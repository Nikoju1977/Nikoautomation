# Cahier des charges — suivi RC28

Objectifs initiaux : 12 agents, plusieurs LLM locaux, 200 skills exécutables, 12 studios spécialisés, 100 formats, MCP client et serveur, accélération matérielle, mémoire locale, autocorrection, tests, gestion ressources, Android 13 ARM64, sauvegarde/restauration, signature/migration, qualité bloquante, hors ligne sans abonnement.

## Baseline RC27, CI 43
- 200 skills catalogués et tests existants; 12 rôles techniques déterministes et 3 LLM locaux, pas 12 LLM indépendants.
- 12 constructeurs de projets interactifs, pas encore 12 studios professionnels complets.
- 23 formats de création à la RC19; 58 signatures à RC20, plus conversions audio, image, vidéo et 3D RC21–27. Ces métriques se recouvrent et ne valent pas 100 formats de conversion validés. Inventaire par format et opération à établir.
- Mémoire locale et sauvegardes présentes, restauration intégrale et migration/signature permanente à auditer.
- MCP local présent; conformité client/serveur complète à auditer.
- Android 13 sur émulateur x86_64 et compilation ARM64; mesures sur appareil physique requises.

## Suite
RC28 viewer 3D Filament, à valider. RC29 ONNX Runtime mobile, RC30 Depth Anything V2 Small INT8 (profondeur relative/relief, pas reconstruction 360°). Puis inventaire formats et tests par opération, conversions documents/données/archives, vérification MCP et sauvegarde/restauration, consolidation des 12 studios, mesures ARM64 sur appareil réel, sécurité/licences/signature et publication seulement après qualité bloquante. Aucun service payant ou déploiement Vercel.
