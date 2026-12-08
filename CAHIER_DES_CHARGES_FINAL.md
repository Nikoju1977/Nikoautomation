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
