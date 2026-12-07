# Nikoautomation — Android V3 (branche de compilation)

Projet Android natif intégrant Chaquopy 16.1.0, Python 3.11, AGP 8.7.3 et Gradle 8.9. Android 7 (API 24) minimum, architectures arm64-v8a et x86_64. Sans serveur HTTP, sans Termux, sans Docker. Huit transformations Python et workflows SQLite locaux ; les dix moteurs externes ne sont pas adaptés à Android.

Les tests Python ont réussi sous Linux. La compilation et le démarrage Android doivent réussir avant publication de l'APK de test. L'APK de débogage est destiné aux essais, pas à une distribution de production. Les préversions GitHub contiennent l'APK signé et son SHA-256 seulement si les contrôles du workflow réussissent.

Le workflow est limité à la branche android-v3 et aux exécuteurs standards des dépôts publics. Aucun cache GitHub Actions, aucun stockage d'artefacts Actions, aucun Vercel. Le code V1 de la branche main reste intact.

Compilation manuelle avec JDK 17, SDK 35, Gradle 8.9 et Python 3.11 :
```sh
python -m unittest discover -s tests -v
node --check app/src/main/assets/app.js
gradle --no-daemon :app:assembleDebug
```
