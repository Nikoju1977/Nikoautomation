# Studio Niko — Vision LAB : portes de qualité PRO

## Objet et périmètre
Version candidate autonome fr.studioniko.visionlab. La qualification de Vision LAB ne valide pas NIKOautomation RC78/RC79 ni ses moteurs multi-agents. Aucun changement de signature historique, de données utilisateur ou de licence. Aucun Vercel, API payante, publication ou installation automatique. L'état "PRO" est bloqué tant que les preuves exigées ne sont pas disponibles. Les objectifs chiffrés ci-dessous sont des critères proposés, pas des performances mesurées.

| Porte | Critère d'acceptation | Preuve exigée |
|---|---|---|
| Q01 Reproductibilité | Commit, révisions et SHA-256 du GGUF fixés ; compilation ARM64 et CI verte | Run, logs, SHA APK |
| Q02 Inférence | Vecteurs réels 768 composantes finies ; parité CLI/JNI >= 0.999 sur mêmes entrées ; tests de références indépendants | Fixtures, vecteurs, rapports ; aucune sortie simulée |
| Q03 Photo | Sélection SAF locale, EXIF 1–8 respecté, proportions préservées, limites d'image explicites, traitement sans modifier l'original | Fixtures portrait/paysage, images corrompues, comparaison visuelle ; le recadrage central actuel ne suffit pas |
| Q04 Cinéma | Timecodes clairement étiquetés comme estimés jusqu'à validation PTS ; corpus de plans et transitions annotés ; rapport exportable CSV/JSON ; limites 10 min/32 échantillons visibles | Tests vidéo réels et métriques précision/rappel à définir sur corpus, exports relus ; aucun montage automatique prétendu |
| Q05 UX | Sélection, import, résultat, annulation et erreurs compréhensibles ; boutons et états cohérents ; restauration après rotation et reprise ; contraste, TalkBack, cibles tactiles >= 48 dp | Essais Android, captures et inspection accessibilité |
| Q06 Résilience | 20 cycles consécutifs image/recherche ; 5 analyses vidéo ; annulation, stockage plein, modèle invalide, interruption et relance | Logs sans crash/ANR, aucune écriture partielle ; seuils sont des objectifs de qualification |
| Q07 Ressources | RAM/temps/batterie/température mesurés sur Galaxy S20 FE ARM64 ; admission thermique sûre, libération après erreur/annulation, aucun conflit de moteurs ; pas de seuil arbitraire de performance annoncé | Mesures p50/p95, pic RSS, état thermique et journal admission ; coexistence avec NIKOautomation à qualifier séparément |
| Q08 Hors ligne | Import d'un modèle local préalablement obtenu et autorisé, puis toutes les opérations en mode avion ; aucune permission réseau ; aucun original transmis | Manifeste et test physique, réseau coupé |
| Q09 Données | Stockage privé, suppression/annulation, persistance, export et restauration validés ; pas de perte lors d'une mise à jour ; limites de protection explicites | Tests d'intégrité et de récupération ; aucune clé ni fichier utilisateur dans les logs |
| Q10 Installation | APK autonome ARM64, certificat durable distinct vérifié, payload inchangé, installation et relance sans toucher au package NIKOautomation ; upgrade même certificat | APK réel, apksigner, empreinte indépendante, preuves de mise à jour et sauvegarde |
| Q11 Droits | Notices exactes de toutes les dépendances compilées et autorisation pour les modèles distribués ; respect des contributions originales Studio Niko | Inventaire révisé, textes et audit des assets APK ; revue indépendante requise |
| Q12 Livraison | APK effectivement accessible directement, non chiffré, avec version, taille, SHA-256 et instructions simples ; pas de promesse de fichier sans téléchargement vérifié | Fichier réel, contrôle de disponibilité et intégrité, tests post-installation |

## Etat initial — preuves et limites au 17 décembre 2026
- ARM64 : compilation, packaging et signature temporaire vérifiés au run 49964383446. Aucun artefact conservé. Pas de signature permanente.
- Android 13 x86_64 : installation, lancement et inférence réelle observés au run 49965816850 ; échec du script final pour erreur de syntaxe. Le run 49966601332 qualifie la réparation. Ne pas confondre avec test physique ARM64.
- Photo : décodage réduit et recadrage central ; correction EXIF non implémentée. Aucune mesure qualitative de similitude sémantique indépendante. Mémoire stocke identifiants, libellés et vecteurs, pas les images ; pas d'export/restauration complète ni chiffrement applicatif.
- Vidéo : échantillonnage et regroupement indicatifs, seuils exploratoires non calibrés, pas de test réel du décodage vidéo dans l'instrumentation actuelle, pas d'export de rapport.
- Ressources : lease dans un processus seulement ; ne pas revendiquer l'exclusion inter-applications ou tous les moteurs. Aucun test prolongé sur téléphone.
- Droits : six notices connues dans le candidat, revue statique runtime NDK/LLVM et autres attributions à compléter ; aucun modèle embarqué.
- Signature : script durable à clé externe, aucun secret provisionné. Ne pas contourner en changeant le package ou en désinstallant.
- Aucun test de toute l'application NIKOautomation, ni revue indépendante, ni livraison à ce stade.

## Ordre de travail
1. Terminer l'actuel run sans relance concurrente. Corriger toute défaillance avec preuve et test de régression.
2. Prioriser les portes de livraison Q10–Q12 et documenter les preuves de droits. Aucune diffusion tant que les verrous existants ne sont pas satisfaits.
3. Qualifier les vrais parcours Android (SAF image/vidéo, erreurs, annulation, récupération, mode avion), puis le corpus créatif et le téléphone physique. Distinguer une version de qualification d'une version PRO.
4. Mettre à jour un rapport de preuves avec PASS/FAIL/BLOCKED/NOT RUN par porte et référence exacte. Pas de pourcentage de qualité sans définition et mesures. Aucun nouveau moteur tant que ces portes essentielles sont ouvertes.

Ce document est un référentiel d'acceptation, pas un certificat de conformité. Il ne modifie aucun contrôle qualité existant et ne lance aucun build.
