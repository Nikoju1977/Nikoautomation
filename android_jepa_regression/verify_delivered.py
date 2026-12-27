"""Verify the exact delivered ARM64 APK against its admitted runtime and model proof."""
import hashlib
import json
from pathlib import Path
import struct
import sys
import zipfile

apk, aar, model, fixture = map(Path, sys.argv[1:5])
def sha(data):
    return hashlib.sha256(data).hexdigest()

assert sha(apk.read_bytes()) == "bbd010423aec5253f23439fdd09ffb21ad3f7cd0f2467483609e0ff1c483e198"
assert sha(aar.read_bytes()) == "07a8f71ef890afed8c6087a56220e6d558a492804276ee2dd7cb7f6262242027"
assert sha(model.read_bytes()) == "7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce"
with zipfile.ZipFile(apk) as app, zipfile.ZipFile(aar) as runtime:
    assert app.testzip() is None and runtime.testzip() is None
    names = app.namelist()
    assert len(set(names)) == len(names)
    libs = [n for n in names if n.startswith("lib/") and n.endswith(".so")]
    assert len(libs) == 2
    for name in libs:
        raw = app.read(name)
        assert name.startswith("lib/arm64-v8a/") and struct.unpack_from("<H", raw, 18)[0] == 183
        assert raw == runtime.read(name.replace("lib/", "jni/", 1))
    assert not any(n.lower().endswith((".onnx",".gguf",".pt",".tflite")) for n in names)
    assert "assets/licenses/onnxruntime-LICENSE" in names
    assert "assets/licenses/onnxruntime-ThirdPartyNotices.txt" in names
    data = app.read("assets/reference.bin")
    assert len(data) == 9584 and sha(data) == "452c76cba3a4b9fabf5af65a45e035b7b0302fe261187acdf80a006285fc1619"
    fixture.write_bytes(data)
print(json.dumps({"apk": "exact delivered ARM64 build", "native_libraries": libs,
                  "runtime_byte_identity": True, "fixture_verified": True,
                  "model_verified": True, "no_model_embedded": True}))
