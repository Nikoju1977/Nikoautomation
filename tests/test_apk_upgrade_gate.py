"""Host regression tests; SDK command responses are simulated, not real APKs."""
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location(
    "apk_upgrade_gate", Path(__file__).resolve().parents[1] / "tools" / "verify_apk_upgrade.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


class ApkUpgradeRegression(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.apk = self.root / "candidate.apk"
        self.apk.write_bytes(b"fixture-not-an-apk")
        self.cert = "a" * 64
        self.badging = "package: name='" + gate.PACKAGE + "' versionCode='17' versionName='5.9'"
        self.signer = "Signer #1 certificate SHA-256 digest: " + self.cert

    def test_inspect_valid_fixture(self):
        with patch.object(gate, "command", side_effect=[self.badging, self.signer, ""]) as cmd:
            info = gate.inspect(self.apk, self.root)
        self.assertEqual(info["sha256"], gate.file_hash(self.apk))
        self.assertEqual(info["cert"], self.cert)
        self.assertFalse(info["internet"])
        self.assertEqual(cmd.call_count, 3)

    def test_internet_permission_detected(self):
        with patch.object(gate, "command", side_effect=[self.badging, self.signer,
                "uses-permission: name='android.permission.INTERNET'"]):
            info = gate.inspect(self.apk, self.root)
        with self.assertRaises(ValueError):
            gate.validate(dict(info, versionCode=16), info, self.cert)

    def test_signature_tool_error_is_not_ignored(self):
        with patch.object(gate, "command", side_effect=[self.badging,
                subprocess.CalledProcessError(1, "apksigner")]):
            with self.assertRaises(subprocess.CalledProcessError):
                gate.inspect(self.apk, self.root)

    def test_file_changes_during_inspection_rejected(self):
        def output(*args):
            if args[1] == "verify":
                self.apk.write_bytes(b"changed")
                return self.signer
            return self.badging if args[2] == "badging" else ""
        with patch.object(gate, "command", side_effect=output):
            with self.assertRaisesRegex(ValueError, "changed during inspection"):
                gate.inspect(self.apk, self.root)

    def test_missing_and_directory_paths_rejected(self):
        with self.assertRaises(FileNotFoundError):
            gate.inspect(self.root / "missing.apk", self.root)
        with self.assertRaises(ValueError):
            gate.inspect(self.root, self.root)

    def test_badging_ambiguity_and_range_rejected(self):
        for value in (self.badging + "\n" + self.badging,
                      self.badging.replace("versionCode='17'", "versionCode='0'"),
                      self.badging.replace("versionCode='17'", "versionCode='2100000001'")):
            with self.subTest(value=value), self.assertRaises(ValueError):
                gate.parse_badging(value)

    def test_cli_fails_closed_when_missing_files(self):
        result = subprocess.run(["python3", str(Path(gate.__file__)), "--previous", str(self.apk),
            "--candidate", str(self.root / "missing.apk"), "--build-tools", str(self.root),
            "--expected-cert", self.cert], capture_output=True, text=True, timeout=10)
        self.assertEqual(result.returncode, 1)
        self.assertIn("BLOCKED", result.stderr)
        self.assertNotIn("apk_metadata_gate", result.stdout)


# Include the original four unit tests in normal CI discovery too.
GateTests = gate.GateTests
