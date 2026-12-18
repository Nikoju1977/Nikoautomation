#!/usr/bin/env bash
# Build-only experiment: no signing, installation, upload or publication.
set -euo pipefail
if [[ $# != 3 && $# != 4 ]]; then echo "Usage: $0 PINNED_JEPA_SOURCE NATIVE_LIB NEW_OUTPUT_DIR [emulator]" >&2; exit 2; fi
upstream="$(realpath "$1")"
lib="$(realpath "$2")"
mkdir -- "$3"
out="$(realpath "$3")"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
sdk="${ANDROID_HOME:?Android SDK required}"
bt="$sdk/build-tools/35.0.0"
jar="$sdk/platforms/android-35/android.jar"
test "$(git -C "$upstream" rev-parse HEAD)" = b44866e0f384b8816156427c8c20aae705574bad
test "$(git -C "$upstream/ggml" rev-parse HEAD)" = 36da57138425487184aa1da2eee2cde155909c6f
abi=arm64-v8a
manifest="$root/experiments/jepa/AndroidManifest.xml"
if [[ "${4:-}" == emulator ]]; then
  abi=x86_64
  manifest="$root/experiments/jepa/AndroidManifest.emulator.xml"
  readelf -h "$lib" | grep -Eq 'Machine:.*X86-64'
elif [[ $# == 3 ]]; then
  readelf -h "$lib" | grep -Eq 'Machine:.*AArch64'
else
  exit 2
fi
src="$root/app/src/main/java/fr/studioniko/automation"
mkdir "$out/classes" "$out/dex"
javac --release 17 -cp "$jar" -d "$out/classes" \
  "$src/AiResourceLease.java" "$src/ResourcePolicy.java" "$src/ResourceGuard.java" \
  "$src/JepaModelStore.java" "$src/jepalab/JepaLab.java" "$src/JepaEngine.java" \
  "$src/VisualMemory.java" "$src/CinemaAnalysis.java" "$src/JepaStudioActivity.java" "$src/CraftTimeline.java" "$src/CraftRenderer.java" "$src/CraftStudioActivity.java"
if [[ "$abi" == x86_64 ]]; then
  javac --release 17 -cp "$jar:$out/classes" -d "$out/classes" "$root/experiments/jepa/JepaAndroidSmoke.java"
fi
mapfile -d '' classes < <(find "$out/classes" -name '*.class' -print0)
"$bt/d8" --min-api 29 --lib "$jar" --output "$out/dex" "${classes[@]}"
"$bt/aapt2" link -I "$jar" --manifest "$manifest" -o "$out/base.apk"
python3 - "$out" "$root" "$upstream" "$lib" "$abi" <<'PY'
import sys, zipfile
from pathlib import Path
out, root, upstream, lib = map(Path, sys.argv[1:5])
abi = sys.argv[5]
notices = {
    "studio-niko-design.txt": root / "app/src/main/assets/licenses/studio-niko-design.txt",
    "ogam-MIT.txt": root / "third_party/ogam/LICENSE",
    "jepa.cpp-MIT.txt": upstream / "LICENSE",
    "ggml-MIT.txt": upstream / "ggml/LICENSE",
}
# preprocess.cpp compiles stb_image.h; preserve its exact upstream MIT alternative.
header = (upstream / "third_party/stb_image.h").read_text(encoding="utf-8")
start = header.rindex("ALTERNATIVE A - MIT License")
end = header.index("ALTERNATIVE B - Public Domain", start)
stb_mit = header[start:end].strip().rstrip("-").strip() + "\n"
assert "Copyright (c) 2017 Sean Barrett" in stb_mit
assert "THE SOFTWARE IS PROVIDED" in stb_mit
(out / "stb-image-MIT.txt").write_text(stb_mit, encoding="utf-8")
notices["stb-image-MIT.txt"] = out / "stb-image-MIT.txt"
# Preserve the separate Mozilla attribution in the compiled GGML llamafile kernel.
lines = (upstream / "ggml/src/ggml-cpu/llamafile/sgemm.cpp").read_text(encoding="utf-8").splitlines()
assert lines[0] == "// Copyright 2024 Mozilla Foundation"
end = lines.index("// SOFTWARE.")
notice = "\n".join(line.removeprefix("//").lstrip() for line in lines[:end+1]) + "\n"
assert "THE SOFTWARE IS PROVIDED" in notice and "Permission is hereby granted" in notice
(out / "llamafile-Mozilla-MIT.txt").write_text(notice, encoding="utf-8")
notices["llamafile-Mozilla-MIT.txt"] = out / "llamafile-Mozilla-MIT.txt"
with zipfile.ZipFile(out / "base.apk", "a", compression=zipfile.ZIP_DEFLATED) as z:
    for dex in sorted((out / "dex").glob("classes*.dex")):
        z.write(dex, dex.name)
    z.write(lib, f"lib/{abi}/libniko_jepa_lab.so")
    for name, path in notices.items():
        z.write(path, "assets/licenses/" + name)
PY
"$bt/zipalign" -f 4 "$out/base.apk" "$out/NIKO-Vision-LAB-unsigned.apk"
apk="$out/NIKO-Vision-LAB-unsigned.apk"
"$bt/zipalign" -c 4 "$apk"
"$bt/aapt" dump badging "$apk" > "$out/badging.txt"
cat "$out/badging.txt"
grep -F "package: name='fr.studioniko.visionlab'" "$out/badging.txt"
grep -F "launchable-activity: name='fr.studioniko.automation.JepaStudioActivity'" "$out/badging.txt"
if grep -F 'uses-permission:' "$out/badging.txt"; then exit 1; fi
python3 - "$apk" "$lib" "$out" "$abi" <<'PY'
import sys, zipfile, hashlib
from pathlib import Path
abi = sys.argv[4]
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.testzip() is None
    names = z.namelist()
    assert len(names) == len(set(names))
    assert "classes.dex" in names
    assert {n for n in names if n.startswith("lib/") and n.endswith(".so")} == {f"lib/{abi}/libniko_jepa_lab.so"}
    assert z.read(f"lib/{abi}/libniko_jepa_lab.so") == Path(sys.argv[2]).read_bytes()
    assert {n for n in names if n.startswith("assets/licenses/")} == {
        "assets/licenses/" + n for n in (
            "studio-niko-design.txt", "ogam-MIT.txt", "jepa.cpp-MIT.txt",
            "ggml-MIT.txt", "stb-image-MIT.txt", "llamafile-Mozilla-MIT.txt")
    }
    assert z.read("assets/licenses/stb-image-MIT.txt") == (Path(sys.argv[3]) / "stb-image-MIT.txt").read_bytes()
    assert z.read("assets/licenses/llamafile-Mozilla-MIT.txt") == (Path(sys.argv[3]) / "llamafile-Mozilla-MIT.txt").read_bytes()
    assert not any(n.lower().endswith((".gguf", ".onnx", ".tflite")) for n in names)
    print("PASS: standalone archive, native library byte identity, six known notices, no model weights")
PY
if "$bt/apksigner" verify "$apk"; then echo "Unexpected signed APK" >&2; exit 1; fi
sha256sum "$apk"
ls -lh "$apk"
echo "UNSIGNED BUILD ONLY — NOT INSTALLABLE, NOT DISTRIBUTED"

