#!/usr/bin/env bash
set -euo pipefail
pkg=fr.studioniko.automation.rc78test
adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.HybridArithmeticTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-hybrid-arithmetic.txt
grep -Fq 'OK (1 test)' /tmp/niko-hybrid-arithmetic.txt
echo 'PASS: embedded Android Python exact arithmetic, invalid input rejection, no LLM.'
