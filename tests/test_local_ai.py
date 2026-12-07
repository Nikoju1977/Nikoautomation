import pathlib,sys,unittest,xml.etree.ElementTree as ET
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from local_document import validate_html
HTML='<!doctype html><html><body><button>Test</button></body></html>'
class LocalAITests(unittest.TestCase):
    def test_document(self): self.assertEqual(validate_html(HTML),HTML)
    def test_fence(self): self.assertEqual(validate_html('```html\n'+HTML),HTML)
    def test_closed_fence(self): self.assertEqual(validate_html('```html\n'+HTML+'\n```'),HTML)
    def test_incomplete(self):
        for s in ('<html><body>test','<html><body>test</html>','Voici le code '+HTML,HTML+' autre'):
            with self.subTest(s=s),self.assertRaises(ValueError):validate_html(s)
    def test_oversized(self):
        with self.assertRaises(ValueError):validate_html('x'*80001)
    def test_no_server(self):
        bridge=(ROOT/'app/src/main/python/android_bridge.py').read_text();js=(ROOT/'app/src/main/assets/app.js').read_text()
        self.assertNotIn('ollama_local',bridge);self.assertNotIn('/api/ollama/',js);self.assertIn('/api/local-ai/generate',js)
    def test_independent_package(self): self.assertIn("applicationId 'fr.studioniko.automation.local'",(ROOT/'app/build.gradle').read_text())
    def test_pinned_native_dependency(self):
        cmake=(ROOT/'app/src/main/cpp/CMakeLists.txt').read_text()
        self.assertIn('GIT_TAG a7a98e0fffed794396b3fbad4dcdbbc184963645',cmake);self.assertIn('GGML_NATIVE OFF',cmake);self.assertIn('armv8-a',cmake)
    def test_preview_isolated(self):
        java=(ROOT/'app/src/main/java/fr/studioniko/automation/MainActivity.java').read_text();preview=java.split('private void previewHtml')[1].split('@Override protected void onActivityResult')[0]
        self.assertNotIn('addJavascriptInterface',preview);self.assertIn('setBlockNetworkLoads(true)',preview);self.assertIn("connect-src 'none'",preview)
    def test_native_inference_calls(self):
        cpp=(ROOT/'app/src/main/cpp/native_engine.cpp').read_text()
        for name in ('llama_model_load_from_file','llama_init_from_model','llama_decode','llama_sampler_sample','llama_token_to_piece','nativeCancel'):self.assertIn(name,cpp)
if __name__=='__main__':unittest.main()
