// JNI bridge between the Kotlin NeuTts object and the NeuTTS C API (neutts.h).
//
// One model and one voice live here for the app's lifetime. Synthesis calls run one
// at a time (the C API serialises calls on a model); the UI disables the buttons while
// one is in flight. Streaming runs on the calling thread, so its audio/word callbacks
// fire on that same attached Java thread and can call back into Kotlin directly.
#include <jni.h>
#include <neutts.h>
#include <android/log.h>

#include <atomic>
#include <mutex>
#include <string>

#define TAG "NeuTtsDemo"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static JavaVM *g_jvm = nullptr;
static neutts_model *g_model = nullptr;
static neutts_voice *g_voice = nullptr;
static std::atomic<bool> g_cancel{false};
static std::mutex g_lifecycle;   // guards g_model / g_voice against open/close races

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *) {
    g_jvm = vm;
    return JNI_VERSION_1_6;
}

// The callbacks run on a thread that called a native method, so it is already attached;
// GetEnv succeeds. AttachCurrentThread is only a safety net.
static JNIEnv *env() {
    JNIEnv *e = nullptr;
    if (g_jvm->GetEnv(reinterpret_cast<void **>(&e), JNI_VERSION_1_6) == JNI_OK) return e;
    if (g_jvm->AttachCurrentThread(&e, nullptr) == JNI_OK) return e;
    return nullptr;
}

static const char *err_or_null() {
    const char *e = neutts_last_error();
    return e ? e : "unknown error";
}

// Per-call context for the streaming callbacks: a global ref to the Kotlin listener and
// the method ids to call on it, resolved once when the stream starts.
struct StreamCtx {
    jobject listener;     // global ref
    jmethodID on_audio;   // ([F)V
    jmethodID on_word;    // (ILjava/lang/String;DD)V
    jmethodID on_done;    // (ILjava/lang/String;)V
};

static std::atomic<size_t> g_cb_chunks{0};
static std::atomic<size_t> g_cb_samples{0};

static int audio_cb(const float *samples, size_t n, void *user) {
    if (g_cancel.load()) { LOGW("audio_cb: cancelled"); return 0; }   // returning 0 stops the stream
    StreamCtx *ctx = static_cast<StreamCtx *>(user);
    JNIEnv *e = env();
    if (!e || !ctx || !ctx->listener) { LOGW("audio_cb: no env/ctx/listener"); return 0; }
    jfloatArray arr = e->NewFloatArray(static_cast<jsize>(n));
    if (!arr) { LOGW("audio_cb: NewFloatArray failed (n=%zu)", n); return 0; }
    e->SetFloatArrayRegion(arr, 0, static_cast<jsize>(n), samples);
    e->CallVoidMethod(ctx->listener, ctx->on_audio, arr);
    e->DeleteLocalRef(arr);
    if (e->ExceptionCheck()) { LOGW("audio_cb: exception from onAudio (n=%zu)", n); e->ExceptionClear(); return 0; }
    g_cb_chunks.fetch_add(1);
    g_cb_samples.fetch_add(n);
    return 1;
}

static void word_cb(int index, const char *text, double start_s, double end_s, void *user) {
    StreamCtx *ctx = static_cast<StreamCtx *>(user);
    JNIEnv *e = env();
    if (!e || !ctx || !ctx->listener || !text) return;
    jstring jt = e->NewStringUTF(text);
    e->CallVoidMethod(ctx->listener, ctx->on_word, index, jt, start_s, end_s);
    e->DeleteLocalRef(jt);
    if (e->ExceptionCheck()) e->ExceptionClear();
}

static void notify_done(JNIEnv *e, StreamCtx *ctx, jint status) {
    if (!e || !ctx || !ctx->listener) return;
    jstring err = nullptr;
    if (status != NEUTTS_OK) err = e->NewStringUTF(err_or_null());
    e->CallVoidMethod(ctx->listener, ctx->on_done, status, err);
    if (err) e->DeleteLocalRef(err);
    if (e->ExceptionCheck()) e->ExceptionClear();
}

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeVersion(JNIEnv *e, jobject) {
    return e->NewStringUTF(neutts_version());
}

JNIEXPORT jstring JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeLastError(JNIEnv *e, jobject) {
    return e->NewStringUTF(err_or_null());
}

