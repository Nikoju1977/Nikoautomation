import json,hashlib,pathlib,sys,tempfile,unittest,zipfile
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/python'))
from android_bridge import Bridge
from snapshot import create_snapshot,stage_snapshot
class SnapshotTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.p=pathlib.Path(self.tmp.name);self.root=self.p/'app';self.b=Bridge(self.root)
        self.project=self.b.team.execute('portfolio','Niko')
        self.steps=[{'tool':'niko-python','action':'uppercase','input':'Niko'}];self.b.engine.save(self.steps)
        self.ident='a'*32;d=self.root/'inbox'/self.ident;d.mkdir();raw=b'abc';(d/'payload').write_bytes(raw);(d/'meta').write_text('test.txt\ntext/plain\n3\n'+hashlib.sha256(raw).hexdigest()+'\n')
        self.archive=self.p/'snapshot.zip'
    def test_roundtrip(self):
        self.assertEqual(create_snapshot(self.root,self.archive)['entries'],4)
        stage=stage_snapshot(self.archive,self.p/'staging');b=Bridge(stage)
        self.assertEqual(b.team.get(self.project['id']),self.project);self.assertEqual(b.engine.saved()['steps'],self.steps);self.assertEqual(b.inbox.read(self.ident)['text'],'abc')
        b.engine.save([]);self.assertEqual(self.b.engine.saved()['steps'],self.steps)
    def test_verify_does_not_activate(self):
        create_snapshot(self.root,self.archive)
        report=json.loads(self.b.verify_snapshot(self.archive))
        self.assertEqual(report,{'documents':1,'activated':False})
        self.assertEqual(self.b.engine.saved()['steps'],self.steps)
        self.assertEqual(list(self.root.glob('niko-verify-*')),[])
        self.archive.write_bytes(b'not a zip')
        with self.assertRaises(zipfile.BadZipFile):self.b.verify_snapshot(self.archive)
        self.assertEqual(list(self.root.glob('niko-verify-*')),[])
        self.assertEqual(self.b.engine.saved()['steps'],self.steps)
    def test_corrupt_payload(self):
        (self.root/'inbox'/self.ident/'payload').write_bytes(b'xyz')
        with self.assertRaises(ValueError):create_snapshot(self.root,self.archive)
    def test_path_traversal(self):
        with zipfile.ZipFile(self.archive,'w') as z:z.writestr('../escape','bad');z.writestr('manifest.json','{}')
        with self.assertRaises(ValueError):stage_snapshot(self.archive,self.p/'staging')
        self.assertFalse((self.p/'escape').exists());self.assertEqual(list((self.p/'staging').iterdir()),[])
    def test_tampering(self):
        create_snapshot(self.root,self.archive)
        with zipfile.ZipFile(self.archive) as z:data={n:z.read(n) for n in z.namelist()}
        data['inbox/'+self.ident+'/payload']=b'xyz'
        with zipfile.ZipFile(self.archive,'w') as z:
            for n,v in data.items():z.writestr(n,v)
        with self.assertRaises(ValueError):stage_snapshot(self.archive,self.p/'staging')
