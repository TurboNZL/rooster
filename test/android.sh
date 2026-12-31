#!/bin/bash
# Opens the Android app in an emulator against the demo, and checks it from the inside.
set -u; mkdir -p out; ORIGIN=http://10.0.2.2:7690 node test/demo.mjs & D=$!; sleep 2; P=nz.turbo.rooster
adb install -r android/app/build/outputs/apk/debug/app-debug.apk; adb logcat -c
# a slow emulator's own "isn't responding" dialogs would sit over the app
adb shell settings put global hide_error_dialogs 1; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb shell "am start -W -a android.intent.action.VIEW -d 'rooster://connect?url=http%3A%2F%2F10.0.2.2%3A7690' $P"; sleep 4; adb exec-out screencap -p > out/1-connect.png
timeout 60 adb shell uiautomator dump /sdcard/u.xml >/dev/null; B=$(adb shell cat /sdcard/u.xml | grep -o 'text="Connect"[^>]*bounds="[^"]*"' | grep -o '\[[0-9,]*\]\[[0-9,]*\]' | tr '[],' ' '); set -- $B; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 7; adb exec-out screencap -p > out/2-list.png
adb forward tcp:9333 localabstract:webview_devtools_remote_$(adb shell pidof $P | tr -d '\r'); timeout 180 node test/android.mjs; R=$?
adb logcat -d -s AndroidRuntime:E chromium:E > out/log.txt; grep -A12 FATAL out/log.txt && R=1; kill $D; exit $R
