#!/usr/bin/env bash
# Lance FUGA dans un émulateur Android 14 en 1080p, navigue, et échoue si l'appli plante.
set -eu
mkdir -p shots
adb shell wm size 1920x1080
adb shell wm density 320
adb install -r app-debug.apk
adb logcat -c
adb shell am start -W -n tv.fuga.launcher/.HomeActivity
sleep 8
shot() { adb exec-out screencap -p > "shots/$1.png"; }
key() { adb shell input keyevent "$@"; sleep 2; }
shot 1-accueil
key DPAD_CENTER; shot 2-bientot
key BACK; key DPAD_UP; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; shot 3-stream
key DPAD_DOWN; key DPAD_CENTER; shot 4-non-installee
key BACK; key DPAD_DOWN; key DPAD_DOWN; shot 5-settings
adb logcat -d > shots/logcat.txt
if grep -A20 "FATAL EXCEPTION" shots/logcat.txt; then
  echo "::error::$(grep -A8 'FATAL EXCEPTION' shots/logcat.txt | tr '\n' ' ' | cut -c1-900)"; exit 1
fi
adb shell pidof tv.fuga.launcher
