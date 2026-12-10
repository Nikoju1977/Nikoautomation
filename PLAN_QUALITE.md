# NIKOautomation — Plan qualité logiciel
**Révision QP-001 · 8 décembre 2026 · Code Mode X Pro Mobile 5.6.1**

## 1. Objet et exigences non négociables
- Une seule application Android, identifiant `fr.studioniko.automation.qwen` conservé, Qwen embarqué et fonctionnement local sans accès Internet ni API externe. Aucune infrastructure payante.
- 50 skills exécutables, quatre constructeurs natifs, workflows, édition, aperçu, export et historique. Les rôles techniques ne sont pas des LLM indépendants. Aucun ancien moteur serveur inactif annoncé comme opérationnel.
- Préservation des projets, versions et modèles. Aucun effacement, remplacement de signature, changement de package ou publication sans validation explicite.
- Une preuve de compilation ne constitue pas une preuve de fonctionnement. Un test simulé n'est jamais présenté comme une inférence réelle.

## 2. Portes qualité et critères d'acceptation
| Porte | Critère bloquant | Preuve attendue |
|---|---|---|
| Q1 — Intégrité | Toutes les compétences exposées ont un test de sortie attendu ; aucune régression des workflows, données ou versions | `python -m unittest discover -s tests -v` : zéro échec, zéro erreur, 50/50 cas nominal des skills |
| Q2 — Composants | Syntaxe JS/shell, contrôles Java de modèle et d'import, compteurs C++ et annulation | `node --check`, `tests/check_java.sh`, `tests/check_progress.sh`, `bash -n` |
| Q3 — Fonctionnel web | Calculatrice (7 cas), budget, tâches, portfolio ; aucun débordement à 360 px ni erreur JS ; sauvegarde, sélection, restauration, export | Quatre parcours Chromium bloquants ; transport Android/LLM simulé explicitement |
| Q4 — Construction | APK et test instrumenté compilés ; bibliothèques ARM64 et x86_64 ; GGUF officiel avec SHA-256 attendu ; signature vérifiable ; aucune permission Internet | CI Android, apksigner, aapt, SHA-256 et inventaire ZIP |
| Q5 — Android réel | Démarrage sur émulateur x86_64 ; extraction du modèle embarqué ; inférence réelle ; skill stats exécutée par Python embarqué ; deux routages Qwen corrects (calculatrice et stats) | `NativeInferenceTest` sans injection de modèle ni simulation ; 1 token de sélection de skill, prompt inférieur à 160 tokens pour le cas de référence, délai inférieur ou égal à 180 s |
| Q6 — Appareil cible | Installation et lancement sur Samsung S20 FE 5G ARM64 ; test Qwen réel ; génération/aperçu d'une calculatrice, sélection et exécution d'une skill, sauvegarde/reprise après redémarrage, mode avion ; mesures de durée et mémoire | Procès-verbal sur téléphone physique ; non couvert par l'émulateur ; en attente |
| Q7 — Livraison | Clé privée durable protégée hors Git ; certificat compatible avec l'APK installé ou migration/export autorisé et validé ; aucune perte de projets ; empreinte APK ; revue des résultats Q1–Q6 | Comparaison des certificats, essai de mise à jour ou migration, décision explicite de livraison |

Q1–Q5 doivent être verts pour qu'une version candidate puisse être examinée. Q6–Q7 sont des portes manuelles bloquantes de livraison. La CI reste en lecture seule et ne publie aucun APK. Ne pas neutraliser un test, ignorer une erreur ou augmenter un délai sans justification technique. Aucun critère ne certifie une sécurité ou qualité absolue.

