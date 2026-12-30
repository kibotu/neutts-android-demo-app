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

## Demo

[Watch the app speak a sentence end to end](docs/demo.mp4) — 26 s, 0.6 MB,
driven by maestro (`maestro record maestro/speak.yaml`), re-encoded with x264.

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
2. First launch offers to download the ~224 MB model weights from Hugging
   Face (gated repo): paste a token from an account that accepted the terms.
   Wi-Fi advised, once; the token is kept on the device only.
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

The 224 MB model weights are neither bundled nor in the repo: they sit behind
a gated Hugging Face license, so **the app downloads them at runtime** into
internal storage on first launch (see Getting started). A build needs no
fetch. For a manual or offline copy of the same files — or to check copies
against the repo's `SHA256SUMS` — see the notebook-style guide
[docs/model-download.md](docs/model-download.md).

```
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:assembleRelease :app:bundleRelease   # signed release APK + AAB
```

Release builds are signed with the demo keystore checked in at
`keystore/neutts-demo.jks` (passwords in `app/build.gradle.kts`). It is a
demo identity for sideloading only — this app is not meant for a store.

The AAR can only be rebuilt on Linux or in Docker (the ICU text front end
needs a Linux/macOS host); see `build/build-aar.sh`.

## Size analysis

[Ruler](https://github.com/kibotu/ruler) measures the bundle file by file for
the target device:

```
./gradlew :app:analyzeReleaseBundle
```

HTML and JSON reports land in `app/build/reports/ruler/release/`.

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