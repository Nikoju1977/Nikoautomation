"""Contract tests only: the spy is not an inference engine."""
import tempfile
import unittest
from pathlib import Path

from jepa_engine.engine import Engine
from jepa_engine.memory import Memory
from jepa_engine.planner import Planner
from jepa_engine.pusht_planner import (
    ACTION_DIM, LATENT_DIM, OBSERVATION_VALUES, PushTPlannerModel, pack_observation,
)


def frame(n, width=LATENT_DIM):
    return (float(n),) * width


class PredictorSpy:
    """Records ABI inputs and returns a deterministic test-only result."""
    def __init__(self):
        self.calls = []
        self.result = None

    def predict(self, states, actions):
        self.calls.append((states, actions))
        return self.result if self.result is not None else (frame(actions[0][-1][0]),)


class TestEnvironment:
    def __init__(self, observation):
        self.observation = observation
        self.actions = []

    def observe(self):
        return self.observation

    def execute(self, action):
        self.actions.append(action)


class PushTPlannerTests(unittest.TestCase):
    def setUp(self):
        self.latents = (frame(1), frame(2), frame(3))
        self.past = (frame(4, ACTION_DIM), frame(5, ACTION_DIM))
        self.observation = pack_observation(self.latents, self.past)
        self.spy = PredictorSpy()
        self.model = PushTPlannerModel(self.spy, {
            "a": frame(6, ACTION_DIM), "b": frame(7, ACTION_DIM),
        })

    def test_preserves_temporal_order_and_candidate(self):
        self.assertEqual(len(self.observation), OBSERVATION_VALUES)
        self.assertEqual(self.model.predict(self.observation, "b"), frame(7))
        self.assertEqual(self.spy.calls, [((self.latents,), (self.past + (frame(7, ACTION_DIM),),))])

    def test_planner_ranks_candidates(self):
        plan = Planner(self.model).choose(self.observation, frame(7), ("a", "b"))
        self.assertEqual((plan.action, plan.score), ("b", 0))
        self.assertEqual(len(self.spy.calls), 2)

    def test_rejects_missing_history(self):
        with self.assertRaises(ValueError):
            pack_observation(self.latents[:2], self.past)
        with self.assertRaises(ValueError):
            pack_observation(self.latents, self.past[:1])

    def test_rejects_invalid_vector(self):
        for bad in (float("nan"), float("inf"), True, "1"):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                pack_observation((frame(1), frame(2), (bad,) + frame(3)[1:]), self.past)

    def test_rejects_unknown_action_without_inference(self):
        with self.assertRaises(ValueError):
            self.model.predict(self.observation, "unknown")
        self.assertFalse(self.spy.calls)

    def test_rejects_truncated_observation(self):
        with self.assertRaises(ValueError):
            self.model.predict(self.observation[:-1], "a")
        self.assertFalse(self.spy.calls)

    def test_rejects_bad_candidate_configuration(self):
        for options in ({}, {"a": (1,)}, {"": frame(1, ACTION_DIM)}):
            with self.subTest(options=options), self.assertRaises(ValueError):
                PushTPlannerModel(self.spy, options)

    def test_rejects_invalid_prediction(self):
        for result in ((), (frame(1), frame(2)), ((1.0,),), (frame(float("nan")),)):
            self.spy.result = result
            with self.subTest(result=result), self.assertRaises(ValueError):
                self.model.predict(self.observation, "a")

    def test_engine_denial_does_not_execute_or_write(self):
        with tempfile.TemporaryDirectory() as temp:
            memory = Memory(Path(temp) / "episodes.sqlite")
            env = TestEnvironment(self.observation)
            engine = Engine(Planner(self.model), memory, env, ("a", "b"))
            self.assertEqual(engine.step(frame(7), lambda plan: False)["status"], "denied")
            self.assertEqual(env.actions, [])
            self.assertEqual(memory.recent(), [])

    def test_engine_authorized_action_records_real_observation(self):
        with tempfile.TemporaryDirectory() as temp:
            memory = Memory(Path(temp) / "episodes.sqlite")
            env = TestEnvironment(self.observation)
            engine = Engine(Planner(self.model), memory, env, ("a", "b"))
            result = engine.step(frame(7), lambda plan: True)
            self.assertEqual(result["status"], "observed")
            self.assertEqual(env.actions, ["b"])
            row = memory.recent()[0]
            self.assertEqual(row["prediction"], list(frame(7)))
            self.assertEqual(row["outcome"], list(self.observation))

    def test_engine_rejects_stale_observation(self):
        with tempfile.TemporaryDirectory() as temp:
            memory = Memory(Path(temp) / "episodes.sqlite")
            env = TestEnvironment(self.observation)
            engine = Engine(Planner(self.model), memory, env, ("a", "b"))

            def change_observation(plan):
                env.observation = pack_observation((frame(2), frame(3), frame(4)), self.past)
                return True

            self.assertEqual(engine.step(frame(7), change_observation)["status"], "stale")
            self.assertFalse(env.actions)
            self.assertFalse(memory.recent())


if __name__ == "__main__":
    unittest.main()
