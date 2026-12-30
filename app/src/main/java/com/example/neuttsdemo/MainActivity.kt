package com.example.neuttsdemo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.neuttsdemo.ui.ChipRow
import com.example.neuttsdemo.ui.ClearButton
import com.example.neuttsdemo.ui.NeuTtsTheme
import com.example.neuttsdemo.ui.SectionLabel
import com.example.neuttsdemo.ui.Success
import com.example.neuttsdemo.ui.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is dark-only: transparent bars with light icons, content draws behind them.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { NeuTtsApp() }
    }
}

/** One word's timing, in seconds, as the stream reports it. */
data class WordTiming(val index: Int, val text: String, val start: Double, val end: Double)

/** All the screen's state in one holder, so the native callbacks can mutate it safely. */
class AppState {
    var text by mutableStateOf("")
    var language by mutableStateOf("en")
    var voiceName by mutableStateOf("")
    var seedText by mutableStateOf("0")
    var threads by mutableStateOf(0)          // 0 = the engine's default
    var streaming by mutableStateOf(true)
    var sentences by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var engineReady by mutableStateOf(false)
    var needsModels by mutableStateOf(false)   // weights not downloaded yet
    var modelVersion by mutableStateOf("")
    var statusText by mutableStateOf("Starting…")
    var defaultLang by mutableStateOf("en")      // language the default texts were filled for
    var normalised by mutableStateOf<String?>(null)
    var words by mutableStateOf<List<WordTiming>>(emptyList())
    var voices by mutableStateOf<List<Voice>>(emptyList())
    var selectedTab by mutableStateOf(0)

    // Clone tab
    var recName by mutableStateOf("")
    var recLanguage by mutableStateOf("en")
    var recTranscript by mutableStateOf("")
    var recordedSamples by mutableStateOf<FloatArray?>(null)
    var isRecording by mutableStateOf(false)
    var cloneStatus by mutableStateOf("")
    var cloneWarnings by mutableStateOf(0)
}

