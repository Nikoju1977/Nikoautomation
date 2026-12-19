# NIKO VIDEO AI — port natif candidat (non livré)

## Ce qui existe

- Adaptateur C++ original contre l'API C publique de stable-diffusion.cpp
  [e31a86c](https://github.com/leejet/stable-diffusion.cpp/tree/e31a86ce9110b11a98bd5990c329093244c2d1e3).
  Il appelle réellement new_sd_ctx et generate_video, contrôle dimensions,
  canaux et nombre d'images, libère toutes les sorties et le contexte par
  RAII. Pas de vidéo de secours, ni de shell.
- Pont JNI, chargeur Java à usage unique, callback RGB borné, annulation et
  protection de la durée de vie du pointeur natif. Annulation coopérative
  aux callbacks de progression ; le chargement ou un calcul natif long
  ne sont pas forcément interruptibles immédiatement. Un résultat annulé
  n'est pas publié. Le verrou ne libère qu'après retour et nettoyage du natif.
- Contrôle des trois poids SHA-256 en flux dans filesDir/wan-models,
  exclusion mutuelle avec Qwen/JEPA/CRAFT, échantillonnage du budget
  existant au démarrage puis toutes les secondes pendant le calcul.
- Réception des 17 images RGB dans un fichier de travail privé unique, rejet
  des séquences immobiles ou partielles. Le fichier RGB n'est PAS un MP4 :
  l'encodage MediaCodec et l'import CRAFT restent à faire. Le futur appelant
  doit supprimer les fichiers de travail après usage et lors de la récupération
  au démarrage, car un arrêt forcé du processus peut laisser un résidu privé.
- Configuration CMake candidate ARM64 API >= 29, épingle le moteur et ggml,
  CPU d'abord, interdit RPC, n'intègre pas le fixture. Aucun changement de
  manifeste, d'activité, du paquet APK ou de la signature.

L'API du modèle reste texte → vidéo uniquement. MobileI2V et animation
de galerie restent un chantier distinct. Le fichier de poids est à importer
explicitement dans le futur ; aucun téléchargement intégré.

## Blocage mémoire sur le S20 FE

Pack de référence : 4 725 021 654 octets = 4507 MiB arrondis.
ResourcePolicy ajoute 512 MiB de marge (estimation, PAS pic mesuré).
Besoin pour admission : 5019 MiB. Budget physique maximal à 6 GiB :
3686 MiB ; à 8 GiB : 4915 MiB. Les deux tests de refus passent sans
affaiblir la protection. Les mesures réelles peuvent être encore moins
favorables. Ce pack est donc bloqué sur les deux profils, avant chargement.

Autre candidat à étudier, NON accepté par la liste de poids :
[UMT5 XXL Q2_K](https://huggingface.co/chatpig/umt5xxl-encoder-gguf)
publié sous licence Apache-2.0, annoncé à 2,53 Go au lieu de 3,66 Go pour
le Q4_K_M. Pack théorique ≈ 3,60 Go avec le même diffuseur et VAE.
Le profil 8 GiB pourrait passer le plafond physique théorique, celui à
6 GiB non ; aucune garantie de RAM libre, de qualité du conditionnement,
de compatibilité du tenseur ni de latence. Avant adaptation : verrouiller
provenance/taille/SHA-256, tester les vrais poids sur hôte, puis mesurer
Android physique en respectant les mêmes protections. Le stockage sur disque
ne constitue jamais une preuve de consommation RAM.

## Exécution des tests de contrat (Linux)

Nécessite le checkout propre épinglé du moteur (pour le header officiel)
et un JDK complet 17+ avec jni.h, compilateur C++17.

    bash experiments/video_ai/tests/check_native_host.sh /chemin/stable-diffusion.cpp /chemin/jdk

Le fixture de test génère des tableaux RGB dont le premier octet varie ;
il n'effectue AUCUNE inférence IA. Il est lié uniquement dans la bibliothèque
de test hôte temporaire, jamais dans la cible Android. Tests : passage des
arguments de génération, absence de contexte, modèle non vidéo, retour faux
avec allocation, mauvais nombre de frames, canal invalide, audio inattendu,
annulation, sessions concurrentes, rejet du callback, nettoyage RAII ;
transport JNI réel et exceptions Java ; intégrité des fichiers miniatures,
liens symboliques, admission 6/8 GiB et verrou partagé.
Les six tests Python de qualify.py ont aussi été relancés avec FFmpeg.

Résultats de ce changement : contrat C++ PASS, JNI hôte PASS, admission PASS,
six tests Python PASS. C++ compilé contre header amont épinglé, JNI contre
headers OpenJDK utilisés temporairement (non distribués) ; Java compilé avec
le module javac disponible en mode source/target 17. Pas de SDK/NDK/CMake
ni téléphone/poids sur cet hôte ; l'AndroidRunner n'a pas été compilé contre
android.jar, CMake non exécuté, pas de test du moteur réel, ni APK. Suite
globale du dépôt non exécutée faute de checkout complet/outils ; auto-relecture,
pas de revue indépendante. Pas de nouvelle CI ni publication.
Les licences amont et des poids ne sont pas encore auditées pour l'APK :
aucune bibliothèque ni poids redistribué. Ne pas supprimer les gates de
signature, de droits, mémoire, preuves de génération et export de la recette
VIDEO_AI_QUALIFICATION.md.

## Build candidat à qualifier ultérieurement

Compiler avec NDK et CMake déjà installés localement, en fournissant
WAN_SOURCE avec checkout et sous-modules propres, sans télécharger
automatiquement. ABI arm64-v8a, niveau API 29+, CPU d'abord. Vérifier
les dépendances ELF et l'isolation des symboles avant fusion avec JEPA.
Puis liaison avec l'activité, import et export via Storage Access Framework,
encodeur H.264 Android, mesure physique et test de signature. Ne pas intégrer
un binaire non testé au package de qualification.
