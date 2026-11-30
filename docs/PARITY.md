# Luma Music 0.2: Musicolet parity register

**Read this first.** The code has never been compiled: this workspace can't reach Google Maven or the Android SDK. "Built" below means the code is written and wired to its button or setting. Nothing has been run on a device. The first CI build is the first compile, and some errors are likely.

Sources:
- the user's changelog file (v4.3 and v6.2–6.14.1)
- APKMirror release notes for v4.2, 4.3, 4.5, 4.6, 5.0, 6.0 and 6.14
- Musicolet's store and feature listing
- the user's own Musicolet backup

**The full in-app history from v1.0 still needs to be supplied** (Musicolet → Help and info → What's new).

## Musicolet changelog → Luma

| Musicolet | Feature | Luma status |
|---|---|---|
| 6.14 | Next/Previous act like fast-forward/rewind | Built: Settings → Playback → Next and previous buttons (headphones/car only, or always) |
| 6.14 | Replace/merge when a queue with the same name exists | Built: Settings → Queues (Ask / Replace / Merge / New queue) with an Ask dialog |
| 6.14 | "Our commitment" note | Built: Help and info |
| 6.13 | Export most played songs/artists to CSV | Built: Stats page and Settings → Statistics |
| 6.13 Pro | Automatic CSV at the end of each week/month/year | Built: WorkManager daily check, writes into a chosen folder |
| 6.12 | Bookmarks/notes as separate files; share; open/edit files from elsewhere | Built: Share / Save file / Open file in the bookmarks sheet. Musicolet `.info` JSON compatible |
| 6.11 | Customise blurred background in Now Playing | Built: background style, blur strength, dimming |
| 6.11 | Sleep timer: one-tap recent timers | Built: last 3 timers |
| 6.11 | "Stop after this song" in the queues tab | Built: any song in the queue |
| 6.11 Pro | Screencast / Chromecast | **Not built.** Needs Google Play Services Cast. Waiting on the user's decision |
| 6.9 | Most played artists with play percentage | Built |
| 6.9 | Select lyric lines → copy/share | Built |
| 6.9 | A-B repeat on selected synced lines | Built, plus A/B points from the repeat menu |
| 6.9 | Create/edit LRC | Built: editor with tap-to-sync |
| 6.9 | Different lyrics source per song | Built: Auto / Saved / .lrc / Embedded / None |
| 6.9 | Fast-forward/rewind buttons only for long audio | Built: Never / Always / Long audio (5–60 min threshold) |
| 6.9 | Speed/pitch to 4 decimals | Built: advanced speed control |
| 6.7 | Share Most Played summary | Built as a text share. Automatic monthly/yearly prompt not built |
| 6.6 | Simple/advanced repeat and speed UI | Built |
| 6.5 | Different speed per file | Built (also imported from the Musicolet backup) |
| 6.4 | Create synced lyrics; bookmarks/notes; sleep-timer fade | Built |
| 6.3 Pro | ReplayGain and calculating it | Built. Reads tags, or calculates on the phone (approximate, RG1-style, −18 dBFS). Results are stored in Luma, not written into files |
| 6.2 | Separate equaliser per Bluetooth device | Built, on the phone's system equaliser bands |
| 6.0 | Tab bar top/bottom | Not built (Luma uses a Pixel-style bottom bar) |
| 6.0 | Precise seek with cancel | Partial: the seek bar only seeks on release. A cancel gesture isn't built |
| 6.0 | Widget themes | **Widgets not built** |
| 6.0 | Backup as a single zip | Built (Luma's own format) |
| 5.0 Pro | Crossfade | Partial: fade out then fade in. True overlapping crossfade is not built |
| 5.0 Pro | Artist/genre separators | Built for artists (configurable). Genre splitting not built |
| 5.0 Pro | Most played by week/month/year | Built |
| 4.6 | Own decoder: WMA, ALAC, APE, DSF, AIFF | Built via the Jellyfin Media3 FFmpeg decoder (fallback when the phone lacks one) |
| 4.5 | Lyrics/LRC from Song info; more widget options | Lyrics: built. Widgets: not built |
| 4.4 | Drag all selected songs at once in queues/playlists | **Not built.** Reordering is move up/down per song |
| 4.3 | Clear playback history of songs | Built (song menu) |
| 4.3 | Resume next/previous queue from its last position | Built: ‹ › in Queues, plus a setting |
| 4.3 | Reshuffle a queue when it ends | Built |
| 4.2 | Preview a song without queuing it | Built |
| 4.2 | USB/OTG drives | Whatever MediaStore indexes. Not tested |
| 4.2 | Scan video files as audio | **Not built** |
| 4.2 | Scan inside .nomedia and hidden folders | **Not built** (needs a file walker) |
| 4.2 | MiniPlayer for playback from other apps ("Open with") | **Not built** |
| feature list | Up to 20 queues | Built: 1–30, default 10 (user's choice) |
| feature list | Folder hierarchy + flat view | Built |
| feature list | Multi-select everywhere, invert, bulk actions | Built on song lists. Not yet on album/artist grids |
| feature list | Edit tags of multiple songs | Built |
| feature list | Move/copy songs; rename | Built (files). Renaming folders not built |
| feature list | Add to playlists from notification / widget / lock screen | **Not built** |
| feature list | Lock screen with queue and lyrics | Standard Media3 lock-screen controls only |
| feature list | Full-screen album-art zoom + save to gallery | **Not built** |
| feature list | Share a Now Playing screenshot | **Not built** |
| feature list | Quick search box on every list | Built, placed at the top (as requested): songs, albums, artists, genres/composers, folders, playlists, and every album/artist/playlist/folder page |
| feature list | Android Auto | **Not built** (needs a MediaLibraryService browse tree) |
| feature list | Help/FAQ in app | Help and info page |

## Settings: every option is wired

Appearance:
- theme, colour theme (Pixel default, 7 others, Material You)
- player background with blur and dim, artwork tinting, squiggly/straight bar, artwork shape
- list artwork on/off, compact lists, keep screen on, start tab, Home sections on/off, Library tabs on/off

Library:
- rescan, rescan on launch, minimum length, non-music audio, excluded folders, hidden songs
- artist separators, group by album artist, ignore articles when sorting, file name as title
- All files access

Playback:
- tap action, previous-restart time, next/previous mode, seek steps
- fast-forward/rewind buttons with long-audio threshold, repeat UI, speed UI
- skip silence, play on launch, stop on swipe-away, audio focus, pause on unplug, play on headset connect

Queues: one queue per source, same-name policy, queues to keep, continue from last position, reshuffle at end, duplicates.

Resume and play count: everything from 0.1.

Transitions and sleep: fade on/off, length and curve; sleep fade, finish last song.

Headphones: double/triple-click actions, click window.

Audio: equaliser, per-device profiles, ReplayGain mode, pre-amp, clipping protection, calculate.

Lyrics: text size, follow.

Song menu: every item can be hidden.

Playlists: duplicates, M3U import/export.

Statistics: CSV songs/artists, auto export with folder, clear history, reset counts.

Backup: back up, restore, Musicolet import.

## Unit tests

`PlaybackPolicyTest` (resume and play count, 17 cases) and `TrackKeysTest` were written for 0.1 and haven't been run yet. The new 0.2 code (LRC parser, conflict policy, backup round-trip) has no tests. Those should be added once the first build passes.

## Bug check (0.2.1)

Fixed in this pass:
- The engine's startup ran before some of its fields existed. It was harmless only because of timing; it now runs after everything is set up.
- The first scan after launch could use default settings, ignoring excluded folders. It now reads the saved settings.
- The Library pager kept its old page count after tabs were hidden or shown.
- "Skip songs already in the playlist" wasn't applied.
- Changing ReplayGain or "Separate equaliser per device" only took effect on the next song or device change. Both now apply straight away.

Known risks, which need a device to confirm:
- **Files on a removable SD card:** "All files access" covers internal storage only. On Android 11+, tag editing, rename, copy, move and `.lrc` writing will probably **fail for songs on the SD card**. Playback, stats and lyrics reading are unaffected. Fix: use the Storage Access Framework (one-time folder grant) or MediaStore write requests for files on other volumes.
- **First compile:** Media3 1.10 `MediaSession.Callback.onMediaButtonEvent`, jaudiotagger's Android artwork API and a few icon names have been checked by reading only.
- **Media button resumption from a cold start** (Bluetooth play with the app closed) isn't implemented (`onPlaybackResumption`).


## Changelog batch (delete.txt, Musicolet 0.5.3 – 6.15) — status in 0.3.0

Built: Luma-style multi-band EQ (3/5/10/15/31 bands, pre-amp, bass, balance), fade on play/pause, pause after each song, shuffle modes, pause/resume on mute, zero-volume warning, share artwork, notification buttons (favourite, rewind, forward), Android Auto browse tree, Bluetooth resumption, widgets (4×1, 4×2), open files from other apps, pinned and static shortcuts (album, artist, playlist, folder, shuffle all, favourites, recently added, search), A–Z fast scroller, quick search, range select, multi-playlist picker with ticks, folder rename/exclude, tab history and confirm exit, day/night by time, album grid columns, recently added/played windows, previous week/month/year stats, volume slider, tap title/artist to open, swipe to remove from queue, seek-cancel, "load next song and pause", automatic backups, hide tag clutter, force rescan.

Partial: "Previous week/month/year" uses this app's own history, so imported Musicolet counts are not included. Folder rename on removable SD cards will fail on Android 11+ (same limit as file operations).

Added after 0.3.0: share a Now Playing picture (player menu); full-screen artwork zoom (pinch, pan, double-tap reset) with save to Pictures/Shir Player — tap the artwork on the player.

Settings are sorted into pages: General, Interface, Playback, Audio, Song library and tags, Queues, Resume and play count, Headset/Bluetooth, Notification and widgets, Backup and restore, Advanced (maintenance and anything unplaced). Names follow Musicolet's where its photos were readable.

Not built: audio cutter, translations, Musicolet's own lock screen, tab bar on top, Folder.jpg artwork, Chromecast / Screencast, reverb.

Unverified until a device build: everything above has been written but never compiled or run.

## Batch: headset, notification, small screens
- Headset page: pause on disconnect, resume on Bluetooth/aux connect, resume only if paused by the disconnection.
- Per-file skip silence, m4b scanning, hold-to-change skip length, compact layout for small screens (< 620 dp tall).
- Notification: three configurable button slots (favourite, rewind, forward, loop, next, shuffle, repeat), background (system / album art / light / dark), close button.
- Pixel Player default palette (navy) and a contrast guard on every theme.

## Batch: Pixel-style player and lists
- Player: Pixel Player layout (Now Playing top bar, bar with skip/shuffle/repeat/favourite/more), swipe down to close, swipe artwork to change song, option to hide the bar, art shrinks to fit.
- Lists: animated bars on the playing song, long-press tab names, A-Z fast scroller, vibrations.
- Queue: drag handle to reorder, swipe to remove. Predictive back. Lock screen swipe-up and a test button.
- Most played can cover this week / month / year / all time (page chips and Settings → Library); play-count badge in every song row with a setting to hide it.

## Batch: small-screen layout and consistency
- Player hides the nav bar (more artwork); Home icon in the player top bar.
- Songs tab: Shuffle + sort in one row; quick-search row dropped (Search is in the top bar).
- Home: compact "Your Mix" hero and collage under 620 dp tall; accents follow the theme.
- Song cards setting (default on) for lists and the queue; queue rows show playing bars and play counts.
- Undo bar for queue removal, hide, and delete (delete moves to the bin on Android 11+).
- Artists show the art of their most-played album (fallback: any album).
