#!/usr/bin/env bash
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n fr.studioniko.automation/.MainActivity
for i in $(seq 1 20); do
  adb shell uiautomator dump /sdcard/niko-window.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/niko-window.xml > /tmp/niko-window.xml 2>/dev/null || true
  if grep -Fq 'PYTHON · LOCAL' /tmp/niko-window.xml && grep -Fq 'Python local prêt.' /tmp/niko-window.xml; then
    echo 'PASS: Android WebView et initialisation du moteur Python.'
    exit 0
  fi
  sleep 3
done
cat /tmp/niko-window.xml || true
adb logcat -d -t 300 | tail -n 150
echo 'FAIL: Python ou interface non initialisés.'
exit 1
