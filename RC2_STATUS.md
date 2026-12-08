# NIKOautomation 5.8.0 RC2 — incréments de validation
Base GitHub RC1 7340cd7b107372c1b449e6553229e9d9c1623284 : CI 47977422387 réussie, émulateur Android 13 x86_64. Les validations physiques/signature restent ouvertes.

- 62 skills (50 + 12), exemples et résultats vérifiés, catalogue natif et MCP synchronisés. Tests de rejet maintenus. Pas 200 skills.
- SmartCore : route exacte d'identifiant sans LLM, aucune exécution automatique, cache RAM LRU 16 résultats numériques déterministes non sensibles, compteurs de durée/coups/échecs en session. Ni cache KV ni cache de réponses LLM.
- Sauvegarde ZIP à la demande : copie SQLite via API backup et fichiers déposés par blocs, SHA-256, maximum 512 Mio. Modèles GGUF exclus, à réinstaller par préparation/import. Archive non chiffrée, à garder privée. Restauration testée dans un dossier isolé uniquement, non exposée en UI et aucune activation automatique. Import d'archive de tiers et migration active non validés. Pas de sauvegarde intégrale du téléphone.
- 12 agents autonomes, graphe d'exécution, RAG, réparation généraliste, accélération physique, 12 studios, 100 formats, signature durable et migration active : restent à réaliser. Le laboratoire d'inférence expérimental n'est pas fusionné.
- La CI RC2 doit encore compiler et exécuter les tests Android. Aucun APK publié.
