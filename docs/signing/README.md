# Signature permanente — procédure propriétaire
Studio Niko Design · RC78 · package fr.studioniko.automation.qwen.

Le build RC78 48658324904 a réussi, mais la signature est temporaire. Le connecteur GitHub ne donne pas accès à la clé historique ni aux secrets Actions. Une clé privée ne peut pas être reconstruite à partir d'un APK ou de son certificat. Ne jamais désinstaller l'application actuelle, générer une clé de remplacement pour prétendre conserver la continuité, ou envoyer une clé/mot de passe dans le chat.

## 1. Sur un ordinateur de confiance
Prérequis gratuits : Python 3.11+, JDK 17 (keytool), Android SDK Platform Tools + Build Tools 35.0.0, GitHub CLI (uniquement si configuration distante), câble USB. Commandes pour Linux/macOS ou environnement POSIX configuré. Le script ne crée pas de clé et ne publie pas d'APK.

Sauvegarder et exporter les projets depuis NIKOautomation sur un support externe; vérifier leur intégrité et conserver les fichiers/modèles exclus. Activer temporairement le débogage USB sur le Samsung, autoriser uniquement l'ordinateur de confiance, puis:
```sh
adb devices
adb shell pm path fr.studioniko.automation.qwen
```
Copier le chemin exact de base.apk renvoyé (sans le préfixe package:).
```sh
adb pull /chemin/exact/base.apk ancien.apk
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs --min-sdk-version 33 ancien.apk
```
Comparer l'empreinte SHA-256 du certificat à une trace de confiance indépendante. Si aucune trace n'existe, documenter comment l'APK installé a été identifié comme authentique avant d'établir la référence; une release historique ne prouve pas qu'elle est celle installée. Désactiver le débogage USB après récupération. L'APK seul ne contient pas les données des projets.

## 2. Retrouver la clé existante
Rechercher le keystore historique dans les sauvegardes du propriétaire, sans le déposer sur GitHub. Il doit être au format PKCS12 et conservé hors du dépôt. Si seule une clé JKS valide existe, préparer une conversion locale contrôlée préservant la même clé et le même certificat, sans écraser l'original. En cas de perte définitive de la clé, aucune mise à jour compatible avec la signature historique ne peut être assurée par ce mécanisme : préparer une migration séparée, avec sauvegarde vérifiée et décision explicite du propriétaire. Ne pas désinstaller.

## 3. Vérifier avant toute modification
Depuis la branche android-rc78-final-qualification:
```sh
python3 docs/signing/prepare_signing.py --previous ancien.apk \
  --build-tools "$ANDROID_HOME/build-tools/35.0.0" \
  --keystore /chemin/prive/historique.p12 --alias ALIAS_HISTORIQUE \
  --expected-cert EMPREINTE_SHA256_VERIFIEE
```
Le script demande les mots de passe localement (saisie masquée), vérifie le package, le certificat, la possession de la clé et que versionCode 40 est supérieur à la version installée. Sans --apply, aucune modification GitHub.

## 4. Configurer GitHub si la vérification réussit
L'administrateur doit autoriser son propre CLI GitHub (`gh auth login`) et examiner les workflows autorisés à utiliser les secrets. Relancer la commande précédente avec `--apply`. Le script active le contrôle de signature permanente, épingle le certificat et transfère quatre secrets par stdin à GitHub. Il laisse NIKO_ALLOW_CANDIDATE_ARTIFACT=false afin de ne pas autoriser la redistribution avant la revue des licences. En cas de configuration partielle, réparer la configuration avant compilation; ne pas désactiver les portes. Conserver une sauvegarde chiffrée hors ligne de la clé.

Puis relancer la qualification RC78 sur GitHub Actions. Une signature permanente vérifiée ne suffit pas à prouver la migration ni à autoriser la distribution. Revue des droits, essais ARM64 physiques, sauvegarde/restauration et décision de livraison restent requis.

## 5. Sortie privée
Si le propriétaire dispose de la clé et de l'environnement de compilation, il peut compiler localement en reprenant les étapes de préparation des modèles et dépendances du workflow RC78. Le Gradle existant accepte NIKO_KEYSTORE_PATH, NIKO_ANDROID_STORE_PASSWORD, NIKO_ANDROID_KEY_ALIAS, NIKO_ANDROID_KEY_PASSWORD (ne pas les écrire dans un historique de commandes). Avant installation utiliser tools/verify_apk_upgrade.py avec ancien.apk, le candidat, les outils SDK et le certificat de confiance; vérifier aussi les licences, la sauvegarde et la migration. Ce document ne certifie pas une compilation locale effectivement réalisée.

**Aucune nouvelle clé, aucun secret accessible au connecteur, aucune publication, aucun Vercel.** Les contributions originales et notices tierces demeurent protégées.
