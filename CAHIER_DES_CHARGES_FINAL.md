# NIKOautomation — Cahier des charges final consolidé RC78
**Studio Niko Design · 10 décembre 2026 · v5.32.0-rc78 (candidat de qualification, non release)**

## Référentiel
- Android 13 API 33, Samsung Galaxy S20 FE 5G ARM64, package historique `fr.studioniko.automation.qwen`, versionCode candidat 40. Aucun Vercel, abonnement, API payante ou runner payant.
- Base intégralement qualifiée sur émulateur : RC74, commit `5b3a01dcdc195efa118788710a253e010b276e88`, [CI 48650994922](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48650994922), succès des étapes de compilation et tests Android.
- RC76 et RC77 pointaient vers `90a4d9821731c35301ba3362f9d30823c0a50746`. Les fondus vidéo et les contrôles de plan RC75–76 sont intégrés aux sources, non encore qualifiés sur Android. Aucun moteur de fondu audio RC77 supplémentaire démontré.
- Le référentiel historique reste ci-dessous. Les objectifs ne sont ni réduits ni déclarés réalisés sans preuve.

## Matrice d'acceptation
| ID | Exigence | État observé au relevé | Critère restant |
|---|---|---|---|
| F01 | 12 agents | 12 rôles déterministes (RC14), pas 12 LLM indépendants | Arbitrage, concurrence, isolation et reprise sur ARM64 |
| F02 | Plusieurs LLM locaux | 3 GGUF embarqués Qwen Coder, Qwen Instruct, SmolLM2, chemin d'inférence Android qualifié | Comparer chaque modèle et consensus sur téléphone; un seul modèle actif |
| F03 | 200 skills exécutables | Catalogue de 200, tests hôte et navigateur; pas une garantie universelle | Vérifier parcours critiques et échecs sur appareil |
| F04 | 12 studios | Ateliers et moteurs bornés, pas 12 suites professionnelles complètes | Qualification réelle de chaque atelier; cinéma, son, 3D, documents et autres limites explicites |
| F05 | 100 formats opérationnels | 114 identifiants, 92 avec une opération bornée, 22 signatures seules, 71 créations (test exact du registre) | 8 formats réellement implémentés, avec tests et validation indépendante; aucune extension fictive |
| F06 | Client/serveur MCP | Sous-ensemble local JSON-RPC, 212 outils et 2 ressources | Tests sur téléphone; transport distant facultatif non démontré |
| F07 | Accélération matérielle | MediaCodec, ONNX Runtime, Filament, LLM CPU | Mesures GPU/CPU/RAM et énergie; pas de promesse NPU |
| F08 | Mémoire locale | SQLite, recherche lexicale, projets, notes | Mémoire sémantique/RAG si exigée, essais de durabilité |
| F09 | Autocorrection | Diagnostics, réparation HTML bornée, tests et rollback | Réparation générale multifichier non réalisée; validation avant application |
| F10 | Ressources | RAM, batterie, thermique, annulation et politique OGAM | PSS, durée, chauffe, stabilité sur téléphone |
| F11 | Android 13 ARM64 | API33 x86_64 qualifiée et présence des libs ARM64 | Installation et exécution physique sur Galaxy S20 FE 5G |
| F12 | Sauvegarde/restauration | ZIP/SQLite, restauration isolée et retour original testés | Sauvegarde externe et migration physique; exclusions modèles/réglages à documenter, chiffrement et authenticité non garantis |
| F13 | Signature permanente | apksigner et contrôle d'empreinte configurables; continuité historique non prouvée | Clé durable, certificat historique indépendant, versionCode supérieur et migration sans perte |
| F14 | Qualité bloquante | CI RC74 verte, RC78 à qualifier | Aucun contournement des tests, preuve CI exacte, revue de livraison, portes Q6/Q7 et licences |
| F15 | Hors ligne gratuit | Pas de permission INTERNET, calcul et modèles locaux | Mode avion et fournisseur SAF local sur téléphone |
| F16 | Dépôt fichiers | Sélecteur, stockage privé, limites, SHA-256, lecture/export bornés | Import/export, interruption, intégrité, reprise sur Samsung |

## Livraison et signature
La nouvelle CI reste sur runner standard public, permissions contents: read, aucun déploiement ni GitHub Release. Elle conserve les preuves seulement après réussite de tous les contrôles et tests instrumentés. La conservation de l'APK candidat (artefact de qualification, pas release finale) est conditionnée à la réussite complète, à la clé permanente et à l'empreinte attendue vérifiée, et à l'autorisation explicite via la variable de dépôt `NIKO_ALLOW_CANDIDATE_ARTIFACT=true`. Ce dernier verrou est nécessaire car un artefact sur dépôt public peut être accessible à des tiers: l'activer seulement après revue des droits et de la distribution. Rétention 1 jour pour limiter le stockage. Ne jamais déposer de secrets en clair, inventer une empreinte ou remplacer l'ancienne clé. En l'absence de signature compatible, ne pas désinstaller l'application existante.

