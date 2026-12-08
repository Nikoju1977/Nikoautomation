import json,pathlib,sys,tempfile,unittest
from unittest.mock import patch
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/python'))
from smart_core import SmartCore,direct_route
from android_bridge import Bridge
class SmartTests(unittest.TestCase):
    def test_route_never_executes(self):
        self.assertEqual(direct_route('stats')['action'],'stats')
        self.assertTrue(direct_route('stats')['requires_confirmation'])
        self.assertIsNone(direct_route('calculate stats and delete files')['action'])
        self.assertIsNone(direct_route('shell')['action'])
    def test_cache(self):
        c=SmartCore();v=c.run('stats','[1,2]')
        with patch('smart_core.transform',side_effect=AssertionError('recomputed')):
            self.assertEqual(c.run('stats','[1,2]'),v)
        self.assertEqual(c.stats()['hits'],1)
        for i in range(20):c.run('stats',json.dumps([i,i+1]))
        self.assertEqual(c.stats()['cached'],16)
    def test_no_sensitive_cache_or_errors(self):
        c=SmartCore();c.run('uppercase','secret');c.run('uppercase','secret')
        with self.assertRaises(ValueError):c.run('stats','invalid')
        self.assertEqual(c.stats()['cached'],0);self.assertEqual(c.stats()['failures'],1)
    def test_bridge(self):
        with tempfile.TemporaryDirectory() as d:
            b=Bridge(d);q=lambda path,body=None:json.loads(b.request(path,'' if body is None else json.dumps(body)))
            self.assertEqual(q('/api/smart/route',{'prompt':'stats'})['value']['action'],'stats')
            self.assertEqual(q('/api/smart/route',{'prompt':'stats','extra':1})['status'],400)
            steps={'steps':[{'tool':'niko-python','action':'stats','input':'[1,2]'}]}
            self.assertEqual(q('/api/run',steps)['value']['output'],q('/api/run',steps)['value']['output'])
            self.assertEqual(q('/api/status')['value']['smart']['hits'],1)
            self.assertEqual(json.loads(Bridge(d).request('/api/status'))['value']['smart']['hits'],0)
