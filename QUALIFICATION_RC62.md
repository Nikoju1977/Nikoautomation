# NIKOautomation — Matrice de qualification consolidée RC62

Studio Niko Design — 10 décembre 2026.

Dernière base entièrement validée au relevé : RC60, commit 675c84d841a19f0d7d35de75c51c312674c86e19, [CI 48557445497](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48557445497), 26 étapes réussies. RC61, commit c5ab591d3b4021b8d20abe697169b249d01064ca, [CI 48565889025](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48565889025), en cours au relevé. RC62 est un dossier documentaire, pas une nouvelle compilation. Il complète le cahier des charges historique sans supprimer aucune exigence.

## Exigences fonctionnelles

| ID | Réalisation démontrée / périmètre actuel | Reste à qualifier ou développer |
|---|---|---|
| F01 | 12 rôles techniques déterministes, exécution ordonnée, artefacts isolés (RC14). | Ce ne sont pas 12 LLM autonomes ; conflits, arbitrage et reprise à éprouver sur téléphone. |
| F02 | Trois GGUF locaux (Qwen Coder, Qwen Instruct, SmolLM2), inférence réelle Android testée pour le parcours prévu en CI. | Comparaison indépendante des trois modèles et consensus sur ARM64 ; aucun score de qualité générale garanti. |
| F03 | Catalogue de 200 skills exécutables ; tests hôte et parcours navigateur. | Couverture physique et cas limites ; pas de garantie universelle de résultat. |
| F04 | 12 ateliers déterministes et outils médias/voix/vision/3D, tests Android des ateliers. | Pas douze suites professionnelles complètes (DAW, montage, CAO, etc.). |
| F05 | 87 identifiants canoniques, 60 avec au moins une opération bornée, 27 signature seule, 39 créations (RC44 et extensions RC46–48). | 40 formats opérationnels supplémentaires pour atteindre 100 ; ne pas compter alias/signatures seuls. Décodage et conversion partiels, codecs selon matériel. |
| F06 | Sous-ensemble MCP JSON-RPC local 2025-11-25, 212 outils (200 skills + 12 ateliers), deux ressources ; stdio sur hôte, transport interne Android. | Transport distant absent ; pas de certification MCP exhaustive. |
| F07 | MediaCodec, ONNX Runtime, Filament ; ARM64 et x86_64 compilés. | Mesure réelle CPU/GPU/NPU et énergie ; LLM CPU, accélération GPU non démontrée. |
| F08 | Projets, notes, workflows et recherche lexicale locale SQLite. | RAG vectoriel et mémoire sémantique non réalisés. |
| F09 | Diagnostics et corrections HTML bornées, tests et restauration de versions. | Réparation autonome générale multifichiers non réalisée. |
| F10 | Admission RAM, température, batterie, annulation et séparation des opérations ; politique OGAM intégrée. | PSS, chauffe, stabilité, consommation et interférences sur appareil physique non mesurées. |
| F11 | APK Android API33 x86_64 testé ; bibliothèques ARM64 vérifiées dans l'APK. | Installation, fonctionnement et performances Galaxy S20 FE 5G ARM64 non démontrés. |
| F12 | Restauration réelle en espace isolé, intégrité ZIP/SQLite, retour original testé. | Sauvegarde externe physique et migration ; poids IA et réglages Android exclus ; archive non chiffrée, provenance non authentifiée. |
| F13 | Contrôle apksigner, vérificateur de continuité de deux APK et certificat indépendant. | Certificat historique non épinglé (avertissement RC60), clé ancienne indisponibilité possible ; mise à jour sans perte non démontrée. |
| F14 | CI bloquante RC60 verte, contrôles notices et tests ; aucun APK distribué. | Revue de livraison indépendante, qualification RC61, conformité complète et portes physiques. |
| F15 | APK sans permission INTERNET, modèles locaux, pas de Vercel ni d'API payante. | Mode avion sur téléphone et fournisseur local de fichiers à vérifier. |
| F16 | Dépôt privé, intégrité SHA-256, lecture et exports bornés ; tests Android du pont et médias. | Sélecteur Samsung, interruptions et récupération physique à tester. |

## Voix et audiovisuel

RC54 a validé 70 secondes de voix française, sept fenêtres de 10 s traitées en 472 s sur émulateur, et MP3/FLAC/MP4. RC60 rejoue cette suite. L'entrée jusqu'à 600 s reste une limite de conception, pas une durée qualifiée avec succès ; l'alignement A/V automatique n'est pas certifié. Horodatages relatifs au PCM décodé, décalage manuel et export SRT/VTT ; pas de mux ou incrustation automatique.

## Licences et provenance

- RC60 : 17 notices sources, 12 notices APK épinglées, 26 notices Rust copiées octet pour octet et contrôlées dans l'APK réel.
- RC57 : 38 modules Maven observés ; 35 POM avec déclaration directe, trois Guava sans déclaration directe. Licence Guava v33.3.1 conservée ; parent et notices des deux artefacts associés à examiner.
- RC59 : 7 paquets Python observés, 11 notices dans les archives Chaquopy, 16 paquets Cargo (dont le bridge local). RC61 ajoute la comparaison stricte du rapport Python et une copie du texte QRcode BSD trois clauses avec attribution MIT ; vérification RC61 encore attendue au relevé.
- Inventaire de provenance des cinq modèles ; quatre poids embarqués, Whisper Tiny import manuel/test uniquement. Déclarations de licence ne valent pas revue complète de redistribution.
- Restent notamment notices exactes des dépendances transitives et runtimes (Chaquopy/CPython, ggml, Android/Maven), attribution et origine des sources dérivées, conditions propres aux modèles. Revue indépendante non réalisée.
- Mention STUDIO NIKO DESIGN — Tous droits réservés pour les contributions originales dans la mesure des droits effectivement détenus. Ne jamais requalifier le code tiers sous licence propriétaire ou modifier ses notices. Aucune licence globale imposée.

## Plan de qualification physique et livraison

1. Vérifier la clé et l'empreinte historiques auprès du propriétaire ; récupérer l'ancien APK sans accéder aux données privées de l'appareil. Ne pas partager les secrets. Aucun changement de clé automatique.
2. Exporter une sauvegarde externe vérifiée et les fichiers/modèles exclus ; conserver l'application existante. Si clé absente ou certificat incompatible, BLOQUER la mise à jour ; migration séparée, consentie et vérifiée.
3. Vérifier ancien/candidat avec tools/verify_apk_upgrade.py et une empreinte déjà connue de manière indépendante, versionCode strictement supérieur. Les RC57–61 conservent le code32 pour qualification ; ne pas les distribuer comme mises à jour.
4. Essais Android 13 ARM64 en mode avion : lancement, modèles séparés, import/export réel, 12 rôles, skills et ateliers représentatifs, MCP local, médias et sauvegarde/restauration. Mesurer RAM/PSS, temps, thermique, batterie et annulation. Aucun seuil matériel présumé réussi.
5. Achever les exigences non réalisées, les obligations de licence et la revue de livraison. Exiger résultats physiques, certificat permanent et preuve de conservation des données. Pas de release, main merge, publication APK ni déploiement payant sans autorisation et levée des portes.

**Décision : NON PUBLIABLE.** Le taux de réussite CI ne mesure pas l'avancement global du cahier des charges. RC62 est une consolidation documentaire, aucune modification du runtime, des clés, des dépendances ou des workflows ; aucun nouveau run.
