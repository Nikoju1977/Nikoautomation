import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from cinema_binary_writers import FORMATS,create


class CinemaBinaryTests(unittest.TestCase):
    def decode(self,fmt,data,pixfmt):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/('sample.'+fmt)
            path.write_bytes(create(fmt,json.dumps(data)))
            return subprocess.run(['ffmpeg','-v','error','-i',str(path),'-f','rawvideo','-pix_fmt',pixfmt,'pipe:1'],capture_output=True,check=True,timeout=20).stdout

    def test_exr_float_pixels(self):
        for w,h in ((1,1),(3,2),(128,2)):
            samples=[(i%17-8)/4 for i in range(w*h*3)]
            with self.subTest(w=w,h=h):
                raw=self.decode('exr',{'width':w,'height':h,'samples':samples},'gbrpf32le')
                self.assertEqual(struct.unpack('<'+'f'*(w*h*3),raw),tuple(samples[1::3]+samples[2::3]+samples[0::3]))

    def test_avi_exact_frames(self):
        for w,h in ((1,1),(3,2),(4,3),(128,2)):
            frames=[[((i+offset)*17)%256 for i in range(w*h*3)] for offset in (0,1,2)]
            with self.subTest(w=w,h=h):
                data={'width':w,'height':h,'fps':25,'frames':frames}
                self.assertEqual(self.decode('avi',data,'rgb24'),b''.join(bytes(f) for f in frames))

    def test_avi_metadata(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'sample.avi'
            path.write_bytes(create('avi',FORMATS['avi'][2]))
            report=json.loads(subprocess.run(['ffprobe','-v','error','-show_streams','-of','json',str(path)],capture_output=True,check=True,timeout=20).stdout)
            self.assertEqual(len(report['streams']),1)
            stream=report['streams'][0]
            self.assertEqual((stream['codec_name'],stream['width'],stream['height'],stream['r_frame_rate'],stream['nb_frames']),('rawvideo',2,1,'24/1','2'))

    def test_examples(self):
        self.assertEqual(create('exr',FORMATS['exr'][2])[:8],struct.pack('<II',20000630,2))
        self.assertEqual(create('avi',FORMATS['avi'][2])[:4],b'RIFF')

    def test_invalid_inputs(self):
        for fmt in FORMATS:
            for raw in ('{}','{"a":1,"a":2}','{"x":NaN}','{"x":Infinity}'):
                with self.subTest(fmt=fmt,raw=raw),self.assertRaises(ValueError):create(fmt,raw)
        for fmt,raw in [('exr','{"width":1,"height":1,"samples":[0,0,true]}'),('exr','{"width":1,"height":1,"samples":[0,0,1e999]}'),('exr','{"width":129,"height":1,"samples":[]}'),('avi','{"width":1,"height":1,"fps":29,"frames":[[0,0,0]]}'),('avi','{"width":1,"height":1,"fps":24,"frames":[[0,0,256]]}'),('avi','{"width":1,"height":1,"fps":24,"frames":[]}')]:
            with self.subTest(fmt=fmt,raw=raw),self.assertRaises(ValueError):create(fmt,raw)


if __name__=='__main__':unittest.main()
