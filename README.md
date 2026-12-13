![Shir Player](docs/images/banner.png)

# Shir Player

**An offline music player and home screen for Android.** Built by RFKosher.

Shir Player plays the music already on your phone, with no account, and nothing about your music or listening ever leaves the phone (it only goes online to check for a newer version). It has a clean Google-style (Material You) look sized for small, tall screens such as a 3.99″ 400×960 Android 13 phone. Hebrew and Yiddish read right to left.

## Download

Get the newest APK from [Releases](https://github.com/mbrose138-rgb/Shir-Player/releases/latest) and open it on your phone. After that, Shir Player updates itself: **Settings → Help and info → Check for updates** (it also checks about once a day).

## Screenshots

<p>
  <img src="docs/images/home.png" width="200" alt="Home: clock and Your Mix">
  <img src="docs/images/nowplaying.png" width="200" alt="Now Playing">
  <img src="docs/images/artists.png" width="200" alt="Artists">
  <img src="docs/images/albums.png" width="200" alt="Albums">
</p>
<p>
  <img src="docs/images/artist-page.png" width="200" alt="An artist's page">
  <img src="docs/images/playlists.png" width="200" alt="Playlists">
  <img src="docs/images/home-2.png" width="200" alt="Home: library tiles, Jump back in, moods">
  <img src="docs/images/home-3.png" width="200" alt="Home: forgotten favourites, finish these albums">
</p>

*Real screenshots from the app on a 400×960 phone.*

## Features

- **Your Mix and Home:** a fresh mix each time, listening stats, album of the day, and an optional launcher mode with a clock.
- **Library:** songs, albums, artists, genres, folders (phone storage and memory card by name) and playlists, with a letter scroll bar and pull down to rescan.
- **Sound:** a built-in equaliser per device, ReplayGain, speed and pitch, fades and crossfade, sleep timer.
- **Your data:** play counts, real listening time, favourites, backups, and an importer for Musicolet backups.
- **Languages:** English, Hebrew, Yiddish, French and Spanish.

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
