# FUGA Launcher

Launcher Android TV pour la clé H96 Max RK3518 (Android 14). Kotlin, vues Android natives, sans dépendance.

## Récupérer l'APK
Onglet **Actions** > dernier build vert > **Artifacts** > `fuga-launcher-apk`.
Les captures du dernier build sont sur la branche `apercu`.

## Installer sur la clé
    adb connect IP_DE_LA_CLE
    adb install -r app-debug.apk

Puis appuyer sur la touche Accueil et choisir FUGA.

## Rejouer le premier démarrage
    adb shell pm clear tv.fuga.launcher

## Signature
`keystore/test.keystore` est une clé de **test publique**. Ne jamais distribuer de clé HDMI avec elle :
la version finale utilisera une signature privée, rangée dans les secrets GitHub.

## Codes de droit
Textes officiels de la base LEGI (DILA, Licence Ouverte 2.0), embarqués dans `app/src/main/assets/codes.bin`.
Pour les mettre à jour : **Actions** > **Codes de droit** > **Run workflow**, puis relancer **APK**.

## Catalogue d'applis
`app/src/main/assets/catalogue.json` liste les applis, leur source officielle et l'empreinte de signature de l'éditeur.
FUGA passe par le Play Store s'il existe, sinon par l'éditeur, et refuse tout fichier dont la signature diffère.
**Actions** > **Catalogue** vérifie que les sources marchent toujours.

## Langues
Ajouter une langue : copier `res/values/strings.xml` dans `res/values-xx`, le traduire, puis ajouter la langue dans `Languages.kt`.
La compilation échoue s'il manque un texte.

## Menu FUGA
Touche **Menu** ou **F12**, partout, une fois le service activé : Réglages > Télécommande > Menu FUGA.
Pour un test rapide :

    adb shell settings put secure enabled_accessibility_services tv.fuga.launcher/tv.fuga.launcher.MenuService
    adb shell settings put secure accessibility_enabled 1

## Étapes
1. [x] Accueil
2. [ ] Test sur la clé
3. [x] Premier démarrage
4. [x] Games (jetons fictifs uniquement)
5. [x] Droit
6. [x] Catalogue
7. [x] Files
8. [x] Settings
9. [x] Menu FUGA et chargements
10. [x] Langues : français, anglais, espagnol, portugais, allemand, italien
