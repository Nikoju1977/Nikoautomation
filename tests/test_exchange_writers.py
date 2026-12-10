import configparser
import json
from pathlib import Path
import plistlib
import subprocess
import sys
import tempfile
import tomllib
import unittest
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'app/src/main/python'))
from exchange_writers import FORMATS, create


class ExchangeTests(unittest.TestCase):
    def test_config_roundtrip(self):
        data = {'studio': {'name': 'Niko é " & %', 'mode': 'local'}}
        text = json.dumps(data)
        ini = configparser.ConfigParser(interpolation=None)
        ini.read_string(create('ini', text).decode())
        self.assertEqual(dict(ini['studio']), data['studio'])
        data['studio'].update(count=7, ready=True, gain=0.25)
        text = json.dumps(data)
        self.assertEqual(tomllib.loads(create('toml', text).decode()), data)
        raw = create('plist', text)
        self.assertTrue(raw.startswith(b'bplist00'))
        self.assertEqual(plistlib.loads(raw), data)

    def test_route_coordinates(self):
        name = 'Niko & <test>'
        points = [[-1.55, 47.22], [179.99999999, -90]]
        text = json.dumps({'name': name, 'points': points})
        gpx = ET.fromstring(create('gpx', text))
        ns = {'g': 'http://www.topografix.com/GPX/1/1'}
        self.assertEqual(gpx.attrib['version'], '1.1')
        self.assertEqual(gpx.findtext('g:trk/g:name', namespaces=ns), name)
        self.assertEqual([[float(p.attrib['lon']), float(p.attrib['lat'])] for p in gpx.findall('.//g:trkpt', ns)], points)
        kml = ET.fromstring(create('kml', text))
        ns = {'k': 'http://www.opengis.net/kml/2.2'}
        self.assertEqual(kml.findtext('.//k:name', namespaces=ns), name)
        self.assertEqual([[float(x) for x in p.split(',')] for p in kml.findtext('.//k:coordinates', namespaces=ns).split()], points)
        geo = json.loads(create('geojson', text))
        self.assertEqual(geo['geometry'], {'type': 'LineString', 'coordinates': points})
        self.assertEqual(geo['properties']['name'], name)

    def test_gpx_exclusive_longitude_bound(self):
        for lon in (180, 179.999999999):
            with self.assertRaises(ValueError):
                create('gpx', json.dumps({'name':'test','points':[[0,0],[lon,0]]}))
        self.assertIn(b'lon="-180.00000000"', create('gpx', '{"name":"test","points":[[0,0],[-180,0]]}'))

    def test_cube_order_and_ffmpeg(self):
        raw = create('cube', '{"size":2,"gamma":[1,1,1]}')
        rows = [tuple(map(float, s.split())) for s in raw.decode().splitlines()[3:]]
        self.assertEqual(rows, [(r,g,b) for b in (0,1) for g in (0,1) for r in (0,1)])
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / 'identity.cube'
            path.write_bytes(raw)
            pixels = bytes([0,64,255,255,128,0,31,127,201,250,10,99])
            args = ['ffmpeg','-v','error','-f','rawvideo','-pixel_format','rgb24','-video_size','2x2','-i','pipe:0','-vf',f'lut3d=file={path}', '-frames:v','1','-f','rawvideo','-pix_fmt','rgb24','pipe:1']
            out = subprocess.run(args, input=pixels, capture_output=True, check=True, timeout=20).stdout
            self.assertEqual(len(out), len(pixels))
            self.assertTrue(all(abs(a-b)<=1 for a,b in zip(out,pixels)))
        rows = create('cube', '{"size":3,"gamma":[2,1,1]}').decode().splitlines()[3:]
        self.assertEqual(len(rows), 27)
        self.assertAlmostEqual(float(rows[1].split()[0]), 0.5**0.5, places=7)

    def test_edl_frame_math(self):
        text = json.dumps({'fps':25,'record_start':90000,'shots':[{'reel':'A','start':10,'end':35},{'reel':'B','start':49,'end':51}]})
        lines = create('edl', text).decode().splitlines()
        self.assertEqual(lines[:3], ['TITLE: NIKO','FCM: NON-DROP FRAME','* FRAME RATE: 25'])
        self.assertEqual(lines[4].split(), ['001','A','V','C','00:00:00:10','00:00:01:10','01:00:00:00','01:00:01:00'])
        self.assertEqual(lines[5].split()[-4:], ['00:00:01:24','00:00:02:01','01:00:01:00','01:00:01:02'])

    def test_mesh_and_material(self):
        off = create('off', FORMATS['off'][2]).decode().splitlines()
        self.assertEqual(off[:2], ['OFF', '3 1 0'])
        self.assertEqual([list(map(float,x.split())) for x in off[2:5]], [[0,0,0],[1,0,0],[0,1,0]])
        self.assertEqual(off[5], '3 0 1 2')
        mtl = dict(line.split(' ',1) for line in create('mtl',FORMATS['mtl'][2]).decode().splitlines())
        self.assertEqual(mtl['newmtl'],'Niko')
        self.assertEqual(list(map(float,mtl['Kd'].split())),[0.8,0.2,0.1])
        self.assertEqual(float(mtl['Ns']),32)
        self.assertEqual(float(mtl['d']),1)

    def test_every_example(self):
        for fmt, (_,_,text) in FORMATS.items():
            with self.subTest(fmt=fmt):
                self.assertGreater(len(create(fmt,text)),0)

    def test_invalid_inputs(self):
        for fmt in FORMATS:
            for raw in ('[]','{"a":1,"a":2}','{"x":NaN}','{"x":Infinity}'):
                with self.subTest(fmt=fmt,raw=raw),self.assertRaises(ValueError):
                    create(fmt,raw)
        for fmt, raw in [('ini','{"DEFAULT":{"a":"b"}}'),('ini','{"a":{"A":"b"}}'),('ini','{"a":{"a":"x\\ny"}}'),('toml','{"a":{"a":null}}'),('plist','{"a":{"b":1e999}}'),('gpx','{"name":"x","points":[[181,0],[0,0]]}'),('kml','{"name":"x","points":[[0,91],[0,0]]}'),('geojson','{"name":"x","points":[[0,0]]}'),('cube','{"size":34,"gamma":[1,1,1]}'),('cube','{"size":2,"gamma":[0,1,1]}'),('edl','{"fps":29,"record_start":0,"shots":[]}'),('off','{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,3]]}'),('mtl','{"name":"bad name","diffuse":[1,1,1],"specular":[0,0,0],"shininess":0,"opacity":1}')]:
            with self.subTest(fmt=fmt,raw=raw),self.assertRaises(ValueError):
                create(fmt,raw)


if __name__ == '__main__':
    unittest.main()
