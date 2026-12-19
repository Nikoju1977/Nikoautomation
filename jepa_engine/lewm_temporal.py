"""LeWM temporal predictor wrapper, preserving observation and action history.
Upstream contract: https://github.com/lucas-maes/le-wm/blob/main/jepa.py
Dimensions must be obtained from the verified checkpoint configuration.
"""
import torch
from torch import nn

class TemporalPredictor(nn.Module):
    def __init__(self, model):
        super().__init__()
        self.model = model

    def forward(self, state, action):
        action_embedding = self.model.action_encoder(action)
        return self.model.predict(state, action_embedding)[:, -1, :]

class ObservationEncoder(nn.Module):
    def __init__(self, model):
        super().__init__()
        self.model = model

    def forward(self, pixels):
        return self.model.encode({"pixels": pixels})["emb"]

def export_temporal(model, cases, destination):
    from export_qualified import export_qualified
    import numpy as np
    cases = list(cases)
    for state, action in cases:
        state, action = np.asarray(state), np.asarray(action)
        if state.ndim != 3 or action.ndim != 3 or state.shape[:2] != action.shape[:2]:
            raise ValueError("Expected aligned B,T,D and B,T,A histories")
        if min(state.shape) < 1 or min(action.shape) < 1:
            raise ValueError("Empty history")
    return export_qualified(TemporalPredictor(model), cases, destination)
