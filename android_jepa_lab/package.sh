#!/usr/bin/env bash
# Independent test package; no production signing, no model weights.
set -euo pipefail
[[ $# == 5 ]]
aar="$(realpath "$1")"; fixture="$(realpath "$2")"; notices="$(realpath "$3")"
mkdir -p "$4"; out="$(realpath "$4")"; abi="$5"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdk="${ANDROID_HOME:?SDK required}"
bt="$sdk/build-tools/35.0.0"; jar="$sdk/platforms/android-35/android.jar"
mkdir "$out/classes" "$out/dex" "$out/native"
python - "$aar" "$out" "$abi" <<'PY'
import sys, zipfile
from pathlib import Path
aar, out = map(Path, sys.argv[1:3])
abi = sys.argv[3]
if abi not in ("arm64-v8a", "x86_64"):
    raise ValueError("ABI denied")
with zipfile.ZipFile(aar) as z:
    assert z.testzip() is None
    (out/"ort.jar").write_bytes(z.read("classes.jar"))
    libs = [n for n in z.namelist() if n.startswith(f"jni/{abi}/") and n.endswith(".so")]
    names = {Path(n).name for n in libs}
    assert {"libonnxruntime.so","libonnxruntime4j_jni.so"} <= names, names
    for n in libs:
        (out/"native"/Path(n).name).write_bytes(z.read(n))
PY
for so in "$out/native/"*.so; do
  if [[ "$abi" == arm64-v8a ]]; then readelf -h "$so" | grep -Eq 'Machine:.*AArch64'
  else readelf -h "$so" | grep -Eq 'Machine:.*X86-64'; fi
done
manifest="$root/AndroidManifest.xml"
mapfile -t sources < <(find "$root/src" -name '*.java' ! -name AndroidSmoke.java)
if [[ "$abi" == x86_64 ]]; then
  sources+=("$root/src/fr/studioniko/jepaqualification/AndroidSmoke.java")
  sed -e 's/android:debuggable="false"/android:debuggable="true"/' \
      -e 's@</manifest>@<instrumentation android:name="fr.studioniko.jepaqualification.AndroidSmoke" android:targetPackage="fr.studioniko.jepaqualification"/></manifest>@' "$manifest" > "$out/manifest.xml"
  manifest="$out/manifest.xml"
fi
javac --release 8 -cp "$jar:$out/ort.jar" -d "$out/classes" "${sources[@]}"
mapfile -t classes < <(find "$out/classes" -name '*.class')
"$bt/d8" --min-api 29 --lib "$jar" --output "$out/dex" "$out/ort.jar" "${classes[@]}"
"$bt/aapt2" link -I "$jar" --manifest "$manifest" -o "$out/base.apk"
python - "$out" "$fixture" "$notices" "$abi" <<'PY'
import sys, zipfile
from pathlib import Path
out, fixture, notices = map(Path, sys.argv[1:4])
abi = sys.argv[4]
assert fixture.stat().st_size == 9584
with zipfile.ZipFile(out/"base.apk", "a", compression=zipfile.ZIP_DEFLATED) as z:
    for p in (out/"dex").glob("classes*.dex"):
        z.write(p, p.name)
    for p in (out/"native").glob("*.so"):
        z.write(p, f"lib/{abi}/{p.name}")
    z.write(fixture, "assets/reference.bin")
    for p in ["LICENSE", "ThirdPartyNotices.txt"]:
        z.write(notices/p, "assets/licenses/onnxruntime-"+p)
with zipfile.ZipFile(out/"base.apk") as z:
    assert z.testzip() is None
    assert len(set(z.namelist())) == len(z.namelist())
    assert not any(n.lower().endswith((".onnx",".gguf",".pt",".tflite")) for n in z.namelist())
    assert {n.split("/")[1] for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")} == {abi}
PY
"$bt/zipalign" -f 4 "$out/base.apk" "$out/unsigned.apk"
"$bt/aapt" dump badging "$out/unsigned.apk" | tee "$out/badging.txt"
"$bt/aapt" dump permissions "$out/unsigned.apk" | tee "$out/permissions.txt"
if grep -F 'uses-permission' "$out/permissions.txt"; then exit 1; fi
if "$bt/apksigner" verify "$out/unsigned.apk"; then exit 1; fi
