# Nikoautomation — récupération de la signature historique (lecture seule)

Studio Niko Design • 10 décembre 2026

## Situation vérifiée
- RC78 b98b4afb : qualification réussie (run 48658324904), signature debug temporaire ; aucun APK candidat archivé.
- RC78 consolidée 4b8483de : run 48664026203 distinct, qualification en cours lors de la rédaction.
- Six releases de test anciennes sont présentes dans GitHub Releases. Elles ne prouvent ni le certificat installé ni la disponibilité de sa clé privée.
- La récupération de l'APK installé ne récupère pas ses données privées ni sa clé de signature. Ne pas désinstaller, ne pas effacer les données, ne pas effectuer de mise à jour avant les portes Q6/Q7.

## 1. Identifier le véritable APK installé

Sur un ordinateur équipé de Platform Tools (ADB) et Android SDK Build Tools 35.0.0, activer temporairement le débogage USB sur le téléphone et autoriser uniquement cet ordinateur de confiance. Les commandes ci-dessous sont pour un terminal Bash (Linux/macOS ou environnement Bash avec ADB accessible). Aucun accès root.

```bash
adb devices
# Si plusieurs appareils : sélectionner explicitement le numéro de série.
adb -s SERIAL shell pm path fr.studioniko.automation.qwen
# Copier le chemin exact de base.apk affiché après « package: ».
mkdir -p niko-signing-check
adb -s SERIAL pull '/CHEMIN/EXACT/base.apk' niko-signing-check/installed-base.apk
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs --min-sdk-version 33 niko-signing-check/installed-base.apk
"$ANDROID_HOME/build-tools/35.0.0/aapt" dump badging niko-signing-check/installed-base.apk
```

Remplacer SERIAL et /CHEMIN/EXACT/base.apk par les valeurs réellement affichées. Si le package est absent ou si plusieurs APK de base sont signalés, arrêter et identifier l'installation avant de continuer. Garder l'APK localement. Noter le versionCode et l'empreinte SHA-256 du certificat vérifié (information publique, pas une clé privée). Désactiver le débogage USB à la fin.

## 2. Retrouver la clé correspondante

Chercher dans les sauvegardes privées de l'ordinateur qui a signé l'ancien APK, notamment ~/.android/debug.keystore si une signature debug locale était utilisée, ou le keystore PKCS12 historique. Une clé de runner GitHub éphémère peut être irrécupérable. Comparer les certificats avec keytool -list -v -keystore CHEMIN, sans passer de mot de passe en argument. Ne retenir qu'une clé privée dont le certificat correspond exactement à celui de l'APK installé. Ne jamais transmettre de clé, mot de passe ou valeur base64 dans un chat ou un dépôt.

## 3. Configuration GitHub (propriétaire uniquement)

Dépôt Nikoju1977/Nikoautomation > Settings > Secrets and variables > Actions.
Secrets attendus : NIKO_ANDROID_KEYSTORE_B64 (PKCS12 historique), NIKO_ANDROID_STORE_PASSWORD, NIKO_ANDROID_KEY_ALIAS, NIKO_ANDROID_KEY_PASSWORD.
Variables : NIKO_EXPECTED_CERT_SHA256 (empreinte indépendante vérifiée), NIKO_REQUIRE_STABLE_SIGNING=true. NIKO_ALLOW_CANDIDATE_ARTIFACT=true uniquement après accord du propriétaire pour conserver un candidat signé de qualification. Cette option ne publie pas une release. Le connecteur utilisé ne peut ni lire ni configurer ces secrets.

## 4. Contrôle avant mise à jour

Utiliser le vérificateur existant après compilation signée :
```bash
python tools/verify_apk_upgrade.py --previous niko-signing-check/installed-base.apk --candidate /CHEMIN/candidat.apk --build-tools "$ANDROID_HOME/build-tools/35.0.0" --expected-cert EMPREINTE_VERIFIEE
```
Le script exige même package, même certificat, versionCode strictement croissant et absence de permission INTERNET. Le succès ne prouve pas une migration physique. Sauvegarder et vérifier l'ensemble des données avant installation, puis démontrer leur conservation sur le S20 FE. Si la clé est introuvable, aucun remplacement forcé : concevoir et valider une migration avec sauvegarde/restauration sous contrôle du propriétaire. Ne pas confondre extraction du binaire et sauvegarde des projets.

## Liens
- https://github.com/Nikoju1977/Nikoautomation/releases
- https://github.com/Nikoju1977/Nikoautomation/actions/runs/48664026203
- https://github.com/Nikoju1977/Nikoautomation/settings/secrets/actions

Procédure préparée, non exécutée sur le téléphone. Aucun secret changé, aucun APK publié, aucun déploiement, aucune CI supplémentaire lancée.
