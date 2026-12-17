import hashlib
import pathlib
import tempfile
import unittest
from verify_model import verify

class ModelGateTest(unittest.TestCase):
    def test_valid_fixture(self):
        with tempfile.TemporaryDirectory() as d:
            p = pathlib.Path(d) / "model.gguf"
            data = b"GGUFtest"
            p.write_bytes(data)
            self.assertEqual(verify(p, hashlib.sha256(data).hexdigest()), len(data))

    def test_bad_magic(self):
        with tempfile.TemporaryDirectory() as d:
            p = pathlib.Path(d) / "model.gguf"
            p.write_bytes(b"NOPE")
            with self.assertRaisesRegex(ValueError, "magic"):
                verify(p)

    def test_wrong_hash(self):
        with tempfile.TemporaryDirectory() as d:
            p = pathlib.Path(d) / "model.gguf"
            p.write_bytes(b"GGUFtest")
            with self.assertRaisesRegex(ValueError, "SHA-256"):
                verify(p)

if __name__ == "__main__":
    unittest.main()
