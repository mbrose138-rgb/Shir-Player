# Shir Player changelog

Newest first. Each batch is one set of uploads to GitHub.

## 0.6.5

- The A to Z scroll bar is now on the right edge in Songs, Albums, Artists and the other lists.
- Hold any tab at the top of Library for a pop-up: switch tabs off, hold the grip to move them, or show the tabs as text instead of icons.
- Song menus (three dots): swiping up quickly right after opening one no longer makes it jump up and down. It now opens straight to full height.
- Updates: the app now checks GitHub for a new version once a week instead of every day (Settings → Help and info → Check for updates automatically).

## 0.6.4

### Latest additions
- Progress bar: dragging it always works, on any song. A slightly slanted drag used to be taken as a swipe on the player instead.
- New setting: Settings → Now Playing → "Progress bar: drag only". Tapping the bar then does nothing; drag it to move through the song.
- Back returns to the same scroll position: in Settings, and after opening an artist, album, folder or playlist from a list. Switching tabs starts from the top.
- Queues to keep: 10, and the setting now shows without developer mode.
- GitHub page: real screenshots from the app.

## 0.6.3

### Latest additions
- Equaliser: a "Curve width" slider sits under the graph all the time, from Narrow to Wide. It sets how far each dot's bump or dip spreads into its neighbours, like the Q control on studio equalisers; Auto puts it back.
- Equaliser: a small round reset button in the bottom-left corner of the graph puts everything back to flat.
- Equaliser: while it's switched off, touching the graph or a slider says "Turn the equaliser on first to adjust" instead of doing nothing.

## 0.6.2

### Latest additions
- Each new build is published as an update by itself, with its own build number (for example 0.6.2.112); no release to make by hand.
- Equaliser: a Curve width slider (the Q control in studio equalisers). Touch a dot, then make its bump or dip narrow or wide; "Back to automatic width" undoes it.
- Equaliser: smaller dots, and a dot slides side to side (frequency) as freely as up and down.
- Leave the app and come back while it's still running, and it opens on the same page you left.

## 0.6.1

### Latest additions
- Queues page follows your finger: swipe up on Now Playing and it comes up with you, drag its top down and it goes down with you. Let go and it finishes the way you were going, or springs back if you only moved it a little.
- Swiping down on the queue's song list only scrolls the list; it no longer closes the page (drag the title area at the top to close it).

## 0.6.0

### Latest additions
- New app icon: a bold round play button in Material You blue, with a one-colour version for themed icons.
- Queues: swipe up anywhere on Now Playing to open them, and swipe down from the top to close them.
- Now Playing: a bar along the very bottom shows the next song; tap it or swipe up for the queues.
- Now Playing: the queue button is gone from the button pill (swipe up instead).
- Queues: songs are the same size as in the rest of the app, and the move handle is the usual lines icon.
- Queues drop-down: no up arrow; tap the Queues title to close it.
- Folders: a folder opens as its own page that slides in like an artist, with a back button; no more ".." row and no "No songs here" for folders that only hold other folders.
- Skip buttons only show on songs longer than a time you choose: Settings → Now Playing → Skip buttons, with the minutes slider inside.
- A play counts after 50% of a song by default; Settings → A play counts after opens its own page with the percent slider ("Percent of a song").
- Speed always uses Android's own engine; the Speed engine and Speed sound choices are gone.
- Developer mode starts off.
- Removed the "Tapping a song" setting: tapping a song always plays the list from that song.
- Help and info: Check for updates and Check automatically are now on the page itself.
- What's new is closed until you tap it.
- Hold a Library tile on Home (Songs, Albums, Artists, Folders, Playlists, Favourites) to remove it; Edit Home → Reset brings them back.

## 0.5.0

