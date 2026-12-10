# RC55 — Droits, licences et signature de livraison

Base runtime RC54 39a03ba2986fe690cce8db5e4a5d0ff0ae970994, CI 48499865513 : 26 étapes réussies, inférence réelle de 70 s terminée en 472 s sur émulateur x86_64 API33, MP3/FLAC/MP4 et SRT/VTT validés. Ce résultat ne valide pas 10 minutes d'audio ni le Galaxy S20 FE physique.

## Droits et licences

- Contributions originales, dans la mesure des droits effectivement détenus : **STUDIO NIKO DESIGN — Tous droits réservés.** Identifiant GitHub Nikoju1977. Notice intégrée dans les assets, sans changer les licences des tiers ni revendiquer des droits sur leurs contributions.
- Le dépôt reste inchangé quant à sa visibilité ; aucune licence globale MIT ou autre imposée. L'absence de licence racine ne suffit pas à démontrer la titularité de toutes les sources. Conserver les notices et attributions originales et les obligations des composants dérivés.
- Le manifeste qualification/license-notices.json est une liste PARTIELLE de huit notices déjà identifiées, dont quatre assets APK. Les empreintes Git proviennent des blobs effectivement lus dans le dépôt. Le vérificateur bloque les changements, suppressions et erreurs de packaging des notices recensées. Il ne valide pas les licences de l'ensemble du logiciel.
- Avant distribution : inventaire exhaustif des dépendances directes/transitives Python, Java/Kotlin, Rust, C/C++, ressources et modèles ; vérifier à leurs versions exactes les textes MIT/Apache et autres licences, obligations de notices et de redistribution, origine des poids (Qwen, SmolLM2, Depth Anything, Whisper) et éventuelles restrictions commerciales. Ne pas redistribuer Darwin propriétaire. Faire revoir les contributions et éventuelles portions dérivées. Pas de conclusion juridique de conformité complète à ce stade.

## Signature et conservation des données

- Package fr.studioniko.automation.qwen inchangé. Version candidate 5.23.0-rc55 / versionCode 31. Aucun changement de clé, aucun secret créé, copié ou publié.
- La CI existante accepte le keystore PKCS12 durable configuré avec les secrets NIKO_ANDROID_KEYSTORE_B64, NIKO_ANDROID_STORE_PASSWORD, NIKO_ANDROID_KEY_ALIAS, NIKO_ANDROID_KEY_PASSWORD. La variable NIKO_EXPECTED_CERT_SHA256 doit être l'empreinte antérieure vérifiée indépendamment ; NIKO_REQUIRE_STABLE_SIGNING=true exige la signature durable. Ne jamais déposer une clé dans le dépôt, ni partager une clé privée dans une conversation.
- Les accès et la disponibilité de la clé historique ne sont pas prouvés. Le README historique indique une clé temporaire pour un APK antérieur. Ne pas confondre signature valide d'un APK de CI et continuité de signature. Si l'ancienne clé manque, arrêter la mise à jour ; aucune désinstallation ni effacement. Définir séparément une migration contrôlée et consentie.
- Vérification locale des notices : python tools/check_license_notices.py --apk chemin/vers/candidat.apk. Vérification des deux APK et du certificat indépendant : python tools/verify_apk_upgrade.py --previous ancien.apk --candidate candidat.apk --build-tools "$ANDROID_HOME/build-tools/35.0.0" --expected-cert EMPREINTE_DE_CONFIANCE.
- Sauvegarde externe contrôlée avant installation, puis test réel de mise à jour et restauration, mode avion, ressources et intégrité sur ARM64 Android 13. Voir QUALIFICATION_RC42.md. Pas de diffusion, publication d'APK, fusion main ou release avant les portes de livraison. L'ancienne sauvegarde n'inclut pas les modèles ni tous les réglages Android.
- RC54 n'a aucun artefact APK téléchargeable dans GitHub Actions. Aucun fichier APK signé historique n'a été récupéré. Ne pas présenter un APK de développement comme une mise à jour sûre.

## Preuves

8/8 tests Python locaux du vérificateur sur fichiers/ZIP témoins. Code et tests vérifiés par empreintes Git be9912af0f4e466241b474643105d87468eb41b4 et 560dc8dacf8a04be84298c2b6678826f2e1068ff. Notice Studio Niko a732ba1df2c58c6d8031e58691bce5289d7f712c. Le test APK réel et la qualification RC55 restent à exécuter. Revue indépendante non réalisée. L'exécution du vérificateur ne dispense pas de l'inventaire exhaustif ni de la vérification physique et de signature. 
