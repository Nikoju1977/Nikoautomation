# Nikoautomation Qwen intégré

APK autonome avec Qwen2.5-Coder-0.5B-Instruct Q4_K_M officiel. GitHub Actions récupère et vérifie le GGUF de 491 Mo avant de l'inclure dans l'APK avec sa licence Apache-2.0. Aucun téléchargement distinct de modèle, compte, API, Termux ou PC requis. Le modèle est préparé automatiquement au premier démarrage dans le stockage privé, avec progression et SHA-256. Prévoir environ 1,5 Go libres (APK et modèle extrait). Un bouton permet de relancer la préparation après une interruption. Le modèle 1.5B reste importable manuellement, sans suppression des originaux.

La précédente version Repair est signée avec une clé debug temporaire. Cette édition a donc un identifiant indépendant `fr.studioniko.automation.qwen` pour ne pas imposer de désinstallation ni perdre les données des anciennes versions. Les projets et modèles privés des anciennes applications ne sont pas migrés. Une clé permanente doit être configurée dans les secrets GitHub pour garantir les futures mises à jour. Ne jamais publier cette clé dans le dépôt.

Les tests locaux couvrent la préparation atomique du modèle avec données de test, les diagnostics C++, Python, Java, JS et l'interface simulée. La CI doit vérifier le SHA-256 du GGUF contenu dans l'APK, le démarrage sans injection ADB et la génération réelle sur émulateur x86_64 avant publication. Cela ne valide pas l'inférence ARM64 physique ni une calculatrice complète. Les dix moteurs externes ne sont pas adaptés. Pas de canal MCP distant, pas d'accès à d'autres applications.

Sources : https://huggingface.co/Qwen/Qwen2.5-Coder-0.5B-Instruct-GGUF (Apache-2.0), llama.cpp MIT (révision a7a98e0fffed794396b3fbad4dcdbbc184963645). Aucun Vercel ni service payant ajouté. CI sur runner standard du dépôt public uniquement.