### Latest additions
- Queues page redesigned: the open queue is one row at the top; tap it or pull it down for a drop-down of every queue (drag to reorder, ✕ to close, Rename, Duplicate, Clear).
- Queues page uses the app's own colours instead of the album art's.
- New up-and-down icon for moving songs in the queue.
- Swipe up on the bar at the bottom of Now Playing to open the queues; they slide up over the player.
- New option: Multiple queues. Off = one queue only, and the Queues page shows just the current queue.
- Remembering each song's position is now off by default; switch it on in developer mode, with a minutes slider for which songs.
- Skip buttons show only on songs longer than 20 minutes by default; change the minutes with a slider and − / + buttons.
- Changing songs no longer flashes the player buttons: the old colours stay until the new artwork has loaded.
- Fixed: songs without their own artwork could show another song's picture.
- Album artists tab is hidden by default (Settings → Look → Library tabs).
- Removed: the "When I tap the artwork" choice, earphone double/triple click choices, and a playlist for each headphone.
- Speed engine and Speed sound now sit under Settings → Playback → Speed, for everyone.
- Library: a letter scroll bar on the left of Songs, Albums, Artists and Genres, with a bubble showing the letter.
- Pull down on any Library tab to look for new music.
- Folders shows your phone storage and memory card by name.
- Stats count the time you actually listened, not the songs' lengths.
- Your Mix is a different blend each time.
- If the app ever crashes, it offers to share a crash report next time it opens.
- Now built by RFKosher.
- Shir Player can update itself: Settings → Help and info → Check for updates, and it checks about once a day by itself.
- Releases are now signed with one permanent key, so updates install over the old version.
- Equaliser sounds cleaner: it leaves headroom so boosts don't distort, glides smoothly when you move a slider, and no longer squeezes loud songs.
- Backups now hold everything, including ratings and hidden songs.

## 0.4.0

