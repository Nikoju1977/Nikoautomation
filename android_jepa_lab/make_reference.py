"""Produce a reference from the SHA-256-verified CPU ONNX runtime, not a mock."""
import hashlib
import json
from pathlib import Path
import struct
import sys
import numpy as np
import onnxruntime as ort

model, target = map(Path, sys.argv[1:3])
with model.open("rb") as f:
    digest = hashlib.file_digest(f, "sha256").hexdigest()
if digest != "7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce":
    raise ValueError("Unqualified model")
session = ort.InferenceSession(str(model), providers=["CPUExecutionProvider"])
rng = np.random.default_rng(42)
with target.open("wb") as stream:
    stream.write(struct.pack(">4sI", b"JEPA", 3))
    for _ in range(3):
        state = rng.normal(size=(1,3,192)).astype(np.float32)
        action = rng.normal(size=(1,3,10)).astype(np.float32)
        result, = session.run(["prediction"], {"state":state, "action":action})
        if result.shape != (1,192) or not np.isfinite(result).all():
            raise ValueError("Invalid reference")
        for value in (state,action,result):
            stream.write(value.astype(">f4").tobytes())
print(json.dumps({"reference_runtime": ort.__version__, "cases": 3, "model_sha256": digest,
                  "fixture_sha256": hashlib.sha256(target.read_bytes()).hexdigest()}))
