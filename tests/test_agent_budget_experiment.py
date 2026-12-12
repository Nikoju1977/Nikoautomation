"""Standalone experiment; no runtime integration or external dependencies."""
import unittest
import time

def bounded_context(records, max_chars):
    if type(max_chars) is not int or max_chars < 0:
        raise ValueError("invalid budget")
    selected = []
    remaining = max_chars
    for record in reversed(records):
        if not isinstance(record, str):
            raise ValueError("invalid context record")
        if len(record) > remaining:
            break
        selected.append(record)
        remaining -= len(record)
    return list(reversed(selected))

class Budget:
    def __init__(self, seconds, steps, clock=time.monotonic):
        if seconds <= 0 or type(steps) is not int or steps <= 0:
            raise ValueError("invalid budget")
        self.clock = clock
        self.deadline = clock() + seconds
        self.remaining = steps

    def admit(self):
        if self.remaining <= 0 or self.clock() >= self.deadline:
            raise TimeoutError("agent budget exhausted")
        self.remaining -= 1

class AgentBudgetExperiment(unittest.TestCase):
    def test_context_keeps_recent_complete_records(self):
        self.assertEqual(bounded_context(["old", "new", "last"], 7), ["new", "last"])
        self.assertEqual(bounded_context(["long"], 2), [])
        self.assertEqual(bounded_context([], 0), [])
    def test_invalid_budget(self):
        with self.assertRaises(ValueError):
            bounded_context([], -1)
    def test_step_limit(self):
        b = Budget(10, 1, lambda: 0)
        b.admit()
        with self.assertRaises(TimeoutError):
            b.admit()
    def test_deadline(self):
        now = [0]
        b = Budget(1, 2, lambda: now[0])
        now[0] = 1
        with self.assertRaises(TimeoutError):
            b.admit()

if __name__ == "__main__":
    unittest.main()
