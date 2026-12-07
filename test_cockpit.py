import json, threading, unittest, urllib.request, urllib.error
from unittest.mock import patch
from types import SimpleNamespace
from server import Cockpit, make_server

class CockpitTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.c=Cockpit(); cls.server=make_server('127.0.0.1',0,'local-test-token',cls.c); cls.thread=threading.Thread(target=cls.server.serve_forever,daemon=True);cls.thread.start(); cls.url=f'http://127.0.0.1:{cls.server.server_port}'
    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown();cls.server.server_close();cls.thread.join()
    def request(self,path,body=None,token='local-test-token',origin=None):
        headers={'Authorization':'Bearer '+token}
        if body is not None: headers['Content-Type']='application/json'
        if origin: headers['Origin']=origin
        req=urllib.request.Request(self.url+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
        try:
            with urllib.request.urlopen(req,timeout=10) as r: return r.status,r.read()
        except urllib.error.HTTPError as e:return e.code,e.read()
    def test_static(self):
        for f in ('/','/app.js','/style.css','/manifest.json','/sw.js','/icon-192.png','/icon-512.png'):
            self.assertEqual(self.request(f)[0],200)
        self.assertEqual(self.request('/server.py')[0],404)
    def test_auth(self):
        self.assertEqual(self.request('/api/status',token='bad')[0],401)
        self.assertEqual(self.request('/api/run',{'steps':[]},token='bad')[0],401)
    def test_catalogue(self):
        code,raw=self.request('/api/status'); self.assertEqual(code,200); data=json.loads(raw); self.assertEqual(len(data['tools']),10);self.assertEqual(sum(t['direct'] for t in data['tools']),5);self.assertFalse(data['budget']['external_billing_verified'])
    def test_invalid_steps(self):
        for steps in ([],[{'tool':'flowise','action':'fetch'}],[{'tool':'sim','action':'start'}],[{'tool':'flowise; echo x','action':'start'}],[{'tool':[],'action':'start'}],[{'tool':'flowise','action':'start','extra':1}]):
            self.assertEqual(self.request('/api/run',{'steps':steps})[0],400)
    def test_cross_origin(self):
        self.assertEqual(self.request('/api/run',{'steps':[]},origin='https://example.invalid')[0],403)
    def test_missing_docker_no_subprocess(self):
        c=Cockpit()
        with patch('server.shutil.which',return_value=None),patch('server.subprocess.run') as run:
            r=c.execute([{'tool':'flowise','action':'start'},{'tool':'flowise','action':'stop'}]); self.assertFalse(r['ok']);self.assertEqual(len(r['results']),1);run.assert_not_called();self.assertIn('Docker absent',r['results'][0]['output'])
    def test_busy(self):
        c=Cockpit();c.busy=True
        with self.assertRaises(RuntimeError):c.execute([{'tool':'flowise','action':'start'}])
    def test_stop_on_failure_mock(self):
        c=Cockpit();status={'docker':True,'error':None,'tools':[{'id':'flowise','state':'actif'}]}
        with patch.object(c,'status',return_value=status),patch('server.subprocess.run',return_value=SimpleNamespace(returncode=1,stdout='',stderr='test failure')) as run:
            r=c.execute([{'tool':'flowise','action':'test'},{'tool':'flowise','action':'stop'}]);self.assertFalse(r['ok']);self.assertEqual(run.call_count,1);self.assertFalse(c.busy)
    def test_success_mock(self):
        c=Cockpit();status={'docker':True,'error':None,'tools':[{'id':'flowise','state':'actif'}]}
        with patch.object(c,'status',return_value=status),patch('server.subprocess.run',return_value=SimpleNamespace(returncode=0,stdout='OK',stderr='')) as run:
            r=c.execute([{'tool':'flowise','action':'test'},{'tool':'flowise','action':'stop'}]);self.assertTrue(r['ok']);self.assertEqual(run.call_count,2);self.assertEqual(len(c.logs),2);self.assertFalse(c.busy)
if __name__=='__main__':unittest.main()