### Latest additions
- Speed sound: the music-quality stretcher now uses longer slices by default ("Fuller"), keeping more bass and body and less of the robotic, bitty edge. Settings → Transitions → Speed sound lets you pick Fuller, Balanced or Sharper.
- New "Speed engine" choice: Music quality, Android's built-in (the phone's own audio system, like Musicolet; applies after reopening the app) or Standard.
- Fixed: switching Library tabs (especially ones far apart) could leave the page stuck half on one tab and half on another. The tab you tap is highlighted straight away, and the page always lands fully on it.
- Queues page tidied: the queues are thin numbered rows (1, 2, 3…) in a small block at the top, so the songs start much higher; song rows are thinner too, so about ten fit on screen. Songs already played are faded.
- The playing song in the queue is now a solid highlight with dark text (readable on any artwork colour), instead of a see-through tint with coloured text.
- The Queues page has a back arrow and sweeps in from the side; going back sweeps it away to Now Playing.
- Library: on the first tab, one more swipe towards the start goes back to Home.
- Home ↔ Library uses Google's shared-axis motion (a short drift and fade), smoother than sliding two whole pages.
- Music-quality speed: playing faster or slower while keeping the pitch (and changing the pitch on its own) now uses a high-quality stretcher built for music (Signalsmith Stretch, MIT licence) instead of Android's standard one, which was made for speech and smeared music. "Pitch follows speed" still plays like a sped-up record. Developer option to switch back: Settings → Sound and playback → Music-quality speed changes.
- Speed pill: a Pitch slider now sits under the speed slider for everyone (not only in advanced mode), with a "Pitch follows speed" option. When pitch follows speed, the music is simply played faster or slower like a record, with no time-stretching, which is the clearest sound at speeds other than 1×.
- Bug check fixes: tapping an empty part of the Queues page could press whatever was on the page underneath; now nothing gets through.
- Swiping Now Playing down now tracks your finger exactly (the touch handling sat inside the moving layer, which made it lag behind).
- A song's saved place was wiped if you skipped it in its first few seconds (before it jumped to its saved place). Now a place is only cleared when the song really finishes.
- A song that can't be played at the end of a queue no longer starts the whole queue again.
- Tapping a song in a queue that isn't playing: the queue's own current song carries on from where it was; other songs start or resume their own saved place.
- Quick scans read every song once when a reading setting changed (file name as title, website clutter, .nomedia folders), so those settings apply without a manual rescan.
- Equaliser curve: an up/down drag keeps the dot's frequency (sideways only once you clearly move sideways), the dot no longer jumps to your fingertip, and dragging on the curve away from a dot scrolls the page.
- Equaliser: picking a number of bands after placing your own points brings back that band count's saved levels.
- Queues page: the cards show straight away (no empty first frame), and the saved order no longer flickers after a drag.
- Welcome screens: folders you untick are left out even if the first scan was still running.
- Now Playing opens with its artwork and colours straight away: the big artwork and the blurred background are loaded as soon as a song starts, and the colours are remembered.
- Swipe Now Playing down and it follows your finger and is gone the moment you let go. Close button and Back slide it away quickly.
- Closing Now Playing goes back to exactly the page you opened it from (an album, a folder, Settings…), not Home.
- The Playing button is gone from the top bar; open the player from the mini player.
- Home: swipe left to go to the Library (swiping right does nothing).
- Queues page redesigned: each queue is a card you can drag to reorder or close with ✕ (with Undo). Tap a card to open it; its songs show underneath, numbered. Colours follow the artwork, like Now Playing.
- Opening a queue no longer starts it: its songs show faded with "Not playing · tap a song to start this queue" until you tap one.
- When the last song of a queue ends, the music stops. Developer options → When a queue ends: stop, open the next queue paused, play the next queue, or start the same queue again.
- Every song now remembers where you stopped (before, only songs longer than 10 minutes did), and moving the position while paused is saved straight away.
- Sound quality: a speed that showed as 1.00× could really be 1.0000001×, which kept the time-stretcher running and dulled the sound; speeds are now rounded and 1× is exactly 1×. The equaliser no longer restarts its filters while you adjust it (that caused clicks), rounds instead of cutting off, and smooths loud peaks instead of clipping them.
- Equaliser redesigned: a pill switches between Sliders and a new Curve view. Drag the dots up, down or sideways; tap empty space to add a dot (up to 31) and double-tap one to remove it. The line shows the real sound of the equaliser, and bars move with the music behind it.
- Sleep timer: After a time is now three buttons in order, 15 min, 30 min and 1 h.
- Volume steps (Settings → Sound and playback → Volume): 30, 45 or 60 steps instead of the phone's 15, so each volume button press is a smaller change.
- Welcome screens on first open: allow music access, untick folders you don't want, then pick a theme and language. Anyone already using the app skips them.
- Friendly empty screens with a helpful button: empty playlists, favourites, history lists, queue, library and hidden songs. With nothing playing, Now Playing offers "Tap here to shuffle all your songs".
- One-time tips for gestures that are easy to miss (artwork hold, −10/+10 hold, mini player swipes, queue swipes, Home editing, selecting songs). Close one with ✕ and it never comes back.
- Hold any icon button (top bars, Now Playing, mini player) to see its name.
- Simpler settings: in normal mode Playback, Audio, Headphones and Resume are one "Sound and playback" page, and the lock screen options moved to "Notification and lock screen". Developer mode keeps the separate pages.
- "Reset this page" at the bottom of every settings page, and "Reset all settings" on the main settings list (your music, playlists, play counts and history stay).
- Setting descriptions, empty screens, tips and the welcome screens are translated into Hebrew, Yiddish, French and Spanish.
- Mini player gestures: swipe left or right to change song, swipe up to open Now Playing.
- Undo bar after deleting a playlist, clearing listening history (all or one song) and resetting play counts (all or one song).
- Automatic backup: shows when it last ran, and tapping it backs up to the folder straight away.
- Quicker scans: the quiet scan when the app opens only reads new and changed files. A scan you start yourself (Rescan, Scan for music) still reads everything.
- Broken files: a song that can't be played is skipped with a short message instead of stopping the music. Deleted files leave the library; damaged ones show "Couldn't be played last time" until they play again.
- Battery: with the screen off the player checks its position less often, and the artwork caches have a size limit.
- True crossfade: Settings → Sound and playback → Crossfade. The next song starts while the current one fades out (needs "Fade between songs" on).
- Now Playing ⋮: Share Now Playing picture removed. Save queue as playlist is now a developer option (Settings → Now Playing), off by default.
- Restore also takes Musicolet backups: pick the Musicolet .zip in Settings → Backup and restore → Restore, check the preview, then import.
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

## Earlier versions (also in the app: Settings → Help and info → What's new)

