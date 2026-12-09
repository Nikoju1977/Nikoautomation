# RC34 — OGAM memory admission

Base: RC33, commit a309c43fa2cb1846dc7fde6621ba1d1d375de6ce.
Source: [OGAM memoryBudget.ts](https://github.com/off-grid-ai/OGAM/blob/697496ef4b7f896f9addb2cd1ed6fc89e9761c5b/src/services/memoryBudget.ts), MIT, notice in third_party/ogam/LICENSE.

Java adaptation of the Android balanced physical budget: 50/60/70% by RAM tier, with 1500 MiB physical reserve. Niko adds its existing 512 MiB overhead estimate, requires the existing live RAM check and preserves thermal, battery, thread, cancellation and single-model safeguards. No forced loading, no aggressive policy, no network, no paid features. Runtime checks do not reserve the already-loaded model a second time. No claim of measured peak memory.

ResourceGuard uses the new cap for load admission and exposes physicalModelBudgetMiB in its snapshot. Existing host Java tests gain tier, threshold, overflow and regression cases. Run bash tests/check_java.sh. Full Android compilation, ARM64 physical testing and actual performance remain unverified. No new native engines are included. Whisper, GPU/NPU, vision and image generation require separate ABI and license validation. Existing CI branches are left unchanged; this branch is a review candidate only.
