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
key DPAD_LEFT # l'émulateur est en anglais : on prend le français
key DPAD_CENTER; shot setup-3-telecommande
key DPAD_CENTER; shot setup-4-internet
key DPAD_CENTER; shot setup-5-vpn
key DPAD_CENTER; shot setup-5b-vpn-absent
key DPAD_DOWN; key DPAD_CENTER; shot setup-6-pret
sleep 5
shot 1-accueil
# Jeux
key DPAD_CENTER; sleep 2; shot jeux-1-liste
key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; shot jeux-2-braqueurs
key BACK; key DPAD_LEFT; key DPAD_LEFT; key DPAD_UP
for i in 1 2 3 4 5 6; do key DPAD_RIGHT; done; key DPAD_CENTER; key DPAD_DOWN; shot ps-1-tuile
key DPAD_CENTER; shot ps-2-etapes; key DPAD_CENTER; shot ps-3-sans-play-store
key BACK; key DPAD_UP; for i in 1 2 3 4 5; do key DPAD_LEFT; done; key DPAD_CENTER; shot jeux-3-casino
key DPAD_LEFT; key DPAD_CENTER; key DPAD_DOWN; key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot jeux-4-roulette
key DPAD_CENTER; key DPAD_RIGHT; key DPAD_CENTER; key DPAD_CENTER; shot jeux-5-mises
key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_RIGHT; key DPAD_RIGHT; shot jeux-6-avant-lancer
key DPAD_CENTER; sleep 6; shot jeux-7-resultat
key BACK; key DPAD_RIGHT; key DPAD_CENTER; sleep 1; shot jeux-8-blackjack
key DPAD_CENTER; shot jeux-9-main
key DPAD_RIGHT; key DPAD_CENTER; shot jeux-10-fin
for i in 1 2 3 4 5 6 7 8; do key DPAD_CENTER; done; shot jeux-11-suite
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
# Droit
key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; shot droit-0-ouverture; sleep 15; shot droit-1-accueil
key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; key DPAD_CENTER; shot droit-2-sommaire
key DPAD_CENTER; key DPAD_CENTER; key DPAD_CENTER; shot droit-3-plus-bas
for i in 1 2 3 4; do key BACK; done; shot droit-4-retour
shot droit-5-accueil
key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; shot droit-6-clavier
adb shell input text "conges%spayes"; sleep 4; shot droit-7-recherche
for i in 1 2 3 4 5 6 7 8 9 10; do key DPAD_RIGHT; done; key DPAD_DOWN; shot droit-8-resultat
key DPAD_CENTER; shot droit-9-article
key DPAD_RIGHT; key DPAD_DOWN; shot droit-10-suivant
key BACK; shot droit-11-retour
for i in $(seq 12); do adb shell input keyevent DEL; done; adb shell input text "L3121-27"; sleep 4; shot droit-12-numero
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_LEFT; key DPAD_LEFT
# Panneaux de l'accueil
key DPAD_DOWN; key DPAD_LEFT; key DPAD_CENTER; shot 2-bientot
key BACK; key DPAD_UP; key DPAD_UP; key DPAD_CENTER; shot 4-non-installee
key BACK; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; sleep 1; shot tv-1-stream
key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot tv-2-chaines
key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; shot tv-3-francetv
# le site vidéo lui-même fait tomber l émulateur : à vérifier sur la clé
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_DOWN; key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot msg-1-liste
key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; shot msg-2-whatsapp
key DPAD_CENTER; sleep 2; shot msg-3-installation; key BACK; key BACK
key DPAD_DOWN; key DPAD_CENTER; shot msg-4-snapchat
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot reg-1-connexion
key DPAD_RIGHT; key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 5; shot reg-2-test
key DPAD_LEFT; key DPAD_DOWN; shot reg-3-telecommande
key DPAD_DOWN; shot reg-4-vpn; key DPAD_DOWN; shot reg-5-affichage
key DPAD_DOWN; key DPAD_RIGHT; shot reg-6-langue
# On passe par chaque langue ; la sélection doit rester sur la ligne choisie.
for l in en es pt de it; do
  key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot lang-$l-reglages
  key BACK; key BACK; sleep 2; shot lang-$l-accueil
  if [ $l = de ]; then
    key DPAD_UP; key DPAD_UP; key DPAD_CENTER; shot lang-de-manque; key BACK
    key DPAD_DOWN; key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot lang-de-jeux; key BACK
    key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot lang-de-applis; key BACK
    key DPAD_RIGHT
  fi
  key DPAD_CENTER; sleep 1; for i in 1 2 3 4; do key DPAD_DOWN; done; key DPAD_RIGHT
done
for i in 1 2 3 4 5; do key DPAD_UP; done; key DPAD_CENTER; sleep 2; key BACK; key BACK; sleep 1; shot lang-fr-retour
# Catalogue : vraie installation de Proton VPN depuis son éditeur (après les autres écrans)
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot apps-1-liste
for i in 1 2 3 4 5 6; do key DPAD_DOWN; done; key DPAD_CENTER; shot apps-2-autoriser
key BACK; adb shell appops set tv.fuga.launcher REQUEST_INSTALL_PACKAGES allow
key DPAD_CENTER; sleep 1; shot apps-3-telechargement
for i in $(seq 40); do adb shell dumpsys activity activities | grep -qi "packageinstaller" && break; sleep 3; done; sleep 2; shot apps-4-confirmation
adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1 || true
adb shell cat /sdcard/u.xml | python3 -c "
import re,sys,subprocess
m=re.search(r'text=\"(?:INSTALL|Install)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.stdin.read())
if m:
    a,b,c,d=map(int,m.groups());subprocess.run(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)])
else: print('bouton installer introuvable')"
for i in $(seq 20); do adb shell pm path ch.protonvpn.android > /dev/null 2>&1 && break; sleep 2; done; sleep 4; shot apps-5-installe
adb shell pm path ch.protonvpn.android || echo "::warning::Proton VPN non installé : $(adb logcat -d -s FUGA | tail -4 | tr '\n' ' ' | cut -c1-500)"
adb logcat -d -s FUGA | grep -q "API GitHub" && echo "::notice::Secours GitHub utilisé : $(adb logcat -d -s FUGA | grep "API GitHub" | head -1 | cut -c1-200)" || true
key DPAD_CENTER; key DPAD_CENTER; shot apps-6-actions
key BACK; for i in 1 2 3 4 5 6 7; do key DPAD_UP; done; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_RIGHT; key DPAD_CENTER; key DPAD_DOWN; shot apps-7-jeux
key DPAD_UP; key DPAD_UP; key DPAD_CENTER; sleep 1; adb shell input text "tor"; sleep 2; shot apps-8-recherche
# Sans aucune action : l'aide télécommande doit apparaître seule, puis retour à la langue ; on choisit l'anglais.
adb shell pm clear tv.fuga.launcher
adb shell am start -W -n tv.fuga.launcher/.HomeActivity
sleep 22; shot en-1-aide-auto
key DPAD_CENTER; shot en-2-langue
key DPAD_CENTER; sleep 2; shot en-3-remote
key DPAD_CENTER; sleep 2; shot en-4-network
adb logcat -d > shots/logcat.txt
if grep -A20 "FATAL EXCEPTION" shots/logcat.txt; then
  echo "::error::$(grep -A8 'FATAL EXCEPTION' shots/logcat.txt | tr '\n' ' ' | cut -c1-900)"; exit 1
fi
adb shell pidof tv.fuga.launcher
