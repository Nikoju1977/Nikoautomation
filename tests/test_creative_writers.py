import io
import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
import zipfile
from PIL import Image

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from creative_writers import FORMATS,create


class CreativeTests(unittest.TestCase):
    def test_hdr_float(self):
        for w in (8,127,128):
            with self.subTest(width=w),tempfile.TemporaryDirectory() as d:
                p=Path(d)/'test.hdr'
                p.write_bytes(create('hdr',json.dumps({'width':w,'height':2,'samples':[1,0.5,2]*(w*2)})))
                raw=subprocess.run(['ffmpeg','-v','error','-i',str(p),'-f','rawvideo','-pix_fmt','gbrpf32le','-frames:v','1','pipe:1'],capture_output=True,check=True,timeout=20).stdout
                self.assertEqual(struct.unpack('<'+'f'*(w*6),raw),(0.5,)*(w*2)+(2.0,)*(w*2)+(1.0,)*(w*2))

    def test_ora(self):
        with zipfile.ZipFile(io.BytesIO(create('ora',FORMATS['ora'][2]))) as z:
            self.assertEqual(z.infolist()[0].filename,'mimetype')
            self.assertEqual(z.infolist()[0].compress_type,zipfile.ZIP_STORED)
            self.assertEqual(z.read('mimetype'),b'image/openraster')
            root=ET.fromstring(z.read('stack.xml'))
            self.assertEqual(root.attrib['w'],'2')
            self.assertEqual(root.find('stack/layer').attrib['src'],'data/layer.png')
            for name in ('data/layer.png','mergedimage.png','Thumbnails/thumbnail.png'):
                with Image.open(io.BytesIO(z.read(name))) as im:
                    self.assertEqual(im.size,(2,1));self.assertEqual(im.tobytes(),bytes([255,0,0,0,0,255]))

    def test_fits_icns(self):
        raw=create('fits',FORMATS['fits'][2]);self.assertEqual(len(raw),5760)
        with Image.open(io.BytesIO(raw)) as im:
            self.assertEqual(im.format,'FITS');self.assertEqual(im.size,(2,2));self.assertEqual(im.tobytes(),bytes([128,255,0,64]))
        with Image.open(io.BytesIO(create('icns',FORMATS['icns'][2]))) as im:
            self.assertEqual(im.size,(16,16));self.assertEqual(im.convert('RGB').tobytes(),bytes([24,72,128])*256)

    def test_xml_xmp(self):
        root=ET.fromstring(create('xml',json.dumps({'records':[{'a&b':'<test> é'}]})))
        self.assertEqual(root.find('record/field').attrib['name'],'a&b');self.assertEqual(root.findtext('record/field'),'<test> é')
        root=ET.fromstring(create('xmp',json.dumps({'title':'é & test','description':'<image>'})))
        ns={'dc':'http://purl.org/dc/elements/1.1/','rdf':'http://www.w3.org/1999/02/22-rdf-syntax-ns#'}
        self.assertEqual(root.findtext('.//dc:title/rdf:Alt/rdf:li',namespaces=ns),'é & test')
        self.assertEqual(root.findtext('.//dc:description/rdf:Alt/rdf:li',namespaces=ns),'<image>')

    def test_rtf_dxf_structure(self):
        r=create('rtf',json.dumps({'text':'é {a} \\ 😀\nB'})).decode('ascii')
        self.assertIn(r'\u233? \{a\} \\ \u-10179?\u-8704?\par',r)
        lines=create('dxf',FORMATS['dxf'][2]).decode().splitlines();pairs=list(zip(lines[::2],lines[1::2]));i=pairs.index(('0','LINE'))
        self.assertEqual(dict(pairs[i+1:i+8]),{'8':'0','10':'0','20':'0','30':'0','11':'1','21':'1','31':'0'})
        self.assertEqual(pairs[-1],('0','EOF'))

    def test_examples_rejections(self):
        for fmt,(_,_,example) in FORMATS.items():
            with self.subTest(fmt=fmt):self.assertTrue(create(fmt,example))
            for bad in ('{}','{"a":1,"a":2}','{"x":NaN}'):
                with self.subTest(fmt=fmt,bad=bad),self.assertRaises(ValueError):create(fmt,bad)
        for fmt,bad in [('hdr','{"width":1,"height":1,"samples":[1,2,3]}'),('ora','{"width":1,"height":1,"samples":[256,0,0]}'),('fits','{"width":1,"height":1,"samples":[-1]}'),('icns','{"color":[0,0,true]}'),('xml','{"records":[{"x":"\\u0000"}]}'),('rtf','{"text":"\\u0000"}'),('xmp','{"title":"a","description":"\\u0000"}'),('dxf','{"lines":[[[0,0,0],[0,0,0]]]}')]:
            with self.subTest(fmt=fmt),self.assertRaises(ValueError):create(fmt,bad)


if __name__=='__main__':unittest.main()
