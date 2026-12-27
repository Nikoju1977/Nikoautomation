# NIKO JEPA Lab – PWA
Version de qualification indépendante du prédicteur LeWM PushT. Le moteur ONNX Runtime Web 1.22.0 est distribué localement ; le modèle qualifié, importé par utilisateur, n'est pas embarqué. Aucun abonnement, clé API ou calcul serveur requis. La licence du modèle doit être vérifiée pour toute redistribution ; la PWA ne le redistribue pas.

## Installer
Servir le contenu du paquet de qualification via HTTPS ou via localhost. Ne pas ouvrir index.html via file://. Importer le predictor.onnx SHA-256 `7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce` (47 160 059 octets). Attendre « Mode hors ligne prêt », lancer les trois tests puis utiliser l'installation du navigateur. Les données restent dans IndexedDB sur l'origine de l'application. Le navigateur peut supprimer le cache/stockage.

## Périmètre
Entrées latentes synthétiques et références CPU préalablement qualifiées, pas de traitement de photos/vidéos ni d'agent autonome. Test navigateur Chromium, pas de validation sur téléphone physique. Le workflow crée deux artefacts distincts, sans déploiement.
