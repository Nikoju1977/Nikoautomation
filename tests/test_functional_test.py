import json,pathlib,sys,tempfile,unittest,hashlib
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from functional_test import functional_plan,COUNTS
from android_bridge import Bridge

class FunctionalTests(unittest.TestCase):
    def test_exact_documents_and_rejection(self):
        with tempfile.TemporaryDirectory() as d:
            bridge=Bridge(d)
            for kind,count in COUNTS.items():
                p=bridge.team.execute(kind,'Niko')
                plan=functional_plan(p)
                self.assertEqual(plan['expected'],count)
                self.assertEqual(plan['sha256'],hashlib.sha256(p['html'].encode()).hexdigest())
                self.assertEqual(plan['html'],p['html'])
                result=json.loads(bridge.request('/api/team/functional-plan',json.dumps({'id':p['id']})))
                self.assertEqual(result['status'],200)
                self.assertEqual(result['value'],plan)
                self.assertEqual(bridge.team.get(p['id']),p)
                bridge.team.save_revision(p['id'],1,p['html'].replace('Niko','Niko modifié'))
                self.assertEqual(json.loads(bridge.request('/api/team/functional-plan',json.dumps({'id':p['id']})))['status'],400)
            custom=bridge.team.adopt('Custom',bridge.team.execute('portfolio','Niko')['html'])
            with self.assertRaises(ValueError):functional_plan(custom)
if __name__=='__main__':unittest.main()
