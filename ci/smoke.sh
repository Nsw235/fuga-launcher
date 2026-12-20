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
# Menu FUGA : proposition quand il est éteint, puis service réel par-dessus une autre appli
key F12; shot menu-1-proposer; key BACK
adb shell settings put secure enabled_accessibility_services tv.fuga.launcher/tv.fuga.launcher.MenuService
adb shell settings put secure accessibility_enabled 1; sleep 5
# Clavier virtuel branché à Android : ses touches suivent le même chemin que celles de HID HOP.
# « adb input » ne convient pas, il contourne les services d'accessibilité.
cat > clavier.py <<'P'
import json,subprocess,sys
codes=[1,28,59,88,102,103,105,106,108,139,158]
c=[{"id":1,"command":"register","name":"Clavier test","vid":6421,"pid":21248,"bus":"usb","configuration":[{"type":100,"data":[1]},{"type":101,"data":codes}]},{"id":1,"command":"delay","duration":2500}]
for k in sys.argv[1:]:
    for v in (1,0): c+=[{"id":1,"command":"inject","events":[1,int(k),v,0,0,0]},{"id":1,"command":"delay","duration":80}]
    c.append({"id":1,"command":"delay","duration":1200})
r=subprocess.run(["adb","shell","uinput","-"],input="\n".join(map(json.dumps,c)),text=True,capture_output=True,timeout=60)
if r.returncode or r.stderr: print("uinput :",r.returncode,r.stdout[-300:],r.stderr[-300:])
P
opened() { adb shell dumpsys window windows | grep -q "Menu FUGA"; }
adb shell am start -W -a android.settings.SETTINGS; sleep 3
python3 clavier.py 88; shot menu-2-ouvert
if opened; then echo "::notice::F12 ouvre le menu par-dessus les réglages Android"
else
  echo "::warning::menu absent ; services : $(adb shell dumpsys accessibility | grep -i 'fuga' | head -6 | tr '\r\n' '  ' | cut -c1-600)"
  echo "::warning::journal : $(adb logcat -d -s FUGA AndroidRuntime AccessibilityManagerService | tail -8 | tr '\r\n' '  ' | cut -c1-900)"
