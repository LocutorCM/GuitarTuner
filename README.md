# EC Guitar Tuner

Android tuner by EC AUDIO, built with Kotlin, Jetpack Compose and an on-device YIN-style pitch detector.

## Features
- Neon dark interface and animated cents gauge.
- Standard EADGBE, Drop D, Drop C and chromatic modes.
- A4 calibration from 430 to 450 Hz.
- 48 kHz mono microphone capture, periodicity detection and pitch smoothing.
- Fallback from Android UNPROCESSED audio source to MIC.

## Build
Open in Android Studio with JDK 17 and Android SDK 35, or run `gradle assembleDebug`.
GitHub Actions builds a debug APK on pushes to `main` or manually from Actions. Download the artifact named `EC-Guitar-Tuner-debug`.

## Detection limitations
This is a practical instrument-tuner heuristic, not a voice classifier. A sustained vowel can also be periodic and may be detected. For the cleanest guitar-only input, use a compatible USB audio interface and mute other sources.