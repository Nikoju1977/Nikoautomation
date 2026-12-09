# RC42 — Matrice d'acceptation et qualification physique

Référence de code : RC41 d7feaa47d246c1272c6d48c004dea3a869df703b, complétée par la documentation Superpowers RC42 d1024c1d38571a4700dd00402db61d9f7fe4c644. Qualification : [RC38 verte](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48381331886) ; [RC41](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48384961379), compilation et contrôle APK réussis, tests émulateur en cours au relevé. RC42 ne change pas encore le runtime Android.

Cette matrice actualise les constats historiques de CAHIER_DES_CHARGES_FINAL.md et PLAN_QUALITE.md sans supprimer les exigences. Un résultat sur émulateur x86_64 ne valide pas ARM64 physique.

| Exigence | Preuve / état actuel | Reste à qualifier |
|---|---|---|
| F01 — 12 agents | RC14 : douze rôles déterministes, artefacts isolés, ordre et arrêt sur erreur | Pas douze LLM autonomes ; mesurer les conflits et limites sur appareil |
| F02 — LLM locaux | Trois GGUF intégrés et empreintes vérifiées par CI ; RC38 inférence réelle | RC41 inférence, essais indépendants et consensus sur ARM64 |
| F03 — 200 skills | Catalogue et tests existants ; RC41 tests hôte/navigateur verts | Cas limites et exécution physique |
| F04 — 12 studios | RC36 : 12 ateliers déterministes ; RC38 test Android ; RC41 Cinema Toolkit | Vérifier les tâches cibles ; pas douze suites professionnelles complètes |
| F05 — 100 formats opérationnels | RC35 : 80 identifiants, 50 opérationnels bornés, 30 signature seule, 29 créations | Au moins 50 opérations-format supplémentaires ; compter les formats uniques et tests de lecture réelle, pas les alias |
| F06 — MCP | RC37 : 212 outils et deux ressources, transport interne et stdio hôte, test Android RC38 | Transport distant absent ; pas de conformité exhaustive |
| F07 — accélération | MediaCodec, ONNX, Filament ; bibliothèques ARM64 et x86_64 présentes | Mesurer accélération réelle et CPU/GPU/NPU ; pas de preuve de GPU LLM |
| F08 — mémoire | RC15 notes/recherche lexicale locale et SQLite, récupération RC38 | RAG vectoriel, mémoire sémantique et provenance à développer si requis |
| F09 — réparation | RC16/17/18 diagnostics HTML, corrections limitées et 17 scénarios fixes ; Superpowers documentaire | Réparation générale multifichiers et exécution autonome non réalisées |
| F10 — ressources | RC39 OGAM budget physique, RAM disponible, thermique/batterie ; tests hôte RC41 verts | Mesures PSS, durée, chauffe, autonomie, interférences |
| F11 — Android 13 ARM64 | RC41 compilation et présence des deux ABI confirmées ; RC38 émulateur x86_64 vert | Installation et fonctionnement sur Galaxy S20 FE 5G |
| F12 — récupération | RC38 restauration isolée et retour original testés sur émulateur | Modèles et réglages Android exclus ; export externe, migration et reprise physique |
| F13 — signature | RC41 APK vérifié par apksigner ; RC39 vérificateur de continuité testé avec réponses simulées | Empreinte indépendante de l'ancienne clé et du nouveau certificat ; mise à jour sans perte |
| F14 — qualité | CI bloquante, aucune publication ; 15 procédures Superpowers présentes dans RC42 | RC41 émulateur, validation physique et revue de livraison |
| F15 — hors ligne | RC41 contrôle APK sans permission INTERNET réussi ; runner public standard | Mode avion physique, aucun fournisseur de fichiers cloud |
| F16 — fichiers | Dépôt privé, SHA-256, opérations bornées et tests Android RC38 | Sélecteur réel Samsung, interruption, conservation et réexport |

## Procédure physique bloquante (Q6/Q7/Q10/Q11/Q12)

1. Ne pas désinstaller l'application ni effacer ses données. Exporter une sauvegarde externe et les modèles/documents nécessaires, puis vérifier sa lisibilité. La sauvegarde RC38 ne comprend pas les poids IA et n'est pas chiffrée.
2. Sur un PC doté du SDK Android, comparer les deux APK réellement signés via tools/verify_apk_upgrade.py avec l'empreinte de confiance déjà connue. Ne jamais utiliser un certificat candidat comme référence de confiance. Si l'ancienne clé est indisponible, arrêter et définir une migration distincte approuvée.
3. Vérifier package, versionCode, architecture, espace libre et niveau batterie. Installer par mise à jour seulement si la continuité est prouvée.
4. En mode avion, vérifier lancement, projets/notes/workflows, dépôt d'un fichier local, export et restauration dans un espace isolé. Revenir à l'original et redémarrer.
5. Exécuter Qwen, les trois modèles individuellement, une skill, un atelier, un appel MCP, un traitement média, un plan cinéma et Whisper avec WAV français de référence. Mesurer temps, mémoire PSS, état thermique et batterie avant/pendant/après. Vérifier l'annulation, la reprise et la non-concurrence entre tâches. Aucun seuil de performance physique n'est déclaré atteint avant mesure.
6. Renseigner le PV ci-dessous et faire approuver la livraison. Aucun APK final, tag, fusion main ou publication tant que les portes restent ouvertes.

| Mesure / preuve | Résultat |
|---|---|
| Date, appareil, API, ABI, version APK | Non mesuré |
| SHA-256 APK et certificat ancien/nouveau | Non vérifié sur appareil |
| Sauvegarde externe et restauration contrôlée | Non vérifié sur appareil |
| Démarrage, temps d'inférence et PSS | Non mesuré |
| Batterie, état thermique, stabilité | Non mesuré |
| Mode avion et conflits entre moteurs | Non vérifié sur appareil |
| Décision finale | NON PUBLIABLE |

Priorité fonctionnelle après qualification : étendre les 50 formats opérationnels manquants selon un registre conservateur et des tests indépendants. Superpowers est une méthodologie de développement, pas une preuve d'exécution de 15 nouveaux outils Android.