JNIEXPORT jboolean JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeOpen(JNIEnv *e, jobject,
                                              jstring backbone, jstring decoder,
                                              jstring dataDir, jint threads, jint telemetry) {
    const char *cb = e->GetStringUTFChars(backbone, nullptr);
    const char *cd = e->GetStringUTFChars(decoder, nullptr);
    const char *cdata = e->GetStringUTFChars(dataDir, nullptr);

    neutts_options options = neutts_options_default();
    options.data_dir = cdata;
    options.n_threads = threads;
    options.telemetry = telemetry;

    neutts_model *model = nullptr;
    neutts_status st = neutts_model_open(cb, cd, &options, &model);

    e->ReleaseStringUTFChars(backbone, cb);
    e->ReleaseStringUTFChars(decoder, cd);
    e->ReleaseStringUTFChars(dataDir, cdata);

    if (st != NEUTTS_OK) { LOGE("model_open failed: %s", err_or_null()); return JNI_FALSE; }
    std::lock_guard<std::mutex> lock(g_lifecycle);
    if (g_model) neutts_model_close(g_model);      // replace any previous model
    g_model = model;
    g_voice = nullptr;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeClose(JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_lifecycle);
    if (g_voice) { neutts_voice_close(g_voice); g_voice = nullptr; }
    if (g_model) { neutts_model_close(g_model); g_model = nullptr; }
}

JNIEXPORT jboolean JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeSupportsLanguage(JNIEnv *e, jobject, jstring language) {
    if (!g_model) return JNI_FALSE;
    const char *cl = e->GetStringUTFChars(language, nullptr);
    jboolean ok = neutts_supports_language(g_model, cl) ? JNI_TRUE : JNI_FALSE;
    e->ReleaseStringUTFChars(language, cl);
    return ok;
}

