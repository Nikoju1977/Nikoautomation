import copy
import unittest
from check_python_notices import verify


class PythonNoticeTests(unittest.TestCase):
    def setUp(self):
        self.expected = {'python': {'state': 'observed', 'archives_observed': 3, 'packages': [
            {'archive': 'assets/chaquopy/requirements-common.imy', 'name': 'demo', 'version': '1.0',
             'metadata_sha256': 'a' * 64, 'notices': [{'path': 'demo.dist-info/LICENSE', 'sha256': 'b' * 64}]}]}}
        self.actual = copy.deepcopy(self.expected)
        self.p = self.actual['python']['packages'][0]

    def test_exact(self):
        r = verify(self.expected, self.actual)
        self.assertEqual(r['python_notices_verified'], 1)
        self.assertFalse(r['distribution_authorized'])

    def test_metadata(self):
        self.p['metadata_sha256'] = 'c' * 64
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_notice(self):
        self.p['notices'][0]['sha256'] = 'c' * 64
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_missing_notice(self):
        self.p['notices'] = []
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_duplicate_notice(self):
        self.p['notices'] *= 2
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_version(self):
        self.p['version'] = '2.0'
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_duplicate_package(self):
        self.actual['python']['packages'].append(self.p)
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_new_package(self):
        self.actual['python']['packages'].append(dict(self.p, name='extra'))
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_missing_metadata(self):
        self.actual['python']['state'] = 'metadata-not-observed'
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)

    def test_archive_count(self):
        self.actual['python']['archives_observed'] = 2
        with self.assertRaises(ValueError):
            verify(self.expected, self.actual)


if __name__ == '__main__':
    unittest.main()
