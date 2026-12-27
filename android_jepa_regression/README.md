# Non-regression Android du candidat déjà livré

Ce pipeline réexamine exactement le binaire ARM64 livré dans le run 52103933976 et le modèle admis dans le run 52102775230. Il vérifie la signature, les permissions, l'intégrité, l'égalité octet pour octet des bibliothèques ARM64 avec l'AAR ONNX Runtime officiel et la référence CPU.

Il recompile uniquement le candidat d'émulation x86_64 avec les sources de production strictement inchangées et un harnais de 17 contrôles (imports invalides, dimensions, valeurs non finies, références corrompues, 20 prédictions répétées, fermeture/réouverture). L'émulateur Android 13 est en mode avion. Il ne distribue pas de nouvel APK et ne modifie aucune clé de l'APK livré. Les mesures de temps de l'émulateur ne sont pas celles d'un téléphone ARM64. Le mode de sélection de fichier par l'utilisateur et l'exécution physique restent à qualifier.
