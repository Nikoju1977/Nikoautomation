#!/usr/bin/env python3
"""Offline APK upgrade gate. Use Android SDK build-tools (aapt, apksigner)."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import unittest

PACKAGE = "fr.studioniko.automation.qwen"
HEX = re.compile(r"[0-9a-f]{64}")

def digest(value):
    value = value.strip().lower()
    if not HEX.fullmatch(value):
        raise ValueError("Invalid SHA-256 certificate fingerprint")
    return value

def parse_badging(output):
    lines = [line for line in output.splitlines() if line.startswith("package: ")]
    if len(lines) != 1:
        raise ValueError("Expected exactly one package declaration")
    match = re.match(r"package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']*)'", lines[0])
    if not match:
        raise ValueError("Unrecognized APK package declaration")
    name, version, label = match.groups()
    if not 0 < int(version) <= 2100000000:
        raise ValueError("Invalid versionCode")
    return {"package": name, "versionCode": int(version), "versionName": label}

def parse_certificate(output):
    matches = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F]+)\s*$", output, re.M)
    if len(matches) != 1:
        raise ValueError("Exactly one verified APK signer required")
    return digest(matches[0])

def command(*args):
    return subprocess.run([str(x) for x in args], check=True, capture_output=True,
                          text=True, timeout=180).stdout

def file_hash(path):
    with path.open("rb") as f:
        h = hashlib.sha256()
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def inspect(path, tools):
    path = path.resolve(strict=True)
    if not path.is_file():
        raise ValueError("APK must be a regular file")
    before = file_hash(path)
    info = parse_badging(command(tools / "aapt", "dump", "badging", path))
    info["cert"] = parse_certificate(command(tools / "apksigner", "verify",
                                               "--verbose", "--print-certs",
                                               "--min-sdk-version", "33", path))
    permissions = command(tools / "aapt", "dump", "permissions", path)
    info["internet"] = bool(re.search(r"\bandroid\.permission\.INTERNET\b", permissions))
    if file_hash(path) != before:
        raise ValueError("APK changed during inspection")
    info["sha256"] = before
    return info

def validate(previous, candidate, expected):
    expected = digest(expected)
    if previous["package"] != PACKAGE or candidate["package"] != PACKAGE:
        raise ValueError("Unexpected applicationId")
    if previous["cert"] != expected or candidate["cert"] != expected:
        raise ValueError("Signing continuity not established")
    if candidate["versionCode"] <= previous["versionCode"]:
        raise ValueError("Candidate versionCode must strictly increase")
    if candidate["internet"]:
        raise ValueError("Candidate requests INTERNET permission")

class GateTests(unittest.TestCase):
    def setUp(self):
        self.cert = "a" * 64
        self.old = {"package": PACKAGE, "versionCode": 16, "cert": self.cert, "internet": False}
        self.new = dict(self.old, versionCode=17)
    def test_valid(self):
        validate(self.old, self.new, self.cert)
    def test_reject(self):
        for bad in (dict(self.new, package="other"), dict(self.new, cert="b"*64),
                    dict(self.new, versionCode=16), dict(self.new, versionCode=15),
                    dict(self.new, internet=True)):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                validate(self.old, bad, self.cert)
        with self.assertRaises(ValueError):
            validate(self.old, self.new, "b"*64)
    def test_badging(self):
        self.assertEqual(parse_badging("package: name='"+PACKAGE+"' versionCode='17' versionName='5.9'")["versionCode"], 17)
        with self.assertRaises(ValueError):
            parse_badging("malformed")
    def test_certificate(self):
        line = "Signer #1 certificate SHA-256 digest: " + self.cert
        self.assertEqual(parse_certificate(line), self.cert)
        for bad in ("", line + "\n" + line, line[:-1]):
            with self.assertRaises(ValueError):
                parse_certificate(bad)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--previous", type=Path)
    parser.add_argument("--candidate", type=Path)
    parser.add_argument("--build-tools", type=Path)
    parser.add_argument("--expected-cert", help="Trusted previously recorded certificate SHA-256")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return 0 if unittest.TextTestRunner(verbosity=2).run(
            unittest.defaultTestLoader.loadTestsFromTestCase(GateTests)).wasSuccessful() else 1
    if not all((args.previous, args.candidate, args.build_tools, args.expected_cert)):
        parser.error("All four APK verification arguments are required")
    try:
        previous = inspect(args.previous, args.build_tools)
        candidate = inspect(args.candidate, args.build_tools)
        validate(previous, candidate, args.expected_cert)
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as exc:
        print("BLOCKED: " + str(exc), file=sys.stderr)
        return 1
    print(json.dumps({"apk_metadata_gate": "pass", "previous": previous, "candidate": candidate,
                      "device_upgrade_verified": False}, indent=2))
    return 0

if __name__ == "__main__":
    sys.exit(main())
