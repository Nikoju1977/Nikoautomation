# NIKO JEPA · qualification Android indépendante

Application de qualification `fr.studioniko.jepaqualification`, Android API 29+, distincte des packages NIKOautomation et NIKO Vision LAB. Elle utilise ONNX Runtime Android 1.20.0 (MIT et notices tierces exactes incluses), avec modèle LeWM PushT importé depuis le stockage local. Aucun compte, abonnement, API distante, autorisation Internet ou modèle embarqué.

## Parcours
1. Télécharger l'archive du [run de qualification CPU](https://github.com/Nikoju1977/Nikoautomation/actions/runs/52102775230/artifacts/17972574950), extraire `predictor.onnx`.
2. Installer le candidat ARM64 signé temporairement si et seulement si le run Android réussit. La clé de test est jetable : une installation future peut nécessiter la désinstallation de ce package indépendant.
3. Importer le fichier ONNX. La taille 47 160 059 octets et l'empreinte SHA-256 `7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce` sont obligatoires. Un import incorrect ne remplace jamais le modèle vérifié.
4. Appuyer sur « Vérifier l'inférence locale ». Les trois prédictions sur latents synthétiques sont comparées à une référence calculée par ONNX Runtime CPU 1.32.0 sur le modèle admis, dont la parité PyTorch a été établie précédemment.

Le workflow vérifie séparément le contenu, l'ABI, les permissions et la signature du candidat ARM64, puis lance une vraie inférence sur un APK x86_64 distinct dans un émulateur Android 13. Il ne valide pas les performances sur ARM64 ni un téléphone physique, un encodeur d'images, Qwen, MCP ou les douze agents. Aucun changement de clé ou de package des autres applications.
