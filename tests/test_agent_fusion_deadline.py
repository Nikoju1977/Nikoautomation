import pathlib
import sys
import unittest
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/python'))
from agent_fusion import run_fusion
from agent_team import KINDS, build, audit

class FusionDeadlineTests(unittest.TestCase):
    def test_normal_mission(self):
        title,doc,journal,digest=run_fusion('portfolio','Niko',KINDS,build,audit,clock=lambda:0)
        self.assertEqual(len(journal),11)
        self.assertEqual(title,'Niko')
    def test_expired_before_stage(self):
        ticks=iter([0,31])
        with self.assertRaisesRegex(ValueError,'Budget temporel'):
            run_fusion('portfolio','Niko',KINDS,build,audit,clock=lambda:next(ticks))
    def test_expired_after_stage(self):
        ticks=iter([0,0,31])
        with self.assertRaisesRegex(ValueError,'Budget temporel'):
            run_fusion('portfolio','Niko',KINDS,build,audit,clock=lambda:next(ticks))
    def test_invalid_budget(self):
        for value in (0,-1,float('nan'),float('inf'),True):
            with self.assertRaises(ValueError):
                run_fusion('portfolio','Niko',KINDS,build,audit,max_seconds=value)

if __name__=='__main__':
    unittest.main()
