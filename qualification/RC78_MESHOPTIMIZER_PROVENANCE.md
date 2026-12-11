# RC78 — Meshoptimizer provenance verification
2026-12-11. Compared GitHub file contents and Git blob identifiers against upstream tag [v0.25](https://github.com/zeux/meshoptimizer/tree/v0.25). All three compiled translation units, their header and license match exactly:

| File | Matching Git blob |
|---|---|
| src/meshoptimizer.h | e7fb2fecfe02371b80dd8b3dc7cf18c39cd15fc5 |
| src/simplifier.cpp | f1effc38eae80a1d289a06ce72e26528c0b4016e |
| src/allocator.cpp | 6b6083da280b85ef2d1071a72ae58108b23de5ea |
| src/vcacheoptimizer.cpp | e4ecc71d36e5acb28752c03d0e28df33175f497b |
| LICENSE.md | a5c3b1ccca7bbe958d17644bde2ec1fc6f14c19d |

The same MIT license blob is present at app/src/main/assets/licenses/meshoptimizer.txt and meshoptimizer-MIT.txt. CMake compiles the three listed translation units. This closes the source provenance question for these files, subject to binary notice verification. It does not certify other components or authorize distribution. No quality gate, signing setting, or publication variable changed. No runtime changes.
