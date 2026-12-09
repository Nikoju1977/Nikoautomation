import io
import json
import pathlib
import sys
import unittest
from PIL import Image

sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/python'))
from image_writers import FORMATS,create

class ImageWriterTests(unittest.TestCase):
    def test_independent_rgb_decode(self):
        for fmt,name in [('tga','TGA'),('tif','TIFF'),('qoi','QOI'),('ico','ICO')]:
            with self.subTest(fmt=fmt),Image.open(io.BytesIO(create(fmt,FORMATS[fmt][2]))) as im:
                self.assertEqual(im.format,name)
                self.assertEqual(im.size,(2,2))
                self.assertEqual(list(im.convert('RGB').get_flattened_data()),[(255,0,0),(0,255,0),(0,0,255),(255,255,255)])
    def test_xbm_odd_width_row_padding(self):
        data={'width':9,'height':2,'samples':[1,0,0,0,0,0,0,0,1,0,1,0,0,0,0,0,1,0]}
        with Image.open(io.BytesIO(create('xbm',json.dumps(data)))) as im:
            self.assertEqual(im.format,'XBM');self.assertEqual(im.size,(9,2))
            self.assertEqual(list(im.convert('L').get_flattened_data()),[x*255 for x in data['samples']])
    def test_reject_invalid(self):
        for fmt in FORMATS:
            for value in ['{}','{"width":1,"width":2,"height":1,"samples":[0]}','{"width":129,"height":1,"samples":[]}','{"width":true,"height":1,"samples":[0]}','{"width":1,"height":1,"samples":[NaN]}','{"width":1,"height":1,"samples":[-1]}','{"width":1,"height":1,"samples":[]}']:
                with self.subTest(fmt=fmt,value=value),self.assertRaises(ValueError):create(fmt,value)
        with self.assertRaises(ValueError):create('xbm','{"width":1,"height":1,"samples":[2]}')
        with self.assertRaises(ValueError):create('tga','{"width":1,"height":1,"samples":[1,2,256]}')
    def test_boundary_and_single_pixel(self):
        for fmt in ('tga','tif','qoi','ico'):
            with self.subTest(fmt=fmt),Image.open(io.BytesIO(create(fmt,'{"width":1,"height":1,"samples":[12,34,56]}'))) as im:
                self.assertEqual(im.convert('RGB').getpixel((0,0)),(12,34,56))
        with Image.open(io.BytesIO(create('xbm',json.dumps({'width':128,'height':128,'samples':[1]*16384})))) as im:
            self.assertEqual(im.size,(128,128));self.assertEqual(im.convert('L').getextrema(),(255,255))
if __name__=='__main__':unittest.main()
