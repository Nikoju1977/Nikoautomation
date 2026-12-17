# Vision LAB — recherche locale et accès fichiers

Modification source, non encore qualifiée sur Android. La version installée sur le Galaxy démarre, mais l'utilisateur a observé un refus du fournisseur Downloads pour une URI media. Aucun succès d'import ou d'inférence physique n'est établi.

- Recherche textuelle locale sur identifiant et libellé, accents et casse ignorés, tous les mots doivent correspondre ; aucune inférence nécessaire pour la liste.
- Recherche image par cosinus réel, filtre textuel optionnel, seuils exploratoires -1 / .50 / .75 / .90, maximum 50 résultats affichés, comptage des correspondances et état vide. Ni confiance probabiliste ni recherche sémantique texte-image.
- Même format et normalisation d'embeddings, aucun changement de fichier mémoire ni suppression de référence. Les résultats restent triés par cosinus décroissant et identifiant.
- Sélecteur de modèle ouvert initialement dans Documents si accepté par le fournisseur, second choix ACTION_GET_CONTENT local, explication du refus Android. Les droits URI restent temporaires, aucune permission globale, aucun contournement du fournisseur, même validation SHA-256. Le correctif ne garantit pas la résolution du refus sur le Samsung.
- Nouveaux cas de régression dans VisualMemoryTest (accents, mots, seuil, limite, absence, annulation). A exécuter ; compile Android et essai réel du sélecteur restent requis.
- L'APK déjà installé a une clé temporaire : aucune mise à jour compatible ne peut être présumée. Ne pas désinstaller, effacer les données, remplacer le certificat ou distribuer sans qualification et accord.
