# RC78 — Notices transitives Filament et Chaquopy
11 décembre 2026 — Studio Niko Design.
Sources : Filament v1.56.0 commit 003e5005713cba55cbd3f3a423c472000b96b868, Chaquopy 16.1.0 commit 0500374981298fb3a8e5879b56afd64f4b9bc9e0.
Les CMake amont android/filament-android, android/gltfio-android, android/filament-utils-android, libs/gltfio, libs/utils et filament/backend établissent notamment les liens ou inclusions avec Basis Universal, zstd, cgltf, Draco, Meshoptimizer, robin-map, stb, CivetWeb, zlib et, selon configuration Vulkan, smol-v. Le runtime Chaquopy contient les répertoires de pyelftools 0.26 et setuptools 68.2.2 ; leurs licences sont conservées. Il ne s'agit pas d'une preuve que chaque composant conditionnel est effectivement lié dans l'APK. La notice stb générique amont est incluse ; les mentions spécifiques des en-têtes restent à vérifier.
Les 12 documents sont ajoutés sans modification aux assets et au manifeste qualification/rc78-upstream-notices.json ; le contrôle existant compare leur blob exact dans les sources et leur contenu dans l'APK. Aucune dépendance ni moteur ajouté ou retiré. Aucun changement de signature, de package ou de porte de publication.
## Sources épinglées
- filament-basisu: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/basisu/LICENSE) ; blob 261eeb9e9f8b2b4b0d119366dda99c6fd7d35c64
- filament-zstd: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/basisu/zstd/LICENSE) ; blob a793a802892567f17d464a831e2e531dc8833f55
- filament-cgltf: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/cgltf/LICENSE) ; blob 599d9341a7d681d7f68b614625c0664c949a6a90
- filament-draco: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/draco/LICENSE) ; blob 30109545483a9b9889532c2bd5254c6fee4eb121
- filament-meshoptimizer: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/meshoptimizer/LICENSE) ; blob b673c248b22c9e5a448e07610cb0bd34abcce636
- filament-robin-map: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/robin-map/LICENSE) ; blob af99670b2dc0de45e2c37be33c134699929583b5
- filament-stb: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/stb/LICENSE) ; blob 11079e97a6289515527b4bcfe00bad83a59f5557
- filament-civetweb: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/civetweb/LICENSE.md) ; blob ab049e3e72e7bd04d4bccaf25397fa93dc8353a5
- filament-libz: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/libz/LICENSE) ; blob ab8ee6f71428c3e4646b12b64ad387cde33462e5
- filament-smol-v: [source](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/smol-v/LICENSE) ; blob 594910d42d0c156bf32f88e9c8eedd989731871b
- chaquopy-pyelftools-0.26: [source](https://github.com/chaquo/chaquopy/blob/0500374981298fb3a8e5879b56afd64f4b9bc9e0/product/runtime/src/main/python/java/_vendor/pyelftools-0.26.dist-info/LICENSE.txt) ; blob 26c1b8ffa0e0d7c69df65efa8e060606258b5099
- chaquopy-setuptools-68.2.2: [source](https://github.com/chaquo/chaquopy/blob/0500374981298fb3a8e5879b56afd64f4b9bc9e0/product/runtime/src/main/python/setuptools-68.2.2.dist-info/LICENSE) ; blob 1bb5a44356f00884a71ceeefd24ded6caaba2418
## Restes
Analyser le relevé ELF réel du candidat (CI 48753462242) ainsi que les dépendances statiquement liées ; vérifier les notices BSD/Zlib de BasisU, Vulkan, les notices spécifiques des modèles, l'origine des contributions locales et l'exhaustivité des notices du binaire indépendant. Les notices ci-dessus ne valent pas une autorisation globale. Ne pas positionner NIKO_PUBLIC_TEST_RIGHTS_REVIEWED=true avant clôture réelle. Aucun Vercel, aucune publication prématurée.

## Extension des notices
Sept textes amont supplémentaires (BasisU BSD/Zlib/Apache, crédits CivetWeb, Vulkan VMA/SPIRV-Headers et FSR) conservés intégralement, avec empreintes identiques aux blobs du commit Filament épinglé. Certains composants dépendent des options de compilation : conserver la notice ne prouve pas leur présence binaire.
- [third_party/basisu/LICENSES/BSD.txt](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/basisu/LICENSES/BSD.txt) : 18a8814cfb7304b61de6b684cb50fdc6c97a8ed5
- [third_party/basisu/LICENSES/Zlib.txt](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/basisu/LICENSES/Zlib.txt) : 508a9b5b969ac70b57601f6962b2bc8b40129af3
- [third_party/basisu/LICENSES/Apache-2.0.txt](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/basisu/LICENSES/Apache-2.0.txt) : 4ed90b952240cb872426e64da9e41252cc61ae3e
- [third_party/civetweb/CREDITS.md](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/civetweb/CREDITS.md) : 8d0e2edf2aa582193bdf1bb661f7d0115b7b9016
- [third_party/vkmemalloc/LICENSE.txt](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/vkmemalloc/LICENSE.txt) : fcf8b67de1f433634963108bee518f51ddee71f5
- [third_party/spirv-headers/LICENSE](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/third_party/spirv-headers/LICENSE) : 47974f8ce39c18b2809be2131cdd6f8a699c5a5a
- [filament/src/materials/fsr/license.txt](https://github.com/google/filament/blob/003e5005713cba55cbd3f3a423c472000b96b868/filament/src/materials/fsr/license.txt) : 324cba594d11f918191907676a99deed2fea51d0
Total : 19 nouveaux documents, 26 entrées du manifeste amont. Vérification du prochain APK requise. La notice spécifique de stb_image.h et les dépendances natives restantes sont toujours à examiner.
