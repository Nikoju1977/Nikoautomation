import io
import unittest
import zipfile
from inventory_apk_license_evidence import inventory

def archive(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        for name, data in entries:
            z.writestr(name, data)
    return buf.getvalue()

class EvidenceTests(unittest.TestCase):
    def inspect(self, entries):
        with zipfile.ZipFile(io.BytesIO(archive(entries))) as z:
            return inventory(z)

    def test_nested_python(self):
        entries, gaps = self.inspect([("assets/python.imy", archive([
            ("pkg.dist-info/METADATA", b"License: MIT"),
            ("pkg.dist-info/LICENSE", b"example")]))])
        self.assertEqual(len(entries), 3)
        self.assertTrue(any("inheritance" in g["reason"] for g in gaps))

    def test_native(self):
        entries, gaps = self.inspect([("lib/arm64-v8a/libtest.so", b"ELF")])
        self.assertEqual(entries[0]["kind"], "native")
        self.assertEqual(len(entries[0]["sha256"]), 64)
        self.assertTrue(gaps)

    def test_invalid_archive(self):
        _, gaps = self.inspect([("assets/broken.whl", b"invalid")])
        self.assertTrue(gaps)

    def test_depth_limit(self):
        data = archive([("LICENSE", b"example")])
        for _ in range(6):
            data = archive([("nested.zip", data)])
        _, gaps = self.inspect([("nested.zip", data)])
        self.assertTrue(any("limit" in g["reason"] for g in gaps))

if __name__ == "__main__":
    unittest.main()
