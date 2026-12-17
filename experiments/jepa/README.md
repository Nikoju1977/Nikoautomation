# NIKOautomation — JEPA lab (not qualified)

Separate native visual experiment, based on RC79. No application, signing, permissions, workflow or runtime dependencies modified. Do not load a second GGML into the existing llama.cpp process; the experiment is a standalone executable for developer testing only. No shell execution from the application.

## Upstream and weights

- https://github.com/aselimc/jepa.cpp — MIT, source pin b44866e0f384b8816156427c8c20aae705574bad. Its recursive submodule checkout must match its recorded gitlinks. Review source, transitive licenses and notices before use.
- https://huggingface.co/jepacpp/vjepa2_1-vitb-384-GGUF — V-JEPA 2.1 ViT-B/16, Q8_0, 113.3 MiB. Verify with verify_model.py before use. Model card attributes MIT to the Meta repository-level grant; checkpoint redistribution rights require existing release gate review. No upstream binaries or weights are bundled.
- https://github.com/facebookresearch/vjepa2 — original model source.
- No audio, language, predictive planning or agent autonomy is implemented in this experiment.

## Reproduce (developer workstation, no cloud services)
Manually obtain and audit the pinned recursive checkout of jepa.cpp, the exact GGUF above, and Android NDK 27.2.12479018. Use two local RGB8 frames of exactly 384 x 384 (no header). Ensure adb device access is authorized. The native probe does not itself hash the file: verify before copying and confirm identical hash on device before execution. Use only a trusted, private test directory, and never distribute this executable as an APK.

```sh
cd experiments/jepa
python3 -m unittest discover -v
python3 verify_model.py /absolute/path/vjepa2_1-vitb-384-q8_0.gguf
cmake -S . -B /tmp/niko-jepa-arm64 -G Ninja \
  -DJEPA_SOURCE=/absolute/path/jepa.cpp \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 \
  -DCMAKE_BUILD_TYPE=Release
cmake --build /tmp/niko-jepa-arm64 --target niko-jepa-probe -j2
```

Manually transfer the executable, verified GGUF and frame(s) to a developer-only directory on a test phone; run the probe there with the model and one or two RGB files. No automatic adb, installs, downloads, CI or retries. Check ARM64 ELF and dynamic dependencies before copying. The probe emits a JSON array of 768 pooled features to stdout and metrics to stderr. Upstream logging may also appear; verify that the captured vector is valid JSON. Compare against a separately generated reference using identical source frames and preprocessing: `python3 parity_gate.py actual.json reference.json`. The experimental pooled cosine threshold of 0.999 is a first gate, not full token-level, magnitude or predictor parity.

## Blocking gates before integrating with the APK

1. Native build, device load, one-image and two-frame inference. Negative tests: bad file, wrong size, wrong model, missing asset. Compare embeddings against upstream golden reference; the probe now exports pooled vectors; full token-level and predictor comparisons still need implementation. No synthetic pass may replace real model inference.
2. Measure peak RSS, latency and thermal behavior on actual device; define safe graph budget. Reject work without shared memory admission; support cancellation, lifecycle cleanup and no concurrent Qwen/JEPA load until verified.
3. Independently review GGML coexistence or process isolation, JNI boundary, private model storage, integrity on import, notices, rights and existing tests.
4. Only then add optional vision to Android app. Preserve RC78/RC79 qualification, signing and all tests. Audio and cross-modal fusion are independent later research stages.

Status: source prototype only. Android build, inference, parity and physical-device tests NOT RUN. No independent review yet. No APK produced. Host-only Python tests: 10/10 passed (synthetic inputs, 2026-12-17).

## CI experiment

The owner-authorized push on the isolated public branch runs one bounded standard Linux runner job: integrity tests, pinned upstream CPU build, SHA-256 verified research model, real image and two-frame host inference, repeatability, missing-input checks, and Android ARM64 cross-build with ELF inspection. No model or binary uploaded, no release or APK. Reproducibility on host is not independent reference parity; no phone validation. CI output determines status, not this document.
