#!/usr/bin/env bash
set -euo pipefail
pkg=fr.studioniko.automation.rc78test
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n "$pkg/fr.studioniko.automation.MainActivity"
ready=0
for i in $(seq 1 60); do
  adb shell uiautomator dump /sdcard/niko-v5.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/niko-v5.xml > /tmp/niko-v5.xml 2>/dev/null || true
  if grep -Fq 'PYTHON · LOCAL' /tmp/niko-v5.xml && grep -Fq 'Moteur natif prêt' /tmp/niko-v5.xml; then ready=1;break;fi
  sleep 3
done
if [ "$ready" != 1 ]; then
  echo 'FAIL: expected startup UI never became ready'
  cat /tmp/niko-v5.xml || true
  adb shell pidof "$pkg" || true
  adb shell dumpsys activity exit-info "$pkg" || true
  adb logcat -b crash -d -v threadtime || true
  adb logcat -d -v threadtime -s AndroidRuntime:E Niko:V NikoNative:V libc:E ActivityManager:I ActivityTaskManager:I || true
  exit 1
fi
# No adb model injection: test the bundled model prepared at first launch.
adb shell am force-stop "$pkg"
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class fr.studioniko.automation.NativeInferenceTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-inference.txt
grep -Fq 'OK (1 test)' /tmp/niko-inference.txt
echo 'PASS: Android startup and actual model token generation on x86_64 emulator.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.FileAndMediaTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-file-media.txt
grep -Fq 'OK (4 tests)' /tmp/niko-file-media.txt
echo 'PASS: Android private inbox, actual Python bridge, PDF, AAC/M4A, H.264/MP4.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.FunctionalRunnerTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-functional.txt
grep -Fq 'OK (1 test)' /tmp/niko-functional.txt
echo 'PASS: actual Android WebView functional tests for built-in projects.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.CraftFormatsTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-craft.txt
grep -Fq 'OK (1 test)' /tmp/niko-craft.txt
echo 'PASS: actual Craft Rust JNI signature inspection on Android.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.CraftAudioTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-craft-audio.txt
grep -Fq 'OK (1 test)' /tmp/niko-craft-audio.txt
echo 'PASS: actual Craft audio PCM conversion and resampling on Android.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.StreamAudioTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-stream-audio.txt
grep -Fq 'OK (2 tests)' /tmp/niko-stream-audio.txt
echo 'PASS: Android streaming audio decode, FLAC PCM16 round trip and compressed fixtures.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.CraftImageTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-craft-image.txt
grep -Fq 'OK (4 tests)' /tmp/niko-craft-image.txt
echo 'PASS: actual Android photo conversion, transparency, resize and Craft JPEG EXIF.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.VideoProTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-video-pro.txt
grep -Fq 'OK (2 tests)' /tmp/niko-video-pro.txt
echo 'PASS: H.264/AAC and H.265 MP4 remux, actual frame and audio extraction.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.VideoTranscodeTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-video-transcode.txt
grep -Fq 'OK (10 tests)' /tmp/niko-video-transcode.txt
echo 'PASS: adaptive resize, HEVC to AVC, grayscale rendering, scene trim and ordered clip assembly on Android.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.CraftMeshTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-craft-mesh.txt
grep -Fq 'OK (1 test)' /tmp/niko-craft-mesh.txt
echo 'PASS: actual Craft Rust JNI OBJ/STL/PLY/GLB geometry conversion.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.MeshOptimizerTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-meshopt.txt
grep -Fq 'OK (2 tests)' /tmp/niko-meshopt.txt
echo 'PASS: actual C++ mesh simplification through Rust JNI, validated geometry and report.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.MeshViewerTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-filament.txt
grep -Fq 'OK (1 test)' /tmp/niko-filament.txt
echo 'PASS: actual Filament Android viewer loads validated GLB and renders scene entities.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.NeuralEngineTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-neural.txt
grep -Fq 'OK (2 tests)' /tmp/niko-neural.txt
echo 'PASS: real ONNX Runtime FP32 and UINT8 execution, resource admission and provider reporting.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.DepthEngineTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-depth.txt
grep -Fq 'OK (2 tests)' /tmp/niko-depth.txt
echo 'PASS: actual Depth Anything inference on a generated scene, validated grayscale PNG and guards.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.ReliefEngineTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-relief.txt
grep -Fq 'OK (3 tests)' /tmp/niko-relief.txt
echo 'PASS: actual photo-to-depth-to-GLB, binary PLY, STL and OBJ, discontinuity cuts and native LOD.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.MaterialEngineTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-material.txt
grep -Fq 'OK (2 tests)' /tmp/niko-material.txt
echo 'PASS: actual photo relief GLB with embedded texture, UV, normals, PBR and Filament scene loading.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.DataArchiveTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-data-archive.txt
grep -Fq 'OK (2 tests)' /tmp/niko-data-archive.txt
echo 'PASS: actual Android Python data, archive creation/analysis and format registry.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.ProfessionalStudioTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-studio-pro.txt
grep -Fq 'OK (1 test)' /tmp/niko-studio-pro.txt
echo 'PASS: actual Android Python execution and export of twelve professional studio reports.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.MCPProTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-mcp-pro.txt
grep -Fq 'OK (1 test)' /tmp/niko-mcp-pro.txt
echo 'PASS: actual Android MCP negotiation, paginated catalog, structured studio call and resource controls.'

adb shell am force-stop "$pkg"
adb shell am instrument -w -r -e class fr.studioniko.automation.RecoveryTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-recovery.txt
grep -Fq 'OK (1 test)' /tmp/niko-recovery.txt
echo 'PASS: actual Android snapshot recovery into isolated workspace, switch and rollback.'

adb shell am force-stop "$pkg"
if ! adb shell am instrument -w -r -e class fr.studioniko.automation.VoiceEngineTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-voice.txt; then
  adb logcat -d -v threadtime -s NikoVoice:I || true
  exit 1
fi
adb logcat -d -v threadtime -s NikoVoice:I || true
grep -Fq 'OK (3 tests)' /tmp/niko-voice.txt
echo 'PASS: actual short and long French Whisper inference, native timestamp offsets, SRT/VTT export, cancellation and corrupt-model rejection.'

# Observe versions from the actual embedded runtime, never the CI host Python.
adb shell am force-stop "$pkg"
adb logcat -c
adb shell am instrument -w -r -e class fr.studioniko.automation.RuntimeVersionEvidenceTest "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/niko-runtime-version-test.txt
grep -Fq 'OK (1 test)' /tmp/niko-runtime-version-test.txt
adb logcat -d -v raw -s NikoRuntimeProof:I > /tmp/niko-runtime-version-log.txt
python3 - <<'PY'
import json
from pathlib import Path
lines=Path('/tmp/niko-runtime-version-log.txt').read_text().splitlines()
reports=[json.loads(line.split('RC78_RUNTIME_VERSIONS ',1)[1]) for line in lines if line.startswith('RC78_RUNTIME_VERSIONS ')]
assert len(reports)==1, 'Expected one actual Android runtime report'
report=reports[0]
assert report['abi']=='x86_64', report
assert report['distribution_authorized'] is False
assert report['openssl'].startswith('OpenSSL ')
assert report['python'].startswith('3.11.')
Path('/tmp/niko-embedded-runtime-versions.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report,sort_keys=True))
PY
