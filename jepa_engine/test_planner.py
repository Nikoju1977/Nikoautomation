import unittest
from jepa_engine.planner import Planner

class TestModel:
    """Test double only; not a JEPA inference engine."""
    def predict(self, state, action):
        return {"left": (0.0,), "right": (2.0,), "invalid": (float("nan"),)}[action]

class PlannerTests(unittest.TestCase):
    def test_selects_nearest_prediction(self):
        self.assertEqual(Planner(TestModel()).choose((1.0,), (2.0,), ("left", "right")).action, "right")

    def test_rejects_nonfinite_prediction(self):
        with self.assertRaises(ValueError):
            Planner(TestModel()).choose((1.0,), (2.0,), ("invalid",))

    def test_rejects_empty_actions(self):
        with self.assertRaises(ValueError):
            Planner(TestModel()).choose((1.0,), (2.0,), ())

if __name__ == "__main__":
    unittest.main()
