# RC39 — OGAM physical RAM admission

Integrated from Nikoautomation candidate ccfd7f03956de0aa6ae1743edb61b7636a0e5679. Adapted from [OGAM memoryBudget.ts](https://github.com/off-grid-ai/OGAM/blob/697496ef4b7f896f9addb2cd1ed6fc89e9761c5b/src/services/memoryBudget.ts), MIT; notices in third_party/ogam/LICENSE and app/src/main/assets/licenses/ogam.txt.

The three affected RC39 files were byte-identical to their common base before integration. The imported Java policy uses 50/60/70% physical RAM tiers with 1500 MiB reserve, in addition to live RAM, 512 MiB estimated native overhead, existing battery/thermal limits, and existing thread limits. No aggressive mode or new native dependency. Runtime checks with modelMiB=0 avoid charging the loaded model twice. ResourceGuard exposes the physical budget to its JSON snapshot. This is RAM admission, not persistent or semantic memory.

Host verification: javac -encoding UTF-8 followed by ResourcePolicyTest completed with PASS. Git blob hashes of the tested files matched the repository: ResourcePolicy.java 90252224da57a9f84965538f83b3b7128d5503bf and ResourcePolicyTest.java c35b5bdfd67cff746540e5250056b65019f8be63. All assertions in that class passed. ResourceGuard Android compilation, full regression suite and physical device measurements remain pending. The 512 MiB estimate is not a measured peak.

No new build triggered, no publication or main merge. Whisper and Cinema Toolkit remain separate candidates.
