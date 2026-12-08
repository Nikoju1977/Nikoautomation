import json, tempfile, pathlib, sys, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from agent_team import AgentTeam, parse_plan, build, audit, KINDS, MAX_HISTORY
from android_bridge import Bridge
class TeamTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup);self.bridge=Bridge(self.temp.name)
    def request(self,path,payload=None):return json.loads(self.bridge.request(path,'' if payload is None else json.dumps(payload)))
    def test_build_all(self):
        for kind in KINDS:
            with self.subTest(kind=kind):
                r=self.request('/api/team/run',{'kind':kind,'prompt':'Studio Niko'})
                self.assertEqual(r['status'],200);self.assertEqual(len(r['value']['journal']),12);self.assertEqual(len(audit(r['value']['html'])),3)
    def test_fusion_integrity_and_atomic_rejection(self):
        import hashlib
        from unittest.mock import patch
        r=self.bridge.team.execute('calculator','Niko')
        self.assertEqual(len({j['role'] for j in r['journal']}),12)
        self.assertEqual(r['fusion']['sha256'],hashlib.sha256(r['html'].encode()).hexdigest())
        self.assertEqual(r['fusion']['mode'],'deterministic')
        before=self.bridge.team.history()
        original=build('calculator','Niko')
        for bad in (original.replace('id="b"','id="a"'),original.replace('for="b"','for="missing"'),original.replace('id="compute"','id="absent"'),original.replace('</body>','<img src="https://example.org/a.png"></body>')):
            with patch('agent_team.build',return_value=bad):
                with self.assertRaises(ValueError):self.bridge.team.execute('calculator','Niko')
            self.assertEqual(self.bridge.team.history(),before)
        edited=self.bridge.team.save_revision(r['id'],1,r['html'].replace('Niko','Niko 2'))
        self.assertNotIn('fusion',edited)
    def test_stage_ownership_and_no_overwrite(self):
        from agent_fusion import StageState
        s=StageState()
        def write(key,value):
            s[key]=value
            return 'ok'
        with self.assertRaises(ValueError):s.run('Sécurité',lambda:write('doc','bad'))
        s.run('Développeur',lambda:write('doc','original'))
        with self.assertRaises(ValueError):s.run('Développeur',lambda:write('doc','overwrite'))
        with self.assertRaises(ValueError):s.run('Structure',lambda:write('doc','overwrite'))
        self.assertEqual(s['doc'],'original')
        with self.assertRaises(ValueError):s.run('Analyste',lambda:'missing artifact')
        with self.assertRaises(ValueError):s.run('Superviseur',lambda:s.run('Intégrité',lambda:'nested'))
    def test_rc14_transactional_stages_and_order(self):
        from agent_fusion import StageState, STAGE_ORDER
        s=StageState(strict=True)
        def fail():
            s['title']='provisoire'
            raise ValueError('failure')
        with self.assertRaises(ValueError):s.run('Analyste',fail)
        with self.assertRaises(KeyError):s['title']
        self.assertEqual(s.completed,())
        with self.assertRaises(ValueError):s.run('Analyste',lambda:'retry')
        out_of_order=StageState(strict=True)
        with self.assertRaises(ValueError):out_of_order.run('Architecte',lambda:'bad order')
        with self.assertRaises(ValueError):out_of_order.run('Analyste',lambda:'blocked')
        t=StageState(strict=True)
        def analyst():
            t['title']='test'
            return 'ok'
        t.run('Analyste',analyst)
        source={'a':['input']}
        def architect():
            t['contract']=source
            return 'ok'
        t.run('Architecte',architect)
        source['a'].append('changed')
        self.assertEqual(t['contract']['a'],('input',))
        with self.assertRaises(TypeError):t['contract']['a']='overwrite'
        self.assertEqual(t.completed,STAGE_ORDER[:2])
        with self.assertRaises(ValueError):t.run('Architecte',architect)
        with self.assertRaises(ValueError):t.run('Développeur',lambda:'blocked')
        r=self.bridge.team.execute('portfolio','RC14')
        self.assertEqual(tuple(j['role'] for j in r['journal']),STAGE_ORDER+('Archiviste',))
    def test_rc14_failed_stage_never_commits_partial_artifact(self):
        from agent_fusion import StageState
        s=StageState()
        def invalid():
            s['doc']='temporary'
            return ''
        with self.assertRaises(ValueError):s.run('Développeur',invalid)
        with self.assertRaises(KeyError):s['doc']
        def valid():
            s['doc']='final'
            return 'ok'
        s.run('Développeur',valid)
        self.assertEqual(s['doc'],'final')
        self.assertEqual(s.completed,('Développeur',))
        with self.assertRaises(ValueError):s.run('Développeur',valid)
    def test_concurrent_revision_conflict(self):
        from concurrent.futures import ThreadPoolExecutor
        from threading import Barrier
        project=self.bridge.team.execute('portfolio','Niko')
        barrier=Barrier(2)
        def edit(suffix):
            team=AgentTeam(self.bridge.team.db)
            candidate=project['html'].replace('Niko','Niko '+suffix)
            barrier.wait(timeout=5)
            try:return ('ok',team.save_revision(project['id'],1,candidate)['html'])
            except ValueError:return ('conflict',None)
        with ThreadPoolExecutor(max_workers=2) as pool:
            outcomes=list(pool.map(edit,['A','B']))
        self.assertEqual(sorted(x[0] for x in outcomes),['conflict','ok'])
        winner=next(x[1] for x in outcomes if x[0]=='ok')
        self.assertEqual(self.bridge.team.get(project['id'])['html'],winner)
        self.assertEqual(self.bridge.team.version(project['id'],1),project['html'])
        self.assertEqual([x['revision'] for x in self.bridge.team.versions(project['id'])],[2,1])
    def test_router(self):
        self.assertEqual(parse_plan(' calculator\n'),'calculator')
        for x in ('unsupported','calculator portfolio','```calculator```','exec',None):
            with self.assertRaises(ValueError):parse_plan(x)
    def test_persistence(self):
        r=self.request('/api/team/run',{'kind':'portfolio','prompt':'Niko'})['value'];self.bridge=Bridge(self.temp.name)
        self.assertEqual(self.request('/api/team/get',{'id':r['id']})['value'],r)
        self.assertEqual(self.request('/api/team/history')['value'][0]['title'],'Niko')
    def test_escape(self):
        s=build('portfolio','<script>alert(1)</script>');self.assertNotIn('<script>alert',s);self.assertIn('&lt;script&gt;',s)
    def test_audit_rejects_external(self):
        for x in ('<script src="https://example.com/x.js"></script>','<script>eval("x")</script>','<iframe></iframe>'):
            with self.assertRaises(ValueError):audit(build('portfolio','safe').replace('</body>',x+'</body>'))
    def test_invalid_requests(self):
        for p in ({'kind':'shell','prompt':'test'},{'kind':'portfolio','prompt':''},{'kind':'portfolio','prompt':'x'*1201},{'kind':'portfolio','prompt':'test','extra':1}):
            self.assertEqual(self.request('/api/team/run',p)['status'],400)
        self.assertEqual(self.request('/api/team/get',{'id':'../../files'})['status'],400)
    def test_history_bound(self):
        for i in range(MAX_HISTORY):self.bridge.team.execute('portfolio',str(i))
        initial=self.bridge.team.history()
        with self.assertRaises(ValueError):self.bridge.team.execute('portfolio','overflow')
        self.assertEqual(self.bridge.team.history(),initial)
        self.assertEqual(len(initial),MAX_HISTORY)
    def test_plan_wire(self):
        j=(ROOT/'app/src/main/java/fr/studioniko/automation/LocalAi.java').read_text();self.assertIn('planning?12:test?32:1900',j);self.assertIn('callAttr("parse_plan",result)',j)
        m=(ROOT/'app/src/main/java/fr/studioniko/automation/MainActivity.java').read_text();self.assertIn('/api/local-ai/plan',m);self.assertIn('Intent.ACTION_CREATE_DOCUMENT',m)
    def test_revision_and_restore(self):
        first=self.bridge.team.execute('calculator','Calculatrice');id=first['id'];original=first['html'];changed=original.replace('Calculatrice','Calculatrice Niko')
        rev=self.request('/api/team/save',{'id':id,'base_revision':1,'html':changed});self.assertEqual(rev['status'],200);self.assertEqual(rev['value']['revision'],2)
        self.assertEqual(self.request('/api/team/save',{'id':id,'base_revision':1,'html':original})['status'],400)
        self.assertEqual(self.request('/api/team/version',{'id':id,'revision':1})['value']['html'],original)
        restored=self.request('/api/team/save',{'id':id,'base_revision':2,'html':original})['value'];self.assertEqual(restored['revision'],3)
        self.bridge=Bridge(self.temp.name);self.assertEqual(self.request('/api/team/get',{'id':id})['value']['html'],original)
        self.assertEqual([x['revision'] for x in self.request('/api/team/versions',{'id':id})['value']],[3,2,1])
    def test_custom_adopt_and_invalid_edit(self):
        doc=build('portfolio','Niko');r=self.request('/api/team/adopt',{'prompt':'Projet IA','html':doc});self.assertEqual(r['status'],200);self.assertEqual(r['value']['kind'],'custom')
        id=r['value']['id'];bad=self.request('/api/team/save',{'id':id,'base_revision':1,'html':'<html>'});self.assertEqual(bad['status'],400)
        self.assertEqual(self.request('/api/team/get',{'id':id})['value']['html'],doc)
    def test_existing_project_migration(self):
        import sqlite3
        r=self.bridge.team.execute('portfolio','Ancien projet');r.pop('revision');id=r['id']
        with sqlite3.connect(self.bridge.team.db) as c:
            c.execute('DELETE FROM team_versions WHERE id=?',(id,));c.execute('UPDATE team_missions SET payload=? WHERE id=?',(json.dumps(r),id))
        self.assertEqual(self.bridge.team.get(id)['revision'],1);self.assertEqual(self.bridge.team.version(id,1),r['html'])
        new=self.bridge.team.save_revision(id,1,r['html'].replace('Ancien projet','Nouveau projet'));self.assertEqual(new['revision'],2);self.assertEqual(self.bridge.team.version(id,1),r['html'])
    def test_revision_limit_no_deletion(self):
        from agent_team import MAX_VERSIONS
        r=self.bridge.team.execute('portfolio','Niko');id=r['id'];doc=r['html']
        for i in range(1,MAX_VERSIONS):self.bridge.team.save_revision(id,i,doc.replace('</body>',f'<!-- {i} --></body>'))
        before=self.bridge.team.versions(id)
        with self.assertRaises(ValueError):self.bridge.team.save_revision(id,MAX_VERSIONS,doc)
        self.assertEqual(before,self.bridge.team.versions(id));self.assertEqual(self.bridge.team.version(id,1),doc)
if __name__=='__main__':unittest.main()
