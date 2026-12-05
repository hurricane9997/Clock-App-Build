# Clock — Android

Modern digital clock with live time, 12/24-hour display, optional seconds, world clocks, real alarms (repeat days, snooze, lock-screen ringing) and a searchable world clock, stopwatch, countdown timer, and light/dark appearance.

## Build an APK using GitHub Actions

1. Upload the contents of this folder to the root of a GitHub repository.
2. Use `main` as the branch.
3. Open **Actions** and select **Build Android APK**.
4. Tap **Run workflow** (or push a commit to `main`).
5. Open the completed run and download the `Clock-debug-apk` artifact.
6. Extract the artifact ZIP and install `app-debug.apk` on your Android phone.

## Local build

Requires JDK 17, Gradle 8.11.1, Android SDK platform 35, and build-tools 35.0.0.

Run from the folder containing `settings.gradle.kts`:
```bash
gradle --no-daemon clean assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.
