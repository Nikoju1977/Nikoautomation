# RC43 — Universal Format Engine, lot 1

Base RC42 7d0f421d975c3739f05a8d35e42057f9c9a488b7. RC41 run 48384961379 completed successfully including Android emulator and Whisper test.

Five new bounded writers integrated through FileFactory and the existing export bridge: SRT and WebVTT UTF-8 plain-text subtitle cues (integer milliseconds, nonoverlapping, 1–200 cues, no styles); Netpbm PBM/P4 monochrome, PGM/P5 grayscale and PPM/P6 RGB (dimensions up to 128 x 128, bounded input). No new dependency on the phone. No generic subtitle import or image conversion promised. No automatic Whisper-to-subtitle conversion.

Host evidence: 4/4 unittest methods passed, no skips, including actual independent decoding by Pillow 12.3.0 of three sample images and FFprobe recognition/timing of both subtitle formats, Unicode and malformed-input cases. Tested Git blob hashes match the committed module (95534857aa1e787c2cc4e39ed566e42510ff9560) and test (68035411d32b2bb28ee8d7d9057896ac822320b3). Integration tests updated, including exact byte checks via Android Python bridge; full RC43 regression and instrumentation still pending.

Expected registry: 85 canonical IDs, 55 with bounded operations, 30 signature-only, 34 writers, 45 operational IDs remaining. No claim of full-format support. Android 5.12.0-rc43 versionCode 20. RC41 remains preserved. Physical ARM64, permanent signing continuity and release gates remain open.
