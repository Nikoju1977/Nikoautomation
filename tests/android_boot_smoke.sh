#!/usr/bin/env bash
set -euo pipefail
pkg=fr.studioniko.automation.local.repair
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n "$pkg/fr.studioniko.automation.MainActivity"
ready=0
for i in $(seq 1 25); do
  adb shell uiautomator dump /sdcard/niko-v5.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/niko-v5.xml > /tmp/niko-v5.xml 2>/dev/null || true
  if grep -Fq 'PYTHON · LOCAL' /tmp/niko-v5.xml && grep -Fq 'Moteur natif chargé' /tmp/niko-v5.xml; then ready=1;break;fi
  sleep 3
done
if [ "$ready" != 1 ]; then cat /tmp/niko-v5.xml || true; adb logcat -d -t 200; exit 1;fi
# Run real inference with a verified 0.5B model in the private target directory.
adb shell am force-stop "$pkg"
adb shell -T "run-as $pkg sh -c 'mkdir -p files && cat > files/ci-qwen.gguf'" < /tmp/niko-ci-qwen.gguf
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class fr.studioniko.automation.NativeInferenceTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-inference.txt
grep -Fq 'OK (1 test)' /tmp/niko-inference.txt
adb shell "run-as $pkg rm -f files/ci-qwen.gguf"
echo 'PASS: Android startup and actual model token generation on x86_64 emulator.'