### 0.3.1
- Notification: choose the 3 buttons (including a loop button that steps shuffle → repeat all → repeat one), background to match the system, artwork, light or dark, and an optional close button
- Pixel Player navy theme by default, and a contrast guard so text never disappears into its background
- Library tabs as icons (on by default) with a logo, Search and Settings in the top row; long-press a tab icon to see its name; rounded panel behind the lists
- Skip buttons in the player: off, on, or only for songs longer than a time you choose
- Scan library settings: excluded folders, ignore short files, only scan when I ask
- Back up and Restore buttons at the bottom of Settings
- Shir Player lock screen: big artwork, clock, seek bar and controls; swipe up to unlock; a button to test it
- Slide animations for screens, the player and the mini player
- Song menus split: the Now Playing menu and the Library menu each show only what makes sense there
- Pixel-style Now Playing: top bar, a bar of shuffle / repeat / favourite / skip / more, swipe down to close, swipe the artwork to change song, artwork shrinks on small screens
- Drag songs in the queue to reorder them; predictive back gesture
- Animated bars on the song that's playing; small vibrations on play, skip and long press (can be turned off)
- Most played by week, month, year or all time, and a play-count badge on every song (can be turned off)
- Play counts follow the 'A play counts after' setting exactly, and the weekly, monthly and yearly counts reset on time
- Small screens: the player hides the bottom bar for bigger artwork; Shuffle and sort share one row on the Songs tab; compact Your Mix
- Song cards (setting), queue rows with playing bars and play counts, Home colours follow the theme
- Undo bar for removing from the queue, hiding and deleting (delete moves to the bin first)
- Artists show the art of their most-played album

### 0.3
- Renamed Shir Player, by RoseStudios
- Built-in equaliser: 3 to 31 bands, pre-amp, bass boost and left/right balance, identical on every phone (or use the phone's own)
- Notification, lock screen and car buttons for favourite, rewind and fast-forward; share artwork with the system
- Android Auto browsing: queues, favourites, recently played, playlists, albums, artists; Bluetooth play resumes your queue
- Home-screen widgets: 4×1 and a resizable 4×2, light, dark or artwork colour
- Play audio files from other apps; shortcuts for albums, artists, playlists and folders; long-press the app icon for quick actions
- A–Z fast scroller, quick search in long lists, range select, add to or remove from several playlists at once
- Folder options: rename, exclude, add to home screen; renames keep your play counts
- Shuffle by album, artist or folder; shuffle only what's below the current song; pause after each song; fade on play/pause
- Pause when muted, resume when unmuted, warning at zero volume; volume slider in the player
- Tap the title or artist in the player to open its album or artist; swipe a queue row to remove it; drag off the seek bar to cancel
- Day/night theme by time, album grid columns, recently added/played windows, previous week/month/year in Stats
- Automatic daily/weekly backup, hide website clutter in tags, force rescan, back-button tab history, confirm before exit

### 0.2
- Swipe between Library tabs; every list remembers its own sort (artists by name, songs, albums or plays)
- Settings rebuilt: category pages, search, and a full page for every multi-choice option
- Tag editor for one or many songs, with artwork
- Lyrics: embedded, .lrc files or saved in Shir Player; choose the source per song; synced highlighting
- Select lyric lines to copy, share or A-B repeat; create and sync LRC by tapping along
- Rename, copy and move files; preview a song without queuing it
- Bookmarks/notes files: share, save, open (Musicolet .info compatible)
- Queues: replace, merge or ask when a queue with the same name exists; reshuffle at the end; next/previous queue
- Next/Previous as fast-forward/rewind for headphones and car; double/triple-click actions
- ReplayGain: from tags or calculated on the phone, with pre-amp and clipping protection
- Most played artists CSV, automatic CSV export at the end of each week/month/year, shareable summary
- Blurred artwork background, artwork shape, recent sleep timers, simple/advanced repeat and speed
- Backup and restore of everything in one .zip; M3U playlist import/export
- Pixel colour theme by default; FFmpeg decoders for WMA, APE, ALAC, DSF and more

### 0.1
- Multiple queues, per-song resume position, configurable play-count threshold
- PixelPlayer-style Home with Your Mix, stats, Smart Mix and transitions
- Musicolet backup import
