# Qualification JEPA — 2026-12-27

## Gate du moteur LeWM PushT

- Source : https://github.com/lucas-maes/le-wm (MIT).
- Checkpoint officiel : https://huggingface.co/quentinll/lewm-pusht (fiche MIT).
- Le run historique [50439117196](https://github.com/Nikoju1977/Nikoautomation/actions/runs/50439117196) indique le succès du chargement des poids et de la qualification de l'export temporel sur CPU. Les artefacts de ce run ne sont plus accessibles.
- Empreinte du prédicteur reprise du runtime navigateur au commit `eb0eadf7fdac2bff21110885c0f7fbb60328fe10` ; elle n'a pas été recalculée ici, faute de modèle disponible.
- `pusht_planner.py` relie le planificateur existant au prédicteur ONNX temporel qualifié. Les trois latents observés (3 × 192) et les deux actions réellement exécutées (2 × 10) sont fournis par l'appelant, sans remplissage artificiel. Chaque action candidate fournit le troisième vecteur d'action. Le résultat attendu est un latent de 192 valeurs.
- Aucun encodeur d'images, environnement PushT, contrôle physique, inférence réelle ou binaire Android n'a été exécuté dans cette intervention.
- Test local Python 3.12 : `python -m unittest -v jepa_engine.test_planner jepa_engine.test_pusht_planner` : 14 réussites, dont 11 nouveaux tests de contrat. Le prédicteur espion et l'environnement de test sont exclusivement des doubles de test.
- Avant déploiement : récupérer un export vérifié, tester la parité réelle avec PyTorch, qualifier l'encodeur et l'environnement PushT, vérifier latence/mémoire sur Android ARM64, puis faire une exécution hors ligne sur téléphone physique. L'observation historique enregistrée en mémoire ne doit pas être directement comparée au latent de prédiction.

## Autres moteurs

| Moteur | Source officielle et licence | Décision |
|---|---|---|
| V-JEPA 2 | https://github.com/facebookresearch/vjepa2 (MIT) ; https://huggingface.co/facebook/vjepa2-vith-fpc64-256 (fiche MIT) | Candidat vision ; vérifier séparément chaque variante et dépendance ; runtime ARM64 et coût matériel inconnus. |
| Strands | https://github.com/strands-agents/harness-sdk (Apache-2.0 pour le composant MCP : https://github.com/strands-agents/harness-sdk/blob/main/strands-mcp/LICENSE) ; https://strandsagents.com/docs/user-guide/sdk/model-providers/ollama/index | Candidat agentique : SDK Python et provider local explicite. Pas d'appel au provider cloud par défaut ; Qwen, 12 agents et MCP restent à valider sur matériel cible. |
| Mech-JEPA | https://github.com/GerardCB/mech-jepa (aucune licence déclarée ni fichier LICENSE observé au 27 décembre 2026) | Bloqué pour incorporation/distribution commerciale tant que les droits ne sont pas explicitement établis. |

Aucun téléchargement de poids, lancement de CI, entraînement, déploiement ou changement de signature APK dans ce lot.
