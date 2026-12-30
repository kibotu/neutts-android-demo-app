# NeuTTS Android

On-device speech for the [NeuTTS Mini 1](https://github.com/neuphonic/neutts) engine:
text to speech in 9 languages, 20 stock voices, streaming playback with word
timings, and voice cloning recorded on the device.

NeuTTS upstream ships the C engine and the models — but no Android app. This
repository is that missing app: a Jetpack Compose UI over the engine's C API
through a small JNI bridge, plus the `neutts.aar` built from source.

| Speak | Clone |
|---|---|
| ![Speak tab](docs/screenshots/speak.png) | ![Clone tab](docs/screenshots/clone.png) |

## Features

- **Text to speech** in 9 languages, 20 stock voices, streaming or whole-buffer.
- **Word timings** shown as they stream in.
- **Voice cloning**: record 5–8 seconds, type the transcript, get a `.mtv`
  voice built on the device. Cloned voices are remembered across launches.
- **Normalise** preview (how the engine reads your text), seed, thread count,
  sentence splitting.
- Night-theme Material 3 UI, edge to edge. Fully offline after first launch.

## Getting started

1. Download `app-release.apk` from [Releases](../../releases) and install it
   (`adb install app-release.apk`, or sideload).
2. First launch copies ~225 MB of models into internal storage. That takes
   30–60 s once; later launches are quick.
3. **Text to speech**: type, pick language and voice, press **Speak**.
   **Voice cloning**: **Record** a few seconds, edit the transcript until it
   matches what you said, then **Clone voice** and tap the new voice in
   "Your voices".

The models come from a gated Hugging Face repo under the NeuTTS Open License.
They are bundled here for personal and demo use — check the license before
redistributing them.

## Building from source

Requirements: JDK 17+, Android SDK with platform 37, NDK 28.2.13676358 and
CMake 3.31.1 (the Gradle wrapper fetches Gradle itself). The prebuilt
`app/libs/neutts.aar` and the 2.7 MB stock voices are checked in.

The 224 MB model weights are **not** in the repo: they sit behind a gated
Hugging Face license. Fetch them once into `app/src/main/assets/models/` from
[neuphonic/neutts-mini-1](https://huggingface.co/neuphonic/neutts-mini-1) —
accept the terms with your account, then download with your token:

- `neutts-backbone-q8_0.gguf`
- `neutts-decoder-q8_0.gguf`
- `neutts-voice-encoder-q8_0.gguf`
- `japanese/` — char.bin, COPYING, left-id.def, matrix.bin, pos-id.def,
  rewrite.def, right-id.def, sys.dic, unk.dic

The release workflow performs the same fetch using the `HF_TOKEN` repo secret.
Step-by-step, notebook style: [docs/model-download.md](docs/model-download.md).

```
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:assembleRelease :app:bundleRelease   # signed release APK + AAB
```

Release builds are signed with the demo keystore checked in at
`keystore/neutts-demo.jks` (passwords in `app/build.gradle.kts`). It is a
demo identity for sideloading only — this app is not meant for a store.

The AAR can only be rebuilt on Linux or in Docker (the ICU text front end
needs a Linux/macOS host); see `build/build-aar.sh`.

## Tests

UI flows live in `maestro/`:

```
maestro test maestro/speak.yaml
```

They drive the app on a connected device: launch, wait for the engine, type,
speak, and assert playback reaches "Done".

## License

Code here is demo material; the bundled models and voices are governed by the
[NeuTTS Open License](https://github.com/neuphonic/neutts) and the gated
Hugging Face repo they come from.