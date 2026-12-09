import io
import json
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'app/src/main/python'))
from format_extensions import FORMATS, create


class FormatExtensionTests(unittest.TestCase):
    def test_netpbm_independent_decoder(self):
        expected = {'pbm': ((3, 2), [0,255,0,255,0,255]),
                    'pgm': ((2, 2), [0,64,128,255]),
                    'ppm': ((2, 1), [(255,0,0),(0,0,255)])}
        for fmt, (size, pixels) in expected.items():
            with self.subTest(fmt=fmt), Image.open(io.BytesIO(create(fmt, FORMATS[fmt][2]))) as image:
                self.assertEqual(image.size, size)
                self.assertEqual(list(image.get_flattened_data()), pixels)

    def test_subtitle_exact_timing_and_unicode(self):
        data = '[{"start_ms":3723004,"end_ms":3724999,"text":"Été à Nantes\u00a0!"}]'
        self.assertEqual(create('srt', data).decode(), '1\n01:02:03,004 --> 01:02:04,999\nÉté à Nantes\u00a0!\n\n')
        self.assertEqual(create('vtt', data).decode(), 'WEBVTT\n\n01:02:03.004 --> 01:02:04.999\nÉté à Nantes\u00a0!\n\n')

    @unittest.skipUnless(shutil.which('ffprobe'), 'ffprobe not installed')
    def test_subtitles_independent_demuxer(self):
        with tempfile.TemporaryDirectory() as d:
            for fmt, codec in [('srt','subrip'), ('vtt','webvtt')]:
                with self.subTest(fmt=fmt):
                    path = pathlib.Path(d) / ('sample.' + fmt)
                    path.write_bytes(create(fmt, FORMATS[fmt][2]))
                    result = json.loads(subprocess.check_output(['ffprobe','-v','error','-show_streams','-show_packets','-of','json',str(path)], timeout=15))
                    self.assertEqual(result['streams'][0]['codec_name'], codec)
                    self.assertEqual([float(p['pts_time']) for p in result['packets']], [0,2])
                    self.assertEqual([float(p['duration_time']) for p in result['packets']], [1.5,1.5])

    def test_reject_invalid(self):
        for fmt, value in [('pbm',{'width':1,'height':1,'samples':[2]}),('ppm',{'width':1,'height':1,'samples':[1]}),('pgm',{'width':129,'height':1,'samples':[]}),('pgm',{'width':True,'height':1,'samples':[1]}),('pgm',{'width':1,'height':1,'samples':[True]}),('srt',[{'start_ms':0,'end_ms':0,'text':'x'}]),('srt',[{'start_ms':0,'end_ms':10,'text':'a\n\nb'}]),('vtt',[{'start_ms':0,'end_ms':1,'text':'<b>a</b>'}]),('vtt',[{'start_ms':0,'end_ms':10,'text':'a'},{'start_ms':5,'end_ms':20,'text':'b'}])]:
            with self.subTest(fmt=fmt,value=value), self.assertRaises(ValueError):
                create(fmt,json.dumps(value))
        for invalid in ['{"width":1,"width":2,"height":1,"samples":[1]}','{"width":1,"height":1,"samples":[NaN]}']:
            with self.assertRaises(ValueError):create('pgm',invalid)


if __name__ == '__main__':
    unittest.main()
