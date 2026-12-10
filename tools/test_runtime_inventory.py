import json
from pathlib import Path
import tempfile
import unittest
import zipfile
from runtime_inventory import collect, pom_evidence, apk_notices


class RuntimeInventoryTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.graph = self.root / 'graph.json'
        self.apk = self.root / 'app.apk'
        self.cache = self.root / 'cache'
        self.value = 'org.example:engine:1.0'
        self.write_graph([self.value])
        with zipfile.ZipFile(self.apk, 'w') as z:
            z.writestr('assets/licenses/studio.txt', b'Rights')
            z.writestr('META-INF/LICENSE.txt', b'Third party')
            z.writestr('assets/qwen/LICENSE', b'Model license')
            z.writestr('classes.dex', b'Not a notice')

    def write_graph(self, modules):
        self.graph.write_text(json.dumps({'configuration': 'debugRuntimeClasspath', 'modules': modules}))

    def pom(self, text, slot='abc'):
        path = self.cache / 'org.example/engine/1.0' / slot / 'engine-1.0.pom'
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)

    def test_missing(self):
        report = collect(self.graph, self.cache, self.apk)
        self.assertEqual(report['modules'][0]['state'], 'missing')
        self.assertFalse(report['distribution_authorized'])
        self.assertEqual(len(report['apk_notices']), 3)

    def test_namespace(self):
        self.pom('<project xmlns="http://maven.apache.org/POM/4.0.0"><licenses><license><name>MIT</name><url>https://example.org/MIT</url></license></licenses></project>')
        item = pom_evidence(self.cache, self.value)
        self.assertEqual(item['state'], 'declared')
        self.assertEqual(item['licenses'][0]['name'], 'MIT')

    def test_no_license(self):
        self.pom('<project/>')
        self.assertEqual(pom_evidence(self.cache, self.value)['state'], 'not-declared')

    def test_ambiguous(self):
        self.pom('<project/>')
        self.pom('<project><licenses/></project>', 'def')
        self.assertEqual(pom_evidence(self.cache, self.value)['state'], 'ambiguous')

    def test_dtd(self):
        self.pom('<!DOCTYPE project [<!ENTITY x "test">]><project>&x;</project>')
        self.assertEqual(pom_evidence(self.cache, self.value)['state'], 'unreadable')

    def test_invalid_graph(self):
        for modules in ([], [self.value, self.value], ['../bad:engine:1.0'], [None]):
            self.write_graph(modules)
            with self.assertRaises(ValueError):
                collect(self.graph, self.cache, self.apk)

    def test_duplicate_notice(self):
        import warnings
        with warnings.catch_warnings():
            warnings.simplefilter('ignore', UserWarning)
            with zipfile.ZipFile(self.apk, 'a') as z:
                z.writestr('META-INF/LICENSE.txt', b'duplicate')
        with self.assertRaises(ValueError):
            apk_notices(self.apk)

    def test_notice_hash(self):
        import hashlib
        item = next(x for x in apk_notices(self.apk) if x['path'] == 'assets/licenses/studio.txt')
        self.assertEqual(item['sha256'], hashlib.sha256(b'Rights').hexdigest())


if __name__ == '__main__':
    unittest.main()
