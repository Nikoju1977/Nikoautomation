# Vision LAB — NIKO VIDEO AI (qualification, non livré)

Objectif : texte → vraie séquence vidéo, hors ligne, puis export MP4 H.264
vers le montage CRAFT à terme. Aucun service ni API payante. Il ne s'agit pas
d'une promesse de compatibilité avec le Galaxy S20 FE, ni d'un moteur Android
intégré. Ce dossier n'ajoute aucune permission, activité ou bibliothèque à l'APK.

## Moteur retenu pour l'essai

- stable-diffusion.cpp (MIT), candidat amont
  [e31a86c](https://github.com/leejet/stable-diffusion.cpp/tree/e31a86ce9110b11a98bd5990c329093244c2d1e3)
  et [exemples Wan](https://github.com/leejet/stable-diffusion.cpp/blob/e31a86ce9110b11a98bd5990c329093244c2d1e3/docs/wan.md).
  Vérifier la révision, les sous-modules, la compilation et les avis de licence.
- [Wan2.1 T2V 1.3B](https://huggingface.co/Wan-AI/Wan2.1-T2V-1.3B)
  (modèle amont Apache-2.0) pour une vraie diffusion texte-vers-vidéo.
- Le profil expérimental de poids Q4 et les empreintes exactes proviennent du
  manifeste public [Saient model pack](https://github.com/SaientAI/saient/blob/main/engine/wan/MODEL_PACK_LOCK.json).
  Trois fichiers, 4 725 021 654 octets de poids. Ce n'est pas le pic de RAM.
  Aucune implémentation Saient ni patch n'a été recopié. Une adaptation
  mémoire est nécessaire selon ce projet ; le backend amont seul n'a pas
  été qualifié sur Android ici. Examiner séparément les droits et la
  provenance de chaque poids converti avant toute redistribution.
- Image → vidéo : [MobileI2V](https://github.com/hustvl/MobileI2V), piste
  de recherche distincte. Ne pas réutiliser un port tiers dont la chaîne
  tokenizer / conditionnement texte n'est pas conforme. Vérifier licences
  du code et des poids, conversion complète, VAE, encodeur et parité des
  résultats avant intégration. Le T2V 1.3B ne remplace pas l'I2V.

## Recette développeur hôte (Linux)

Prérequis : Python 3.11+, FFmpeg avec libx264, ffprobe, un binaire
sd-cli de confiance compilé depuis l'amont épinglé, trois poids locaux
dont la taille et la somme SHA-256 correspondent à PACK dans qualify.py.
Aucun téléchargement automatique effectué. Le script ne prouve pas la
provenance du binaire : le développeur doit la vérifier avant exécution.

    cd experiments/video_ai
    python3 -m unittest -v
    python3 qualify.py --models /chemin/poids --cli /chemin/sd-cli \
      --prompt "cinematic slow tracking shot through a forest" --output /chemin/test.mp4

La recette fixe 416 × 240, 17 images, 8 i/s (environ 2,125 s), seed 12345,
8 étapes Euler, CFG 6, flow shift 8. Elle contrôle l'intégrité des fichiers,
refuse les séquences incomplètes, décode le MP4, contrôle le format, la cadence,
la résolution et la différence entre les images. Elle ne prétend pas mesurer
la créativité, la qualité visuelle ou la provenance IA des images. Le
développeur vérifie visuellement le clip et les journaux du moteur.
La destination ne peut pas écraser un fichier existant.

Les six tests locaux utilisent des petites données de test et des images
synthétiques FFmpeg (pas d'inférence IA), notamment rejet des poids incorrects,
du clip statique et de la mauvaise résolution. Aucun poids réel ni binaire
sd-cli, Android SDK/NDK ou téléphone connecté n'est disponible ici.

## Portage Android : portes bloquantes, dans cet ordre

1. Vérifier les licences de tous les composants et les poids, compiler le
   moteur natif ARM64 avec NDK et ggml ; choisir CPU ou Vulkan selon capacités.
2. Sur appareil physique Android 13 : mesurer le RSS, RAM disponible, température,
   temps par étape, stabilité pendant l'encodage. Le pack Q4 de 4,73 Go ne
   garantit pas que le téléphone possède suffisamment de RAM. Arrêter en
   cas de pression mémoire ou thermique ; réduire le profil expérimental
   seulement si un test valide la nouvelle configuration.
3. Intégrer une interface native/JNI, sans shell depuis l'app, ni réseau :
   import des poids via sélecteur système, hachage en flux, stockage privé,
   partage du verrou AiResourceLease avec JEPA et CRAFT, annulation et libération
   du moteur. Utiliser MediaCodec/MediaMuxer pour produire H.264 MP4.
4. Recette sur S20 FE : génération vidéo réellement conditionnée par le
   prompt (deux prompts et contenu différent, même graine), preuve de
   fonctionnement hors ligne, export, import dans CRAFT, interruption,
   restauration et gestion de RAM. L'image→vidéo fait l'objet d'une recette
   séparée. Ne pas présenter un test de mouvement synthétique comme un
   résultat de diffusion.
5. Contrôles de l'APK complet, signature historique, installation/mise à
   jour sans effacer les données. Ne pas livrer de version non qualifiée.

État : recette hôte et tests locaux seulement. Auto-relecture, pas de revue
indépendante. Pas de nouveau build CI, de distribution ni de fusion autorisée
par cette modification.