JNIEXPORT jboolean JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeOpenVoice(JNIEnv *e, jobject,
                                                   jstring voicePath, jstring transcript,
                                                   jstring language) {
    if (!g_model) return JNI_FALSE;
    const char *cv = e->GetStringUTFChars(voicePath, nullptr);
    const char *ct = e->GetStringUTFChars(transcript, nullptr);
    const char *cl = e->GetStringUTFChars(language, nullptr);

    neutts_voice *voice = nullptr;
    uint32_t warnings = 0;
    neutts_status st = neutts_voice_open_ex(g_model, cv, ct, cl, &voice, &warnings);

    e->ReleaseStringUTFChars(voicePath, cv);
    e->ReleaseStringUTFChars(transcript, ct);
    e->ReleaseStringUTFChars(language, cl);

    if (st != NEUTTS_OK) { LOGE("voice_open failed: %s", err_or_null()); return JNI_FALSE; }
    std::lock_guard<std::mutex> lock(g_lifecycle);
    if (g_voice) neutts_voice_close(g_voice);
    g_voice = voice;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeCloseVoice(JNIEnv *, jobject) {
    std::lock_guard<std::mutex> lock(g_lifecycle);
    if (g_voice) { neutts_voice_close(g_voice); g_voice = nullptr; }
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeSynthesize(JNIEnv *e, jobject,
                                                    jstring text, jstring language, jlong seed) {
    if (!g_model || !g_voice) return nullptr;
    const char *ct = e->GetStringUTFChars(text, nullptr);
    const char *cl = e->GetStringUTFChars(language, nullptr);

    neutts_audio *audio = nullptr;
    neutts_status st = neutts_synthesize(g_model, g_voice, ct, cl, static_cast<uint64_t>(seed), &audio);

    e->ReleaseStringUTFChars(text, ct);
    e->ReleaseStringUTFChars(language, cl);

    if (st != NEUTTS_OK || !audio) { LOGE("synthesize failed: %s", err_or_null()); return nullptr; }
    size_t n = 0;
    const float *pcm = neutts_audio_samples(audio, &n);
    jfloatArray arr = e->NewFloatArray(static_cast<jsize>(n));
    if (arr && pcm) e->SetFloatArrayRegion(arr, 0, static_cast<jsize>(n), pcm);
    neutts_audio_free(audio);
    return arr;
}

JNIEXPORT jint JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeSynthesizeStream(JNIEnv *e, jobject,
                                                          jstring text, jstring language,
                                                          jlong seed, jboolean sentences,
                                                          jobject listener) {
    if (!g_model || !g_voice) return NEUTTS_ERR_INTERNAL;
    const char *ct = e->GetStringUTFChars(text, nullptr);
    const char *cl = e->GetStringUTFChars(language, nullptr);

    StreamCtx ctx{};
    ctx.listener = e->NewGlobalRef(listener);
    jclass cls = e->GetObjectClass(listener);
    ctx.on_audio = e->GetMethodID(cls, "onAudio", "([F)V");
    ctx.on_word = e->GetMethodID(cls, "onWord", "(ILjava/lang/String;DD)V");
    ctx.on_done = e->GetMethodID(cls, "onDone", "(ILjava/lang/String;)V");
    e->DeleteLocalRef(cls);
    g_cancel.store(false);
    g_cb_chunks.store(0);
    g_cb_samples.store(0);

    neutts_stream_options options = neutts_stream_options_default();
    options.sentences = sentences ? 1 : 0;

    neutts_audio *out = nullptr;
    neutts_status st = neutts_synthesize_stream_ex(g_model, g_voice, ct, cl,
                                                   static_cast<uint64_t>(seed), &options,
                                                   audio_cb, nullptr /* sources */,
                                                   word_cb, &ctx, &out);
    LOGI("stream done: status=%d chunks=%zu samples=%zu cut_short=%d",
         st, g_cb_chunks.load(), g_cb_samples.load(), out ? neutts_audio_cut_short(out) : -1);
    notify_done(e, &ctx, st);
    if (out) neutts_audio_free(out);

    e->DeleteGlobalRef(ctx.listener);
    e->ReleaseStringUTFChars(text, ct);
    e->ReleaseStringUTFChars(language, cl);
    return st;
}

JNIEXPORT void JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeCancelStream(JNIEnv *, jobject) {
    g_cancel.store(true);
}

JNIEXPORT jstring JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeNormalise(JNIEnv *e, jobject,
                                                   jstring text, jstring language) {
    if (!g_model) return nullptr;
    const char *ct = e->GetStringUTFChars(text, nullptr);
    const char *cl = e->GetStringUTFChars(language, nullptr);
    char *out = nullptr;
    neutts_status st = neutts_normalise(g_model, ct, cl, &out);
    e->ReleaseStringUTFChars(text, ct);
    e->ReleaseStringUTFChars(language, cl);
    if (st != NEUTTS_OK || !out) return nullptr;
    jstring jout = e->NewStringUTF(out);
    neutts_string_free(out);
    return jout;
}

// Returns the status; writes neutts_voice_create_ex's warning bits into warnings[0].
JNIEXPORT jint JNICALL
Java_com_example_neuttsdemo_NeuTts_nativeCloneVoice(JNIEnv *e, jobject,
                                                    jstring encoderPath, jfloatArray samples,
                                                    jint sampleRate, jstring transcript,
                                                    jstring language, jstring outPath,
                                                    jintArray warnings) {
    if (!g_model) return NEUTTS_ERR_INTERNAL;
    const char *ce = e->GetStringUTFChars(encoderPath, nullptr);
    const char *ct = e->GetStringUTFChars(transcript, nullptr);
    const char *cl = e->GetStringUTFChars(language, nullptr);
    const char *co = e->GetStringUTFChars(outPath, nullptr);

    jsize n = e->GetArrayLength(samples);
    jfloat *pcm = e->GetFloatArrayElements(samples, nullptr);
    uint32_t w = 0;
    neutts_status st = neutts_voice_create_ex(g_model, ce, pcm, static_cast<size_t>(n),
                                              sampleRate, ct, cl, co, &w);
    e->ReleaseFloatArrayElements(samples, pcm, JNI_ABORT);

    e->ReleaseStringUTFChars(encoderPath, ce);
    e->ReleaseStringUTFChars(transcript, ct);
    e->ReleaseStringUTFChars(language, cl);
    e->ReleaseStringUTFChars(outPath, co);

    if (warnings) {
        jint ww = static_cast<jint>(w);
        e->SetIntArrayRegion(warnings, 0, 1, &ww);
    }
    if (st != NEUTTS_OK) LOGE("clone failed: %s", err_or_null());
    return st;
}

} // extern "C"