# Nikoautomation V5 Local — Studio Niko

Prototype Android autonome avec Python (Chaquopy 16.1.0, Python 3.11) et moteur C++ llama.cpp **embarqué dans le futur APK** via JNI. La V5 ne requiert ni OllamaServer, ni Termux, ni Docker, ni serveur distant. Elle n'embarque pas encore les poids du modèle : téléchargement et import GGUF en une fois. Le moteur d'inférence lui-même doit encore être compilé et validé par Android. Les 10 moteurs externes du catalogue restent non adaptés ; pas de revendication d'orchestrateur multi-agents complet.

## Téléphone cible

Galaxy S20 FE 5G ARM64, Android 13. `minSdk 24`, `targetSdk 34`, `compileSdk 35`. ABI arm64-v8a pour le téléphone, x86_64 pour les tests sur émulateur. Le code cible le CPU générique ARMv8-A (sans exiger des extensions spécifiques récentes), utilise mmap, au plus quatre threads, contexte 3072 tokens, batch 128, génération plafonnée à 1900 tokens et délai natif 10 minutes. Ce sont des paramètres conservateurs, pas des mesures de performance sur le Samsung. Le moteur peut être trop lent ou être interrompu par Android par manque de mémoire. En cas de difficulté, essayer le 0.5B. Aucun GPU ou NPU garanti.

L'identifiant indépendant `fr.studioniko.automation.local` évite de devoir désinstaller V3 ou V4. Les données restent séparées. La signature permanente est prise en charge par les secrets GitHub déjà prévus, mais pas configurée. Sans secret, la CI produirait un APK de test signé par une clé temporaire, potentiellement incompatible avec les mises à jour ultérieures de V5.

## Modèles officiels

Deux fichiers Qwen2.5-Coder-Instruct Q4_K_M sont acceptés par leur empreinte SHA-256 exacte, pas par leur simple extension :

- 1.5B (1,12 Go) : https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-1.5b-instruct-q4_k_m.gguf
  - SHA256 `cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046`
- 0.5B (491 Mo) : https://huggingface.co/Qwen/Qwen2.5-Coder-0.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-0.5b-instruct-q4_k_m.gguf
  - SHA256 `1d9614638d18024d0fbb36575a15f1302a3adf044df10345688ec4f6e1c4ff32`

Les poids sont proposés sous Apache-2.0 par Qwen ; le projet ne redistribue pas les poids. Le moteur llama.cpp (MIT, licence incluse dans les assets) est épinglé à `a7a98e0fffed794396b3fbad4dcdbbc184963645` (b6500), avec compilation CMake depuis la source officielle. Cette révision a été choisie pour son API C vérifiée, pas parce qu'elle serait la plus récente. Audit complet de la dépendance non réalisé.

## Utilisation après compilation et validation

1. Ouvrir Nikoautomation Local. Onglet IA : le statut doit indiquer que la bibliothèque est chargée.
2. Toucher Télécharger 1.5B ou 0.5B. Le navigateur système télécharge le fichier officiel (Wi-Fi conseillé). Nikoautomation ne dispose pas de permission Internet. Prévoir au minimum deux fois la taille du modèle en stockage libre (le fichier original et sa copie privée), davantage si plusieurs modèles sont conservés.
3. Toucher Importer un modèle GGUF et sélectionner le fichier téléchargé. Le hash est calculé pendant la copie ; un fichier différent est refusé. Annulation possible. Après import réussi, le fichier original peut être supprimé si nécessaire ; garder une copie si souhaité.
4. Sélectionner le modèle, écrire « Génère-moi une calculatrice fonctionnelle », toucher Générer une application. Le modèle produit le code ; le compteur montre les tokens réellement générés. Aucun fallback de démonstration ni Cloud.
5. Tester le HTML produit dans l'aperçu isolé après confirmation. Vérifier 12+7=19, 9-4=5, 6×7=42, 8/2=4, les décimales et la division par zéro. La validation HTML est structurelle seulement ; les résultats peuvent être incorrects, répétitifs ou incomplets, particulièrement avec 0.5B. La prévisualisation est une WebView séparée sans bridge Java/Python, accès fichiers/contenu/réseau bloqués et CSP restrictive. Une boucle JavaScript peut encore ralentir l'interface. L'inférence réelle et les protections du runtime doivent être validées sur Android.

## Compilation et tests prévus

Java 17, Gradle 8.9, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1, Chaquopy 16.1.0, Python 3.11. Le workflow `.github/workflows/android-v5.yml` est préparé pour une branche `android-v5` d'un dépôt public avec un runner standard `ubuntu-24.04`, délai maximal 50 minutes, pas de stockage d'artefacts Actions, pas de Vercel. Il vérifie le code, compile les deux ABI, vérifie la signature et l'absence de permission Internet, démarre sur émulateur, télécharge et vérifie le GGUF 0.5B puis lance une instrumentation qui exige de vrais tokens produits par le modèle. Ce test ne démontre ni les performances du Galaxy ni la qualité d'une calculatrice complète. Publication d'une préversion seulement si ces étapes réussissent. Pas de workflow lancé dans cette livraison de sources.

```sh
python -m unittest discover -s tests -v
node --check app/src/main/assets/app.js
bash tests/check_java.sh
bash -n tests/android_boot_smoke.sh
# Chromium et Playwright installés pour ce test local :
python tests/ui_smoke.py
# Sur machine avec SDK, NDK et accès aux dépendances :
gradle --no-daemon :app:assembleDebug :app:assembleDebugAndroidTest
```

## État réel de cette livraison

27 tests Python, 7 contrôles Java du catalogue/import, contrôle syntaxe JavaScript et test Chromium 360 px ont réussi. L'interface a été testée avec un pont simulé et une calculatrice de test écrite à la main, qui donne 19 pour 12+7 : **ce n'est pas une réponse générée par un LLM**. Les API C utilisées ont été vérifiées dans les en-têtes de la révision épinglée. Les outils SDK/NDK et Gradle ne sont pas présents dans l'environnement local ; accès GitHub depuis le conteneur bloqué par DNS. Pas d'APK compilé, pas de test JNI réel, pas d'inférence Qwen réelle, pas de test sur Samsung. Aucun push ni dépense. Les sources sont prêtes pour un essai de compilation, pas pour une installation immédiate.
