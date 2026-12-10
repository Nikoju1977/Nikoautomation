# NIKOautomation — CODE MODE X PRO

**STUDIO NIKO DESIGN — Tous droits réservés pour ses contributions originales, dans la mesure des droits détenus.** Les licences, copyrights et obligations des composants tiers restent intégralement applicables. Voir [droits, notices et signature de livraison](RC55_RIGHTS_SIGNING.md).

**État : RC78 en qualification, dernière base RC74 validée sur émulateur Android 13.** Pas de livraison finale ni de preuve de continuité de la signature historique. Ne pas désinstaller l'application installée. Voir [cahier des charges consolidé](CAHIER_DES_CHARGES_FINAL.md).

---

# NIKOautomation — Code Mode X Pro Mobile · candidat 5.8.0-rc1

**Sources candidates, pas un APK final.** Voir [cahier des charges final](CAHIER_DES_CHARGES_FINAL.md), [plan qualité](PLAN_QUALITE.md) et [rapport candidat](VALIDATION_RC1.txt). Cette version ajoute le dépôt de fichiers, les exports et le MCP local, le catalogue multi-LLM et la politique de ressources. Les notes historiques ci-dessous décrivent la base 5.6.1 et ne prouvent pas que la RC1 est validée sur Android.

---

# NIKOautomation — Code Mode X Pro Mobile · Skills

Version source 5.6.1. Base : Nikoautomation Qwen intégré (commit 9d9108c180c53e3596ca73a48053c1dd3de4357c). L'identifiant Android `fr.studioniko.automation.qwen` et le modèle Qwen2.5-Coder-0.5B Q4_K_M sont conservés. Le code est prévu pour Android et l'exécution hors ligne sans serveur ni API. Ce lot n'inclut ni les poids GGUF ni un APK compilé. La CI récupère et vérifie le modèle officiel pour construire l'APK. Aucun effacement de données ou de dépôt n'a été exécuté.

## Architecture et périmètre

- 50 compétences Python natives avec entrées explicites, exemples, bornes de taille et résultats réels, utilisables sans IA. Chaînage de 1 à 12 étapes, arrêt au premier échec, sauvegarde SQLite d'un workflow et 80 entrées de journal. Le registre ne présente plus les dix moteurs serveur non adaptés.
- Qwen est le seul LLM. Le routage par Qwen suggère une compétence présélectionnée (un seul token numérique, au plus six choix, délai natif de 180 secondes) ou un constructeur (12 tokens maximum); le choix doit être confirmé par l'utilisateur. Aucun plan ne donne accès à un shell ou à l'exécution arbitraire. Les rôles architecte, développeur, qualité, superviseur et archiviste sont des modules techniques, pas cinq LLM indépendants.
- Quatre constructeurs d'applications HTML/CSS/JS : calculatrice, budget, tâches et portfolio. Ils construisent des modèles prédéfinis, pas des projets arbitraires. La liste de tâches d'un aperçu n'est pas persistante; les sources des projets le sont.
- Éditeur de code HTML/CSS/JS monofichier, 50 projets et 30 versions par projet, sauvegarde explicite, conflit de version détecté, restauration non destructive. Les anciens projets de cette structure sont migrés sans effacement; le code Qwen complet peut être adopté dans le studio. Aucun projet ou version automatiquement supprimé à saturation. L'export HTML utilise le sélecteur Android. L'aperçu isolé est hors réseau et ne dispose pas du pont natif.
- Génération libre : code partiel visible pendant l'inférence ou après un échec, non exécutable. Seul un document complet peut être prévisualisé; le fragment n'est pas automatiquement sauvegardé après fermeture. La limite native de 10 minutes et les limitations de performance du modèle 0.5B restent présentes.

## Compétences implémentées

### Texte (11)

- `normalize` : Nettoyer le texte — Normalise les espaces.
- `uppercase` : Majuscules — Convertit en majuscules Unicode.
- `lowercase` : Minuscules — Convertit en minuscules Unicode.
- `words` : Compter les mots — Compte les mots séparés par des espaces.
- `lines` : Trier les lignes — Trie les lignes.
- `reverse` : Inverser le texte — Inverse les caractères.
- `unique_lines` : Lignes uniques — Retire les doublons en conservant l’ordre.
- `text_metrics` : Statistiques du texte — Compte caractères, mots, lignes et octets.
- `frequency` : Fréquence des mots — Compte les 30 mots les plus fréquents.
- `slug` : Identifiant URL — Produit un slug ASCII.
- `replace` : Remplacer du texte — Remplacement littéral, sans expression régulière.

### Encodage (7)

- `sha256` : Empreinte SHA-256 — Empreinte du texte UTF-8 (pas un chiffrement).
- `base64_encode` : Encoder Base64 — Encode du texte UTF-8.
- `base64_decode` : Décoder Base64 — Décode strictement un texte UTF-8 encodé.
- `url_encode` : Encoder URL — Encode une valeur URL, sans accès Internet.
- `url_decode` : Décoder URL — Décode les échappements URL UTF-8.
- `html_escape` : Échapper HTML — Échappe les caractères HTML.
- `url_parts` : Analyser une URL — Décompose une URL sans la visiter.

### Données (8)

