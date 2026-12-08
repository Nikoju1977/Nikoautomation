import json,sys,tempfile,unittest,hashlib
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from android_bridge import Bridge
from mission_graph import MissionGraph
from snapshot import stage_snapshot

class MissionTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=Path(self.tmp.name);self.b=Bridge(self.root/'active')
    def request(self,path,body=None):return json.loads(self.b.request('/api/missions/'+path,json.dumps(body) if body is not None else ''))
    def test_graph_order_and_real_outputs(self):
        nodes=[{'id':'hash','action':'sha256','source':'upper'},{'id':'upper','action':'uppercase','source':'clean','after':['other'],'expected':'NIKO'},{'id':'clean','action':'normalize','input':'  niko  '},{'id':'other','action':'words','input':'a b'}]
        plan=self.request('plan',{'nodes':nodes});self.assertEqual([n['id'] for n in plan['value']],['clean','other','upper','hash']);self.assertEqual(self.request('memory')['value'],[])
        r=self.request('run',{'nodes':nodes})['value'];self.assertTrue(r['ok']);self.assertEqual(r['llm_calls'],0);self.assertEqual(r['results'][-1]['output'],hashlib.sha256(b'NIKO').hexdigest());self.assertTrue(r['results'][2]['expected_checked'])
    def test_failure_stops_and_persists(self):
        nodes=[{'id':'a','action':'uppercase','input':'private sample','expected':'wrong'},{'id':'b','action':'sha256','source':'a'}]
        r=self.request('run',{'nodes':nodes})['value'];self.assertFalse(r['ok']);self.assertEqual(r['skipped'],['b']);self.assertEqual(len(r['results']),1)
        memory=Bridge(self.root/'active').missions.memory();self.assertEqual(memory[0]['failure'],1);self.assertNotIn('private sample',json.dumps(memory));self.assertEqual(memory[0]['success'],0)
    def test_reject_invalid_plans(self):
        a={'id':'a','action':'uppercase','input':'x'}
        for nodes in [[],[a]*13,[a,a],[dict(a,after=['missing'])],[dict(a,after=['a'])],[dict(a,action='shell')],[dict(a,source='a')],[dict(a,input='x'*16001)],[{'id':'a','action':'uppercase','source':'b'},{'id':'b','action':'uppercase','source':'a'}]]:
            with self.subTest(nodes=str(nodes)[:150]):self.assertEqual(self.request('plan',{'nodes':nodes})['status'],400)
        self.assertEqual(self.request('memory')['value'],[])
    def test_backup_carries_memory(self):
        self.request('run',{'nodes':[{'id':'a','action':'words','input':'a b'}]})
        arc=self.root/'safe.zip';self.b.export_snapshot(arc);stage=stage_snapshot(arc,self.root/'recovery');m=MissionGraph(stage/'native-v3.sqlite3').memory();self.assertEqual(m[0]['success'],1)
    def test_repeated_numeric_skill_cache(self):
        nodes=[{'id':'a','action':'stats','input':'[1,2]'},{'id':'b','action':'stats','input':'[1,2]'}];r=self.request('run',{'nodes':nodes})['value'];self.assertTrue(r['ok']);self.assertEqual(self.b.missions.core.stats()['hits'],1)
