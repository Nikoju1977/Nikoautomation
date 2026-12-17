#!/usr/bin/env bash
# Ephemeral emulator only. Never run on a physical device.
set -euo pipefail
[[ $# == 3 ]]
apk="$1"; model="$2"; frame="$3"
pkg=fr.studioniko.visionlab
serial="$(adb get-serialno)"
[[ "$serial" == emulator-* ]]
[[ "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" == x86_64 ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
adb install "$apk"
adb shell am start -W -n "$pkg/fr.studioniko.automation.JepaStudioActivity" | tee /tmp/jepa-launch.txt
grep -Fx 'Status: ok' /tmp/jepa-launch.txt
sleep 3
adb shell pidof "$pkg" | grep -Eq '[0-9]+'
adb shell run-as "$pkg" mkdir -p files
adb exec-in run-as "$pkg" sh -c 'cat > files/smoke-model.gguf' < "$model"
adb exec-in run-as "$pkg" sh -c 'cat > files/smoke-frame.rgb' < "$frame"
timeout 360 adb shell am instrument -w -r "$pkg/fr.studioniko.automation.JepaAndroidSmoke" | tee /tmp/jepa-instrument.txt
grep -F 'JEPA_ANDROID_REAL_INFERENCE_PASS' /tmp/jepa-instrument.txt
grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*
if grep -F 'JEPA_ANDROID_REAL_INFERENCE_FAIL' /tmp/jepa-instrument.txt; then exit 1; fi
 /tmp/jepa-instrument.txt
if grep -F 'JEPA_ANDROID_REAL_INFERENCE_FAIL' /tmp/jepa-instrument.txt; then exit 1; fi
