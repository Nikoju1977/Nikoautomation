# RC39 — Qualification de mise à jour

Base RC38 `6dbb65a0af92cbcb9f34fe0be0da39df02ceb23d`, CI 48381331886 encore en cours lors de la création. Branche de préparation isolée : workflow RC38 laissé intact, aucun nouveau build automatique ni publication.

Version candidate 5.9.0-rc39, versionCode 17 (précédemment 16), applicationId inchangé. Le nouvel outil local vérifie deux APK réels avec aapt et apksigner, le certificat permanent connu indépendamment, un versionCode strictement supérieur, l'absence de permission INTERNET et l'empreinte des fichiers. Il refuse les signataires multiples et ne vérifie pas les migrations de clés. Linux/macOS avec SDK Android ; aucune API ni dépendance Python externe.

Tests hôte exécutés : 11/11 OK via `python -m unittest discover -s tests -p test_apk_upgrade_gate.py -v` sur les deux fichiers dont les empreintes Git correspondent au dépôt. Les réponses SDK sont simulées, avec fichiers témoins et contrôle réel de l'empreinte. Aucun APK signé réel ni appareil testé. Qualification réelle : `python tools/verify_apk_upgrade.py --previous ancien.apk --candidate nouveau.apk --build-tools "$ANDROID_HOME/build-tools/35.0.0" --expected-cert EMPREINTE_SHA256_CONNUE`.

Ne jamais désinstaller l'application pour contourner une incompatibilité de signature. Sauvegarder hors appareil avant toute mise à jour. Un résultat positif valide seulement les métadonnées et la signature, pas les données ni le matériel.

## Verrous avant distribution

- RC38 CI intégralement verte ; puis activer une CI RC39 dédiée, sans exécutions concurrentes inutiles.
- Rejouer les tests en CI et vérifier deux APK effectivement signés par la même clé permanente. Ne pas prendre une empreinte de candidat non fiable comme référence.
- Sur appareil Android 13 ARM64 : installer la version précédente, créer des données témoins (projets, notes, fichiers, workflows), sauvegarder hors appareil, effectuer la mise à jour sans désinstallation, vérifier intégrité, restauration et retour original. Mesurer mémoire, température, autonomie et temps d'inférence en mode avion.
- Comparer et intégrer séparément les branches divergentes OGAM, Whisper et Cinema Toolkit ; le catalogue MCP 212 outils ne prouve pas une intégration de ces branches. Vérifier licences et compatibilité, tests de régression à chaque intégration.
- Pas de fusion main, tag, release ou diffusion tant que les verrous restent ouverts.
