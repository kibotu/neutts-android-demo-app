# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-30

### Added

- First release of the NeuTTS Android demo app: a Jetpack Compose UI over the
  [NeuTTS Mini 1](https://github.com/neuphonic/neutts) C engine via JNI.
- Text to speech in 9 languages with 20 stock voices.
- Streaming synthesis and playback with word timings.
- On-device voice cloning from a recorded sample plus transcript.
- Text normalisation preview, seed, thread count, sentence-splitting and
  streaming options.
- Night-theme Material 3 UI with edge-to-edge layout.
- GitHub Actions workflow that builds a signed APK and an AAB on version tags
  and attaches them to the GitHub release.