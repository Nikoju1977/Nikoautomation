#!/usr/bin/env python3
"""Studio Niko Design: local signing preflight. No key creation or APK release."""
import argparse
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from verify_apk_upgrade import inspect, PACKAGE, digest

REPO = "Nikoju1977/Nikoautomation"

def checked(args, *, env=None, data=None):
    # Never echo command output, environment or secret input on failure.
    result = subprocess.run([str(x) for x in args], input=data, capture_output=True,
                            env=env, timeout=180, check=False)
    if result.returncode:
        raise ValueError(f"{Path(str(args[0])).name} failed (exit {result.returncode})")
    return result.stdout

def certificate(keystore, alias, store_password, key_password):
    env = dict(os.environ, NIKO_LOCAL_STORE_PASS=store_password,
               NIKO_LOCAL_KEY_PASS=key_password)
    with tempfile.TemporaryDirectory() as tmp:
        csr = Path(tmp) / "proof.csr"
        common = ["-keystore", str(keystore), "-storetype", "PKCS12",
                  "-alias", alias, "-storepass:env", "NIKO_LOCAL_STORE_PASS"]
        cert = checked(["keytool", "-exportcert", *common], env=env)
        if not cert:
            raise ValueError("Empty certificate")
        # A certificate-only entry cannot create a certificate signing request.
        checked(["keytool", "-certreq", *common, "-keypass:env",
                 "NIKO_LOCAL_KEY_PASS", "-file", csr], env=env)
        if not csr.is_file() or not csr.stat().st_size:
            raise ValueError("Private key proof missing")
        return hashlib.sha256(cert).hexdigest()

def validate(old, signer, expected):
    if old["package"] != PACKAGE:
        raise ValueError("Unexpected installed applicationId")
    if old["cert"] != digest(expected) or signer != old["cert"]:
        raise ValueError("Historical certificate mismatch: stop; do not uninstall")
    if old["versionCode"] >= 40:
        raise ValueError("RC78 versionCode 40 is not an upgrade of this APK")

def configure(keystore, alias, store_password, key_password, cert):
    # Block public artifact output while license review remains open.
    for name, value in (("NIKO_ALLOW_CANDIDATE_ARTIFACT", "false"),
                        ("NIKO_REQUIRE_STABLE_SIGNING", "true"),
                        ("NIKO_EXPECTED_CERT_SHA256", cert)):
        checked(["gh", "variable", "set", name, "--repo", REPO, "--body", value])
    # gh reads secret values from stdin, never command-line arguments.
    secrets = (("NIKO_ANDROID_KEYSTORE_B64", base64.b64encode(keystore.read_bytes())),
               ("NIKO_ANDROID_STORE_PASSWORD", store_password.encode()),
               ("NIKO_ANDROID_KEY_ALIAS", alias.encode()),
               ("NIKO_ANDROID_KEY_PASSWORD", key_password.encode()))
    for name, value in secrets:
        checked(["gh", "secret", "set", name, "--repo", REPO], data=value)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--previous", required=True, type=Path,
                        help="Base APK pulled from the currently installed application")
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("--keystore", required=True, type=Path,
                        help="Existing historical PKCS12 keystore, outside checkout")
    parser.add_argument("--alias", required=True)
    parser.add_argument("--expected-cert", required=True,
                        help="Independently verified historical certificate SHA-256")
    parser.add_argument("--apply", action="store_true",
                        help="Explicitly configure GitHub secrets and non-distribution gates")
    args = parser.parse_args()
    try:
        key = args.keystore.resolve(strict=True)
        if not key.is_file() or key.is_relative_to(ROOT) or not 0 < key.stat().st_size <= 36000:
            raise ValueError("Keystore must be an existing small file outside repository")
        if not sys.stdin.isatty():
            raise ValueError("Interactive terminal required for private passwords")
        old = inspect(args.previous, args.build_tools)
        if old["package"] != PACKAGE or old["cert"] != digest(args.expected_cert):
            raise ValueError("Installed APK does not match trusted historical certificate")
        store = getpass.getpass("Keystore password (hidden): ")
        password = getpass.getpass("Private key password (hidden; Enter for same): ") or store
        if not store or not password:
            raise ValueError("Passwords must not be empty")
        signer = certificate(key, args.alias, store, password)
        validate(old, signer, args.expected_cert)
        print(json.dumps({"preflight": "pass", "certificate_sha256": signer,
                          "installed_versionCode": old["versionCode"],
                          "device_upgrade_verified": False, "distribution_authorized": False}))
        if args.apply:
            try:
                configure(key, args.alias, store, password, signer)
            except (OSError, ValueError, subprocess.SubprocessError):
                print("BLOCKED: GitHub configuration may be partial; inspect settings and rerun. Do not publish.", file=sys.stderr)
                return 1
            print("GitHub signing configuration submitted; actual signing and migration still require verification.")
        else:
            print("Dry run: no GitHub changes.")
        return 0
    except (OSError, ValueError, subprocess.SubprocessError):
        # Do not expose paths, passwords or subprocess output.
        print("BLOCKED: preflight failed. Check installed APK, certificate, version, keystore and local tools. Do not uninstall.", file=sys.stderr)
        return 1

if __name__ == "__main__":
    sys.exit(main())
