import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from check_dependency_inventory import verify


class InventoryTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.file = self.root / 'requirements.txt'
        self.file.write_bytes(b'example==1.0\n')
        raw = self.file.read_bytes()
        self.entry = {'path': self.file.name, 'git_blob': hashlib.sha1(b'blob ' + str(len(raw)).encode() + b'\0' + raw).hexdigest()}
        self.manifest = self.root / 'inventory.json'
        self.write([self.entry])

    def write(self, entries, authorized=False):
        self.manifest.write_text(json.dumps({'schema': 1, 'source_inputs': entries, 'distribution_authorized': authorized}))

    def test_valid(self):
        self.assertEqual(verify(self.root, self.manifest)['snapshot_inputs_verified'], 1)

    def test_changed(self):
        self.file.write_text('example==2.0\n')
        with self.assertRaisesRegex(ValueError, 'changed'):
            verify(self.root, self.manifest)

    def test_missing(self):
        self.file.unlink()
        with self.assertRaises(OSError):
            verify(self.root, self.manifest)

    def test_duplicate(self):
        self.write([self.entry, self.entry])
        with self.assertRaises(ValueError):
            verify(self.root, self.manifest)

    def test_empty(self):
        self.write([])
        with self.assertRaises(ValueError):
            verify(self.root, self.manifest)

    def test_false_clearance(self):
        self.write([self.entry], True)
        with self.assertRaises(ValueError):
            verify(self.root, self.manifest)

    def test_external_path(self):
        self.write([dict(self.entry, path='/etc/hosts')])
        with self.assertRaises(ValueError):
            verify(self.root, self.manifest)


if __name__ == '__main__':
    unittest.main()
