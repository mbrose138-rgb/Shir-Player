adb install v05.apk; echo "exit $?"
adb shell pm list packages | grep shir
adb shell dumpsys package com.binnyrose.shirplayer | grep -E "versionName|signatures" | head
adb shell pm install-create 2>&1 | head -1
