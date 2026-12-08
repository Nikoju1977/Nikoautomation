# NIKOautomation RC4 — HyperInference / isolated candidate
Parent: RC3 d6e12acca299f7d7fe73d6f10a339832e4d9f02b. RC3 Python/Java/JS gate passed; complete RC3 Android validation was still running when this branch was created.
Selective integration of the previously successful android-inference-lab context-sizing experiment only. No target-specific ARM instructions, GPU/NPU backend, signing change, release, upload, Vercel deployment or model change.
- Context buckets 256/512/1024/2048 based on actual prompt tokens and requested completion length. Existing 1024 input limit and 2048 total ceiling retained. Existing output cap, cancellation, single-model memory residency and thread policy unchanged.
- Host regression exercises all 1,945,600 valid prompt/output combinations. Android CI also runs existing startup, real GGUF generation and multi-model consensus plus backup checks inherited from RC3.
- Context capacity reduction is not a measured total RAM or speed improvement. Physical ARM64 Snapdragon benchmarking and stable signing remain mandatory prior to release. Compare identical prompts, model, threads, output, first-token latency, decode throughput, peak PSS, battery and thermal state.
- Active restore is not implemented. Verification is structural and non-activating; unencrypted backups exclude model weights.
