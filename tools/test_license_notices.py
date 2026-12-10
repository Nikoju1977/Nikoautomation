import json
from pathlib import Path
import tempfile
import unittest
import zipfile
from check_license_notices import check, git_blob


class TestNotices(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.src = self.root / 'notice.txt'
        self.data = b'Copyright example\n'
        self.src.write_bytes(self.data)
        self.target = 'assets/licenses/example.txt'
        self.entry = {'source': 'notice.txt', 'blob': git_blob(self.data), 'apk': self.target}
        self.manifest = self.root / 'manifest.json'
        self.write([self.entry])
        self.apk = self.root / 'test.apk'

    def write(self, entries):
        self.manifest.write_text(json.dumps({'notices': entries}))

    def zip(self, data=None, name=None):
        with zipfile.ZipFile(self.apk, 'w') as z:
            if data is not None:
                z.writestr(name or self.target, data)

    def test_source(self):
        self.assertFalse(check(self.root, self.manifest)['full_license_clearance'])

    def test_apk(self):
        self.zip(self.data)
        self.assertEqual(check(self.root, self.manifest, self.apk)['apk_notices_checked'], 1)

    def test_changed(self):
        self.src.write_bytes(b'changed')
        with self.assertRaises(ValueError):
            check(self.root, self.manifest)

    def test_missing(self):
        self.zip()
        with self.assertRaises(ValueError):
            check(self.root, self.manifest, self.apk)

    def test_wrong_bytes(self):
        self.zip(b'wrong')
        with self.assertRaises(ValueError):
            check(self.root, self.manifest, self.apk)

    def test_duplicate(self):
        self.write([self.entry, self.entry])
        with self.assertRaises(ValueError):
            check(self.root, self.manifest)

    def test_escape(self):
        self.write([dict(self.entry, source='../missing')])
        with self.assertRaises(OSError):
            check(self.root, self.manifest)

    def test_empty_manifest(self):
        self.write([])
        with self.assertRaises(ValueError):
            check(self.root, self.manifest)

if __name__ == '__main__':
    unittest.main()
