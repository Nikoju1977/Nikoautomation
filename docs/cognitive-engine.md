# Niko Cognitive Engine — RC27 (candidat non publié)
Implémentation indépendante, sans code Darwin ni nouvelle dépendance.
Base : RC26, identique au commit RC25 au moment de la création.

- Réutilise les transformations bornées du catalogue Python existant.
- Suggestions lexicales via skill_route (pas un LLM).
- Chaîne explicite de 1 à 6 skills, entrée initiale et passage de la sortie entre étapes.
- Plan unique en RAM, jeton à usage unique, expiration de 120 s, remplacement et annulation.
- Pas de journal persistant propre au moteur ; aucune exécution shell, réseau ou écriture de fichier par ce module.
- Le pont Android refuse l'exécution si IA ou opération fichier active.
- Les modules existants Agent Fusion, mémoire et MCP restent inchangés.

## Vérification locale
Depuis la racine du dépôt : python -m unittest discover -s tests -p test_cognitive_engine.py -v
Puis : python -m unittest discover -s tests -v ; node --check app/src/main/assets/app.js
Le workflow Android existant cible RC25 uniquement. Aucun nouveau workflow ni déploiement n'est déclenché par cette branche.
L'APK Android 13 et les performances sur appareil physique restent à valider avant publication.
Le jeton confirme une opération dans le pont privé ; il ne constitue pas un mécanisme d'authentification.
Ne pas confondre ce module avec un agent autonome ou une usine de code exécutable.
