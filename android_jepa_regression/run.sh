#!/usr/bin/env bash
set -euo pipefail
[[ $# == 3 ]]
[[ "$(adb get-serialno)" == emulator-* ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
# The test device is an ephemeral emulator, never a physical phone.
adb shell cmd connectivity airplane-mode enable
[[ "$(adb shell settings get global airplane_mode_on | tr -d '\r')" == 1 ]]
printf '%s\n' 'Emulator airplane-mode=1; application manifest has no Internet permission' | tee "$3/network.txt"
bash android_jepa_lab/smoke.sh "$1" "$2" "$3"
grep -F 'REGRESSION_PASS tests=17' "$3/android-inference.txt"
