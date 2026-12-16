# Adhkari (أذكاري)

An offline-first Android app for daily morning/evening adhkar, reminders, and tasbih.

## Features

- Morning and evening adhkar reader with progress tracking
- Daily streaks and session progress
- Custom reminder schedules (morning/evening slots, snooze)
- Optional mini adhkar/ayah popups during the day (overlay bubble)
- Queues missed overlay popups while the phone is locked and shows them after unlock (spaced out)
- Tasbih counter
- Home widget
- Arabic UI, offline data

## Tech

- Kotlin + Jetpack Compose (Material 3)
- DataStore for local persistence
- AlarmManager/notifications for reminders
- Min SDK 24, target SDK 36

## Build & install (debug)

```bash
adb devices -l
./gradlew :app:installDebug
adb shell am start -n com.ns.adhkari/com.ns.adhkari.MainActivity
```

## Release build (local)

The project has a `benchmark` build type (release-optimized, minified, signed with debug keystore) used by CI:

```bash
./gradlew :app:assembleBenchmark
# APK: app/build/outputs/apk/benchmark/app-benchmark.apk
```

For a real Play/production release (`assembleRelease`), configure the release keystore and env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).

## GitHub Release

Pushing a tag like `v0.9` triggers `.github/workflows/build-and-release.yml`, which builds `assembleBenchmark` and uploads the APK to the GitHub Release.

## License

This project is fully open source under the [MIT License](LICENSE). You are free to use, modify, and distribute it, including for commercial purposes, as long as the license notice is kept.
