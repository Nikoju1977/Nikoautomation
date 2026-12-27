"""Resolve a reviewed immutable snapshot and verify its official checksum."""
import re

REPOSITORY = "quentinll/lewm-pusht"
REVIEWED_REVISION_PREFIX = "22b330c"
REVIEWED_WEIGHTS_SHA256 = "48938400ae3464c9680731287f583a9cb516f55a8ec64ea13a91be47fb15b607"


def inspect_metadata(info):
    revision = info.sha
    entry = next((f for f in info.siblings if f.rfilename == "weights.pt"), None)
    digest = getattr(getattr(entry, "lfs", None), "sha256", None)
    if not revision or not re.fullmatch(r"[0-9a-f]{40}", revision):
        raise RuntimeError("Missing immutable revision")
    if not revision.startswith(REVIEWED_REVISION_PREFIX):
        raise RuntimeError("Unexpected checkpoint revision")
    if digest != REVIEWED_WEIGHTS_SHA256:
        raise RuntimeError("Checkpoint does not match the reviewed official checksum")
    return revision, digest


def resolve():
    from huggingface_hub import HfApi
    info = HfApi().model_info(REPOSITORY, revision=REVIEWED_REVISION_PREFIX,
                              files_metadata=True, token=False)
    return inspect_metadata(info)


if __name__ == "__main__":
    from download_lewm import download
    revision, digest = resolve()
    print("Revision:", revision, "SHA256:", digest, flush=True)
    print(download(revision, digest))
