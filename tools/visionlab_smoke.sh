#!/usr/bin/env bash
# Developer-only smoke test. Never uninstalls or clears data.
set -euo pipefail
if [[ $# != 4 ]]; then echo "Usage: $0 ADB_SERIAL SIGNED_APK TRUSTED_CERT_SHA256 NEW_REPORT_DIR" >&2; exit 2; fi
serial="$1"; apk="$(realpath "$2")"; cert="$3"; report="$4"
pkg=fr.studioniko.visionlab
activity=fr.studioniko.automation.JepaStudioActivity
bt="${ANDROID_HOME:?SDK required}/build-tools/35.0.0"
[[ "$cert" =~ ^[0-9a-f]{64}$ ]] || exit 2
[[ -f "$apk" ]]
mkdir -- "$report"
report="$(realpath "$report")"
"$bt/apksigner" verify --verbose --print-certs --min-sdk-version 29 "$apk" > "$report/signature.txt"
grep -Fx "Signer #1 certificate SHA-256 digest: $cert" "$report/signature.txt"
grep -Fx 'Number of signers: 1' "$report/signature.txt"
"$bt/aapt" dump badging "$apk" > "$report/badging.txt"
grep -F "package: name='$pkg'" "$report/badging.txt"
grep -F "launchable-activity: name='$activity'" "$report/badging.txt"
a=(adb -s "$serial")
[[ "$("${a[@]}" get-state)" == device ]]
[[ "$("${a[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')" == arm64-v8a ]]
api="$("${a[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
[[ "$api" =~ ^[0-9]+$ && "$api" -ge 29 ]]
existing="$("${a[@]}" shell pm path "$pkg" | tr -d '\r')"
if [[ -n "$existing" ]]; then
  [[ "$existing" == package:* && "$existing" != *$'\n'* ]] || { echo 'Unexpected existing APK layout; refusing upgrade' >&2; exit 3; }
  "${a[@]}" pull "${existing#package:}" "$report/previous.apk" >/dev/null
  "$bt/apksigner" verify --verbose --print-certs "$report/previous.apk" > "$report/previous-signature.txt"
  grep -Fx "Signer #1 certificate SHA-256 digest: $cert" "$report/previous-signature.txt" || { echo 'Certificate mismatch; no install performed' >&2; exit 3; }
  grep -Fx 'Number of signers: 1' "$report/previous-signature.txt"
fi
# Explicit invocation authorizes installing only this isolated package. No -d, uninstall or clear.
"${a[@]}" install -r "$apk" | tee "$report/install.txt"
grep -Fx 'Success' "$report/install.txt"
"${a[@]}" shell am start -W -n "$pkg/$activity" | tee "$report/launch.txt"
grep -Fx 'Status: ok' "$report/launch.txt"
# Check the app is still alive after a brief observation period.
sleep 8
pid="$("${a[@]}" shell pidof "$pkg" | tr -d '\r')"
[[ "$pid" =~ ^[0-9]+$ ]]
"${a[@]}" shell dumpsys activity activities > "$report/activities.txt"
grep -F "$pkg/$activity" "$report/activities.txt" >/dev/null
printf '%s\n' 'PASS: signed isolated APK installation and launch smoke; actual model import, image/video inference, offline operation and sustained stability still require manual device tests.' | tee "$report/scope.txt"
