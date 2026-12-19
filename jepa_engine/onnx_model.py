"""Adapter for exported action-conditioned latent predictors.
Requires an independently qualified ONNX model with the documented ABI.
Not a pretrained JEPA model or a model converter.
"""
from pathlib import Path
import hashlib
import hmac
import math

class OnnxWorldModel:
    def __init__(self, path, sha256, action_vectors):
        import numpy as np
        import onnxruntime as ort
        path = Path(path)
        with path.open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        if not hmac.compare_digest(digest, sha256.lower()):
            raise ValueError("Model checksum mismatch")
        self.np = np
        self.actions = {k: tuple(v) for k, v in action_vectors.items()}
        if not self.actions or any(not v or not all(map(math.isfinite, v)) for v in self.actions.values()):
            raise ValueError("Invalid action vectors")
        self.session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
        inputs = {x.name: x for x in self.session.get_inputs()}
        if set(inputs) != {"state", "action"} or any(x.type != "tensor(float)" or len(x.shape) != 2 for x in inputs.values()):
            raise ValueError("Unsupported predictor ABI")
        outputs = self.session.get_outputs()
        if len(outputs) != 1 or outputs[0].name != "prediction" or outputs[0].type != "tensor(float)":
            raise ValueError("Unsupported output ABI")

    def predict(self, state, action):
        np = self.np
        result, = self.session.run(["prediction"], {
            "state": np.asarray([state], dtype=np.float32),
            "action": np.asarray([self.actions[action]], dtype=np.float32),
        })
        if result.ndim != 2 or result.shape[0] != 1 or result.shape[1] == 0 or not np.isfinite(result).all():
            raise ValueError("Invalid prediction")
        return tuple(float(x) for x in result[0])
