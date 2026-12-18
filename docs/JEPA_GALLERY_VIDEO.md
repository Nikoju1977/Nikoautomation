# Vision LAB — accès galerie et studio vidéo local (incrément 1)

## Périmètre et critères

Application isolée fr.studioniko.visionlab, Android 13 ARM64 cible. Conserver le modèle,
les références, l'identité de l'application et le verrou de ressources existants.
Android propose une sélection photo/vidéo native (API 33+) ; repli Documents et option
explicite Fichiers. Aucun accès global ni permission réseau. Le fournisseur de la
galerie peut présenter des médias distants : sélectionner un fichier disponible
sur l'appareil en mode hors connexion. Aucun téléchargement par Vision LAB.
L'utilisateur choisit également la destination du rapport Markdown.

Le dérushage rapide est une implémentation originale Android (MediaMetadataRetriever
et analyse RGB sur grille 16×16, 120 sondages maximum sur 600 s). Les images ne sont
pas conservées ; les coupures sont approximatives et les suggestions d'extraits
sont des heuristiques non sémantiques. Le moteur JEPA reste séparé et fonctionne avec
le GGUF autorisé. Le rapport n'est pas un MP4, ni un EDL frame-accurate.
Aucune transcription, reconnaissance d'objet, génération IA, animation ou export
vidéo n'est introduit par ce premier incrément.

## Audit de faisabilité des dix dépôts demandés

README et LICENSE lus depuis GitHub le 18 décembre 2026. Aucune dépendance,
source, asset, script d'installation, modèle ou licence tierce n'a été incorporé.
Les fonctionnalités effectivement écrites ici sont du code original, pas des
ports certifiés de ces dépôts.

| Référence | Licence lue | Fonction visée / état |
|---|---|---|
| [HyperFrames](https://github.com/heygen-com/hyperframes) | Apache-2.0 | Rendu HTML et animation ; Node/Chromium, non embarqué. |
| [OpenMontage](https://github.com/OpenMontageInc/OpenMontage) | AGPL-3.0 | Production et orchestration ; pas de copie et aucun port Android qualifié. |
| [video-use](https://github.com/browser-use/video-use) | MIT | Dérushage et contrôle des coupes ; première timeline originale ; transcription et montage agentique non intégrés. |
| [lemo-opuscar](https://github.com/lemomo-ai/lemo-opuscar) | Code MIT, docs CC BY-NC 4.0, certaines productions CC BY 4.0, exceptions | Styles non importés : revoir les droits par fichier et les moteurs nécessaires avant port. |
| [video-shotcraft](https://github.com/Vincentwei1021/video-shotcraft) | Apache-2.0 | Storyboard par plans et animation ; segmentation locale initiale, Remotion non intégré. |
| [brag](https://github.com/latent-spaces/brag) | MIT | Film promotionnel ; pas de moteur de rendu embarqué. |
| [AutoClip](https://github.com/zhouxiaoka/autoclip) | MIT | Suggestions locales heuristiques d'extraits ; pas de recadrage, sous-titres ou publication. |
| [OpenMotion](https://github.com/nexu-io/openmotion) | Apache-2.0 | Motion design / timeline ; aucun runtime desktop ou MCP cloud installé. |
| [rea-video](https://github.com/JuneYaooo/rea-video) | Apache-2.0 | Décomposition par segments et rapport Markdown original ; pas de conformité VIDEO.md annoncée, pas de reconstruction de film. |
| [ffmpeg-skill](https://github.com/kajisho5/ffmpeg-skill) | MIT | Inspection et contrôle qualité ; FFmpeg hôte uniquement pour produire/décoder un vrai MP4 de test, aucune binaire FFmpeg Android intégré. |

## Vérifications réellement effectuées

- Test CinemaAnalysisTest : avant implémentation, absent des symboles quickTimes/quickShots/quickReport ;
  après implémentation, cas rapides, bornes, transitions visuelles, données invalides et tests préexistants passent.
- Fichier MP4 H.264 (64×64, 3 s, 6 frames) généré et décodé par FFmpeg en RGB 16×16 :
  le même algorithme Java a retrouvé les trois segments aux timecodes attendus.
- VisualMemoryTest (vecteurs synthétiques) : PASS ; cinéma JS : 18 assertions PASS.
- Java parse syntaxique de toutes les unités modifiées : PASS. Autorevue uniquement.
- JVM locale 21 avec source/target 17, pas d'android.jar ni SDK/NDK/D8 disponibles ;
  aucun APK nouveau compilé ni test du sélecteur, du fournisseur URI ou de l'export Android.
  Les vecteurs réels, la suite complète, les licences des dépendances transitoires et
  la recette physique ARM64 restent à vérifier.
- Aucun changement des manifestes, du workflow, de l'empaquetage, du modèle ou de
  la signature. Ne pas remplacer le certificat temporaire de l'APK installé,
  désinstaller ou effacer une donnée pour contourner l'incompatibilité.

Procédure d'acceptation physique : sur une version qualifiée et signée de manière
compatible, ouvrir une image et une vidéo locale depuis la Galerie puis depuis
Fichiers ; annuler un choix ; analyser une vidéo sans GGUF ; confirmer les timecodes
sur une vidéo connue ; exporter le rapport dans Documents et l'ouvrir ; tourner
l'écran, interrompre un traitement et vérifier l'absence de fuite de données.
Tester également refus d'URI, fichier corrompu et vidéo trop longue.
