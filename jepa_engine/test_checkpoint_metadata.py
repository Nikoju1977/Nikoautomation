"""Offline tests of the reviewed snapshot admission policy."""
from types import SimpleNamespace
import unittest

from jepa_engine.resolve_checkpoint import (
    REVIEWED_REVISION_PREFIX, REVIEWED_WEIGHTS_SHA256, inspect_metadata,
)


class MetadataTests(unittest.TestCase):
    def info(self, revision=None, digest=REVIEWED_WEIGHTS_SHA256):
        return SimpleNamespace(
            sha=revision if revision is not None else REVIEWED_REVISION_PREFIX + "0" * 33,
            siblings=[SimpleNamespace(rfilename="weights.pt",
                                      lfs=SimpleNamespace(sha256=digest))],
        )

    def test_accepts_matching_full_revision(self):
        info = self.info()
        self.assertEqual(inspect_metadata(info), (info.sha, REVIEWED_WEIGHTS_SHA256))

    def test_rejects_unreviewed_revision(self):
        with self.assertRaises(RuntimeError):
            inspect_metadata(self.info("a" * 40))

    def test_rejects_short_revision(self):
        with self.assertRaises(RuntimeError):
            inspect_metadata(self.info(REVIEWED_REVISION_PREFIX))

    def test_rejects_changed_digest(self):
        with self.assertRaises(RuntimeError):
            inspect_metadata(self.info(digest="0" * 64))

    def test_rejects_missing_weights(self):
        info = self.info()
        info.siblings = []
        with self.assertRaises(RuntimeError):
            inspect_metadata(info)


if __name__ == "__main__":
    unittest.main()
