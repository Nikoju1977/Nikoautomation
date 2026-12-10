import hashlib,json,re,sys,tempfile,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from format_registry import registry,SIGNATURES,ALIASES,IMAGE,PHOTO,MESH
from file_factory import FORMATS,create
from document_engine import FORMATS as DOCUMENT
from data_archive_engine import FORMATS as DATA,extract
from file_inbox import FileInbox
from android_bridge import Bridge

class RegistryTests(unittest.TestCase):
    def test_exact_craft_inventory(self):
        raw=(ROOT/'app/src/main/rust/craft-sniff/src/kind.rs').read_text()
        entries={}
        for a,b,mime,ext,family in re.findall(r'Kind::(\w+)(?:\s*\|\s*Kind::(\w+))? => \("([^"]+)", "([^"]+)", (\w+)\)',raw):
            fam,kinds,mimes=entries.setdefault(ext,(family,[],[]))
            self.assertEqual(fam,family)
            kinds.append(a)
            if b:kinds.append(b)
            if mime not in mimes:mimes.append(mime)
        self.assertEqual(entries,SIGNATURES)
        self.assertEqual(len(entries),56)
        self.assertEqual(sum(len(x[1]) for x in entries.values()),58)
    def test_counts_and_coverage(self):
        r=registry();rows={x['id']:x for x in r['formats']};s=r['summary']
        self.assertEqual(len(rows),len(r['formats']))
        self.assertEqual((s['registered'],s['operational'],s['signatureOnly'],s['creation'],s['remainingOperational']),(114,92,22,71,8))
        self.assertEqual(set(FORMATS),{k for k,v in rows.items() if any(o['kind']=='create' for o in v['operations'])})
        self.assertTrue(DOCUMENT|DATA <= set(rows))
        self.assertEqual(DATA,{k for k,v in rows.items() if any(o['kind']=='analyze' for o in v['operations'])})
        for alias,canonical in ALIASES.items():
            self.assertNotIn(alias,rows);self.assertIn(alias,rows[canonical]['aliases'])
        for fmt in ('rar','7z','fbx','exe','sqlite'):
            self.assertEqual(rows[fmt]['tier'],'signature-only');self.assertEqual(rows[fmt]['operations'],[])
        for fmt in ('tga','tif','qoi','ico','xbm'):
            self.assertEqual(rows[fmt]['tier'],'operational')
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create','convert-in'] if fmt in {'tga','tif','qoi'} else ['create'])
        for fmt in ('exr','avi'):
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create'])
        for fmt in ('hdr','ora','fits','icns','xml','rtf','xmp','dxf'):
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create'])
        for fmt in ('ass','lrc','au','caf','pam','xpm','ics','vcf'):
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create'])
        for fmt in ('ini','toml','plist','gpx','kml','geojson','cube','edl','off','mtl'):
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create'])
        for fmt in ('psd','pcx','sgi','dds'):
            self.assertEqual(rows[fmt]['family'],'Image')
            self.assertEqual(rows[fmt]['tier'],'operational')
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create'])
        for fmt in ('pbm','pgm','ppm'):
            self.assertEqual([o['kind'] for o in rows[fmt]['operations']],['create','convert-in'])
        self.assertTrue(any(o['conditional'] for o in rows['heic']['operations']))
        self.assertFalse(any(o['kind']=='convert-out' for o in rows['mp3']['operations']))
        self.assertFalse(any(o['kind']=='read' for o in rows['pdf']['operations']))
        self.assertEqual(s['conditionalOnly'],sum(bool(v['operations']) and all(o['conditional'] for o in v['operations']) for v in rows.values()))
    def test_native_source_constraints(self):
        java=ROOT/'app/src/main/java/fr/studioniko/automation'
        def literals(s):return set(re.findall(r'"([a-z0-9.]+)"',s))
        for filename,expected,pattern in [
            ('CraftImage.java',IMAGE,r'boolean allowed\(String ext\).*?Arrays\.asList\((.*?)\)'),
            ('DepthEngine.java',PHOTO,r'Arrays\.asList\((.*?)\)\.contains\(ext\)'),
            ('CraftMesh.java',MESH,r'static int kind\(String f\)\{(.*?)default:'),
        ]:
            raw=(java/filename).read_text()
            m=re.search(pattern,raw,re.S);self.assertIsNotNone(m,filename)
            self.assertEqual(literals(m.group(1)),expected,filename)
    def test_new_writers_round_trip(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);inbox=FileInbox(root/'inbox')
            for n,fmt in enumerate(('jsonl','tar','tar.gz','tar.xz','tar.bz2','xz','bz2'),1):
                with self.subTest(fmt=fmt):
                    raw=create(fmt,FORMATS[fmt][2])
                    ident=f'{n:032x}';folder=inbox.root/ident;folder.mkdir()
                    (folder/'payload').write_bytes(raw)
                    (folder/'meta').write_text(f'file.{fmt}\napplication/octet-stream\n{len(raw)}\n{hashlib.sha256(raw).hexdigest()}\n')
                    report=extract(inbox,ident,fmt);self.assertFalse(report['truncated'])
                    data=json.loads(report['text'])
                    if fmt=='jsonl':self.assertEqual(data['records'],2)
                    elif fmt.startswith('tar'):self.assertEqual(data['filesVerified'],2)
                    else:self.assertEqual(data['sha256'],hashlib.sha256(FORMATS[fmt][2].encode()).hexdigest())
            bridge=Bridge(root);self.assertEqual(json.loads(bridge.request('/api/files/registry'))['value'],registry())
            self.assertEqual(json.loads(bridge.request('/api/files/registry','{}'))['status'],404)
        for raw in ('[]','{}','[NaN]','[{"a":1,"a":2}]'):
            with self.assertRaises(ValueError):create('jsonl',raw)
if __name__=='__main__':unittest.main()
