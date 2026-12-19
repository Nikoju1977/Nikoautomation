"""Reconstruct LeWM using the upstream MIT-licensed architecture.
Reference: https://github.com/lucas-maes/le-wm
Requires reviewed upstream jepa.py and module.py on the Python import path.
"""
import json
from pathlib import Path
import hashlib
import hmac

def load_lewm(directory, expected_sha256):
    import torch
    import stable_pretraining as spt
    from jepa import JEPA
    from module import ARPredictor, Embedder, MLP

    root = Path(directory)
    weights = root / "weights.pt"
    with weights.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    if not hmac.compare_digest(digest, expected_sha256.lower()):
        raise ValueError("Checkpoint checksum mismatch")
    cfg = json.loads((root / "config.json").read_text())
    encoder = spt.backbone.utils.vit_hf(
        cfg["encoder"]["size"],
        patch_size=cfg["encoder"]["patch_size"],
        image_size=cfg["encoder"]["image_size"],
        pretrained=False, use_mask_token=False)
    def mlp(key):
        return MLP(input_dim=cfg[key]["input_dim"],
                   output_dim=cfg[key]["output_dim"],
                   hidden_dim=cfg[key]["hidden_dim"],
                   norm_fn=torch.nn.BatchNorm1d)
    model = JEPA(encoder=encoder, predictor=ARPredictor(**cfg["predictor"]),
                 action_encoder=Embedder(**cfg["action_encoder"]),
                 projector=mlp("projector"), pred_proj=mlp("pred_proj"))
    state = torch.load(weights, map_location="cpu", weights_only=True)
    model.load_state_dict(state, strict=True)
    return model.cpu().eval()
