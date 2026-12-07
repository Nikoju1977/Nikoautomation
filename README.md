# Nikoautomation V4 — Ollama local

Cette version conserve l'interface et les huit transformations Python de V3. Elle ajoute un véritable client de l'API Ollama pour générer un document HTML/CSS/JavaScript depuis une demande en langage naturel, avec une prévisualisation dans une WebView distincte sans pont Python. Le modèle produit le code ; aucun modèle ni réponse de démonstration n'est inclus dans l'application. Les dix autres moteurs demeurent non adaptés à Android. Ce n'est pas encore un orchestrateur multi-agents complet.

## Serveur Ollama sur le même Android

Le moteur Ollama n'est pas embarqué dans cet APK : il doit fonctionner dans une application distincte sur le même téléphone. OllamaServer (projet tiers GPL-3.0, non audité ici) propose un serveur Android sans Termux : https://github.com/sunshine0523/OllamaServer/releases . Vérifier la provenance du logiciel avant installation. Démarrer le serveur, garder l'exposition au réseau externe désactivée, installer un modèle Qwen2.5-Coder local, puis laisser le serveur actif. Les modèles et leur taille figurent sur https://ollama.com/library/qwen2.5-coder . Le modèle recommandé est `qwen2.5-coder:1.5b` (986 Mo); `qwen2.5-coder:0.5b` (398 Mo) est un repli manuel moins performant, `qwen2.5-coder:3b` (1,9 Go) nécessite plus de mémoire. Téléchargement initial nécessaire, Wi-Fi conseillé. Les tailles ne représentent pas la RAM totale. Ni les performances ni la compatibilité effective d'OllamaServer avec le Samsung physique n'ont été mesurées. Après installation du modèle, couper l'accès Internet (mode avion) pour exclure les appels externes du serveur tiers. Aucun abonnement ni compte Ollama Cloud requis pour les modèles locaux.

## Utilisation de V4, après compilation

1. Ouvrir Nikoautomation, onglet IA, puis « Vérifier Ollama ».
2. Sélectionner un modèle installé dont l'empreinte correspond au catalogue local autorisé.
3. Saisir « Génère-moi une calculatrice fonctionnelle » et toucher « Générer une application ».
4. Lire le code reçu puis demander explicitement un aperçu isolé. Vérifier 12 + 7 = 19, 9 - 4 = 5, 6 × 7 = 42, 8 / 2 = 4, les décimales et la division par zéro. Une génération incomplète ou indisponible doit donner une erreur, pas un succès. Le modèle peut produire un code erroné : aucune correction automatique ou réussite fonctionnelle n'est revendiquée.

## Sécurité et limites

Le client Python se connecte uniquement à 127.0.0.1:11434, sans proxy, sans redirection, avec routes autorisées et modèles locaux à empreinte connue. Aucun téléchargement automatique ni repli Cloud. Le manifeste doit toutefois déclarer `INTERNET` pour permettre une connexion locale entre applications Android. La configuration Android interdit le HTTP en clair sauf sur la boucle locale ; elle ne constitue pas un pare-feu HTTPS universel. Le serveur tiers n'est pas sous le contrôle de Nikoautomation. Pour garantir une session sans Internet, activer le mode avion après téléchargement du modèle. La prévisualisation du code IA est explicitement confirmée, dans une WebView distincte sans interface Java/Python, avec accès fichier/contenu/réseau bloqués et une CSP restrictive. Ces protections ont été inspectées statiquement ; elles n'ont pas encore été validées dans Android. N'exécuter que du code dont on comprend les effets. Une boucle JavaScript peut notamment ralentir ou bloquer le rendu. Le dernier HTML généré est enregistré dans les données privées de l'application.

## Compilation et tests

JDK 17, Android SDK 35, Gradle 8.9, Python 3.11 et Chaquopy 16.1.0, comme V3. La CI V4 est isolée sur android-v4, exécuteur standard public, sans stockage d'artefacts Actions. Elle vérifie les tests, la signature, la permission Internet requise, la configuration réseau et le démarrage de Python sur émulateur avant la préversion APK. Le test d'inférence Ollama réelle sur le téléphone reste nécessaire. Les APK debug signés avec une nouvelle clé peuvent ne pas être installables par-dessus V3; ne pas désinstaller V3 sans sauvegarder les données.

```sh
python -m unittest discover -s tests -v
node --check app/src/main/assets/app.js
gradle --no-daemon :app:assembleDebug
```

Les 28 tests Python ont réussi (17 régressions et 11 tests Ollama), dont échanges HTTP réels sur la boucle locale avec serveur simulé. La syntaxe JS passe. Le test d'interface local à 360 px a été effectué avec pont et réponse simulés. Le calcul 12+7=19 est vérifié sur un exemple HTML de test écrit pour cette vérification, pas sur une réponse générée par un LLM.
