#!/usr/bin/env bash
# Studio Niko Design — physical-device developer qualification, opt-in only.
set -euo pipefail
if [[ $# != 6 ]]; then
  echo "Usage: $0 SERIAL ARM64_PROBE EXPECTED_SHA256 HOST_PROBE MODEL.gguf NEW_REPORT_DIR" >&2
  exit 2
fi
serial="$1"; binary="$2"; expected="$3"; host="$4"; model="$5"; report="$6"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
lab="$root/experiments/jepa"
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid trusted binary digest" >&2; exit 2; }
for cmd in adb sha256sum readelf python3 timeout; do command -v "$cmd" >/dev/null; done
[[ -f "$binary" && -x "$host" && -f "$model" ]]
actual="$(sha256sum "$binary" | cut -d' ' -f1)"
[[ "$actual" == "$expected" ]] || { echo "ARM64 binary digest mismatch" >&2; exit 3; }
readelf -h "$binary" | grep -Eq 'Machine:.*AArch64'
readelf -l "$binary" | grep -F '/system/bin/linker64' >/dev/null
python3 "$lab/verify_model.py" "$model"
a=(adb -s "$serial")
[[ "$("${a[@]}" get-state)" == device ]]
[[ "$("${a[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')" == arm64-v8a ]]
mkdir -- "$report"
report="$(cd "$report" && pwd)"
python3 - "$report" <<'PY'
import sys
from pathlib import Path
p = Path(sys.argv[1])
for i in range(2):
    p.joinpath(f"frame{i}.rgb").write_bytes(bytes((x//3 + (x//1152)*17 + i*97) % 256 for x in range(384*384*3)))
PY
# Compare against same-engine host results, not independent upstream parity.
timeout 180 "$host" "$model" "$report/frame0.rgb" > "$report/host-image.json" 2> "$report/host-image.log"
timeout 180 "$host" "$model" "$report/frame0.rgb" "$report/frame1.rgb" > "$report/host-clip.json" 2> "$report/host-clip.log"
remote="$("${a[@]}" shell 'mktemp -d /data/local/tmp/niko-jepa.XXXXXXXX' | tr -d '\r')"
[[ "$remote" =~ ^/data/local/tmp/niko-jepa\.[a-zA-Z0-9]{8}$ ]] || { echo "Unexpected temporary directory" >&2; exit 4; }
cleanup() { "${a[@]}" shell "rm -f '$remote/probe' '$remote/model.gguf' '$remote/frame0.rgb' '$remote/frame1.rgb'; rmdir '$remote'" >/dev/null 2>&1 || echo "Cleanup failed: $remote" >&2; }
trap cleanup EXIT
"${a[@]}" shell "chmod 700 '$remote'"
"${a[@]}" push "$binary" "$remote/probe"
"${a[@]}" push "$model" "$remote/model.gguf"
for i in 0 1; do "${a[@]}" push "$report/frame$i.rgb" "$remote/frame$i.rgb"; done
"${a[@]}" shell "chmod 700 '$remote/probe'; chmod 600 '$remote/model.gguf' '$remote/frame0.rgb' '$remote/frame1.rgb'"
check_remote() {
  local local_file="$1" remote_file="$2" h remote_hash
  h="$(sha256sum "$local_file" | cut -d' ' -f1)"
  remote_hash="$("${a[@]}" shell "sha256sum '$remote/$remote_file'" | tr -d '\r' | cut -d' ' -f1)"
  [[ "$h" == "$remote_hash" ]]
}
check_remote "$binary" probe
check_remote "$model" model.gguf
for i in 0 1; do check_remote "$report/frame$i.rgb" "frame$i.rgb"; done
"${a[@]}" shell getprop ro.product.model > "$report/device-model.txt"
"${a[@]}" shell getprop ro.build.version.sdk > "$report/device-api.txt"
"${a[@]}" shell cat /proc/meminfo > "$report/memory-before.txt"
"${a[@]}" shell dumpsys thermalservice > "$report/thermal-before.txt"
# Remote timeout stops the device-side executable even when transport is interrupted.
run_probe() {
  local label="$1" frames="$2"
  timeout 210 "${a[@]}" shell -T "cd '$remote' && timeout 180 ./probe model.gguf $frames" > "$report/$label.json" 2> "$report/$label.log"
}
run_probe android-image 'frame0.rgb'
run_probe android-repeat 'frame0.rgb'
run_probe android-clip 'frame0.rgb frame1.rgb'
"${a[@]}" shell cat /proc/meminfo > "$report/memory-after.txt"
"${a[@]}" shell dumpsys thermalservice > "$report/thermal-after.txt"
python3 "$lab/parity_gate.py" "$report/android-image.json" "$report/host-image.json" | tee "$report/image-parity.json"
python3 "$lab/parity_gate.py" "$report/android-repeat.json" "$report/android-image.json" | tee "$report/repeat-parity.json"
python3 "$lab/parity_gate.py" "$report/android-clip.json" "$report/host-clip.json" | tee "$report/clip-parity.json"
printf '%s\n' "$expected" > "$report/binary-sha256.txt"
printf '%s\n' 'Cross-platform pooled-feature smoke PASS; independent reference parity, peak RSS, sustained thermal tests and APK remain unqualified.' | tee "$report/scope.txt"