fi
key DPAD_DOWN; key DPAD_DOWN; shot menu-3-vpn
python3 clavier.py 88; shot menu-4-referme; opened && echo "::warning::F12 ne referme pas le menu" || true
python3 clavier.py 139; opened && echo "::notice::la touche Menu marche aussi" || echo "::warning::touche Menu sans effet"
key DPAD_CENTER; sleep 2; shot menu-5-accueil
adb shell am start -W -a android.settings.SETTINGS; sleep 2
python3 clavier.py 88; key BACK; opened && echo "::warning::Retour ne ferme pas le menu" || true
python3 clavier.py 88; key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot menu-6-retour
python3 clavier.py 88; key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot menu-7-ferme
adb shell settings delete secure enabled_accessibility_services; adb shell settings put secure accessibility_enabled 0
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
# Jeux
key DPAD_CENTER; sleep 2; shot jeux-1-liste
key DPAD_UP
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
key DPAD_DOWN; key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot fic-0-sans-acces; key DPAD_CENTER; shot fic-0-autoriser; key BACK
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
# Fichiers : dossiers réels, et clé USB virtuelle
adb shell appops set tv.fuga.launcher MANAGE_EXTERNAL_STORAGE allow
adb shell sm set-virtual-disk true; sleep 4
DISK=$(adb shell sm list-disks | tr -d '\r' | head -1); [ -n "$DISK" ] && adb shell sm partition "$DISK" public || true; sleep 8
adb shell sm list-volumes all
adb shell mkdir -p /sdcard/Download/Photos /sdcard/Documents
python3 - <<'P'
import struct,zlib
w,h=640,360
raw=b''.join(b'\0'+b''.join(bytes((x*255//w,y*255//h,160)) for x in range(w)) for y in range(h))
c=lambda t,d:struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d))
open('affiche.png','wb').write(b'\x89PNG\r\n\x1a\n'+c(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+c(b'IDAT',zlib.compress(raw))+c(b'IEND',b''))
o=[b'<</Type/Catalog/Pages 2 0 R>>',b'<</Type/Pages/Kids[3 0 R 4 0 R]/Count 2>>']+[b'<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents %d 0 R/Resources<</Font<</F 7 0 R>>>>>>'%n for n in(5,6)]
for t in(b'Page un',b'Page deux'):
    x=b'BT /F 48 Tf 80 700 Td ('+t+b') Tj ET';o.append(b'<</Length %d>>stream\n'%len(x)+x+b'\nendstream')
o.append(b'<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>')
d=b'%PDF-1.4\n';p=[]
for i,x in enumerate(o): p.append(len(d));d+=b'%d 0 obj'%(i+1)+x+b'endobj\n'
q=len(d);d+=b'xref\n0 8\n0000000000 65535 f \n'+b''.join(b'%010d 00000 n \n'%i for i in p)+b'trailer<</Size 8/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF'%q
open('contrat.pdf','wb').write(d)
open('notes.txt','w').write('\n'.join(f'Ligne {i} : texte de test, accents éàü.' for i in range(60)))
P
for f in affiche.png contrat.pdf notes.txt; do adb push $f /sdcard/Download/ > /dev/null; done
adb push affiche.png /sdcard/Download/Photos/ > /dev/null
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_LEFT; key DPAD_LEFT; key DPAD_CENTER; sleep 1; shot fic-1-accueil
key DPAD_CENTER; sleep 1; shot fic-2-dossier
key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot fic-3-image; key BACK
key DPAD_DOWN; key DPAD_CENTER; sleep 2; key DPAD_DOWN; sleep 1; shot fic-4-pdf; key BACK
key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot fic-5-texte; key BACK
adb shell input keyevent --longpress DPAD_CENTER; sleep 2; shot fic-6-actions
key DPAD_CENTER; sleep 3; shot fic-7-copie; key DPAD_CENTER
adb shell input keyevent --longpress DPAD_CENTER; sleep 2; key DPAD_RIGHT; key DPAD_CENTER; shot fic-8-supprimer
key DPAD_RIGHT; key DPAD_CENTER; sleep 1; shot fic-9-supprime
adb shell ls /sdcard/Download | grep -q notes.txt && echo "::warning::notes.txt toujours là"
key BACK; key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot fic-10-usb; key BACK
key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 2; shot sto-1-sans-detail
adb shell appops set tv.fuga.launcher GET_USAGE_STATS allow; key BACK; key DPAD_CENTER; sleep 3; shot sto-2-detail
key DPAD_CENTER; sleep 3; shot sto-3-android
adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1 || true
adb shell cat /sdcard/u.xml | python3 -c "
import re,sys,subprocess
m=re.search(r'resource-id=\"android:id/button1\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.stdin.read())
if m:
    a,b,c,d=map(int,m.groups());subprocess.run(['adb','shell','input','tap',str((a+c)//2),str((b+d)//2)])
else: print('::warning::confirmation du nettoyage introuvable')"
sleep 4; shot sto-4-nettoye
# Braqueurs : chargement puis site officiel
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 1
key DPAD_UP; key DPAD_UP; key DPAD_UP; key DPAD_DOWN; key DPAD_LEFT; key DPAD_LEFT; key DPAD_LEFT; key DPAD_RIGHT; key DPAD_CENTER; sleep 1
key DPAD_RIGHT; key DPAD_RIGHT; adb shell input keyevent DPAD_CENTER; shot charge-1-braqueurs
sleep 6; shot charge-2-site
adb shell dumpsys activity activities | grep -q "braqueurs.fr" && echo "::notice::braqueurs.fr ouvert" || echo "::warning::braqueurs.fr non ouvert"
# Catalogue : vraie installation de Proton VPN depuis son éditeur (après les autres écrans)
adb shell am start -W -n tv.fuga.launcher/.HomeActivity; sleep 2
key DPAD_DOWN; key DPAD_CENTER; sleep 1; shot apps-1-liste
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
