import hashlib,json,pathlib,sqlite3,sys,tempfile,unittest,zipfile
from contextlib import closing
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from android_bridge import Bridge
from recovery import active_workspace,status,prepare_recovery,select_workspace,RECOVERED
from snapshot import create_snapshot

class RecoveryTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=pathlib.Path(self.temp.name);self.base=self.root/'base'
        self.b=Bridge(self.base);self.project=self.b.team.execute('portfolio','Niko')
        self.note=self.b.knowledge.add(self.project['id'],'Mémoire','Projet local')
        self.steps=[{'tool':'niko-python','action':'uppercase','input':'Niko'}]
        self.b.engine.save(self.steps);self.b.engine.execute(self.steps)
        self.ident='a'*32;d=self.base/'inbox'/self.ident;d.mkdir()
        (d/'payload').write_bytes(b'abc')
        (d/'meta').write_text('test.txt\ntext/plain\n3\n'+hashlib.sha256(b'abc').hexdigest()+'\n')
        self.archive=self.root/'snapshot.zip';create_snapshot(self.base,self.archive)
    def test_isolated_restore_and_rollback(self):
        self.b.engine.save([])
        self.assertEqual(active_workspace(self.base),str(self.base))
        report=json.loads(self.b.prepare_recovery(self.base,self.archive))
        self.assertEqual(report['documents'],1);self.assertEqual(report['projects'],1);self.assertEqual(report['notes'],1);self.assertFalse(report['activated'])
        self.assertEqual(self.b.engine.saved()['steps'],[])
        self.assertTrue(status(self.base)['recoveryAvailable'])
        restored=json.loads(self.b.select_recovery(self.base,'recovered'));self.assertEqual(restored['active'],'recovered')
        b=Bridge(active_workspace(self.base));self.assertEqual(b.team.get(self.project['id']),self.project)
        self.assertEqual(b.knowledge.search('Projet local')['matched'],1)
        self.assertEqual(b.engine.saved()['steps'],self.steps);self.assertEqual(b.inbox.read(self.ident)['text'],'abc')
        b.engine.save([{'tool':'niko-python','action':'lowercase','input':'ABC'}])
        select_workspace(self.base,'original')
        self.assertEqual(Bridge(active_workspace(self.base)).engine.saved()['steps'],[])
        select_workspace(self.base,'recovered')
        self.assertEqual(Bridge(active_workspace(self.base)).engine.saved()['steps'][0]['action'],'lowercase')
        with self.assertRaises(ValueError):prepare_recovery(self.base,self.archive)
    def test_reject_unknown_schema(self):
        with closing(sqlite3.connect(self.base/'team.sqlite3')) as c,c:
            c.execute('CREATE TABLE hostile (x TEXT)')
        create_snapshot(self.base,self.archive)
        with self.assertRaises(ValueError):prepare_recovery(self.base,self.archive)
        self.assertFalse((self.base/RECOVERED).exists());self.assertEqual(active_workspace(self.base),str(self.base))
    def test_reject_invalid_workflow(self):
        with closing(sqlite3.connect(self.base/'native-v3.sqlite3')) as c,c:
            c.execute('UPDATE workflow SET steps=? WHERE id=1',(json.dumps([{'tool':'shell','action':'exec','input':'ls'}]),))
        create_snapshot(self.base,self.archive)
        with self.assertRaises(ValueError):prepare_recovery(self.base,self.archive)
        self.assertFalse(status(self.base)['recoveryAvailable'])
    def test_reject_forged_hash_or_marker(self):
        with zipfile.ZipFile(self.archive) as z:entries={n:z.read(n) for n in z.namelist()}
        entries['inbox/'+self.ident+'/payload']=b'xyz'
        with zipfile.ZipFile(self.archive,'w') as z:
            for n,v in entries.items():z.writestr(n,v)
        with self.assertRaises(ValueError):prepare_recovery(self.base,self.archive)
        with self.assertRaises(ValueError):select_workspace(self.base,'recovered')
        self.assertEqual(active_workspace(self.base),str(self.base))
        (self.base/'workspace-selection').write_text('../elsewhere\n')
        with self.assertRaises(ValueError):active_workspace(self.base)
        self.assertTrue((self.base/'team.sqlite3').exists())
if __name__=='__main__':unittest.main()
