import json, pathlib, sys, unittest, subprocess
ROOT=pathlib.Path(__file__).resolve().parents[1]
PYROOT=ROOT/'app/src/main/python'
sys.path.insert(0,str(PYROOT))
from mcp_local import MCPServer,LocalMCPClient,VERSION
from native_worker import catalog
from android_bridge import Bridge
import tempfile
class MCPTests(unittest.TestCase):
    def test_lifecycle_and_permissions(self):
        s=MCPServer();r=lambda m,p={},i=1:s.handle({'jsonrpc':'2.0','method':m,'params':p,'id':i})
        self.assertIn('error',r('tools/list'))
        self.assertEqual(r('initialize',{'protocolVersion':VERSION,'capabilities':{},'clientInfo':{'name':'test','version':'1'}})['result']['protocolVersion'],VERSION)
        self.assertIn('error',r('tools/list'));self.assertIsNone(s.handle({'jsonrpc':'2.0','method':'notifications/initialized'}))
        self.assertEqual(len(r('tools/list')['result']['tools']),200)
        self.assertEqual(r('tools/call',{'name':'shell','arguments':{'input':'ls'}})['error']['code'],-32602)
        self.assertEqual(r('tools/call',{'name':'stats','arguments':{'input':'[1,2]','path':'/etc/passwd'}})['error']['code'],-32602)
        self.assertEqual(r('resources/read',{'uri':'file:///etc/passwd'})['error']['code'],-32601)
    def test_every_tool(self):
        c=LocalMCPClient()
        for s in catalog():
            with self.subTest(s=s['id']):self.assertFalse(c.call(s['id'],s['example'])['isError'])
        self.assertTrue(c.call('stats','bad')['isError'])
        self.assertEqual(json.loads(c.call('stats','[2,4,6,8]')['content'][0]['text'])['mean'],5)
    def test_parse(self):
        s=MCPServer()
        for v in ['{','[1]','NaN','x'*120001]:self.assertIn('error',s.handle_text(v))
    def test_stdio(self):
        requests=[{'jsonrpc':'2.0','id':1,'method':'initialize','params':{'protocolVersion':VERSION,'capabilities':{},'clientInfo':{'name':'test','version':'1'}}},{'jsonrpc':'2.0','method':'notifications/initialized'},{'jsonrpc':'2.0','id':2,'method':'tools/list'},{'jsonrpc':'2.0','id':3,'method':'tools/call','params':{'name':'uppercase','arguments':{'input':'Niko'}}}]
        p=subprocess.run([sys.executable,str(PYROOT/'mcp_local.py')],input='\n'.join(map(json.dumps,requests))+'\n',capture_output=True,text=True,timeout=10,check=True)
        out=[json.loads(line) for line in p.stdout.splitlines()];self.assertEqual(len(out),3);self.assertEqual(len(out[1]['result']['tools']),200);self.assertEqual(out[2]['result']['content'][0]['text'],'NIKO')
    def test_android_bridge(self):
        with tempfile.TemporaryDirectory() as d:
            b=Bridge(d);self.assertEqual(len(json.loads(b.request('/api/mcp/tools'))['value']['tools']),200)
            self.assertEqual(json.loads(b.request('/api/mcp/call',json.dumps({'name':'uppercase','input':'Niko'})))['value']['content'][0]['text'],'NIKO')
            self.assertEqual(json.loads(b.request('/api/mcp/call',json.dumps({'name':'exec','input':'ls'})))['status'],400)
