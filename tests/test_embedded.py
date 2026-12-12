import json, tempfile, unittest, sys, pathlib, xml.etree.ElementTree as ET
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[1]
PYROOT=ROOT/'app/src/main/python'
sys.path.insert(0,str(PYROOT))
from android_bridge import Bridge
from native_worker import transform, ACTIONS, LIMIT

class EmbeddedTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup);self.bridge=Bridge(self.temp.name)
    def req(self,path,steps=None):
        return json.loads(self.bridge.request(path,'' if steps is None else json.dumps({'steps':steps})))
    def step(self,action='normalize',value='  bonjour   Niko  '):
        return {'tool':'niko-python','action':action,'input':value}
    def test_all_actions(self):
        expected={'normalize':'a b','uppercase':'A B','lowercase':'a b','words':'2','reverse':'b a','lines':'a\nb','sha256':'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad','json':'{\n  "x": 1\n}'}
        values={'normalize':' a  b ','uppercase':'a b','lowercase':'A B','words':'a b','reverse':'a b','lines':'b\na','sha256':'abc','json':'{"x":1}'}
        self.assertTrue(set(expected)<=set(ACTIONS))
        for action,value in values.items():self.assertEqual(transform(action,value),expected[action])
    def test_real_chain(self):
        steps=[self.step(),{'tool':'niko-python','action':'uppercase'}]
        with patch('subprocess.run',side_effect=AssertionError('subprocess interdit')),patch('socket.socket',side_effect=AssertionError('socket interdit')):
            r=self.req('/api/run',steps)
        self.assertEqual(r['status'],200);self.assertEqual(r['value']['output'],'BONJOUR NIKO');self.assertEqual(len(r['value']['results']),2)
    def test_persistence(self):
        steps=[self.step()];self.req('/api/workflow',steps);self.req('/api/run',steps)
        b=Bridge(self.temp.name);self.assertEqual(json.loads(b.request('/api/workflow'))['value']['steps'],steps);self.assertEqual(len(json.loads(b.request('/api/status'))['value']['logs']),1)
    def test_empty_saved_workflow(self):
        self.assertEqual(self.req('/api/workflow')['value']['steps'],[]);self.assertEqual(self.req('/api/workflow',[])['status'],200)
    def test_catalogue(self):
        r=self.req('/api/status')['value'];self.assertEqual(len(r['tools']),1);self.assertEqual(len(r['skills']),200);self.assertEqual(sum(t['direct'] for t in r['tools']),1);self.assertFalse(r['docker']);self.assertTrue(r['ready']);self.assertFalse(r['budget']['external_billing_verified'])
    def test_exact_arithmetic_bridge(self):
        with patch('subprocess.run',side_effect=AssertionError('subprocess interdit')),patch('socket.socket',side_effect=AssertionError('socket interdit')):
            for expression,expected in [('2+2','4'),('0,1+0,2','3/10'),('1/3','1/3')]:
                r=json.loads(self.bridge.request('/api/smart/calculate',json.dumps({'expression':expression})))
                self.assertEqual(r['status'],200);self.assertEqual(r['value']['result'],expected);self.assertFalse(r['value']['llm_used'])
        for body in ('{"expression":"1/0"}','{"expression":"2**3"}','{"expression":"2+2","extra":1}','{"expression":null}','{"expression":"2+2","expression":"1+1"}'):
            self.assertEqual(json.loads(self.bridge.request('/api/smart/calculate',body))['status'],400)
    def test_unknown_route(self):self.assertEqual(self.req('/api/shell')['status'],404)
    def test_unknown_action(self):self.assertEqual(self.req('/api/run',[self.step('exec','print(1)')])['status'],400)
    def test_external_engine(self):self.assertEqual(self.req('/api/run',[{'tool':'flowise','action':'start','input':''}])['status'],400)
    def test_invalid_requests(self):
        for body in ('[1]','{','{"steps":[],"x":1}','{"steps":null}'):
            self.assertEqual(json.loads(self.bridge.request('/api/run',body))['status'],400)
    def test_size_bound(self):self.assertEqual(self.req('/api/run',[self.step(value='a'*(LIMIT+1))])['status'],400)
    def test_missing_first_input(self):self.assertEqual(self.req('/api/run',[{'tool':'niko-python','action':'normalize'}])['status'],400)
    def test_step_limit(self):self.assertEqual(self.req('/api/run',[self.step()]*13)['status'],400)
    def test_stop_on_failure(self):
        r=self.req('/api/run',[self.step('json','not JSON'),self.step()])['value'];self.assertFalse(r['ok']);self.assertEqual(len(r['results']),1);self.assertIsNone(r['output'])
    def test_unicode(self):self.assertEqual(self.req('/api/run',[self.step('uppercase','été 🎵')])['value']['output'],'ÉTÉ 🎵')
    def test_busy(self):
        self.bridge.engine.busy=True;self.assertEqual(self.req('/api/run',[self.step()])['status'],409)
    def test_manifest_no_network_permission(self):
        root=ET.parse(ROOT/'app/src/main/AndroidManifest.xml').getroot();self.assertEqual([x.get('{http://schemas.android.com/apk/res/android}name') for x in root.findall('uses-permission')],[]);self.assertEqual(root.find('application').get('{http://schemas.android.com/apk/res/android}usesCleartextTraffic'),'false')
    def test_packaged_assets(self):
        assets=ROOT/'app/src/main/assets';self.assertTrue(all((assets/p).is_file() for p in ['index.html','app.js','style.css','icon.svg','icon-192.png','icon-512.png']));self.assertNotIn('fetch(', (assets/'app.js').read_text());self.assertNotIn('sessionStorage', (assets/'app.js').read_text())
if __name__=='__main__':unittest.main()
