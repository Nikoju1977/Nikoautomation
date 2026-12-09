# Nikoautomation — Local Control

Version locale à examiner avant tout dépôt GitHub. Aucun service cloud ni clé API ne sont nécessaires au cockpit. Le budget 0 € est un plafond de politique, pas une mesure de la facturation externe. Les fichiers `local_automation.py` et `test_zero_cost.py` sont identiques aux blobs GitHub f66c0ce9c77d9eb70d15eb457446a2ed06fd2747 et d366a2b452abb53fb0592493bf1d566660d0eb5f.

## Démarrage sur le PC

Décompresser l'archive, ouvrir un terminal dans le dossier, utiliser Python 3.9 ou supérieur. Sous Windows, `py` peut remplacer `python`.

```sh
python -m unittest -v test_zero_cost test_cockpit
python server.py
```

Ouvrir http://127.0.0.1:8765 sur le PC et saisir le code de session aléatoire affiché dans le terminal. Arrêter le serveur avec Ctrl+C.

## Téléphone Android / iPhone

Sur un Wi-Fi privé de confiance uniquement, lancer `python server.py --lan` sur le PC. Sur le téléphone connecté au même réseau, ouvrir `http://ADRESSE_IPV4_DU_PC:8765` dans le navigateur, puis saisir le code affiché sur le PC. Sous Windows, `ipconfig` affiche l'adresse IPv4 de la carte Wi-Fi. Si nécessaire, autoriser le port 8765 uniquement sur le réseau privé du pare-feu. Ne pas transférer ce port sur Internet. HTTP sur le LAN n'est pas chiffré : éviter un réseau partagé ou public. Le téléphone et le PC peuvent utiliser un réseau local sans accès à Internet, après préparation des images Docker.

Le manifeste et le service worker sont inclus. Pour une installation PWA complète sur le téléphone, il faut HTTPS avec un certificat local reconnu par le téléphone (`python server.py --lan --cert certificat.pem --key cle.pem`). Aucun certificat n'est généré automatiquement. En HTTP sur IP locale, le navigateur peut permettre un simple raccourci à l'écran d'accueil ; la disponibilité dépend du navigateur. Sur l'appareil physique, l'installation n'a pas été vérifiée.

## Fonctions

- Carte tactile des dix entrées du catalogue ; la topologie est illustrative et ne mesure pas le trafic réseau.
- Registre réel des états Docker lorsqu'il est disponible. Les moteurs non configurés restent explicitement marqués.
- Séquence de 1 à 12 étapes de pilotage (démarrer, vérifier HTTP, arrêter), arrêt au premier échec. Il ne s'agit pas encore d'un éditeur des workflows internes de chaque moteur IA.
- Console avec les 80 dernières étapes, conservées en mémoire pendant la session du serveur.
- Code d'accès local, requêtes autorisées, refus des commandes arbitraires ; aucun téléchargement d'image automatique au lancement.

## Limites

Cinq moteurs ont un lanceur préparé : Activepieces, Flowise, Kestra, Inngest et Temporal. Sim, Windmill, Trigger.dev, Airflow et AutoGPT restent à configurer. Docker et les images locales compatibles sont nécessaires pour lancer les cinq premiers. Aucun démarrage réel Docker n'a été testé ici, car Docker est absent. Le test HTTP vérifie seulement la disponibilité du service. L'isolation des conteneurs doit être validée sur la machine cible ; le navigateur et les autres applications de l'hôte ne sont pas protégés par le réseau Docker. Ne pas configurer d'API payantes. Matériel, électricité et abonnements existants ne sont pas comptabilisés.

## Validation

18 tests Python exécutés avec succès, dont tests HTTP contre un vrai serveur local et tests unitaires avec Docker simulé. Le navigateur automatisé a refusé la navigation directe vers le serveur local (ERR_BLOCKED_BY_ADMINISTRATOR). Le rendu et les interactions du frontend ont donc été vérifiés en mode isolé, avec une réponse d'état issue de l'API locale et une réponse de connexion injectée. Le test visuel ne constitue pas un test de bout en bout sur un téléphone. Voir `test-results.txt`.

## Superpowers — développement assisté

Les 15 définitions de compétences sont intégrées localement dans `.agents/skills/`, avec les références sélectionnées et la licence MIT originale. Voir [AGENTS.md](AGENTS.md) et [la documentation d'intégration](third_party/superpowers/README.md). Cette intégration guide les assistants de code compatibles ; elle ne lance aucun agent, modèle IA, script externe ou service payant depuis le cockpit. Les installateurs, hooks et certains fichiers auxiliaires d'origine ne sont pas inclus.