## Conditions bloquantes de sortie finale
- Qualifier RC78 (hôte, navigateur, APK, Android 13 réel sur émulateur). Tester les fondus vidéo, les refus et les plans périmés; l'audio fade n'est pas revendiqué.
- Atteindre les 100 formats opérationnels, achever les capacités non réalisées prévues au référentiel, et tester les limites; ne pas assimiler un catalogue à une suite complète.
- Vérifier les licences de redistribution et les notices de tous les composants et modèles (inventaires RC55–62 et dépendances transitives). Revue indépendante encore nécessaire.
- Valider sur ARM64 physique en mode avion : modèles, studios, skills, ressources, stockage et sauvegarde/restauration. Comparer les certificats et tester la migration sur données sauvegardées.
- Enregistrer les preuves et la décision du propriétaire. Aucune publication finale avant levée des portes. 

**STUDIO NIKO DESIGN — Tous droits réservés pour ses contributions originales, dans la mesure des droits détenus. Les licences, notices, attributions et copyrights des tiers restent intégralement applicables.**

## Référentiel historique (RC1, conservé sans modification)

# NIKOautomation — Cahier des charges final v1.0

**Candidat 5.8.0-rc1 — 8 décembre 2026** · Studio Niko Design

Base de référence validée sur GitHub : `e6cd2a364e0eb8955e6963b11188210e9d53c95d` (5.6.1), CI 47970895077. Le présent candidat est un lot de sources local : ce n'est pas une release ni un APK validé. Android 13 (API 33), Samsung Galaxy S20 FE 5G ARM64, package `fr.studioniko.automation.qwen` conservé. Ne jamais désinstaller l'APK existant pour contourner un conflit de signature.

## Exigences et critères d'acceptation

| ID | Exigence retenue | État du candidat / critère bloquant restant |
|---|---|---|
| F01 | 12 agents spécialisés | Cinq rôles techniques actuels. Objectif douze : superviseur, architecte, développeur, debugger, qualité, test, cybersécurité, optimisation, UX, innovation, mémoire, livraison. Un rôle doit exécuter un outil et produire une preuve, pas un simple texte de journal. Graphe de tâches, budgets et boucle de réparation à développer. |
| F02 | Plusieurs LLM locaux complémentaires | Qwen Coder 0.5B, Qwen Instruct 0.5B et SmolLM2 360M : sélection, préparation optionnelle et consensus dans les sources, catalogue testé. Modèle 1.5B officiel optionnel. Vérifier les poids, licences, inférences individuelles et consensus sur Android. Un seul modèle chargé à la fois. |
| F03 | 200 skills exécutables (objectif) | 50 compétences existantes, cas nominaux testés. Les 150 autres doivent être implémentées et testées individuellement avant d'être annoncées. |
| F04 | 12 studios spécialisés | Code, audio, cinéma, vision, 3D, documents, données, sciences, automation, sécurité, voix, MCP. Fonctionnalités partielles disponibles, pas douze studios opérationnels. Validation par tâche réelle de chaque studio. |
| F05 | 100 formats de fichiers (objectif) | 23 formats proposés dans le candidat : 20 générateurs Python relus localement et PDF, M4A, MP4 par encodeurs Android à valider. MP3, conversion généraliste, formats 3D avancés et autres formats encore absents. Ne jamais simuler un format en changeant son extension. |
| F06 | Client et serveur MCP | Client et serveur JSON-RPC en mémoire, 50 outils, entrées bornées ; transport stdio disponible dans le module Python. Aucun connecteur MCP distant ni transport externe Android validé. Connexions externes facultatives, consentement et authentification nécessaires. |
| F07 | Accélération matérielle compatible | AAC/H.264 via MediaCodec, codec choisi selon capacité déclarée ; accélération effective à mesurer. LLM CPU ARM64, Vulkan/NPU non intégrés. Pas de promesse de vitesse non mesurée. |
| F08 | Mémoire et connaissances locales | Projets/version SQLite, workflow, journal, dépôt et recherche lexicale locale dans textes UTF-8. Pas encore d'index vectoriel/RAG, lecture PDF/audio/vidéo ou apprentissage autonome. |
| F09 | Autocorrection et tests automatiques | Contrôles structurels, validation de workflow, versionnement et tests de régression. Pas de boucle générale de réparation automatique de projets multifichiers. Exiger reproduction, correctif, test, comparaison et rollback. |
| F10 | Gestion intelligente des ressources | Politique RAM/batterie/thermique, 1–3 threads CPU, blocage critique, arrêt de l'inférence en quittant l'activité et contrôle périodique. Import par blocs et traitements de fichiers séquentiels. Tests de règles Java réussis ; comportement Android, consommation et arbitrage à mesurer. |
| F11 | Android 13 ARM64 | CI candidate réglée API 33 x86_64 et vérification des bibliothèques ARM64. Compilation candidate non exécutée ici ; validation physique ARM64 indispensable. |
| F12 | Sauvegarde/restauration intégrales | Versionnement non destructif et exports individuels existants. Sauvegarde globale et restauration/migration de toutes les données encore à concevoir et tester. |
| F13 | Signature permanente et migration sécurisée | Package conservé ; pas de nouvelle clé générée ni déposée ; ancienne clé debug potentiellement indisponible. Clé durable, vérification certificat et migration approuvée avec preuve d'intégrité avant publication. |
| F14 | Plan qualité bloquant | QP-001 maintenu ; portes supplémentaires ci-dessous. La CI n'a que `contents: read` et aucun job de release. Aucun échec ignoré. |
| F15 | Hors ligne sans abonnement | Pas de permission INTERNET dans l'APK, modèle inclus par CI, calcul local ; téléchargement de dépendances pendant la compilation seulement. Le sélecteur Android peut proposer un fournisseur cloud tiers : sélectionner un fichier local en mode avion. Pas de Vercel ni d'API payante. |
| F16 | Dépôt de fichiers | Sélection multiple Android, stockage privé, limites, SHA-256, lecture/recherche texte, transfert vers skills, réexport original. Code Java, Python et UI intégré ; tests JVM et Python réussis, pont UI simulé. Vrai sélecteur Samsung à tester. |

