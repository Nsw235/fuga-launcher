#!/usr/bin/env bash
# Lance FUGA dans un émulateur Android 14 en 1080p, navigue, et échoue si l'appli plante.
set -eu
mkdir -p shots
adb shell wm size 1920x1080
adb shell wm density 320
adb install -r app-debug.apk
adb logcat -c
shot() { adb exec-out screencap -p > "shots/$1.png"; }
key() { adb shell input keyevent "$@"; sleep 2; }
adb shell settings put secure location_mode 3
for p in FINE COARSE; do adb shell pm grant tv.fuga.launcher android.permission.ACCESS_${p}_LOCATION; done
# Premier démarrage en français
adb shell am start -W -n tv.fuga.launcher/.HomeActivity
sleep 1; shot setup-1-chargement
sleep 6; shot setup-2-langue
key DPAD_CENTER; shot setup-3-telecommande
key DPAD_CENTER; shot setup-4-internet
key DPAD_CENTER; shot setup-5-vpn
key DPAD_CENTER; shot setup-5b-vpn-absent
key DPAD_DOWN; key DPAD_CENTER; shot setup-6-pret
sleep 5
shot 1-accueil
key DPAD_CENTER; shot 2-bientot
key BACK; key DPAD_UP; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; shot 3-stream
key DPAD_DOWN; key DPAD_CENTER; shot 4-non-installee
key BACK; key DPAD_DOWN; key DPAD_DOWN; shot 5-settings
# Sans aucune action : l'aide télécommande doit apparaître seule, puis retour à la langue ; on choisit l'anglais.
adb shell pm clear tv.fuga.launcher
adb shell am start -W -n tv.fuga.launcher/.HomeActivity
sleep 22; shot en-1-aide-auto
key DPAD_CENTER; shot en-2-langue
key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot en-3-remote
key DPAD_CENTER; sleep 2; shot en-4-network
adb logcat -d > shots/logcat.txt
if grep -A20 "FATAL EXCEPTION" shots/logcat.txt; then
  echo "::error::$(grep -A8 'FATAL EXCEPTION' shots/logcat.txt | tr '\n' ' ' | cut -c1-900)"; exit 1
fi
adb shell pidof tv.fuga.launcher
