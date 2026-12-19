"""JEPA orchestration core. No simulated inference or implicit actions."""
from dataclasses import dataclass
from typing import Protocol, Sequence
import math

class WorldModel(Protocol):
    def predict(self, state: tuple[float, ...], action: str) -> Sequence[float]: ...

@dataclass(frozen=True)
class Plan:
    action: str
    score: float
    prediction: tuple[float, ...]

class Planner:
    def __init__(self, model: WorldModel):
        self.model = model

    def choose(self, state: Sequence[float], goal: Sequence[float], actions: Sequence[str]) -> Plan:
        state, goal = tuple(state), tuple(goal)
        if not state or not goal or not actions or not all(map(math.isfinite, state + goal)):
            raise ValueError("Invalid planning inputs")
        candidates = []
        for action in actions:
            if not isinstance(action, str) or not action.strip():
                raise ValueError("Invalid action")
            prediction = tuple(self.model.predict(state, action))
            if len(prediction) != len(goal) or not all(map(math.isfinite, prediction)):
                raise ValueError("Invalid model prediction")
            score = math.dist(prediction, goal)
            if not math.isfinite(score):
                raise ValueError("Invalid distance")
            candidates.append(Plan(action, score, prediction))
        return min(candidates, key=lambda p: p.score)
