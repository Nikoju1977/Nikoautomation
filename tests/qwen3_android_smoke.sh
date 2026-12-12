#!/usr/bin/env bash
set -euo pipefail
pkg=fr.studioniko.automation.rc78test
fixture="$RUNNER_TEMP/qwen3-test.gguf"
test -s "$fixture"
adb shell am force-stop "$pkg"
adb push "$fixture" /data/local/tmp/niko-qwen3-test.gguf
adb shell chmod 644 /data/local/tmp/niko-qwen3-test.gguf
trap 'adb shell rm -f /data/local/tmp/niko-qwen3-test.gguf >/dev/null 2>&1 || true; adb shell run-as "$pkg" rm -f files/models/qwen3-0.6b-q8.gguf >/dev/null 2>&1 || true' EXIT
adb shell run-as "$pkg" mkdir -p files/models
adb shell run-as "$pkg" cp /data/local/tmp/niko-qwen3-test.gguf files/models/qwen3-0.6b-q8.gguf
adb shell rm /data/local/tmp/niko-qwen3-test.gguf
adb shell am instrument -w -r -e class fr.studioniko.automation.Qwen3OptionalInferenceTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-qwen3-inference.txt
grep -Fq 'OK (1 test)' /tmp/niko-qwen3-inference.txt
echo 'PASS: actual optional Qwen3 on Android x86_64; ARM64 physical execution not tested.'
