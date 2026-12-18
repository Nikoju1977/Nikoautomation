# NIKO CRAFT Engine — original Android fast-cut engine

This is new Studio Niko code, independent of proprietary video editor code and
assets. It does not claim compatibility with, or recreation of, PowerDirector's
engine or project format.

## Acceptance scope, branch isolation

- Keep the existing Vision LAB application ID, its JEPA model/index and signing
  gate. Build the new editing activity into the isolated ARM64 package only.
- On Android 13 import a local movie via Gallery or Documents, edit a timeline of
  up to 24 clips / 20 minutes, and explicitly save a locally produced MP4.
- Non-destructive range edits, splits, ordering, removal and bounded undo/redo.
  Source time is in microseconds, ranges are half-open. No original file writes.
- Native fast path uses MediaExtractor + MediaMuxer to copy H.264 / optional AAC
  samples without re-encoding. Clips must match video/audio stream configurations,
  orientation and codec-private data; no mixed silent/audio sources.
  In-points align forward to sync frames, and actual in-points are reported.
  Splits at non-sync frames therefore can leave a gap in source material.
  Output duration and A/V raccords are approximate until playback qualification;
  frame-accurate edit/re-encode is not implemented. Non-monotone, encrypted,
  truncated or oversized samples cause a visible error, never a silent fallback.
- Worker checks the shared JEPA/Qwen/CRAFT resource lease, battery/thermal/RAM
  guard, cancellation, length, sample budget and usable cache storage.
  Encoded payload max 1 GiB, sample buffer max 8 MiB. No model or shell required.
- Output is staged in private cache; structural readback verifies tracks, video
  dimensions, rotation, audio sample rate/channels and sample counts/timestamps.
  This is not a decoder playback or visual quality test. User explicitly chooses
  save destination through SAF. An interrupted provider write can leave a partial
  destination; the UI reports that risk. Cache files are removed on failure or
  activity destruction where possible; abrupt process termination can leave
  temporary cache files for Android to reclaim.
- URI access remains scoped to chosen media, no INTERNET or storage-wide
  permission. The system picker may display provider-backed media; choose a truly
  local file for offline use. The project is session-local with saved-instance
  state, not durable project persistence; after recreation a provider may revoke
  access, and undo/redo history or a staged render may be lost.
- No multi-layer rendering, transitions, filters, titles, mixing, AI, format
  conversion or frame-accurate trimming in this fast path. Next stage: native
  Media3 Composition/Transformer render path, actual multi-track project model,
  common preview/export graph, GPU shaders, audio processor graph and separately
  qualified model adapters. Do not copy proprietary interface/assets.

## Validation performed

- Before implementation: CRAFT timeline test missing-class compile failure.
- After implementation: host JVM source/target 17 compilation and timeline
  contract PASS (trim, split, move, remove, undo/redo, bounded ranges, timestamp
  rebasing, effective duration and capacity).
- Java AST parsing of modified units, shell syntax and manifest XML validation
  PASS. Workflow YAML parsed. The manifests preserve the app ID, minimum Android
  API, and no global/network permission.
- No Android SDK/android.jar, D8, NDK, physical phone or emulator available here;
  no Android compile, actual native MP4 render, gallery/export test or signed APK
  claimed. Only self-review. Full previous regression suite not run.
- Feature branch only. Public experimental CI restricted to experiment/jepa-arm64
  and private workflow originally pinned to an earlier commit; no new run,
  release, merge, signature or key change authorized or performed.

For the next approved Android run, compile the standalone package and exercise:
one clip, two compatible generated H.264/AAC clips, no-audio clips, mismatch,
non-sync in-point, cancellation, long file, damaged provider, output readback
with actual decode/playback, and A/V sync. On the physical Samsung test
gallery access, SAF save, memory/thermal behavior, and compatible signing
before distributing. No APK is installable merely because the sources parse.
