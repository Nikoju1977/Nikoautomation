import bz2,csv,gzip,hashlib,io,json,lzma,stat,sys,tarfile,tempfile,unittest,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from data_archive_engine import extract,TOTAL
from file_inbox import FileInbox
from android_bridge import Bridge

def make_zip(name='folder/test.txt',raw=b'Niko archive\n',link=False):
    b=io.BytesIO()
    with zipfile.ZipFile(b,'w',zipfile.ZIP_DEFLATED) as z:
        info=zipfile.ZipInfo(name);info.create_system=3
        info.external_attr=((stat.S_IFLNK if link else stat.S_IFREG)|0o644)<<16
        info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,raw)
    return b.getvalue()
def make_tar(name='folder/test.txt',raw=b'Niko archive\n',link=False):
    b=io.BytesIO()
    with tarfile.open(fileobj=b,mode='w',format=tarfile.USTAR_FORMAT) as t:
        i=tarfile.TarInfo(name);i.size=len(raw)
        if link:i.type=tarfile.SYMTYPE;i.linkname='elsewhere';i.size=0
        t.addfile(i,io.BytesIO(raw))
    return b.getvalue()
class DataArchive(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.root=Path(self.temp.name);self.inbox=FileInbox(self.root/'inbox');self.n=0
    def tearDown(self):self.temp.cleanup()
    def deposit(self,raw,fmt):
        self.n+=1;ident=f'{self.n:032x}';folder=self.inbox.root/ident;folder.mkdir()
        (folder/'payload').write_bytes(raw)
        (folder/'meta').write_text(f'fixture.{fmt}\napplication/octet-stream\n{len(raw)}\n{hashlib.sha256(raw).hexdigest()}\n')
        return ident
    def run_format(self,raw,fmt):
        ident=self.deposit(raw,fmt);r=extract(self.inbox,ident,fmt)
        self.assertFalse(r['truncated']);self.assertTrue(r['originalPreserved']);self.assertEqual(r['sourceSha256'],hashlib.sha256(raw).hexdigest())
        self.assertEqual((self.inbox.root/ident/'payload').read_bytes(),raw)
        return json.loads(r['text'])
    def test_tables(self):
        for fmt,sep in [('csv',','),('tsv','\t')]:
            with self.subTest(fmt=fmt):
                r=self.run_format(f'name{sep}value\nA{sep}2.5\nB{sep}-3\nC{sep}\nD{sep}=1+2\n'.encode(),fmt)
                self.assertEqual(r['rows'],4);self.assertEqual(r['columns'],2)
                self.assertEqual(r['profiles'][1],{'name':'value','missing':1,'numeric':2,'text':1,'min':-3.0,'max':2.5})
    def test_json(self):
        r=self.run_format(b'{"a":[1,true,null],"b":"text"}','json')
        self.assertEqual(r['nodes'],6);self.assertEqual(r['types']['boolean'],1);self.assertEqual(r['topLevelKeys'],['a','b'])
        r=self.run_format(b'{"a":1}\n{"a":2}\n','jsonl');self.assertEqual(r['records'],2);self.assertEqual(r['nodes'],4)
    def test_zip(self):
        r=self.run_format(make_zip(),'zip');self.assertEqual(r['filesVerified'],1)
        self.assertEqual(r['inventory'][0]['sha256'],hashlib.sha256(b'Niko archive\n').hexdigest());self.assertFalse(r['extracted'])
    def test_tar_variants(self):
        t=make_tar()
        for fmt,raw in [('tar',t),('tar.gz',gzip.compress(t)),('tar.xz',lzma.compress(t)),('tar.bz2',bz2.compress(t))]:
            with self.subTest(fmt=fmt):
                r=self.run_format(raw,fmt);self.assertEqual(r['filesVerified'],1);self.assertEqual(r['inventory'][0]['name'],'folder/test.txt')
    def test_streams(self):
        raw=b'Niko archive\n'
        for fmt,compress in [('gz',gzip.compress),('xz',lzma.compress),('bz2',bz2.compress)]:
            with self.subTest(fmt=fmt):
                r=self.run_format(compress(raw),fmt);self.assertEqual(r['uncompressedBytes'],len(raw));self.assertEqual(r['sha256'],hashlib.sha256(raw).hexdigest())
    def test_guardrails(self):
        corrupt=bytearray(make_zip());corrupt[45]^=255
        for raw,fmt in [(b'a,a\n1,2','csv'),(b'a,b\n1','csv'),(b'{"x":1,"x":2}','json'),(b'{"x":NaN}','json'),(b'{"x":1e999}','json'),(b'['*65+b'0'+b']'*65,'json'),(b'{}\n\n{}','jsonl'),(make_zip('../evil'),'zip'),(make_zip('link',link=True),'zip'),(bytes(corrupt),'zip'),(make_tar('../evil'),'tar'),(make_tar('link',link=True),'tar'),(gzip.compress(b'x')+gzip.compress(b'y'),'gz'),(gzip.compress(b'x'*(TOTAL+1)),'gz'),(b'not compressed','xz')]:
            with self.subTest(fmt=fmt,raw=raw[:12]):
                with self.assertRaises(ValueError):extract(self.inbox,self.deposit(raw,fmt),fmt)
    def test_bridge(self):
        ident=self.deposit(b'a,b\nx,1\n','csv');b=Bridge(self.root)
        r=json.loads(b.extract_document(ident,'csv'));self.assertEqual(json.loads(r['text'])['rows'],1)
        with self.assertRaises(ValueError):extract(self.inbox,'../','zip')
        (self.inbox.root/ident/'payload').write_bytes(b'a,b\nx,2\n')
        with self.assertRaises(ValueError):extract(self.inbox,ident,'csv')
if __name__=='__main__':unittest.main()