@Composable
fun NeuTtsApp() {
    val context = LocalContext.current
    val state = remember { AppState() }
    val player = remember { AudioPlayer(context.filesDir) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val scope = rememberCoroutineScope()
    val recordStop = remember { AtomicBoolean(false) }
    var recMs by remember { mutableStateOf(0L) }

    // Native streaming callbacks fire on the synthesis thread; marshal UI updates to main.
    val listener = remember {
        object : StreamCallback {
            override fun onAudio(samples: FloatArray) = player.push(samples)
            override fun onWord(index: Int, text: String, startS: Double, endS: Double) {
                handler.post { state.words = state.words + WordTiming(index, text, startS, endS) }
            }
            override fun onDone(status: Int, error: String?) { /* handled after the call returns */ }
        }
    }

    fun voicesFor(lang: String) = state.voices.filter { it.language == lang }

    // Copy the small bundled pieces out of assets, then open the model. The
    // weights are a runtime download; until they are on disk, the UI shows the
    // download card instead of the engine.
    suspend fun loadEngine() {
        val files = context.filesDir
        state.statusText = "Preparing model files…"
        withContext(Dispatchers.IO) { Assets.ensureCopied(context) }
        if (!Models.present(File(files, "models"))) {
            state.needsModels = true
            state.statusText = "Model files missing"
            return
        }
        state.needsModels = false
        state.statusText = "Loading model…"
        val ok = withContext(Dispatchers.Default) {
            NeuTts.nativeOpen(
                Assets.backbone(files).path, Assets.decoder(files).path,
                Assets.dataDir(files).path, 0, 0,
            )
        }
        val stock = withContext(Dispatchers.IO) { Voices.loadStock(context.assets) }
        val cloned = withContext(Dispatchers.IO) { ClonedVoices.load(context) }
        state.voices = stock + cloned
        state.engineReady = ok
        state.modelVersion = runCatching { NeuTts.nativeVersion() }.getOrDefault("?")
        if (ok) {
            state.language = "en"
            state.voiceName = voicesFor("en").firstOrNull()?.name ?: ""
            state.statusText = "Ready"
        } else {
            state.statusText = "Model failed to load: ${NeuTts.nativeLastError()}"
        }
    }

    LaunchedEffect(Unit) { loadEngine() }

    // Ticks the recording timer while the mic is open.
    LaunchedEffect(state.isRecording) {
        if (state.isRecording) {
            recMs = 0
            while (state.isRecording) { delay(100); recMs += 100 }
        }
    }

    // First fill: default texts for the starting language, per field.
    LaunchedEffect(Unit) {
        state.defaultLang = state.language
        if (state.text.isBlank()) state.text = Samples.tts(state.language)
        if (state.recTranscript.isBlank()) state.recTranscript = Samples.clone(state.recLanguage)
    }

    fun speak() {
        if (state.busy || !state.engineReady) return
        // Match by name first; a clone picked under another language still resolves.
        val voice = state.voices.firstOrNull { it.name == state.voiceName && it.language == state.language }
            ?: state.voices.firstOrNull { it.name == state.voiceName }
        if (voice == null) { state.statusText = "Choose a voice"; return }
        if (state.text.isBlank()) { state.statusText = "Type something first"; return }
        state.busy = true
        state.words = emptyList()
        state.normalised = null
        state.statusText = "Synthesising…"
        scope.launch {
            val files = context.filesDir
            val voicePath = (if (voice.cloned) Assets.clonedVoice(files, voice.name)
                             else Assets.stockVoice(files, voice.name)).path
            val opened = withContext(Dispatchers.Default) {
                NeuTts.nativeOpenVoice(voicePath, voice.transcript, voice.language)
            }
            if (!opened) {
                state.busy = false
                state.statusText = "Voice error: ${NeuTts.nativeLastError()}"
                return@launch
            }
            val seed = state.seedText.toLongOrNull() ?: 0L
            try {
                if (state.streaming) {
                    player.begin()
                    val code = withContext(Dispatchers.Default) {
                        NeuTts.nativeSynthesizeStream(state.text, state.language, seed, state.sentences, listener)
                    }
                    if (code != 0) state.statusText = "Error: ${NeuTts.nativeLastError()}"
                    player.end {
                        handler.post {
                            state.busy = false
                            if (!state.statusText.startsWith("Error")) state.statusText = "Done"
                        }
                    }
                } else {
                    val audio = withContext(Dispatchers.Default) {
                        NeuTts.nativeSynthesize(state.text, state.language, seed)
                    }
                    if (audio == null) {
                        state.busy = false
                        state.statusText = "Error: ${NeuTts.nativeLastError()}"
                    } else {
                        state.statusText = "Playing…"
                        player.play(audio) {
                            handler.post { state.busy = false; state.statusText = "Done" }
                        }
                    }
                }
            } catch (t: Throwable) {
                state.busy = false
                state.statusText = "Error: ${t.message}"
            }
        }
    }

    fun stopSpeech() {
        NeuTts.nativeCancelStream()
        player.stop()
        state.busy = false
        state.statusText = "Stopped"
    }

    fun normalise() {
        if (!state.engineReady || state.text.isBlank()) return
        scope.launch {
            val result = withContext(Dispatchers.Default) { NeuTts.nativeNormalise(state.text, state.language) }
            state.normalised = result ?: "Error: ${NeuTts.nativeLastError()}"
        }
    }

    @SuppressLint("MissingPermission")
    fun recordAudio(maxSeconds: Int): FloatArray? {
        val sr = 16000
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, sr * 2))
        } catch (t: Throwable) { return null }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return null }
        val chunk = ShortArray(sr / 2)
        val all = ArrayList<Short>(sr * maxSeconds)
        try {
            rec.startRecording()
            while (all.size < sr * maxSeconds && !recordStop.get()) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n > 0) for (i in 0 until n) all.add(chunk[i])
            }
        } finally {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        if (all.isEmpty()) return null
        return FloatArray(all.size) { all[it] / 32768f }
    }

    fun doRecord() {
        recordStop.set(false)
        state.isRecording = true
        state.cloneStatus = ""
        scope.launch {
            val samples = withContext(Dispatchers.IO) { recordAudio(10) }
            state.isRecording = false
            state.recordedSamples = samples
            state.cloneStatus = if (samples != null) "" else "Recording failed"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) doRecord() else state.cloneStatus = "Microphone permission denied" }

    fun startRecord() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) doRecord() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun cloneVoice() {
        val samples = state.recordedSamples
        if (samples == null) { state.cloneStatus = "Record a sample first"; return }
        if (state.recName.isBlank()) { state.cloneStatus = "Give the voice a name"; return }
        if (state.recTranscript.isBlank()) { state.cloneStatus = "Type what is said in the recording"; return }
        val encoder = Assets.encoder(context.filesDir)
        if (!encoder.exists()) { state.cloneStatus = "Voice encoder model is missing"; return }
        if (state.busy) return
        state.busy = true
        state.cloneStatus = "Cloning…"
        scope.launch {
            val outFile = Assets.clonedVoice(context.filesDir, state.recName)
            outFile.parentFile?.mkdirs()   // the engine writes the .mtv here; the dir must exist
            val outPath = outFile.path
            val warnings = IntArray(1)
            val st = withContext(Dispatchers.Default) {
                NeuTts.nativeCloneVoice(encoder.path, samples, 16000,
                    state.recTranscript, state.recLanguage, outPath, warnings)
            }
            state.busy = false
            if (st == 0) {
                val cloned = state.voices.filter { it.cloned }.toMutableList()
                cloned.removeAll { it.name == state.recName }
                cloned.add(Voice(state.recName, state.recLanguage, state.recTranscript, cloned = true))
                ClonedVoices.save(context, cloned)
                state.voices = state.voices.filterNot { it.cloned } + cloned
                state.cloneWarnings = warnings[0]
                state.cloneStatus = "Cloned '${state.recName}' — tap it below to speak with it"
            } else {
                state.cloneStatus = "Clone failed: ${NeuTts.nativeLastError()}"
            }
        }
    }

    NeuTtsTheme {
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                TabRow(selectedTabIndex = state.selectedTab) {
                    Tab(selected = state.selectedTab == 0, onClick = { state.selectedTab = 0 }) {
                        Text("Text to speech", Modifier.padding(12.dp),
                             color = tabColor(state.selectedTab == 0))
                    }
                    Tab(selected = state.selectedTab == 1, onClick = { state.selectedTab = 1 }) {
                        Text("Voice cloning", Modifier.padding(12.dp),
                             color = tabColor(state.selectedTab == 1))
                    }
                }
                Column(
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    StatusBanner(state)
                    if (state.needsModels) ModelDownloadCard { scope.launch { loadEngine() } }
                    if (state.selectedTab == 0) {
                        SpeakTab(state, ::voicesFor, ::speak, ::stopSpeech, ::normalise)
                    } else {
                        CloneTab(state, recMs, ::startRecord, { recordStop.set(true) }, ::cloneVoice) { voice ->
                            state.voiceName = voice.name
                            state.language = voice.language
                            state.selectedTab = 0
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tabColor(selected: Boolean) =
    MaterialTheme.colorScheme.let { if (selected) it.onSurface else it.onSurfaceVariant }

@Composable
private fun StatusBanner(state: AppState) {
    val scheme = MaterialTheme.colorScheme
    val dot = when {
        state.statusText.startsWith("Error") || state.statusText.startsWith("Model failed") ||
            state.statusText.startsWith("Voice error") -> scheme.error
        state.busy || !state.engineReady -> scheme.primary
        else -> Success
    }
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer)) {
        Column {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Text(
                    if (state.engineReady) "NeuTTS ${state.modelVersion}" else "Loading…",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                state.statusText,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 34.dp, end = 14.dp, bottom = 10.dp),
            )
            if (!state.engineReady) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SpeakTab(
    state: AppState,
    voicesFor: (String) -> List<Voice>,
    onSpeak: () -> Unit,
    onStop: () -> Unit,
    onNormalise: () -> Unit,
) {
    OutlinedTextField(
        value = state.text, onValueChange = { state.text = it },
        label = { Text("Say something") }, modifier = Modifier.fillMaxWidth(), minLines = 4,
        trailingIcon = { ClearButton(state.text.isNotEmpty()) { state.text = "" } },
    )

    ChipRow("Speak in", Languages.codes, state.language, { code ->
        val old = state.language
        state.language = code
        // Swap the default only while it is still untouched.
        if (state.text == Samples.tts(old)) state.text = Samples.tts(code)
        // A selected clone stays selected: it can speak in any language.
        val current = state.voices.firstOrNull { it.name == state.voiceName }
        if (current == null || !current.cloned) {
            state.voiceName = voicesFor(code).firstOrNull()?.name ?: ""
        }
    }, labelOf = Languages::label)

    // A cloned voice is a speaker embedding: the engine speaks it in any
    // language, so clones lead the list under every language.
    val shown = state.voices.filter { it.cloned } + voicesFor(state.language)
    ChipRow("Voice", shown.map { it.name }, state.voiceName,
            onSelect = { state.voiceName = it },
            labelOf = { name ->
                val v = shown.first { it.name == name }
                if (v.cloned && v.language != state.language)
                    "${v.name} · ${Languages.label(v.language)}" else v.name
            })

    EngineOptions(state)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onSpeak, enabled = state.engineReady && !state.busy, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Speak")
        }
        FilledTonalButton(onStop, enabled = state.busy, modifier = Modifier.weight(0.62f)) { Text("Stop") }
        TextButton(onNormalise, enabled = state.engineReady && state.text.isNotBlank(),
                    modifier = Modifier.weight(0.78f)) { Text("Normalise") }
    }

    state.normalised?.let { text ->
        Card(shape = RoundedCornerShape(16.dp),
             colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel("Read as")
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    if (state.words.isNotEmpty()) {
        SectionLabel("Word timings")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.words.forEach { w ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp)) {
                    Text(
                        "${w.text} · ${"%.2f".format(w.start)}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EngineOptions(state: AppState) {
    Card(shape = RoundedCornerShape(16.dp),
         colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Engine")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.seedText,
                    onValueChange = { raw -> state.seedText = raw.filter(Char::isDigit) },
                    label = { Text("Seed") }, modifier = Modifier.weight(1f), singleLine = true,
                )
                Column(Modifier.weight(1.2f)) {
                    Text("Threads: ${if (state.threads == 0) "auto" else state.threads.toString()}",
                         style = MaterialTheme.typography.bodySmall,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = state.threads.toFloat(),
                        onValueChange = { state.threads = it.toInt() },
                        valueRange = 0f..8f, steps = 7,
                        colors = SliderDefaults.colors(
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            thumbColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                SwitchRow("Streaming", state.streaming, onChange = { state.streaming = it })
                SwitchRow("By sentence", state.sentences, onChange = { state.sentences = it })
            }
        }
    }
}

@Composable
private fun CloneTab(
    state: AppState,
    recMs: Long,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onClone: () -> Unit,
    onPickCloned: (Voice) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Clone a voice", style = MaterialTheme.typography.titleLarge)
        Text(
            "Record a few seconds of one person speaking, type what they say, and the engine " +
                "makes a voice on this device. 5–8 s sounds most like them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    OutlinedTextField(value = state.recName, onValueChange = { state.recName = it },
        label = { Text("New voice name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

    ChipRow("Recording language", Languages.codes, state.recLanguage, { code ->
        val old = state.recLanguage
        state.recLanguage = code
        if (state.recTranscript == Samples.clone(old)) state.recTranscript = Samples.clone(code)
    }, labelOf = Languages::label)

    Card(shape = RoundedCornerShape(16.dp),
         colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Read this aloud")
            OutlinedTextField(value = state.recTranscript, onValueChange = { state.recTranscript = it },
                modifier = Modifier.fillMaxWidth(), minLines = 3,
                trailingIcon = { ClearButton(state.recTranscript.isNotEmpty()) { state.recTranscript = "" } })
            Text("Edit the words until they match exactly what you record.",
                 style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (state.isRecording) {
        Card(shape = RoundedCornerShape(16.dp),
             colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${"%.1f".format(recMs / 1000.0)} s", style = MaterialTheme.typography.titleMedium)
                    RecordingWave(Modifier.size(width = 72.dp, height = 28.dp))
                    Text("keep going", style = MaterialTheme.typography.bodySmall,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LinearProgressIndicator(
                    progress = { recMs / 10000f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else if (state.recordedSamples != null) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "${"%.1f".format(state.recordedSamples!!.size / 16000.0)} s",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("recorded — ready to clone", style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onStartRecord, enabled = !state.isRecording && !state.busy, modifier = Modifier.weight(1f)) {
            Text(if (state.isRecording) "Recording…" else "Record")
        }
        FilledTonalButton(onStopRecord, enabled = state.isRecording, modifier = Modifier.weight(0.6f)) {
            Text("Stop")
        }
    }

    Button(onClone, enabled = !state.busy && state.recordedSamples != null,
           modifier = Modifier.fillMaxWidth()) {
        if (state.busy) {
            CircularProgressIndicator(
                Modifier.size(16.dp), strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(10.dp))
            Text("Cloning…")
        } else {
            Text("Clone voice")
        }
    }

    if (state.cloneStatus.isNotEmpty()) Text(state.cloneStatus, style = MaterialTheme.typography.bodyMedium)
    if (state.cloneWarnings != 0) Text("Warnings: ${warnText(state.cloneWarnings)}",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    val cloned = state.voices.filter { it.cloned }
    if (cloned.isNotEmpty()) {
        SectionLabel("Your voices")
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cloned.forEach { v ->
                FilterChip(selected = false, onClick = { onPickCloned(v) }, label = { Text(v.name) })
            }
        }
        Text("Tap a voice to speak with it.", style = MaterialTheme.typography.bodySmall,
             color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Seven bars bobbing while the mic is open — motion says "listening". */
@Composable
private fun RecordingWave(modifier: Modifier = Modifier) {
    var phase by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) { delay(50); phase = (phase + 0.05f) % 1f }
    }
    val barColor = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val bars = 7
        val slot = size.width / bars
        for (i in 0 until bars) {
            val wave = abs(sin((i * 0.9 + phase * 2.0) * PI)).toFloat()
            val h = size.height * (0.25f + 0.75f * wave)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(i * slot + slot * 0.25f, (size.height - h) / 2),
                size = Size(slot * 0.5f, h),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

/** Token field + progress for the one-time gated-model download. */
@Composable
private fun ModelDownloadCard(onFinished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var fraction by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        token = prefs(context).getString("hf_token", "").orEmpty()
    }

    Card(shape = RoundedCornerShape(16.dp),
         colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Model files")
            Text(
                "The ~224 MB model weights are not inside the app: they live in a gated " +
                    "Hugging Face repo. Paste a token from an account that accepted the terms " +
                    "and the app downloads them into internal storage, once.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = token, onValueChange = { token = it },
                label = { Text("Hugging Face token") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Button(
                onClick = {
                    running = true
                    failed = false
                    fraction = 0f
                    note = "Starting…"
                    scope.launch {
                        val result = Models.download(File(context.filesDir, "models"), token) { done, name, frac ->
                            fraction = (done + frac) / Models.fileCount
                            note = "$name  ${"%.0f".format(frac * 100)}%"
                        }
                        running = false
                        result.onSuccess {
                            prefs(context).edit().putString("hf_token", token).apply()
                            onFinished()
                        }.onFailure {
                            note = "Download failed: ${it.message}"
                            failed = true
                        }
                    }
                },
                enabled = token.isNotBlank() && !running,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (running) "Downloading…" else "Download models (~224 MB)") }
            if (running) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            // No token yet, or the last attempt failed: the terms have to be
            // accepted on the model repo before any token can download it.
            if (token.isBlank() || failed) {
                TextButton(onClick = {
                    val opened = runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW,
                                   Uri.parse("https://huggingface.co/neuphonic/neutts-mini-1"))
                        )
                    }.isSuccess
                    if (!opened) note = "No browser found on this device"
                }) { Text("Agree to the license on Hugging Face") }
            }
            Text("The token is kept on this device only.",
                 style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun prefs(context: Context) =
    context.getSharedPreferences("neutts-demo", Context.MODE_PRIVATE)

private fun warnText(bits: Int): String {
    val out = ArrayList<String>()
    if (bits and 1 != 0) out += "too short"
    if (bits and 2 != 0) out += "too long"
    if (bits and 4 != 0) out += "edge noise"
    if (bits and 8 != 0) out += "timing"
    if (bits and 16 != 0) out += "transcript mismatch"
    if (bits and 32 != 0) out += "noisy"
    if (bits and 64 != 0) out += "phone quality"
    if (bits and 128 != 0) out += "echo"
    return out.joinToString(", ").ifEmpty { "none" }
}