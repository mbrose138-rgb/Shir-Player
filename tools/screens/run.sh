#!/bin/bash
# Runs inside the emulator job: installs the app, adds sample songs, walks the screens and saves screenshots.
P=com.binnyrose.shirplayer
O=tools/screens/out; mkdir -p $O; rm -f $O/*
F=tools/screens/find.py
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
shot() { sleep ${2:-3}; adb exec-out screencap -p > "$O/$1.png"; dump; cp ui.xml "$O/$1.xml"; echo "shot $1"; }
tap() { dump; xy=$(python3 $F ui.xml "$1" $2); if [ -n "$xy" ]; then adb shell input tap $xy; echo "tap $1 at $xy"; sleep 2; return 0; else echo "NOT FOUND: $1"; return 1; fi; }

# A phone like the person's: 3.99" 400x960 (267x640 dp), shown sharp at 2x
adb shell wm size 800x1920
adb shell wm density 480
adb shell cmd uimode night yes
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true

adb push music/. /sdcard/Music/ >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary || true
find music -name '*.mp3' | while read -r f; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/${f#music/}" >/dev/null 2>&1; done
sleep 10

adb install -r -g app/build/outputs/apk/debug/*.apk
adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null
shot 00-start 10
tap "Skip" && shot 01-after-skip 12

# Library, songs, play one
tap "Library"; shot 10-library
tap "Songs"; shot 11-songs
tap "Harbour Lights" || tap "Paper Lanterns"; sleep 3
shot 12-playing
# Open Now Playing from the mini player
tap "Harbour Lights" last || tap "Paper Lanterns" last
shot 20-nowplaying 4
adb shell input keyevent KEYCODE_BACK; sleep 2

# Artists and Albums
tap "Artists"; shot 30-artists
tap "Albums"; shot 31-albums

# Playlists: make a couple so the page is not empty
tap "Playlists"; shot 40-playlists-empty
for name in Road%sTrip Shabbos%sTable Focus; do
  tap "New playlist" && adb shell input text "$name" && sleep 1 && tap "OK"
done
shot 41-playlists

# Home last, after a play
tap "Home"; shot 50-home 4
adb shell input swipe 400 1500 400 600 400; shot 51-home-scrolled
echo done; ls $O
