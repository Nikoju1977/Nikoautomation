import hashlib
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile
from package_rust_notices import PREFIX, prepare, verify


class RustNoticeTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.crate = self.root / 'crate'
        self.crate.mkdir()
        (self.crate / 'Cargo.toml').write_text('[package]\n')
        self.raw = b'Copyright example\n'
        (self.crate / 'LICENSE-MIT').write_bytes(self.raw)
        self.report = {'cargo': [{'name': 'demo', 'version': '1.0', 'source': 'local/vendored', 'declared_license': 'MIT', 'notices': [{'path': 'LICENSE-MIT', 'sha256': hashlib.sha256(self.raw).hexdigest()}]}]}
        self.metadata = {'packages': [{'name': 'demo', 'version': '1.0', 'source': None, 'license': 'MIT', 'manifest_path': str(self.crate / 'Cargo.toml')}]}
        self.output = self.root / 'output'
        self.apk = self.root / 'test.apk'
        self.entry = PREFIX + 'demo-1.0/LICENSE-MIT'

    def zip(self, entries):
        with zipfile.ZipFile(self.apk, 'w') as z:
            for name, raw in entries:
                z.writestr(name, raw)

    def test_prepare(self):
        self.assertEqual(prepare(self.report, self.metadata, self.output), 1)
        self.assertEqual((self.output / 'demo-1.0/LICENSE-MIT').read_bytes(), self.raw)

    def test_changed_source(self):
        (self.crate / 'LICENSE-MIT').write_bytes(b'changed')
        with self.assertRaises(ValueError):
            prepare(self.report, self.metadata, self.output)
        self.assertFalse(self.output.exists())

    def test_changed_license(self):
        self.metadata['packages'][0]['license'] = 'Apache-2.0'
        with self.assertRaises(ValueError):
            prepare(self.report, self.metadata, self.output)

    def test_traversal(self):
        self.report['cargo'][0]['notices'][0]['path'] = '../LICENSE-MIT'
        with self.assertRaises(ValueError):
            prepare(self.report, self.metadata, self.output)

    def test_symlink_escape(self):
        outside = self.root / 'outside'
        outside.write_bytes(self.raw)
        notice = self.crate / 'LICENSE-MIT'
        notice.unlink()
        notice.symlink_to(outside)
        with self.assertRaises(ValueError):
            prepare(self.report, self.metadata, self.output)

    def test_no_overwrite(self):
        self.output.mkdir()
        with self.assertRaises(FileExistsError):
            prepare(self.report, self.metadata, self.output)

    def test_verify(self):
        self.zip([(self.entry, self.raw)])
        self.assertEqual(verify(self.report, self.apk), 1)

    def test_missing_and_changed_and_extra(self):
        for entries in ([], [(self.entry, b'changed')], [(self.entry, self.raw), (PREFIX + 'extra', b'x')]):
            with self.subTest(entries=entries):
                self.zip(entries)
                with self.assertRaises(ValueError):
                    verify(self.report, self.apk)

    def test_duplicate(self):
        with warnings.catch_warnings():
            warnings.simplefilter('ignore')
            self.zip([(self.entry, self.raw), (self.entry, self.raw)])
        with self.assertRaises(ValueError):
            verify(self.report, self.apk)


if __name__ == '__main__':
    unittest.main()
