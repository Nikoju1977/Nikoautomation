# RC77 — PCM audio fade foundation (staged)

Studio Niko / Nikoautomation. Base RC76 90a4d9821731c35301ba3362f9d30823c0a50746. Standalone PCM16 smoothstep fade on output frame timeline, interleaved mono/stereo, 8–96 kHz, duration 1–120000 ms, independent 0–5000 ms fades without overlap. No per-sample allocation. Explicit buffer frame offset. No new dependencies.

Local javac --release 8 and Java execution: PASS, 392237 assertions (including per-frame checks, not independent test cases). Added host regression gate in tests/check_java.sh; entire gate not run. Media3 audio processor integration, UI/request fields, native report validation, duration/frame reconciliation, real Android rendered audio and full qualification pending. No APK, version/signing change, main merge, workflow trigger change or deployment. Existing project licenses and signature untouched.
