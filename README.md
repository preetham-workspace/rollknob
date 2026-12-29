# RollKnob

A subtle floating control knob for Android that stays tucked at the edge of your display until you need hands-free auto-scrolling.

![RollKnob Preview](screenshots/preview.png)

## Download APK

Grab the latest automatically built APK from the [Releases page](https://github.com/preetham-workspace/rollknob/releases/latest).

## Highlights

- One tap starts smooth auto-scrolling; tap again to pause immediately
- Long-press and drag anywhere; snaps neatly to screen edges
- Double-tap expands a quick action menu
- 7 color swatches (Graphite, Blue, Green, Amber, Red, Indigo, and more)
- 3 speed presets plus fine-tuned custom speed slider (`px/s`)

## Tech Stack

- Kotlin · Jetpack Compose · Android Overlay & Accessibility Service · Gradle (Kotlin DSL)

## Build Locally

1. Open this folder in **Android Studio**.
2. Remove the `debugConfig` signing line in `app/build.gradle.kts` if building without a custom debug keystore.
3. Run on an emulator or physical Android device (Android 7.0+ / API 24+).
