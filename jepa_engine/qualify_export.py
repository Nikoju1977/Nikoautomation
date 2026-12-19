"""Qualify an exported predictor against its real PyTorch reference.
Caller supplies reviewed model wrapper and representative input cases.
This is a qualification utility, not a pretrained model.
"""
def qualify(reference, onnx_path, cases, *, atol=1e-4, rtol=1e-3):
    import numpy as np
    import torch
    import onnxruntime as ort
    if not (0 <= atol <= 1e-3 and 0 <= rtol <= 1e-2):
        raise ValueError("Tolerance outside qualification limits")
    session = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    if [x.name for x in session.get_inputs()] != ["state", "action"]:
        raise ValueError("Unexpected input ABI")
    if [x.name for x in session.get_outputs()] != ["prediction"]:
        raise ValueError("Unexpected output ABI")
    reference.eval()
    results = []
    distinct = set()
    for state, action in cases:
        state = np.asarray(state, dtype=np.float32)
        action = np.asarray(action, dtype=np.float32)
        if not state.size or not action.size or not np.isfinite(state).all() or not np.isfinite(action).all():
            raise ValueError("Invalid input")
        distinct.add((state.shape, state.tobytes(), action.shape, action.tobytes()))
        with torch.inference_mode():
            expected = reference(torch.from_numpy(state), torch.from_numpy(action)).detach().cpu().numpy()
        actual, = session.run(["prediction"], {"state": state, "action": action})
        if expected.shape != actual.shape or not actual.size or not np.isfinite(expected).all() or not np.isfinite(actual).all():
            raise ValueError("Invalid prediction")
        np.testing.assert_allclose(actual, expected, atol=atol, rtol=rtol)
        results.append(float(np.max(np.abs(actual - expected))))
    if len(distinct) < 3:
        raise ValueError("At least three distinct input cases required")
    return {"cases": len(results), "max_absolute_error": max(results), "atol": atol, "rtol": rtol}
