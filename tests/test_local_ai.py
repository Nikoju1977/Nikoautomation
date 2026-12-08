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
    def test_independent_package(self): self.assertIn("applicationId 'fr.studioniko.automation.local.repair'",(ROOT/'app/build.gradle').read_text())
    def test_pinned_native_dependency(self):
        cmake=(ROOT/'app/src/main/cpp/CMakeLists.txt').read_text()
        self.assertIn('GIT_TAG a7a98e0fffed794396b3fbad4dcdbbc184963645',cmake);self.assertIn('GGML_NATIVE OFF',cmake);self.assertIn('armv8-a',cmake)
    def test_preview_isolated(self):
        java=(ROOT/'app/src/main/java/fr/studioniko/automation/MainActivity.java').read_text();preview=java.split('private void previewHtml')[1].split('@Override protected void onActivityResult')[0]
        self.assertNotIn('addJavascriptInterface',preview);self.assertIn('setBlockNetworkLoads(true)',preview);self.assertIn("connect-src 'none'",preview)
    def test_native_inference_calls(self):
        cpp=(ROOT/'app/src/main/cpp/native_engine.cpp').read_text()
        for name in ('llama_model_load_from_file','llama_init_from_model','llama_decode','llama_sampler_sample','llama_token_to_piece','nativeCancel'):self.assertIn(name,cpp)
    def test_explicit_prefill_batch(self):
        cpp=(ROOT/'app/src/main/cpp/native_engine.cpp').read_text()
        for fragment in ('llama_batch_init(capacity,0,1)', 'llama_batch_free(batch)', 'batch.pos[i]=start+i', 'batch.n_seq_id[i]=1', 'batch.seq_id[i][0]=0', 'batch.logits[i]=(i==count-1)', 'tokens.data()+i,std::min(batch_size,n-i),i,control', '&token,1,n+i,control', 'decode_status(rc,start,count,cancelled,timed_out)'):
            self.assertIn(fragment,cpp)
        self.assertNotIn('llama_batch_get_one',cpp)
    def test_alternate_import_and_read_grant(self):
        java=(ROOT/'app/src/main/java/fr/studioniko/automation/MainActivity.java').read_text()
        for fragment in ('Intent.ACTION_GET_CONTENT','Intent.ACTION_OPEN_DOCUMENT','FLAG_GRANT_READ_URI_PERMISSION','takePersistableUriPermission','/api/local-ai/pick-alt'):
            self.assertIn(fragment,java)
    def test_real_import_instrumentation(self):
        java=(ROOT/'app/src/androidTest/java/fr/studioniko/automation/NativeInferenceTest.java').read_text()
        for fragment in ('MediaStore.Downloads','engine.importModel','ModelCatalog.MODELS[1]','nativeGenerate','engine.snapshot()'):
            self.assertIn(fragment,java)
if __name__=='__main__':unittest.main()

