![Shir Player](docs/images/banner.png)

# Shir Player

Shir Player is a free music player for Android that plays the music already on your phone. It has no account, no ads, and sends nothing to the internet. It's built for people who want powerful features with a clean, Google-style (Material You) look. It also works well on small, tall phones, like 4-inch "MP3 player" style devices.

## Main features

* **Home and Your Mix:** a fresh mix each time, listening stats based on time you actually listened, album of the day, and an optional launcher mode so it can be your home screen.
* **Library:** songs, albums, artists, genres, folders (phone and SD card by name) and playlists, with a letter scroll bar and pull down to rescan.
* **Sound:** an equaliser with draggable points and adjustable curve width, ReplayGain, speed and pitch, fades and crossfade, and a sleep timer.
* **Your data:** play counts, favourites, ratings, full backup and restore, and an importer for Musicolet backups.
* **Languages:** English, Hebrew, Yiddish, French and Spanish, with full right-to-left support.
* Updates itself from GitHub releases.
* Developer options with about a million customisation options to get it how you like.
* Home launcher option to set your device so it's like a proper MP3 player, with a widget in the top bar to open the rest of your apps.

## Download

Get the newest APK from [Releases](https://github.com/mbrose138-rgb/Shir-Player/releases/latest) and open it on your phone. After that, Shir Player updates itself: **Settings → Help and info → Check for updates** (it also checks once a week).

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

## I'd love your advice on

1. What's missing that would make you switch from your current player?
2. Anything confusing in the layout or Settings?
3. Bugs or crashes. The app offers to share a crash report if it ever closes unexpectedly.

Many thanks to The c_S for the ideas and suggestions for updates. A lot of what's in Shir Player started there. (And sorry for hijacking your project 🫣)

Thanks for trying it. Every suggestion helps.

**Built by RFKosher for YiDream**

## For developers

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
