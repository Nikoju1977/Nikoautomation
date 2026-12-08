import json,pathlib,sys,tempfile,unittest,hashlib
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from smart_debug import diagnose
from agent_team import build,KINDS
from android_bridge import Bridge

class DebugTests(unittest.TestCase):
    def test_builders(self):
        for kind in KINDS:
            with self.subTest(kind=kind):
                r=diagnose(build(kind,'Niko'))
                self.assertEqual(r['status'],'no_static_findings',r)
                self.assertFalse(r['saved'])
                self.assertEqual(r['verification'],'static-only')
    def test_reference_positions(self):
        source='<html>\n<head></head>\n<body>\n<label for="gone">a</label>\n<input id="a"><input id="a">\n<a href="#none">x</a><img src="x">\n<input list="a" aria-describedby="gone">\n</body></html>'
        r=diagnose(source)
        findings=r['findings']
        self.assertEqual(r['errors'],4,r)
        self.assertEqual(r['warnings'],2,r)
        self.assertIn(('missing_reference',4),[(x['code'],x['line']) for x in findings])
        self.assertIn(('duplicate_id',5),[(x['code'],x['line']) for x in findings])
        self.assertEqual(r['sha256'],hashlib.sha256(source.encode()).hexdigest())
    def test_no_script_execution(self):
        doc=build('portfolio','Niko').replace('</body>','<script>throw new Error("<input id=x>");</script></body>')
        with patch('subprocess.run',side_effect=AssertionError('execution')),patch('socket.socket',side_effect=AssertionError('network')):
            r=diagnose(doc)
        self.assertEqual(r['scripts'],1)
        self.assertEqual(r['ids'],1)
        self.assertEqual(r['total'],0)
    def test_bounds_and_truncation(self):
        r=diagnose('<html><body>'+'<img>'*120+'</body></html>')
        self.assertEqual(r['warnings'],120)
        self.assertEqual(len(r['findings']),100)
        self.assertTrue(r['truncated'])
        for bad in (None,'x'*80001,'\x00'):
            with self.assertRaises(ValueError):diagnose(bad)
    def test_bridge_read_only(self):
        with tempfile.TemporaryDirectory() as d:
            b=Bridge(d);p=b.team.execute('calculator','Niko')
            payload={'html':p['html'].replace('for="b"','for="missing"')}
            r=json.loads(b.request('/api/team/debug',json.dumps(payload)))
            self.assertEqual(r['status'],200)
            self.assertEqual(r['value']['errors'],1)
            self.assertEqual(b.team.get(p['id']),p)
            self.assertEqual(len(b.team.versions(p['id'])),1)
            self.assertEqual(json.loads(b.request('/api/team/debug','{"html":"x","extra":1}'))['status'],400)
if __name__=='__main__':unittest.main()
