import io
import json
from pathlib import Path
import sys
import subprocess
import tempfile
import unittest
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'app/src/main/python'))
from raster_writers import FORMATS, create


class RasterWriterTests(unittest.TestCase):
    def decode(self, fmt, w, h, samples):
        raw = create(fmt, json.dumps({'width': w, 'height': h, 'samples': samples}))
        if fmt == 'pcx':
            # Pillow 12.3.0 misdecodes odd-width planar PCX, including its own files.
            # FFmpeg independently decodes the spec-compliant even-stride planes.
            with tempfile.TemporaryDirectory() as d:
                path = Path(d) / 'image.pcx'
                path.write_bytes(raw)
                out = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(path), '-frames:v', '1',
                                      '-f', 'rawvideo', '-pix_fmt', 'rgb24', 'pipe:1'],
                                     capture_output=True, check=True, timeout=30).stdout
                self.assertEqual(out, bytes(samples))
        with Image.open(io.BytesIO(raw)) as im:
            self.assertEqual(im.format, fmt.upper())
            self.assertEqual(im.size, (w, h))
            if fmt != 'pcx' or w % 2 == 0:
                self.assertEqual(im.convert('RGB').tobytes(), bytes(samples))

    def test_examples(self):
        for fmt, entry in FORMATS.items():
            with self.subTest(fmt=fmt):
                d = json.loads(entry[2])
                self.decode(fmt, d['width'], d['height'], d['samples'])

    def test_odd_rows_and_rle_escapes(self):
        for fmt in FORMATS:
            with self.subTest(fmt=fmt):
                self.decode(fmt, 3, 5, [(i*47+192)%256 for i in range(45)])

    def test_single_pixel(self):
        for fmt in FORMATS:
            with self.subTest(fmt=fmt):
                self.decode(fmt, 1, 1, [12, 34, 56])

    def test_dimension_bound(self):
        for fmt in FORMATS:
            with self.subTest(fmt=fmt):
                self.decode(fmt, 128, 3, [0, 192, 255]*384)

    def test_invalid_inputs(self):
        for fmt in FORMATS:
            for raw in ('{}', '{"width":true,"height":1,"samples":[1,2,3]}',
                        '{"width":1,"width":1,"height":1,"samples":[1,2,3]}',
                        '{"width":129,"height":1,"samples":[]}',
                        '{"width":1,"height":1,"samples":[1,2]}',
                        '{"width":1,"height":1,"samples":[1,2,256]}',
                        '{"width":1,"height":1,"samples":[1,2,NaN]}', ' '*80001):
                with self.subTest(fmt=fmt, raw=raw[:90]), self.assertRaises(ValueError):
                    create(fmt, raw)
        with self.assertRaises(ValueError):
            create('unknown', '{}')


if __name__ == '__main__':
    unittest.main()
