import io
import json
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile
from runtime_python_rust import python_evidence, rust_evidence


class EvidenceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.apk = self.root / 'test.apk'
        self.meta = self.root / 'metadata.json'
        self.crate = self.root / 'crate'
        self.crate.mkdir()
        (self.crate / 'Cargo.toml').write_text('[package]\n')
        (self.crate / 'LICENSE-MIT').write_text('Example notice')
        self.p = {'id': 'example 1.0', 'name': 'example', 'version': '1.0', 'source': None,
                  'manifest_path': str(self.crate / 'Cargo.toml'), 'license': 'MIT', 'license_file': None}
        self.metadata = 'Name: demo\nVersion: 1.0\nLicense-Expression: MIT\n\n'

    def apk_write(self, entries=None):
        with zipfile.ZipFile(self.apk, 'w') as outer:
            if entries is not None:
                buf = io.BytesIO()
                with zipfile.ZipFile(buf, 'w') as inner:
                    for path, data in entries:
                        inner.writestr(path, data)
                outer.writestr('assets/chaquopy/requirements-common.imy', buf.getvalue())

    def cargo_write(self, packages):
        self.meta.write_text(json.dumps({'packages': packages}))

    def test_python_notice(self):
        self.apk_write([('demo-1.0.dist-info/METADATA', self.metadata),
                        ('demo-1.0.dist-info/licenses/LICENSE', 'Example notice')])
        p = python_evidence(self.apk)['packages'][0]
        self.assertEqual(p['license_expression'], 'MIT')
        self.assertEqual(len(p['notices']), 1)

    def test_missing_metadata(self):
        self.apk_write([])
        self.assertEqual(python_evidence(self.apk)['state'], 'metadata-not-observed')

    def test_no_archives(self):
        self.apk_write()
        self.assertEqual(python_evidence(self.apk)['archives_observed'], 0)

    def test_duplicate_metadata(self):
        with warnings.catch_warnings():
            warnings.simplefilter('ignore')
            self.apk_write([('demo.dist-info/METADATA', self.metadata)] * 2)
        with self.assertRaises(ValueError):
            python_evidence(self.apk)

    def test_invalid_identity(self):
        self.apk_write([('demo.dist-info/METADATA', 'Name: demo\n')])
        with self.assertRaises(ValueError):
            python_evidence(self.apk)

    def test_rust_notice(self):
        self.cargo_write([self.p])
        self.assertEqual(rust_evidence(self.meta)[0]['notices'][0]['path'], 'LICENSE-MIT')

    def test_rust_duplicate(self):
        self.cargo_write([self.p, self.p])
        with self.assertRaises(ValueError):
            rust_evidence(self.meta)

    def test_rust_external_notice(self):
        (self.root / 'outside').write_text('outside')
        self.cargo_write([dict(self.p, license_file='../outside')])
        with self.assertRaises(ValueError):
            rust_evidence(self.meta)

if __name__ == '__main__':
    unittest.main()
