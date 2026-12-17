"""Offline admission check; never downloads or executes a model."""
import hashlib
import pathlib
import sys

EXPECTED = "2c6fa6bed8349e06f8b2f63e0e7550791bea16971aba0f66493e4dbcca673d95"
MAX_BYTES = 125 * 1024 * 1024

def verify(path, expected=EXPECTED):
    digest = hashlib.sha256()
    total = 0
    with pathlib.Path(path).open("rb") as stream:
        if stream.read(4) != b"GGUF":
            raise ValueError("Invalid GGUF magic")
        stream.seek(0)
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            total += len(block)
            if total > MAX_BYTES:
                raise ValueError("File exceeds experiment limit")
            digest.update(block)
    if digest.hexdigest() != expected:
        raise ValueError("SHA-256 mismatch")
    return total

if __name__ == "__main__":
    try:
        if len(sys.argv) != 2:
            raise ValueError("Usage: verify_model.py model.gguf")
        print("Verified bytes:", verify(sys.argv[1]))
    except (OSError, ValueError) as error:
        print(error, file=sys.stderr)
        sys.exit(1)
