import json
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from cognitive_engine import CognitiveEngine, TTL_SECONDS
from android_bridge import Bridge

class CognitiveTests(unittest.TestCase):
    def setUp(self):
        self.now=0
        self.engine=CognitiveEngine(clock=lambda:self.now)

    def test_suggest(self):
        self.assertEqual(self.engine.suggest('uppercase')['choices'],['uppercase'])
        self.assertTrue(self.engine.suggest('uppercase')['requires_confirmation'])

    def test_bound_plan_single_use(self):
        actions=['normalize','uppercase']
        plan=self.engine.prepare(actions,'  bonjour   Niko  ')
        actions[1]='lowercase'
        self.assertEqual(self.engine.execute(plan['token'])['output'],'BONJOUR NIKO')
        with self.assertRaises(ValueError):self.engine.execute(plan['token'])

    def test_expiry_cancel_replace(self):
        p=self.engine.prepare(['uppercase'],'a')
        self.now=TTL_SECONDS
        with self.assertRaises(ValueError):self.engine.execute(p['token'])
        p=self.engine.prepare(['uppercase'],'a')
        q=self.engine.prepare(['lowercase'],'B')
        with self.assertRaises(ValueError):self.engine.execute(p['token'])
        self.engine.cancel()
        with self.assertRaises(ValueError):self.engine.execute(q['token'])

    def test_reject_unknown_and_limits(self):
        for actions in ([],['shell'],['uppercase']*7,[{}], 'uppercase'):
            with self.assertRaises(ValueError):self.engine.prepare(actions,'abc')
        with self.assertRaises(ValueError):self.engine.prepare(['uppercase'],'x'*16001)

    def test_failure_stops_and_does_not_expose_input(self):
        p=self.engine.prepare(['uppercase','lowercase','words'],'secret')
        with patch('cognitive_engine.transform',side_effect=['SECRET',ValueError('secret')]) as f:
            r=self.engine.execute(p['token'])
        self.assertEqual(f.call_count,2)
        self.assertFalse(r['ok'])
        self.assertIsNone(r['output'])
        self.assertNotIn('secret',json.dumps(r).lower())
        with self.assertRaises(ValueError):self.engine.execute(p['token'])

    def test_bridge(self):
        with tempfile.TemporaryDirectory() as root:
            bridge=Bridge(root)
            def req(path,data=None):
                return json.loads(bridge.request('/api/cognitive/'+path,'' if data is None else json.dumps(data)))
            self.assertEqual(req('execute',{'token':'0'*32})['status'],400)
            p=req('prepare',{'actions':['normalize','uppercase'],'input':'  hello  '})
            self.assertEqual(p['status'],200)
            self.assertEqual(req('execute',{'token':p['value']['token']})['value']['output'],'HELLO')
            self.assertEqual(req('execute',{'token':p['value']['token']})['status'],400)
            self.assertEqual(req('prepare',{'actions':['shell'],'input':'x'})['status'],400)
