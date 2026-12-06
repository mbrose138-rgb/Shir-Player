# Shir Player

Developed by RoseStudios.

A standalone Android music player with Musicolet's offline, multi-queue behaviour and a PixelPlayer-style UI. It's sized for small, tall screens: the target device is a 3.99″ 400×960 Android 13 phone.

Application ID: `com.binnyrose.shirplayer`. (Internal Kotlin package names still say `luma`; users never see them.)

## Build

You need JDK 21, the Android SDK (platform 37) and an internet connection for Gradle.

```bash
./gradlew testDebugUnitTest   # policy-engine unit tests
./gradlew assembleDebug       # → app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or push this folder to a GitHub repo. `.github/workflows/build.yml` builds the APK and attaches it to the workflow run as an artifact.

On Linux Mint without Android Studio: install `openjdk-21-jdk`, download the Android "command line tools only" package, then run `sdkmanager "platforms;android-37" "build-tools;37.0.0"` and set `ANDROID_HOME`.

## Layout

- `policy/`: pure-Kotlin resume and play-count rules (unit-tested)
- `data/`: Room database, MediaStore scanner, settings (DataStore), track identity
- `playback/`: ExoPlayer engine (queues, resume, counting, sleep, fades), media service, equaliser
- `backup/`: Musicolet backup importer
- `ui/`: Compose screens

See `docs/PARITY.md` for what is and isn't done.
