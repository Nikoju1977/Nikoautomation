"""Resolve checkpoint revision and LFS SHA-256 from official Hugging Face metadata."""
import re

def resolve():
    from huggingface_hub import HfApi
    info = HfApi().model_info("quentinll/lewm-pusht", files_metadata=True)
    revision = info.sha
    entry = next((f for f in info.siblings if f.rfilename == "weights.pt"), None)
    digest = getattr(getattr(entry, "lfs", None), "sha256", None)
    if not revision or not re.fullmatch(r"[0-9a-f]{40}", revision):
        raise RuntimeError("Missing immutable revision")
    if not digest or not re.fullmatch(r"[0-9a-f]{64}", digest):
        raise RuntimeError("Missing official LFS checksum")
    return revision, digest

if __name__ == "__main__":
    from download_lewm import download
    revision, digest = resolve()
    print("Revision:", revision, "SHA256:", digest, flush=True)
    print(download(revision, digest))
