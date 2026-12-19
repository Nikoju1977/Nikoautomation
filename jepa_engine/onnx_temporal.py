"""Execute a qualified temporal predictor without discarding history."""
import hashlib
import hmac
from pathlib import Path

class TemporalOnnx:
    def __init__(self, path, sha256):
        import numpy as np
        import onnxruntime as ort
        path = Path(path)
        with path.open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        if not hmac.compare_digest(digest, sha256.lower()):
            raise ValueError("Checkpoint integrity failure")
        self.np = np
        self.session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
        self.inputs = {x.name: x for x in self.session.get_inputs()}
        if set(self.inputs) != {"state", "action"} or any(len(x.shape) != 3 or x.type != "tensor(float)" for x in self.inputs.values()):
            raise ValueError("Expected temporal float inputs")
        outputs = self.session.get_outputs()
        if len(outputs) != 1 or outputs[0].name != "prediction" or outputs[0].type != "tensor(float)" or len(outputs[0].shape) != 2:
            raise ValueError("Expected next latent state")
    def predict(self, state, action):
        np = self.np
        feed = {k: np.asarray(v, dtype=np.float32) for k,v in (("state",state),("action",action))}
        for name, value in feed.items():
            shape = self.inputs[name].shape
            if value.ndim != 3 or not value.size or not np.isfinite(value).all() or any(isinstance(d,int) and d != a for d,a in zip(shape,value.shape)):
                raise ValueError("Invalid history: " + name)
        if feed["state"].shape[:2] != feed["action"].shape[:2]:
            raise ValueError("Histories not aligned")
        result, = self.session.run(["prediction"], feed)
        if result.shape != (feed["state"].shape[0], feed["state"].shape[2]) or not np.isfinite(result).all():
            raise ValueError("Invalid predicted latent")
        return result
