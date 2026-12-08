import hashlib,json,pathlib,sys,tempfile,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from android_bridge import Bridge
from file_inbox import FileInbox

class InboxTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=pathlib.Path(self.tmp.name);self.bridge=Bridge(self.root);self.inbox=FileInbox(self.root/'inbox')
    def deposit(self,ident,raw,name='note.txt',mime='text/plain'):
        d=self.root/'inbox'/ident;d.mkdir();(d/'payload').write_bytes(raw);(d/'meta').write_text(f'{name}\n{mime}\n{len(raw)}\n{hashlib.sha256(raw).hexdigest()}\n',encoding='utf-8');return d
    def test_inventory_and_read(self):
        ident='a'*32;raw='Niko\nÉtude cinéma'.encode();self.deposit(ident,raw)
        docs=self.inbox.list();self.assertEqual(len(docs),1);self.assertEqual(docs[0]['sha256'],hashlib.sha256(raw).hexdigest());self.assertEqual(self.inbox.read(ident)['text'],raw.decode())
        self.assertEqual(FileInbox(self.root/'inbox').read(ident)['text'],raw.decode())
    def test_binary_and_large_preserved(self):
        for ident,raw in [('a'*32,b'\0\xff'),('b'*32,b'a'*16001)]:
            d=self.deposit(ident,raw)
            with self.assertRaises(ValueError):self.inbox.read(ident)
            self.assertEqual((d/'payload').read_bytes(),raw)
    def test_path_traversal_and_metadata(self):
        d=self.deposit('c'*32,b'abc');(d/'payload').write_bytes(b'changed')
        for ident in ('../etc/passwd','/etc/passwd','c'*32):
            with self.assertRaises(ValueError):self.inbox.read(ident)
        self.assertEqual(self.inbox.list(),[])
    def test_symlink_and_pending_ignored(self):
        d=self.deposit('d'*32,b'abc');(d/'payload').unlink();other=self.root/'other';other.write_bytes(b'abc');(d/'payload').symlink_to(other)
        (self.root/'inbox'/'.pending-test').mkdir();self.assertEqual(self.inbox.list(),[])
    def test_search_and_bridge_workflow(self):
        ident='e'*32;self.deposit(ident,'Bonjour\nCinéma NIKO'.encode());self.assertEqual(self.inbox.search('NIKO')[0]['line'],2)
        reply=json.loads(self.bridge.request('/api/inbox/read',json.dumps({'id':ident})));self.assertEqual(reply['status'],200)
        run=json.loads(self.bridge.request('/api/run',json.dumps({'steps':[{'tool':'niko-python','action':'uppercase','input':reply['value']['text']}]})));self.assertEqual(run['value']['output'],'BONJOUR\nCINÉMA NIKO')
        self.assertEqual(json.loads(self.bridge.request('/api/inbox/read','{"id":"../a"}'))['status'],400)
    def test_same_size_corruption_rejected(self):
        d=self.deposit('1'*32,b'abc');(d/'payload').write_bytes(b'def')
        with self.assertRaises(ValueError):self.inbox.read('1'*32)
    def test_search_limit(self):
        self.deposit('f'*32,b'Niko\n'*50);self.assertEqual(len(self.inbox.search('niko')),20)
        with self.assertRaises(ValueError):self.inbox.search('')
