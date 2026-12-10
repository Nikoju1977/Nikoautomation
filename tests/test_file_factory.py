import bz2,lzma,csv,gzip,io,json,pathlib,sys,tarfile,unittest,wave,zipfile,xml.etree.ElementTree as ET
ROOT=pathlib.Path(__file__).resolve().parents[1];sys.path.insert(0,str(ROOT/'app/src/main/python'))
from file_factory import create,catalog,NATIVE
from exchange_writers import FORMATS as EXCHANGE_FORMATS,create as create_exchange
from media_exchange_writers import FORMATS as MEDIA_EXCHANGE_FORMATS,create as create_media_exchange
from creative_writers import FORMATS as CREATIVE_FORMATS,create as create_creative
from cinema_binary_writers import FORMATS as CINEMA_BINARY_FORMATS,create as create_cinema_binary
class ExportTests(unittest.TestCase):
    def test_every_local_format(self):
        import mido,openpyxl
        from PIL import Image
        for f in catalog():
            key=f['id']
            if key in NATIVE:continue
            with self.subTest(format=key):
                b=create(key,f['example']);self.assertGreater(len(b),0)
                if key=='json':self.assertEqual(json.loads(b)['studio'],'Niko')
                elif key in ('csv','tsv'):self.assertEqual(list(csv.reader(io.StringIO(b.decode('utf-8-sig')),delimiter='\t' if key=='tsv' else ','))[1],['Niko','10'])
                elif key=='xlsx':self.assertEqual(openpyxl.load_workbook(io.BytesIO(b)).active['B2'].value,10)
                elif key in ('zip','docx','odt'):
                    with zipfile.ZipFile(io.BytesIO(b)) as z:
                        self.assertIsNone(z.testzip())
                        if key=='docx':self.assertIn('Studio Niko', ''.join(ET.fromstring(z.read('word/document.xml')).itertext()))
                        elif key=='odt':self.assertEqual(z.read('mimetype'),b'application/vnd.oasis.opendocument.text');ET.fromstring(z.read('content.xml'))
                        else:self.assertEqual(z.read('main.py'),b'print(1)')
                elif key in ('tar','tar.gz','tar.xz','tar.bz2'):
                    with tarfile.open(fileobj=io.BytesIO(b)) as t:self.assertEqual(t.extractfile('main.py').read(),b'print(1)')
                elif key=='gz':self.assertEqual(gzip.decompress(b),f['example'].encode())
                elif key=='xz':self.assertEqual(lzma.decompress(b),f['example'].encode())
                elif key=='bz2':self.assertEqual(bz2.decompress(b),f['example'].encode())
                elif key=='jsonl':self.assertEqual([json.loads(l) for l in b.splitlines()],json.loads(f['example']))
                elif key=='mid':self.assertEqual([x.note for t in mido.MidiFile(file=io.BytesIO(b)).tracks for x in t if x.type=='note_on'],[60,64,67,72])
                elif key=='wav':
                    with wave.open(io.BytesIO(b)) as w:self.assertEqual(w.getnframes(),88200);self.assertEqual(w.getframerate(),44100)
                elif key in ('pbm','pgm','ppm','tga','tif','qoi','ico','xbm','psd','pcx','sgi','dds'):
                    with Image.open(io.BytesIO(b)) as image:image.load();self.assertEqual(image.size,(json.loads(f['example'])['width'],json.loads(f['example'])['height']))
                elif key in ('srt','vtt'):
                    self.assertIn('Bonjour Niko',b.decode('utf-8'));self.assertEqual(b.count(b' --> '),2)
                elif key=='ora':
                    with zipfile.ZipFile(io.BytesIO(b)) as z:self.assertEqual(z.read('mimetype'),b'image/openraster');self.assertIsNone(z.testzip())
                elif key in CINEMA_BINARY_FORMATS:self.assertEqual(b,create_cinema_binary(key,f['example']))
                elif key in CREATIVE_FORMATS:self.assertEqual(b,create_creative(key,f['example']))
                elif key in MEDIA_EXCHANGE_FORMATS:self.assertEqual(b,create_media_exchange(key,f['example']))
                elif key in EXCHANGE_FORMATS:self.assertEqual(b,create_exchange(key,f['example']))
                elif key=='png':
                    with Image.open(io.BytesIO(b)) as image:image.verify()
                elif key=='svg':self.assertTrue(ET.fromstring(b).tag.endswith('svg'))
                elif key=='html':self.assertIn(b'<h1>Studio Niko</h1>',b)
                else:self.assertEqual(b,f['example'].encode())
    def test_reject_invalid(self):
        for fmt,txt in [('mp3','abc'),('zip','{"../escape":"x"}'),('json','NaN'),('wav','{"hz":0,"seconds":1}'),('xlsx','[[]]')]:
            with self.subTest(fmt=fmt),self.assertRaises(ValueError):create(fmt,txt)
    def test_formula_injection_and_markup(self):
        self.assertIn(b"'=1+1",create('csv','[["=1+1"]]'));self.assertNotIn(b'<script>',create('html','<script>alert(1)</script>'))