## F16 — Dépôt et traitement de fichiers

- Sélecteur Android `ACTION_OPEN_DOCUMENT`, `EXTRA_ALLOW_MULTIPLE`, jusqu'à 12 documents à la fois. Le dépôt accepte les formats de fichiers sans exécution automatique et sans extension autorisée obligatoire. Copie privée par blocs de 64 Kio, 64 Mio maximum par fichier, 256 Mio total, 200 fichiers maximum. Aucun effacement automatique, aucun accès global aux Téléchargements. Ces limites sont des choix conservateurs de RC1, à ajuster après mesure.
- Identifiants aléatoires, nom d'origine uniquement en métadonnées, import atomique par fichier, nettoyage en cas d'échec, SHA-256 calculé pendant la copie. Le fichier d'origine reste intact. Lecture texte UTF-8 stricte de 16 000 caractères maximum, empreinte vérifiée, recherche lexicale limitée à 20 résultats. Les fichiers binaires restent déposés et réexportables ; pas d'interprétation automatique des PDF/images/audio/vidéo, pas de RAG vectoriel.
- Export via `ACTION_CREATE_DOCUMENT`, destination choisie explicitement. Les archives créées à partir de sources texte rejettent les chemins traversants. Aucun code importé n'est exécuté. Pas d'envoi automatique du contenu aux LLM ; transfert explicite du texte vers un skill.
- La sélection réelle SAF, la compatibilité des fournisseurs Samsung, la réexportation, le maintien après fermeture, la copie interrompue et le mode avion doivent être validés sur téléphone. Le système de fichiers de l'application n'est pas une sauvegarde externe. Ne pas désinstaller.

## Portes qualité supplémentaires

Q8 : pour chacun des formats proposés, produire un fichier non vide et le relire avec un parseur indépendant ou MediaExtractor ; vérifier les données, pas seulement la signature du fichier. MP4/M4A sont actuellement des générateurs de médias synthétiques courts, pas un studio de montage. Q9 : chaque appel MCP est limité aux outils autorisés ; refuser shell, chemins arbitraires et requêtes invalides ; transport distant absent de la RC. Q10 : import multi-fichier, contrôle d'intégrité, rejet des chemins et des dépassements, reprise après fermeture, export sans écrasement automatique. Q11 : tests de performance et thermique sur S20 FE 5G ; priorité aux autres applications, pas d'inférence en arrière-plan, 1 modèle actif, vérifier mémoire native, batterie et temps de réponse ; aucun chiffre de performance garanti sans mesure. Q12 : revue de licence et inventaire dépendances, clé permanente et sauvegarde/restauration/migration démontrées avant livraison.

## Décision de livraison

**NON PUBLIABLE** : Q4–Q7 et validations physiques Q8–Q12 restent ouvertes pour cette RC. Les objectifs F01–F15 non entièrement réalisés restent au backlog. La réussite de CI 5.6.1 ne vaut pas pour 5.8.0-rc1. Aucun APK produit ni téléversé, aucune donnée du téléphone modifiée. La source locale doit être intégrée à une branche de validation distincte avant exécution CI, puis testée sur Android 13. Les anciens dépôts et fichiers historiques sont à conserver.
