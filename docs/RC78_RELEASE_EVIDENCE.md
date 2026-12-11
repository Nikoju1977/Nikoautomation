# RC78 — Revue de livraison : preuves complémentaires
11 décembre 2026 · Studio Niko Design.

## Provenance Meshoptimizer : point résolu
Le tag amont [v0.25](https://github.com/zeux/meshoptimizer/tree/v0.25), arbre Git 6daea4695c48338363b08022d2fb15deaef6ac09, a été comparé aux fichiers vendoriés de la branche android-rc78-installable-test, commit 80337f49a48ec7c2231e51e8d60505b677539904. Les cinq blobs Git sont identiques aux blobs amont :
- LICENSE.md : a5c3b1ccca7bbe958d17644bde2ec1fc6f14c19d
- src/allocator.cpp : 6b6083da280b85ef2d1071a72ae58108b23de5ea
- src/meshoptimizer.h : e7fb2fecfe02371b80dd8b3dc7cf18c39cd15fc5
- src/simplifier.cpp : f1effc38eae80a1d289a06ce72e26528c0b4016e
- src/vcacheoptimizer.cpp : e4ecc71d36e5acb28752c03d0e28df33175f497b

Licence MIT, copyright Arseny Kapoulkine conservé. Le point « révision exacte de Meshoptimizer vendorié » de qualification/RC78_PUBLIC_RIGHTS_REVIEW.md est donc documenté pour ces fichiers. Aucun changement de code tiers.

## Preuves binaires récentes
[CI 48679305598](https://github.com/Nikoju1977/Nikoautomation/actions/runs/48679305598), commit 9284a16ffd44d34971c14c5239e0e7531a7e7e6e : build réussi, publication ignorée par condition. Les logs du job 149625603364 attestent 13 entrées d'inventaire, 19 notices historiques contrôlées, 7 notices amont exactes dans l'APK, 26 notices Rust, 7 paquets et 11 notices Python, 38 modules Gradle (35 déclarations POM directes, trois Guava sans déclaration directe). Les licences des modules déclarés sont Apache-2.0 ou MIT. Artefact de preuve 16472446126, rétention limitée. Ce build est celui du package historique; ne pas le confondre avec l'édition indépendante.

## Reste bloquant
La preuve de présence de notices n'est pas une autorisation globale. Vérifier les dépendances natives transitives (notamment celles de Filament et du runtime Chaquopy/CPython exact), les attributions et éventuelles notices des modèles, l'origine des contributions locales et la correspondance au binaire indépendant. Le contrôle NIKO_PUBLIC_TEST_RIGHTS_REVIEWED reste inchangé; aucune attestation de conformité complète. Le run indépendant 48679990371 doit réussir ses propres tests. Validation physique sur Samsung non réalisée; aucune garantie de continuité de la signature debug. Aucun nouvel APK produit par ce document, aucun Vercel, aucune publication ni changement de secrets.
