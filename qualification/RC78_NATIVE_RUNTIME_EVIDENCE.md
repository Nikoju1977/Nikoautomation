# RC78 native runtime evidence — 2026-12-17

Evidence: [successful build 49952919072](https://github.com/Nikoju1977/Nikoautomation/actions/runs/49952919072), commit ebad20e1ce58e4381e1561057ea9bdd9754ce019, artifact 17072930230. Downloaded ZIP SHA-256 verified: 15edca00a5d1dbf10ec8a659103aa95efae6d37e479b9f1c77dd91a1fb51f44d.

| Component | Evidence |
| --- | --- |
| Python | 3.11.10 observed on Android x86_64 |
| OpenSSL | 3.0.15 observed on Android x86_64; matching version strings in both ABI crypto binaries |
| SQLite | 3.45.3 observed via actual SQL on Android x86_64; ARM64 version not independently established |
| ARM64 libcrypto_python.so | c6b20b0ed4be44731123a4e0ccb0958abb14d467826a42a1999e0cdbf9c7afd7 |
| ARM64 libsqlite3_python.so | fa355dda67c86b62f67026b7b5a8ec17732ee30e9e8280b86362b4e2a886548b |

Upstream license evidence: OpenSSL 3.0 and later uses Apache-2.0 (https://www.openssl-library.org/source/license/); exact upstream LICENSE.txt from tag openssl-3.0.15, Git blob 49cc83d2ee29d13453188217f0e4edd70c7f842f, archived alongside this note. SQLite upstream declares deliverable code public domain (https://sqlite.org/copyright.html). These statements do not identify all modifications, wrapper code or statically linked components. The archive is review evidence, not proof that notices are present inside the APK.

The build's reported APK SHA-256 is 1aa535a78389160fe175c402306af8adc202d8f665beeb5c65992e6478c0bee3. The ZIP does not contain APK bytes; the digest cannot be independently checked against the APK. Signing mode: temporary debug. This is not the previously requested original APK.

Remaining: ARM64 runtime evidence, complete native/static dependency provenance and applicable notices, local contribution rights, physical device, permanent signing and migration. Distribution not authorized. No release or publication. Do not modify the publication gate.
