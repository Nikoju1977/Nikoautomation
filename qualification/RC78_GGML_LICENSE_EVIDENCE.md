# RC78 — Inference engine license evidence
2026-12-11. The root MIT licenses at the exact CMake-pinned revisions were fetched from upstream and their Git blobs match the existing packaged notice manifest:
- [llama.cpp LICENSE](https://github.com/ggml-org/llama.cpp/blob/a7a98e0fffed794396b3fbad4dcdbbc184963645/LICENSE): acb96ce78e0486e9dc7602cdcdd2f491c34f335a.
- [whisper.cpp LICENSE](https://github.com/ggml-org/whisper.cpp/blob/96ec4d9823e9d0211944172da35f9f29134af990/LICENSE): e7dca554bcb802f98408383a864404e3aa4eacca.
Both pinned trees contain ggml/src/ggml.c and ggml/src/ggml-quants.c. Local CMake disables curl, OpenMP, KleidiAI and dynamic backend loading; llama common/tools/server are disabled. This establishes root license correspondence, not exhaustive transitive copyright coverage. Exact linked native objects and additional notices remain to be reviewed. No distribution authorization, quality gate or runtime change.
