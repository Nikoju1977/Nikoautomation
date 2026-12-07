import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
ANDROID = '{http://schemas.android.com/apk/res/android}'

class InstallIdentityTests(unittest.TestCase):
    def test_independent_application_id(self):
        gradle = (ROOT / 'app/build.gradle').read_text()
        self.assertIn("applicationId 'fr.studioniko.automation.ollama'", gradle)
        self.assertNotIn("applicationId 'fr.studioniko.automation'", gradle)
        self.assertIn("namespace 'fr.studioniko.automation'", gradle)
    def test_manifest_class_and_label(self):
        app = ET.parse(ROOT / 'app/src/main/AndroidManifest.xml').getroot().find('application')
        self.assertEqual(app.get(ANDROID+'label'), 'Nikoautomation Ollama')
        self.assertEqual(app.find('activity').get(ANDROID+'name'), 'fr.studioniko.automation.MainActivity')
    def test_smoke_checks_both_packages(self):
        smoke = (ROOT / 'tests/android_boot_smoke.sh').read_text()
        self.assertIn('adb install -r /tmp/niko-v3.apk', smoke)
        self.assertIn('adb shell pm path fr.studioniko.automation |', smoke)
        self.assertIn('adb shell pm path fr.studioniko.automation.ollama |', smoke)
        self.assertIn('fr.studioniko.automation.ollama/fr.studioniko.automation.MainActivity', smoke)
    def test_signing_from_environment(self):
        gradle = (ROOT / 'app/build.gradle').read_text()
        for name in ('NIKO_KEYSTORE_PATH', 'NIKO_ANDROID_STORE_PASSWORD', 'NIKO_ANDROID_KEY_ALIAS', 'NIKO_ANDROID_KEY_PASSWORD'):
            self.assertIn("System.getenv('"+name+"')", gradle)
        self.assertIn("storeType 'PKCS12'", gradle)

if __name__ == '__main__':
    unittest.main()
