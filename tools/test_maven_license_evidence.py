import tempfile
import unittest
from pathlib import Path
from maven_license_evidence import resolve

class MavenEvidenceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def pom(self, artifact, body):
        path = self.root / "org/example" / artifact / "1" / (artifact + "-1.pom")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('<project xmlns="http://maven.apache.org/POM/4.0.0">' + body + '</project>')

    def parent(self, artifact):
        return "<parent><groupId>org.example</groupId><artifactId>" + artifact + "</artifactId><version>1</version></parent>"

    def test_inheritance(self):
        self.pom("child", self.parent("parent"))
        self.pom("parent", "<licenses><license><name>MIT</name></license></licenses>")
        result = resolve(self.root, "org.example", "child", "1")
        self.assertEqual(result["declared_by"], ("org.example", "parent", "1"))
        self.assertTrue(result["requires_text_review"])

    def test_cycle(self):
        self.pom("child", self.parent("child"))
        with self.assertRaises(ValueError):
            resolve(self.root, "org.example", "child", "1")

    def test_missing_parent(self):
        self.pom("child", self.parent("missing"))
        with self.assertRaises(FileNotFoundError):
            resolve(self.root, "org.example", "child", "1")

    def test_no_license(self):
        self.pom("child", "")
        self.assertEqual(resolve(self.root, "org.example", "child", "1")["licenses"], [])

    def test_unsafe_coordinate(self):
        with self.assertRaises(ValueError):
            resolve(self.root, "../escape", "child", "1")
