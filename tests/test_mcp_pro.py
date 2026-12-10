import json,sys,tempfile,unittest,subprocess
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
PYROOT=ROOT/'app/src/main/python'
sys.path.insert(0,str(PYROOT))
from mcp_pro import MCPProClient,MCPProServer,VERSION,PAGE
from native_worker import catalog
from studio_pro import catalog as studios
from android_bridge import Bridge

class MCPProTests(unittest.TestCase):
    def test_lifecycle_and_pagination(self):
        s=MCPProServer()
        def req(m,p=None,i=1):
            return s.handle_text(json.dumps({'jsonrpc':'2.0','id':i,'method':m,'params':{} if p is None else p}))
        self.assertEqual(req('tools/list')['error']['code'],-32000)
        self.assertIsNone(s.handle({'jsonrpc':'2.0','method':'notifications/initialized'}))
        self.assertEqual(s.state,'new')
        init=req('initialize',{'protocolVersion':VERSION,'clientInfo':{'name':'test','version':'1'},'capabilities':{}})
        self.assertEqual(init['result']['protocolVersion'],VERSION)
        self.assertIn('resources',init['result']['capabilities'])
        self.assertEqual(req('tools/list')['error']['code'],-32000)
        self.assertIsNone(s.handle({'jsonrpc':'2.0','method':'notifications/initialized'}))
        page=req('tools/list')['result']
        self.assertEqual(len(page['tools']),PAGE)
        found=[];cursors=set()
        while True:
            found.extend(t['name'] for t in page['tools'])
            if 'nextCursor' not in page:break
            cursor=page['nextCursor'];self.assertNotIn(cursor,cursors);cursors.add(cursor)
            page=req('tools/list',{'cursor':cursor})['result']
        self.assertEqual(len(found),212);self.assertEqual(len(set(found)),212)
        self.assertEqual(req('tools/list',{'cursor':'fake'})['error']['code'],-32602)
        self.assertEqual(req('initialize')['error']['code'],-32600)
    def test_all_tools_and_audit(self):
        c=MCPProClient();tools=c.list_tools()
        self.assertEqual(len(tools),212)
        self.assertEqual({t['name'] for t in tools},{t['id'] for t in catalog()}|{'studio.'+t['id'] for t in studios()})
        for item in catalog():
            with self.subTest(tool=item['id']):
                self.assertFalse(c.call(item['id'],{'input':item['example']})['isError'])
        for item in studios():
            with self.subTest(studio=item['id']):
                reply=c.call('studio.'+item['id'],item['example'])
                self.assertFalse(reply['isError']);self.assertEqual(reply['structuredContent'],json.loads(reply['content'][0]['text']))
        self.assertEqual(c.server.calls,212)
        self.assertEqual(len(c.server.audit),32)
        self.assertTrue(all(set(e)=={'sequence','tool','ok','inputSha256'} and len(e['inputSha256'])==64 for e in c.server.audit))
        self.assertTrue(c.call('studio.calculator',{'a':'1','b':'0','operation':'/'})['isError'])
        self.assertFalse(c.server.audit[-1]['ok'])
    def test_security_and_resources(self):
        c=MCPProClient();s=c.server
        for raw in ('{','[1]','NaN','{"jsonrpc":"2.0","method":"ping","method":"tools/call","id":1}','x'*120001):
            self.assertIn('error',s.handle_text(raw))
        for bad in (True,1.5,None,2**53):
            self.assertEqual(s.handle({'jsonrpc':'2.0','method':'ping','id':bad})['error']['code'],-32600)
        with self.assertRaises(ValueError):c.call('shell',{'input':'ls'})
        with self.assertRaises(ValueError):c.call('uppercase',{'input':'x','path':'/etc/passwd'})
        with self.assertRaises(ValueError):c.read('file:///etc/passwd')
        with self.assertRaises(ValueError):c.read('https://example.com')
        self.assertEqual(len(c.resources()),2)
        formats=json.loads(c.read('niko://catalog/formats')['contents'][0]['text'])
        self.assertEqual(formats['summary']['operational'],74)
        self.assertEqual(len(json.loads(c.read('niko://catalog/studios')['contents'][0]['text'])),12)
    def test_stdio(self):
        msgs=[{'jsonrpc':'2.0','id':1,'method':'initialize','params':{'protocolVersion':VERSION,'clientInfo':{'name':'test','version':'1'},'capabilities':{}}},{'jsonrpc':'2.0','method':'notifications/initialized'},{'jsonrpc':'2.0','id':2,'method':'tools/call','params':{'name':'uppercase','arguments':{'input':'Niko'}}}]
        p=subprocess.run([sys.executable,str(PYROOT/'mcp_pro.py')],input='\n'.join(map(json.dumps,msgs))+'\n',capture_output=True,text=True,timeout=15,check=True)
        replies=[json.loads(x) for x in p.stdout.splitlines()]
        self.assertEqual(len(replies),2);self.assertEqual(replies[1]['result']['content'][0]['text'],'NIKO')
    def test_bridge(self):
        with tempfile.TemporaryDirectory() as d:
            b=Bridge(d)
            def req(path,data=None):return json.loads(b.request('/api/mcp-pro/'+path,'' if data is None else json.dumps(data)))
            self.assertEqual(len(req('catalog')['value']['tools']),212)
            r=req('call',{'name':'studio.calculator','arguments':{'a':'0.1','b':'0.2','operation':'+'}})
            self.assertEqual(r['status'],200);self.assertEqual(r['value']['structuredContent']['result']['result'],'0.3')
            self.assertEqual(req('read',{'uri':'file:///etc/passwd'})['status'],400)
            self.assertEqual(req('audit')['value']['calls'],1)
            self.assertFalse(req('audit')['value']['persistent'])
            self.assertEqual(len(json.loads(b.request('/api/mcp/tools'))['value']['tools']),200)
if __name__=='__main__':unittest.main()
