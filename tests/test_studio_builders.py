import pathlib,sys,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from agent_team import KINDS,build,audit
from agent_fusion import CONTRACTS
from functional_test import COUNTS,functional_plan
from studio_builders import KINDS as NEW_KINDS
from smart_debug import diagnose
class StudioTests(unittest.TestCase):
    def test_catalogue_consistency(self):
        self.assertEqual(len(KINDS),12)
        self.assertEqual(len(NEW_KINDS),8)
        self.assertEqual(set(KINDS),set(CONTRACTS))
        self.assertEqual(set(KINDS),set(COUNTS))
        self.assertEqual(sum(COUNTS.values()),41)
        for kind in KINDS:
            with self.subTest(kind=kind):
                doc=build(kind,'Niko')
                self.assertEqual(diagnose(doc)['errors'],0)
                self.assertEqual(len(audit(doc)),3)
                plan=functional_plan({'kind':kind,'title':'Niko','html':doc})
                self.assertEqual(plan['expected'],COUNTS[kind])
                self.assertIn('value="'+kind+'"',(ROOT/'app/src/main/assets/index.html').read_text())
if __name__=='__main__':unittest.main()