- `json` : Formater JSON — Valide et indente du JSON.
- `json_minify` : Compacter JSON — Valide et compacte du JSON.
- `json_keys` : Clés JSON — Liste les clés d’un objet JSON.
- `json_select` : Sélection JSON — Sélectionne un chemin explicite dans un document JSON.
- `json_to_csv` : JSON vers CSV — Convertit un tableau d’objets homogènes en CSV.
- `csv_to_json` : CSV vers JSON — Convertit un CSV avec en-têtes uniques en objets JSON.
- `csv_profile` : Profil CSV — Compte lignes, colonnes et valeurs manquantes.
- `list_unique` : Valeurs JSON uniques — Déduplique un tableau JSON de manière stable.

### Calcul (7)

- `stats` : Statistiques descriptives — Somme, moyenne, médiane, extrêmes et écart-type population.
- `sort_numbers` : Trier les nombres — Trie un tableau de nombres.
- `percent_change` : Variation en pourcentage — Calcule la variation relative ; référence positive.
- `vat` : TVA — Calcule le montant de taxe et TTC à partir du HT.
- `budget_balance` : Solde budgétaire — Total des dépenses et reste disponible.
- `date_diff` : Écart entre dates — Nombre de jours entre deux dates ISO.
- `unit_length` : Conversion de longueur — Convertit mm, cm, m, km, in, ft.

### Ingénierie (2)

- `tolerance` : Contrôle dimensionnel — Vérifie une mesure par rapport aux limites spécifiées.
- `ohm` : Loi d’Ohm — Calcule courant et puissance pour une résistance positive.

### Musique (4)

- `audio_delay` : Tempo et delay — Durée des subdivisions d’un temps musical.
- `midi_pitch` : Note MIDI vers fréquence — Calcule la fréquence en tempérament égal.
- `db_gain` : Gain dB vers amplitude — Rapport d’amplitude et de puissance, pas une mesure acoustique.
- `track_duration` : Durée musicale — Calcule la durée de mesures à tempo constant.

### Cinéma (3)

- `shutter_angle` : Angle d’obturateur — Calcule le temps d’exposition pour une cadence et un angle.
- `video_size` : Volume vidéo estimé — Estime le volume vidéo au débit constant (hors overhead).
- `aspect_ratio` : Ratio image — Réduit le ratio de dimensions entières.

### Photographie (1)

- `exposure_ev` : Exposition EV100 — Calcule EV100 = log2(N²/t).

### Développement (5)

- `python_syntax` : Syntaxe Python — Analyse la syntaxe sans exécuter le code.
- `python_inventory` : Inventaire Python — Liste imports, fonctions et classes, sans exécution.
- `html_structure` : Structure HTML — Vérifie la structure de document, sans exécution ni audit complet.
- `code_metrics` : Métriques du code — Compte lignes, lignes non vides et caractères (pas de complexité).
- `project_manifest` : Manifeste de projet — Inventorie des sources texte et leurs empreintes ; aucun fichier écrit.

### Qualité (2)

- `secret_scan` : Détection indicative de secrets — Signale des motifs suspects sans révéler leur valeur ; non exhaustif.
- `check_sha256` : Vérifier SHA-256 — Compare une empreinte attendue au texte UTF-8.

## Vérifications réellement effectuées

Voir `test-results.txt` : 49 tests Python (dont 50 sorties attendues de skills, cas invalides, chaîne réelle, SQLite, versions), 7 vérifications Java ModelCatalog, 5 cas de préparation de modèle avec données de test, test C++ de compteurs/diagnostics, syntaxe JavaScript et shell, YAML, 4 parcours Chromium dont applications construites réellement exécutées. Les ponts Android et le routage Qwen ont été simulés dans les parcours UI. Les tests de syntaxe/structure ne constituent pas un audit complet.

La compilation Android/JNI modifiée et l'inférence réelle de routage n'ont pas été réalisées localement. Un test instrumenté exige la préparation du GGUF embarqué, l'inférence, le retour partiel, 50 skills exposées par Python embarqué, un calcul réel, puis les deux propositions Qwen correctes sur émulateur x86_64. Le nouveau moteur complet sur Samsung ARM64 reste à valider.

## Installation sans perte de données

La CI de la branche `android-code-mode-pro` est réservée à la validation, sans publication automatique. La clé de signature de l'APK Qwen déjà installé était temporaire; une nouvelle clé ne permet pas de signer une mise à jour compatible avec cette signature. Ne pas désinstaller l'application installée. Une sauvegarde/migration et une signature durable sont indispensables avant toute installation de remplacement. Ne jamais déposer une clé privée dans GitHub en clair. Aucune infrastructure payante ni Vercel.

Référence architecturale : https://github.com/Nikoju1977/AutoCoder-Studio-Niko/blob/main/docs/CODE_MODE_X.md . Implémentation Android indépendante. Qwen Apache-2.0, llama.cpp MIT (révision a7a98e0fffed794396b3fbad4dcdbbc184963645).

## Plan qualité

Voir [PLAN_QUALITE.md](PLAN_QUALITE.md) : portes bloquantes, critères mesurables, preuves et traitement des non-conformités. La validation Android du correctif n’est pas encore acquise.
