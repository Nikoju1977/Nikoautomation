# RC78 — ELF linkage review
Evidence: successful run 48762064244, qualification artifact 16513775589, native-elf-dependencies.txt.

ARM64 and x86_64 each contain 16 native libraries. Chaquopy crypto, SSL and SQLite wrappers link to libcrypto_python.so, libssl_python.so and libsqlite3_python.so respectively. libssl_python.so links to libcrypto_python.so; libsqlite3_python.so links to Android libz.so. Filament utils links to gltfio and Filament JNI. ONNX JNI links to ONNX Runtime. Niko inference, Whisper and Craft have only Android system libraries in DT_NEEDED; this does not establish absence of statically linked third-party code.

Remaining evidence: exact OpenSSL and SQLite versions and corresponding notices; static linkage provenance; local contribution rights. ELF evidence does not establish redistribution clearance. Preserve all publication gates.
