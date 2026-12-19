"""Export a reviewed real predictor wrapper; publish only after parity passes.
The upstream-specific wrapper and representative cases must be supplied.
"""
import hashlib
import os
from pathlib import Path
import tempfile
from qualify_export import qualify

def export_qualified(reference, cases, destination):
    import torch
    import numpy as np
    cases = list(cases)
    if len(cases) < 3:
        raise ValueError("Three representative cases required")
    destination = Path(destination)
    destination.parent.mkdir(parents=True, exist_ok=True)
    reference = reference.cpu().eval()
    state, action = (torch.from_numpy(np.asarray(x, dtype=np.float32)) for x in cases[0])
    with tempfile.TemporaryDirectory(dir=destination.parent) as tmp:
        candidate = Path(tmp) / "predictor.onnx"
        with torch.inference_mode():
            torch.onnx.export(reference, (state, action), str(candidate),
                              input_names=["state", "action"],
                              output_names=["prediction"], opset_version=17,
                              dynamo=False)
        import onnx
        model = onnx.load(str(candidate), load_external_data=False)
        onnx.checker.check_model(model)
        if any(t.data_location == onnx.TensorProto.EXTERNAL for t in model.graph.initializer):
            raise ValueError("External tensor data unsupported")
        report = qualify(reference, candidate, cases)
        with candidate.open("rb") as stream:
            report["sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
        report["bytes"] = candidate.stat().st_size
        os.replace(candidate, destination)
    return report
