"""Connect the qualified PushT temporal predictor to the existing Planner.

The observation packs three *observed* latent vectors and the two aligned
previously executed action vectors. A candidate supplies the third action.
No image encoder, robot controller, or inferred history is provided here.
"""
from math import isfinite
from numbers import Real
from typing import Mapping, Protocol, Sequence

from jepa_engine.pusht_contract import ACTION_SHAPE, STATE_SHAPE

QUALIFIED_PREDICTOR_SHA256 = "7b7899b4179f819a254614eaa5bf8a1cbfd2dd08a2f28b7316768fc2725f00ce"
FRAMES, LATENT_DIM = STATE_SHAPE[1:]
ACTION_DIM = ACTION_SHAPE[2]
STATE_VALUES = FRAMES * LATENT_DIM
HISTORY_VALUES = (FRAMES - 1) * ACTION_DIM
OBSERVATION_VALUES = STATE_VALUES + HISTORY_VALUES


class TemporalPredictor(Protocol):
    def predict(self, state, action): ...


def _vector(values, size: int, name: str) -> tuple[float, ...]:
    values = tuple(values)
    if len(values) != size:
        raise ValueError(f"{name}: expected {size} values")
    if any(isinstance(v, bool) or not isinstance(v, Real) or not isfinite(v) for v in values):
        raise ValueError(f"{name}: non-finite or non-numeric values")
    return tuple(float(v) for v in values)


def _history(rows, count: int, width: int, name: str) -> tuple[tuple[float, ...], ...]:
    rows = tuple(rows)
    if len(rows) != count:
        raise ValueError(f"{name}: expected {count} vectors")
    return tuple(_vector(row, width, name) for row in rows)


def pack_observation(latents: Sequence[Sequence[float]],
                     executed_actions: Sequence[Sequence[float]]) -> tuple[float, ...]:
    """Pack real history for Planner/Engine; never pad or repeat missing frames."""
    states = _history(latents, FRAMES, LATENT_DIM, "state history")
    actions = _history(executed_actions, FRAMES - 1, ACTION_DIM, "executed history")
    return tuple(value for row in states + actions for value in row)


class PushTPlannerModel:
    """WorldModel adapter; executes only the supplied temporal predictor."""

    def __init__(self, predictor: TemporalPredictor,
                 action_vectors: Mapping[str, Sequence[float]]):
        if not action_vectors:
            raise ValueError("No explicitly configured candidate actions")
        self._actions = {}
        for name, vector in action_vectors.items():
            if not isinstance(name, str) or not name.strip():
                raise ValueError("Invalid candidate action name")
            self._actions[name] = _vector(vector, ACTION_DIM, "candidate action")
        self._predictor = predictor

    @classmethod
    def open_qualified(cls, model_path, action_vectors):
        """Open only the SHA-256 matching the previously qualified export."""
        from jepa_engine.onnx_temporal import TemporalOnnx
        return cls(TemporalOnnx(model_path, QUALIFIED_PREDICTOR_SHA256), action_vectors)

    def predict(self, state: tuple[float, ...], action: str) -> tuple[float, ...]:
        packed = _vector(state, OBSERVATION_VALUES, "packed observation")
        if action not in self._actions:
            raise ValueError("Unconfigured candidate action")
        states = tuple(packed[i:i + LATENT_DIM] for i in range(0, STATE_VALUES, LATENT_DIM))
        past = tuple(packed[i:i + ACTION_DIM]
                     for i in range(STATE_VALUES, OBSERVATION_VALUES, ACTION_DIM))
        prediction = tuple(self._predictor.predict((states,), (past + (self._actions[action],),)))
        if len(prediction) != 1:
            raise ValueError("Expected one predicted latent")
        return _vector(prediction[0], LATENT_DIM, "predicted latent")
