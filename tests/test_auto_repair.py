import json, tempfile, pathlib, sys, unittest, hashlib
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from agent_team import build, audit
from auto_repair import propose
from android_bridge import Bridge

class RepairTests(unittest.TestCase):
    def setUp(self):
        self.doc=build('calculator','Niko')
    def test_clean(self):
        r=propose(self.doc,audit)
        self.assertEqual(r['status'],'clean')
        self.assertEqual(r['candidate'],self.doc)
        self.assertEqual(r['changes'],[])
    def test_missing_metadata(self):
        source=self.doc.replace('<!doctype html>','').replace('<meta charset="utf-8">','').replace('<meta name="viewport" content="width=device-width,initial-scale=1">','')
        r=propose(source,audit)
        self.assertEqual(r['status'],'proposed')
        self.assertEqual(r['candidate'],self.doc)
        self.assertEqual(len(r['changes']),3)
        self.assertEqual(r['before_sha256'],hashlib.sha256(source.encode()).hexdigest())
        self.assertEqual(r['after_sha256'],hashlib.sha256(self.doc.encode()).hexdigest())
        self.assertEqual(propose(r['candidate'],audit)['status'],'clean')
    def test_markdown(self):
        self.assertEqual(propose(' '+chr(96)*3+'html\n'+self.doc+'\n'+chr(96)*3+' ',audit)['candidate'],self.doc)
    def test_blocked(self):
        for bad in ('<html>',self.doc.replace('</body>','<script>eval("x")</script></body>'),self.doc.replace('</head>','<meta name="viewport"></head>'),self.doc.replace('<head>','<head><head>'),self.doc.replace('</body>','<iframe></iframe></body>')):
            with self.subTest(bad=bad[:50]):
                r=propose(bad,audit);self.assertEqual(r['status'],'blocked');self.assertIsNone(r['candidate']);self.assertFalse(r['saved'])
    def test_no_script_rewrite(self):
        source=self.doc.replace('</script>','const example="<head>";</script>')
        r=propose(source,audit)
        self.assertEqual(r['candidate'],source)
    def test_rc16_multiline_source_offsets(self):
        from auto_repair import inspect
        source=self.doc.replace('<head>','\n<head>\n').replace('<body>','\n<body>\n')
        info=inspect(source)
        self.assertEqual(info.heads,[source.index('<head>')+len('<head>')])
        self.assertEqual(info.body_start,source.index('<body>'))
        self.assertEqual(propose(source,audit)['status'],'clean')
        missing=source.replace('<meta charset="utf-8">','')
        r=propose(missing,audit)
        self.assertEqual(r['status'],'proposed',r['findings'])
        self.assertTrue(r['body_preserved'])
        self.assertEqual(r['candidate'][r['candidate'].index('<body>'):],source[source.index('<body>'):])
    def test_rc16_ambiguous_documents(self):
        for bad in (
            self.doc.replace('id="b"','id="a"'),
            self.doc.replace('for="b"','for="missing"'),
            self.doc.replace('id="a"','id="a" id="other"'),
            self.doc.replace('<body>','<body><body>'),
            self.doc.replace('</head>',''),
            self.doc.replace('<head>','<head></head><head>'),
            self.doc.replace('</body>','</body></body>'),
            self.doc.replace('<meta charset="utf-8">','').replace('</body>','<meta charset="utf-8"></body>')):
            with self.subTest(bad=bad[:100]):
                r=propose(bad,audit)
                self.assertEqual(r['status'],'blocked')
                self.assertIsNone(r['candidate'])
                self.assertFalse(r['body_preserved'])
                self.assertFalse(r['saved'])
    def test_rc16_body_integrity_and_idempotence(self):
        from unittest.mock import patch
        source=self.doc.replace('<!doctype html>','').replace('<meta charset="utf-8">','')
        r=propose(source,audit)
        self.assertEqual(r['status'],'proposed')
        self.assertTrue(r['body_preserved'])
        self.assertEqual(r['verification'],'static-only')
        self.assertEqual(r['candidate'].split('<body>',1)[1],source.split('<body>',1)[1])
        self.assertEqual(propose(r['candidate'],audit)['status'],'clean')
        from local_document import validate_html
        def tampered(doc):
            normalized=validate_html(doc)
            return normalized.replace('value="12"','value="99"') if doc.startswith('<!doctype html>') else normalized
        with patch('auto_repair.validate_html',side_effect=tampered):
            blocked=propose(source,audit)
        self.assertEqual(blocked['status'],'blocked')
        self.assertIsNone(blocked['candidate'])
    def test_bridge_never_saves(self):
        with tempfile.TemporaryDirectory() as d:
            bridge=Bridge(d);project=bridge.team.execute('calculator','Niko')
            source=project['html'].replace('<!doctype html>','')
            r=json.loads(bridge.request('/api/team/repair',json.dumps({'html':source})))
            self.assertEqual(r['status'],200)
            self.assertEqual(r['value']['status'],'proposed')
            self.assertEqual(bridge.team.get(project['id']),project)
            self.assertEqual(len(bridge.team.versions(project['id'])),1)
            for x in ({'html':None},{'html':'x'*80001},{'html':source,'extra':True}):
                self.assertEqual(json.loads(bridge.request('/api/team/repair',json.dumps(x)))['status'],400)
