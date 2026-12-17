# JEPA — physical Android qualification (not an APK)

## Verified evidence, 17 December 2026

[GitHub Actions run 49959844788](https://github.com/Nikoju1977/Nikoautomation/actions/runs/49959844788), commit ce3decbb0630d3326a30b004e870039327ac90f1: success.

- 10 Python tests passed.
- Real Q8_0 model: 118829216 bytes, SHA-256 verified.
- Linux host two-thread graph compute: 608.696 ms image, 602.507 ms repeat, 606.254 ms two-frame clip; peak RSS 149388 KiB. 768 pooled features, 576 tokens. Same-input cosine 0.9999999999999999.
- Android NDK 27.2.12479018 cross-build succeeded: AArch64 ELF PIE, /system/bin/linker64, libm.so/libdl.so/libc.so.
- Built binary SHA-256: c79eff66ac74ea0fdc39a30830b204476200b403ae015c41b601b7aa234e6def. No artifact was uploaded; do not claim the binary can be downloaded or that a local rebuild has this same digest.

## Device bench

`tools/jepa_device_qualification.sh` requires explicit developer invocation, a connected authorized ARM64 Android device, locally rebuilt host and Android probes, a trusted digest of that exact Android binary, verified GGUF and new output directory. Review script and dependencies before execution. See experiments/jepa/README.md for build commands; use an additional host CMake build without Android flags. Use no personal pictures: generated RGB test frames only. The tool checks both local and remote hashes, creates an isolated temporary directory, runs one-frame/repeat/two-frame inference, compares pooled outputs against the same host implementation, collects device model/API and before/after system memory and thermal snapshots, then cleans only its own files. It does not install an APK or start a service. It requires adb developer access, not an app UI.

Example invocation (developer workstation):
```bash
bash tools/jepa_device_qualification.sh SERIAL /path/to/arm64-probe TRUSTED_SHA256 /path/to/host-probe /path/to/model.gguf ./jepa-device-report
```

This script is new and not yet tested on a device. System memory snapshots are not process peak RSS; independent reference parity, sustained temperature, latency and resource arbitration remain mandatory.

## Integration design

Use the existing ResourceGuard / ResourcePolicy (live RAM, physical cap, battery and thermal). The verified model size rounds up to 114 MiB; existing policy adds 512 MiB estimated overhead and requires at least 768 MiB available. This is a conservative starting policy, not validated Android consumption. Limit to at most two workers, reduce to one in eco mode, and fail closed on missing resource telemetry. A common mutually exclusive resource lease must cover Qwen and JEPA, including import, cancellation and cleanup; checking LocalAi.isBusy alone is not atomic. Keep native GGML isolated until symbol/link and lifecycle reviews are complete. No shell execution from the app. No APK, no signing changes, no release, no CI triggered by this documentation and tool commit. No independent review yet.
