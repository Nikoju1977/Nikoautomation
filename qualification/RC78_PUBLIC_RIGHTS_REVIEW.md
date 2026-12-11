# RC78 — Revue de redistribution, éléments vérifiés
11 décembre 2026 — Studio Niko Design. Demande de mise à disposition publique du propriétaire reçue. Le dépôt est déjà public. La CI technique 48665342957 et la compilation de transfert privé 48674470228 ont réussi. La CI de prépublication 48678573583 est ignorée car la condition de revue n'est pas satisfaite. Aucune nouvelle compilation déclenchée pour ce relevé documentaire.

## Déclarations amont vérifiées le 11 décembre 2026
| Composant | Licence déclarée | Source |
|---|---|---|
| Qwen2.5-Coder-0.5B-Instruct-GGUF | Apache-2.0 | https://huggingface.co/Qwen/Qwen2.5-Coder-0.5B-Instruct-GGUF/blob/main/LICENSE |
| Qwen2.5-0.5B-Instruct-GGUF | Apache-2.0 | https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/tree/main |
| SmolLM2-360M-Instruct-GGUF (bartowski) | Apache-2.0 | https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF |
| Depth Anything V2 Small (original et conversion ONNX) | Apache-2.0 | https://huggingface.co/depth-anything/Depth-Anything-V2-Small/tree/main ; https://huggingface.co/onnx-community/depth-anything-v2-small/tree/main/onnx |
| Chaquopy 16.1.0 (version build.gradle) | MIT | https://central.sonatype.com/artifact/com.chaquo.python.runtime/chaquopy/16.1.0 ; https://chaquo.com/chaquopy/license/ |
| failureaccess 1.0.2 | Apache-2.0 | https://central.sonatype.com/artifact/com.google.guava/failureaccess/1.0.2 |
| listenablefuture 9999.0-empty-to-avoid-conflict-with-guava | Apache-2.0, artefact vide annoncé | https://central.sonatype.com/artifact/com.google.guava/listenablefuture ; https://maven.apache.org/components/resolver-2.0.22/maven-resolver-impl/dependencies.html |
| Python 3.11 | PSF et notices incorporées | https://docs.python.org/3.11/license.html (version de maintenance exacte du binaire à relever) |

Les licences indiquées sont permissives sous conditions ; elles ne sont pas un contrôle exhaustif du binaire. Les empreintes des modèles sont déjà épinglées dans l'inventaire et vérifiées en CI. Ne pas étendre le statut du modèle Small aux variantes Depth Anything plus grandes.

## Preuves historiques du dépôt
- RC57 : 38 modules Gradle observés (35 déclarations POM directes, 3 absentes). Guava dispose d'une licence épinglée ; les deux références Maven ci-dessus éclairent les autres déclarations absentes.
- RC59 : 7 paquets Python, 11 notices Python, 16 paquets Cargo, 26 notices Rust ; RC60/RC61 vérifient la conservation des notices observées. QRcode 8.2 : texte BSD/MIT vérifié en RC61 malgré les classificateurs ambigus.
- Les notices OGAM et Open Generative AI présentes dans le dépôt sont MIT, mais leur présence seule ne prouve pas l'origine de tous les fragments dérivés.
- Les contrôles existants de compilation et de notices restent inchangés.

## Restes à vérifier avant diffusion
Inventaire du runtime Chaquopy/CPython exact et ses bibliothèques liées ; notices natives ggml et transitives, révision exacte de Meshoptimizer vendorié ; complétude des notices Apache et des attributions des poids ; origine des contributions locales et droits détenus ; correspondance au paquet livré. Les déclarations ci-dessus n'établissent pas que tous ces textes sont inclus dans le binaire. La signature debug temporaire reste distincte de la continuité d'installation, et l'essai sur téléphone reste ouvert.

Ne pas positionner NIKO_PUBLIC_TEST_RIGHTS_REVIEWED=true sur la seule base de ce relevé. Pas de release créée, pas de changement de signature, pas de nouvelle compilation ni Vercel. Le contrôle final de redistribution n'est pas terminé.
