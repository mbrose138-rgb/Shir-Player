# Shir Player changelog

Newest first. Each batch is one set of uploads to GitHub.

## 0.4.0 (next upload)

### Latest additions
- Languages: Settings → General → Language: English, Hebrew (עברית), Yiddish (ייִדיש), French and Spanish. Hebrew and Yiddish flip the whole layout right to left. Menus, headings, buttons, navigation, Home, Now Playing and the sleep timer are translated; some longer setting descriptions stay in English for now.
- SD card: Settings → Library → SD card access. Give access to the memory card once; then tag editing, renaming, lyrics (.lrc) files, copying, moving and folder renames work on the card.
- New sleep timer: choose "After a time" or "After songs" at the top, a big readout, slider with − and +, quick times, fade-out and let-the-last-song-finish switches, and the running timer with a Turn off button.
- New loading circle matching Google's latest (Material 3 Expressive): a rounded shape that morphs and turns inside a tinted circle.
- Quick Settings tile: add "Shir Player" to the pull-down panel to play or pause, showing the current song.
- Your year in music: listening time, plays, biggest month, month-by-month chart, top songs and artists, and a Share button. Open it from Listening stats (sparkle button) or the Home chips.
- Speed: a pill under the seek bar shows the speed; tap it to change. The speed window has a slider with − and +, a "For this file only" checkbox, and no preset boxes.
- The shuffle / repeat / lyrics / queue row sits in a grey pill.
- Now Playing ⋮: Speed removed (use the pill). Skip buttons, When I tap the artwork…, Home and Skip silence only appear in developer mode.
- Album artists show the art of their most-played album; artists and albums use each song's own artwork, so pictures load more reliably.
- Colourful placeholder art when a song has no artwork at all.
- Dragging to reorder is smooth: the row follows your finger and the others slide out of the way.
- Settings → Song menu (developer mode) is one list: switch options on or off and drag them into order.
- Home settings tidied: one "Edit Home" (on/off, order, reset); the old per-section switches are gone.
- Developer name is now RoseStudios. The full changelog is in the app: Settings → Help and info → What's new.

### Now Playing, redesigned in Google's style
- At the top, only the close arrow, "Playing from …" (tap for queues) and ⋮.
- Bigger artwork; the heart sits beside the title; a big pill play button.
- −10 and +10 buttons beside the controls. Hold one to set how far it jumps with a slider, or to turn the skip buttons off.
- One quiet row underneath: shuffle, repeat, lyrics (speech-bubble icon), queue.
- Tapping the artwork plays or pauses. Long-press it to choose: do nothing, play/pause, show it full size, or change the artwork.
- Swipe down anywhere on the screen to close.
- Speed now uses a slider with − and + buttons and quick chips.
- Developer option: turn off hold previous/next to rewind/fast-forward.

### Settings
- Developer mode (top of Settings → General). Off: only everyday settings. On: every setting appears. Search always finds everything.
- New Now Playing settings page. Launcher options, Song menu and Hidden songs are developer settings.
- "Import from Musicolet" removed; use Back up and Restore.
- "Next and previous buttons" renamed "Headphone and car next/previous buttons" (it only affects those buttons).

### Song menu
- Removed: Lyrics, Set as ringtone, Create shortcut. Library menu: also no Bookmarks or Go to artist. Now Playing menu: no Add to queue or Select.
- Copy to and Move to only appear when you select songs inside a folder.
- Hide from library is off by default (switch it on in Settings → Song menu).
- Song info: tap the artist, album, album artist, genre or folder to go there. Reset play count and Clear history are buttons here now.

### Reordering
- A Google-style grip on the right of each row: hold and slide to move. Edit Home, the queue, playlists and Library tabs (tab order is new). Fixes the queue grip losing its place after one move.

### Scanning
- A "Scanning library" page shows how far the scan has got. Pressing Scan again while it runs just reopens the page instead of restarting.
- The page has the "leave out" options: excluded folders, songs shorter than, .nomedia folders, voice notes and podcasts.
- Progress bars use the same Google wavy style everywhere.

### New layout
- A thin bar at the top of Home and the Library replaces the three-button bar at the bottom. Settings (gear) and Search sit on the left; Home, Playing and Library on the right. Long-press any icon to see its name.
- In launcher mode the bar also has an All apps button, and the clock sits just below it.
- The mini player now sits at the very bottom of the screen.

### Home
- Smart Mix, Decades and Transitions are no longer on Home. The transition settings are still in Settings.
- Pinned, Recently added and Never played are off by default. Switch them on in Edit Home or Settings → Home & launcher.

### Fixes
- Artwork: the mini player, lists, lock screen and player background now show each song's own embedded picture. Before, songs that Android filed under the same album (often songs with no album tag, grouped by folder) all showed one picture. The big tap-to-zoom view was already right.
- Screen transitions are quicker and smoother: a short slide with no cross-fade. Settings → Interface → Screen animations: Off, Quick or Normal.

### Added
- Folder artwork: cover.jpg or folder.jpg from the song's folder when a song has no artwork.
- Folders with a .nomedia file are skipped when scanning (on by default).
- Multi-select on the Albums and Artists tabs: long-press a tile, tap more, then use the selection bar.
- Audiobook mode (Settings → Resume): files over 20, 30 or 60 minutes stay out of Shuffle all, moods and Your Mix, and always remember their position.
- Hide the status and navigation bars on Home (launcher mode).
- Large buttons on the Shir Player lock screen.
- A playlist for each Bluetooth device (Settings → Headset): connect it once, then choose its playlist.

## Library on Home and launcher extras
- Home sections: stats line, Your Mix, Continue listening, Library tiles, Pinned, Jump back in, Moods, Album of the day, Recently added, On this day, Forgotten favourites, Never played, Finish these albums, Folders, Top songs, Top artists, Listening stats, widget.
- Edit Home: long-press a section title to move or hide sections; Reset Home; Lock Home layout.
- Long-press tiles on Home: Play, Shuffle, Add to queue, Open, Pin or Unpin. "Pin to Home" in album, artist, playlist, folder and genre menus.
- Search also finds apps in launcher mode.
- Night Home, Pick-up mode, Battery saver Home and a start-up playlist.
- The app dock was removed.
- Faster swiping between Library tabs; Home no longer rebuilds every time you return to it.

## Launcher mode and speed
- Use as launcher: Shir Player can be the phone's home screen. The Home button always returns to Your Mix.
- Clock, date, battery and the playing song at the top of Home.
- All apps screen with search.
- Settings → Home & launcher page.
- Faster release APK built alongside the debug APK.
- Lists no longer redraw twice a second while music plays; Home and Library sorting run in the background.

## Small screens and consistency
- Full player hides the bottom bar for bigger artwork; Home button in the player.
- Songs tab: Shuffle and sort in one row.
- Compact "Your Mix" on short screens; Home colours follow the theme.
- Song cards (setting), queue rows with playing bars and play counts.
- Undo bar for removing from the queue, hiding and deleting (delete goes to the bin first).
- Artists show the art of their most-played album.

## Earlier
- Notification buttons and colours, Pixel Player navy theme, tabs as icons, Scan library settings, back up and restore, Shir Player lock screen, slide animations, Pixel-style Now Playing with swipe gestures, queue drag to reorder, predictive back, playing bars, vibration, Most played by week, month or year, play-count badges.