## 3. Non-conformité ouverte NC-001 — Routage lent
- Preuve : [CI 47967997848](https://github.com/Nikoju1977/Nikoautomation/actions/runs/47967997848), job 147146547388. Compilation, modèle et contrôles précédents réussis ; `NativeInferenceTest` a échoué à la ligne 56 : `expected:<planned_skill> but was:<running>` après la fenêtre d'attente de 240 s.
- Cause constatée : absence d'état final dans le délai. Hypothèse technique : prompt listant les 50 compétences et décodage de 24 tokens sur CPU. Les temps détaillés du routage initial ne sont pas disponibles ; ne pas présenter cette hypothèse comme une cause racine démontrée.
- Action corrective : présélection lexicale locale de six compétences maximum, Qwen choisit un seul chiffre avec grammaire bornée, zéro signifie refus, aucun choix exécuté sans confirmation, délai natif de 180 s. Le catalogue complet demeure accessible manuellement. La présélection peut manquer une formulation atypique ; signaler ce cas, sans inventer de résultat.
- Vérification d'efficacité : 50 identifiants accessibles par présélection, essais français/anglais, réponses interdites rejetées, test instrumenté de référence maintenu et renforcé. NC-001 reste ouverte jusqu'au succès réel de Q5 puis confirmation sur le téléphone.

## 4. Non-conformité ouverte NC-002 — Signature de mise à jour
L'APK installé a été signé par une clé de débogage éphémère. Une nouvelle clé permanente n'est pas compatible avec l'ancien certificat par magie. Ne pas désinstaller l'application. L'accès aux secrets GitHub et à l'ancienne clé n'est pas établi. Q7 exige comparaison de certificats et preuve de préservation des données ; sinon migration explicite préalable et approuvée. Jamais de clé privée en clair dans le dépôt.

## 5. Pilotage et preuves
- Superviseur : définit périmètre, tient le registre des non-conformités, refuse les livraisons incomplètes.
- Architecte/développeur : correctifs minimaux, dépendances épinglées, revue du diff, conservation des composants historiques non concernés.
- Qualité : résultats attendus, tests de régression et négatifs, logs CI associés au commit exact, mesures réelles ; aucun contrôle simulé compté comme physique.
- Propriétaire (Niko) : essai du téléphone et approbation de la migration/livraison. Le rôle qualité n'est pas une certification indépendante.
- Pour chaque anomalie : identifiant, exigence, version, preuve, impact, hypothèse, correction, test de non-régression, décision de clôture. Un test rouge bloque la livraison ; reprise du dernier commit connu uniquement si explicitement autorisée et sans perte de données.


## Extension RC1 (Q8–Q12)
Voir [cahier des charges final](CAHIER_DES_CHARGES_FINAL.md). La validation Android 13 et physique, la signature et la migration, les nouveaux modèles, le MCP et les nouveaux exports sont des portes bloquantes. Aucun APK candidat ne doit être publié.

## NC-003 — Mémoire de compilation RC1 (ouverte)
- Preuve : [CI 47976239724](https://github.com/Nikoju1977/Nikoautomation/actions/runs/47976239724), job 147174178968. `:app:compressDebugAssets` / `CompressAssetsWorkAction` : `Java heap space`.
- Les tests Python/Java/JS, les parcours navigateur et les téléchargements vérifiés des trois modèles ont réussi. L'assemblage APK et les tests instrumentés Android 13 n'ont pas abouti.
- Correction : heap Gradle de 1536 à 4096 Mio, un worker Gradle maximum, parallélisme désactivé. Ces paramètres ne concernent que la compilation et ne modifient pas la mémoire utilisée par Android. Les trois poids GGUF restent intégrés sans compression et leurs contrôles SHA-256 sont conservés.
- Vérification d'efficacité : compilation complète sur runner standard public, contrôles APK et bibliothèques, puis tests instrumentés Android 13 inchangés. Aucun APK publié. NC-003 reste ouverte jusqu'à une compilation réussie ; toutes les autres portes qualité restent obligatoires.

## NC-004 — Compilation de l'export PDF (ouverte)
- Preuve : [CI 47976875369](https://github.com/Nikoju1977/Nikoautomation/actions/runs/47976875369), job 147176306387. `:app:compileDebugJavaWithJavac` : `PdfDocument cannot be converted to AutoCloseable` dans MediaFiles.java.
- Correction : gérer PdfDocument explicitement, terminer la page en cours et fermer le document dans des blocs finally ; conserver try-with-resources uniquement pour FileOutputStream. Aucun changement de fonctionnalité ni de limite des exports.
- Contrôle : compilation avec le SDK Android réel et test instrumenté PDF conservés. Les tests JVM sur classes indépendantes du SDK ne couvrent pas ce défaut. NC-003 reste également ouverte : cette exécution n'a pas atteint la compression des assets.

## Extension RC78 — Qualification et conservation conditionnelle
Base RC74 verte (48650994922); RC75–76 non qualifiées sur émulateur. Le candidat RC78 hérite de RC76 (RC77 identique au relevé) et passe à versionCode 40. Les portes Q1–Q5, Q8–Q12 et tous les tests existants sont conservés sans assouplissement. Les preuves et SHA-256 sont conservés uniquement après réussite. L'artefact APK candidat n'est conservé qu'avec signature permanente vérifiée contre le certificat épinglé, et `NIKO_ALLOW_CANDIDATE_ARTIFACT=true` après revue des droits. Q6/Q7 et la revue de redistribution restent bloquantes pour la livraison finale. Aucun GitHub Release, changement de clé, déploiement Vercel, ni fusion main. Le cahier des charges consolidé détaille les objectifs ouverts.
