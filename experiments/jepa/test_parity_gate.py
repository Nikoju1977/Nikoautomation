import json
import pathlib
import tempfile
import unittest
from parity_gate import compare, DIM, MIN_COSINE

class ParityTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.a = pathlib.Path(self.tmp.name) / 'actual.json'
        self.b = pathlib.Path(self.tmp.name) / 'reference.json'
        self.b.write_text(json.dumps([1] + [0]*(DIM-1)))

    def check(self, vector):
        self.a.write_text(json.dumps(vector))
        return compare(self.a, self.b)

    def test_identical(self):
        self.assertAlmostEqual(self.check([1]+[0]*(DIM-1)), 1.0)

    def test_orthogonal(self):
        self.assertLess(self.check([0,1]+[0]*(DIM-2)), MIN_COSINE)

    def test_reversed(self):
        self.assertAlmostEqual(self.check([-1]+[0]*(DIM-1)), -1.0)

    def test_invalid_dimension(self):
        with self.assertRaisesRegex(ValueError, '768'):
            self.check([1])

    def test_zero(self):
        with self.assertRaisesRegex(ValueError, 'Zero norm'):
            self.check([0]*DIM)

    def test_nonfinite(self):
        with self.assertRaisesRegex(ValueError, 'Invalid component'):
            self.check([float('nan')]+[0]*(DIM-1))

    def test_boolean(self):
        with self.assertRaisesRegex(ValueError, 'Invalid component'):
            self.check([True]+[0]*(DIM-1))

if __name__ == '__main__':
    unittest.main()
