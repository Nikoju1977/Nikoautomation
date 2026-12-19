"""Load the verified PushT architecture with strict checkpoint matching."""
import json
from pathlib import Path
import hashlib
import hmac
from pusht_contract import validate_config

def load_lewm(directory, expected_sha256):
    import torch
    from stable_pretraining.backbone.utils import vit_hf
    from stable_worldmodel.wm.lewm import LeWM
    from stable_worldmodel.wm.lewm.module import Predictor, Embedder, MLP

    root = Path(directory)
    weights = root / "weights.pt"
    with weights.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    if not hmac.compare_digest(digest, expected_sha256.lower()):
        raise ValueError("Checkpoint checksum mismatch")
    cfg = json.loads((root / "config.json").read_text())
    validate_config(cfg)
    def args(key):
        return {k:v for k,v in cfg[key].items() if k != "_target_"}
    def mlp(key):
        options = args(key)
        options["norm_fn"] = torch.nn.BatchNorm1d
        return MLP(**options)
    model = LeWM(encoder=vit_hf(**args("encoder")),
                 predictor=Predictor(**args("predictor")),
                 action_encoder=Embedder(**args("action_encoder")),
                 projector=mlp("projector"), pred_proj=mlp("pred_proj"))
    state = torch.load(weights, map_location="cpu", weights_only=True)
    model.load_state_dict(state, strict=True)
    return model.cpu().eval()
