# Sculta WASM — RC79 evaluation

Status: candidate only; no third-party code or binary imported.
Upstream: https://github.com/wrong-nebula/sculta/tree/main/crates/sculta-wasm
Observed workspace version: 0.4.6; GPL-3.0-or-later; Rust 1.82 minimum. Pin an exact upstream revision before building.

## Proposed isolated experiment
- Build wasm32-unknown-unknown from pinned source; inventory transitive dependencies and notices.
- Run in a dedicated Web Worker in Android WebView, with no network or filesystem bridge; terminate worker on timeout.
- Test session creation/free, malformed UTF-8, invalid IDs, simple geometry, Boolean operations, and supported exports; verify actual ABI and output formats.
- Proposed initial limits (not measured): 64 MiB WASM linear memory, 5 seconds per operation, 1 active session, 4 MiB input. Reject or terminate on exceeded limits. Measure total process memory separately.
- Compare Android 13 ARM64 device results against existing 3D engine; no replacement without regression tests.
- Review GPL obligations and compatibility with application distribution before any bundling. A worker boundary does not itself resolve licensing.
- Keep RC78 unchanged; no release gate changes, paid services or Vercel.

## Evidence required
Pinned source SHA, reproducible build log, dependency/license inventory, actual WASM size, WebView test results, peak memory and timings, export validation and redistribution decision. None of these execution results is claimed yet.
