#!/usr/bin/env bash
set -euo pipefail
apk="$1"; model="$2"; proof="$3"
pkg=fr.studioniko.jepaqualification
[[ "$(adb get-serialno)" == emulator-* ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" == x86_64 ]]
adb install "$apk"
adb shell am start -W -n "$pkg/.MainActivity" | tee "$proof/launch.txt"
grep -F 'Status: ok' "$proof/launch.txt"
adb shell run-as "$pkg" mkdir -p files
adb exec-in run-as "$pkg" sh -c 'cat > files/smoke-source.onnx' < "$model"
timeout 240 adb shell am instrument -w -r "$pkg/.AndroidSmoke" | tr -d '\r' | tee "$proof/android-inference.txt"
grep -F 'LEWM_ANDROID_REAL_INFERENCE_PASS cases=3' "$proof/android-inference.txt"
grep -Fx 'INSTRUMENTATION_CODE: -1' "$proof/android-inference.txt"
! grep -F 'LEWM_ANDROID_REAL_INFERENCE_FAIL' "$proof/android-inference.txt"
