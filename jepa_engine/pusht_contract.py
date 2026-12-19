"""Architecture contract observed in GitHub Actions run 50436304509.
This is not a model or evidence of successful inference.
"""
STATE_SHAPE = (1, 3, 192)
ACTION_SHAPE = (1, 3, 10)
IMAGE_SIZE = 224

def validate_config(cfg):
    expected = {"encoder": {"size":"tiny","image_size":224,"patch_size":14},
                "predictor":{"num_frames":3,"input_dim":192,"output_dim":192,"depth":6,"heads":16},
                "action_encoder":{"input_dim":10,"emb_dim":192}}
    if cfg.get("_target_") != "stable_worldmodel.wm.lewm.LeWM":
        raise ValueError("Unexpected checkpoint architecture")
    for section, fields in expected.items():
        for key, value in fields.items():
            if cfg[section][key] != value:
                raise ValueError(f"Unexpected {section}.{key}")
    return True
