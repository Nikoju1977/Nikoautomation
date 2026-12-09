# RC28 — Filament Viewer

Base RC27 CI 43 entièrement verte. Filament 1.56.0 (Apache 2.0; dépendance Maven officielle) avec ModelViewer, sur Activity privée non exportée. Entrée via copie GLB géométrique validée Craft Mesh, pas de chargement externe, 16 Mio maximum en aperçu. Modèle cadré dans le volume de vue, rotation / pan / zoom tactiles via ModelViewer. Lumière directe intégrée Filament, pas de HDRI ni import de matériaux originaux. Plafond de rendu approximatif 30 fps, ombres désactivées, admission RAM et ressources, arrêt au passage en arrière-plan ou ressources critiques. Nettoyage copie temporaire à fermeture. Tests interface et instrumentation de vrai chargement GLB et boucle de rendu (entités renderables, pas de comparaison pixels). Compatibilité GPU physique et consommation à mesurer. Pas de modèle IA ajouté, pas de fusion main, pas de publication.

Référence API: https://github.com/google/filament/tree/v1.56.0/android/filament-utils-android. 
