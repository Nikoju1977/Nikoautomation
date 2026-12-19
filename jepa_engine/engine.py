"""Orchestration of prediction, authorized action and observed feedback."""
from typing import Protocol, Sequence
from jepa_engine.planner import Planner
from jepa_engine.memory import Memory

class Environment(Protocol):
    def observe(self) -> Sequence[float]: ...
    def execute(self, action: str) -> None: ...

class Engine:
    def __init__(self, planner: Planner, memory: Memory, environment: Environment, allowed_actions: Sequence[str]):
        self.planner = planner
        self.memory = memory
        self.environment = environment
        self.allowed_actions = tuple(dict.fromkeys(allowed_actions))

    def propose(self, goal):
        state = tuple(self.environment.observe())
        plan = self.planner.choose(state, goal, self.allowed_actions)
        return state, plan

    def step(self, goal, authorize):
        state, plan = self.propose(goal)
        if authorize(plan) is not True:
            return {"status": "denied", "plan": plan}
        if tuple(self.environment.observe()) != state:
            return {"status": "stale", "plan": plan}
        episode = self.memory.record(state, plan.action, plan.prediction)
        self.environment.execute(plan.action)
        outcome = tuple(self.environment.observe())
        self.memory.observe_outcome(episode, outcome)
        return {"status": "observed", "episode": episode, "plan": plan, "outcome": outcome}
