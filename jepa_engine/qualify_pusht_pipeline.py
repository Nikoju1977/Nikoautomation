"""Real CPU export and adapter parity on synthetic latent inputs.

Requires official, previously verified local weights. Never substitutes a
model, fabricates pixels, trains, executes actions, or calls a remote model.
Run with PYTHONPATH=.:jepa_engine.
"""
import json
from pathlib import Path
import time

from jepa_engine.planner import Planner
from jepa_engine.pusht_planner import (
    QUALIFIED_PREDICTOR_SHA256, PushTPlannerModel, pack_observation,
)


def qualify_pipeline(root: Path):
    import numpy as np
    import torch
    from load_lewm import load_lewm
    from lewm_temporal import TemporalPredictor, export_temporal
    from jepa_engine.onnx_temporal import TemporalOnnx

    provenance = json.loads((root / "provenance.json").read_text())
    model = load_lewm(root, provenance["sha256"])
    rng = np.random.default_rng(42)
    cases = [(rng.normal(size=(1, 3, 192)).astype("float32"),
              rng.normal(size=(1, 3, 10)).astype("float32")) for _ in range(3)]
    path = root / "predictor.onnx"
    report = export_temporal(model, cases, path)
    reference = TemporalPredictor(model).cpu().eval()
    digest = report["sha256"]
    matches_admitted = digest == QUALIFIED_PREDICTOR_SHA256
    state, history = cases[0]
    vectors = {"a": history[0, 2], "b": cases[1][1][0, 2]}
    observation = pack_observation(state[0], history[0, :2])
    if matches_admitted:
        adapter = PushTPlannerModel.open_qualified(path, vectors)
    else:
        # Candidate-only qualification; not a new admission or fallback in the app.
        adapter = PushTPlannerModel(TemporalOnnx(path, digest), vectors)

    expected = {}
    actual = {}
    timings = {}
    for name, vector in vectors.items():
        actions = history.copy()
        actions[0, 2] = vector
        with torch.inference_mode():
            expected[name] = reference(torch.from_numpy(state), torch.from_numpy(actions)).numpy()[0]
        started = time.perf_counter()
        actual[name] = np.asarray(adapter.predict(observation, name), dtype=np.float32)
        timings[name] = round((time.perf_counter() - started) * 1000, 3)
        np.testing.assert_allclose(actual[name], expected[name], atol=1e-4, rtol=1e-3)

    goal = expected["b"]
    if np.linalg.norm(expected["a"] - goal) <= 1e-3:
        raise RuntimeError("Candidate actions are not distinguishable in this case")
    choice = Planner(adapter).choose(observation, goal, tuple(vectors))
    if choice.action != "b":
        raise RuntimeError("Planner disagrees with PyTorch reference")
    report.update({
        "reference": "official LeWM PushT weights",
        "input_scope": "synthetic latent histories; no image encoding or physical environment",
        "adapter_cases": len(vectors),
        "adapter_max_absolute_error": max(float(np.max(np.abs(actual[k] - expected[k]))) for k in vectors),
        "adapter_cpu_ms": timings,
        "planner_choice": choice.action,
        "historical_digest_match": matches_admitted,
        "checkpoint": provenance,
    })
    (root / "qualification.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report, indent=2), flush=True)
    if not matches_admitted:
        raise RuntimeError("Export parity passed, but serialised digest changed; independent review required")
    return report


if __name__ == "__main__":
    qualify_pipeline(Path("verified-checkpoint"))
