"""Download a reviewed LeWM snapshot without executing remote code."""
import argparse
import hashlib
import hmac
import re
from pathlib import Path

def download(revision, expected_sha256):
    from huggingface_hub import snapshot_download
    if not re.fullmatch(r"[0-9a-f]{40}", revision):
        raise ValueError("Full immutable commit SHA required")
    if not re.fullmatch(r"[0-9a-f]{64}", expected_sha256):
        raise ValueError("Trusted SHA-256 required")
    root = Path(snapshot_download(repo_id="quentinll/lewm-pusht",
        revision=revision, allow_patterns=["weights.pt", "config.json", "README.md"]))
    with (root / "weights.pt").open("rb") as stream:
        actual = hashlib.file_digest(stream, "sha256").hexdigest()
    if not hmac.compare_digest(actual, expected_sha256):
        raise ValueError("Checkpoint integrity verification failed")
    if not (root / "config.json").is_file():
        raise ValueError("Missing model configuration")
    return root

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--revision", required=True)
    parser.add_argument("--sha256", required=True)
    args = parser.parse_args()
    print(download(args.revision, args.sha256))
