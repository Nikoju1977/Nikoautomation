"""Bounded exchange-file generators. No external dependencies, paths or execution."""
import json
import math
import plistlib
import re
import xml.etree.ElementTree as ET

CONFIG = '{"studio":{"name":"Niko","mode":"local"}}'
TRACK = '{"name":"Studio Niko","points":[[-1.55,47.22],[-1.54,47.23]]}'
FORMATS = {
    'ini': ('INI à sections, valeurs texte', 'text/plain', CONFIG),
    'toml': ('TOML à tables simples', 'application/toml', CONFIG),
    'plist': ('Property List binaire Apple', 'application/x-plist', CONFIG),
    'gpx': ('GPX 1.1, trace GPS 2D', 'application/gpx+xml', TRACK),
    'kml': ('KML 2.2, parcours 2D', 'application/vnd.google-earth.kml+xml', TRACK),
    'geojson': ('GeoJSON, Feature LineString WGS84', 'application/geo+json', TRACK),
    'cube': ('LUT 3D CUBE, gamma RGB', 'text/plain', '{"size":17,"gamma":[1,1,1]}'),
    'edl': ('EDL CMX3600, coupes vidéo non-drop', 'text/plain', '{"fps":24,"record_start":86400,"shots":[{"reel":"SHOT01","start":0,"end":48}]}'),
    'off': ('OFF, maillage triangulaire', 'model/off', '{"vertices":[[0,0,0],[1,0,0],[0,1,0]],"faces":[[0,1,2]]}'),
    'mtl': ('Wavefront MTL, matériau simple', 'model/mtl', '{"name":"Niko","diffuse":[0.8,0.2,0.1],"specular":[0.1,0.1,0.1],"shininess":32,"opacity":1}'),
}
KEY = re.compile(r'[A-Za-z_][A-Za-z0-9_-]{0,63}')


def require(ok):
    if not ok:
        raise ValueError('Paramètres hors limites ou incompatibles avec le format')


def pairs(items):
    result = {}
    for key, value in items:
        require(key not in result)
        result[key] = value
    return result


def load(text):
    require(isinstance(text, str) and 1 <= len(text) <= 80000)
    try:
        return json.loads(text, object_pairs_hook=pairs, parse_constant=lambda _: require(False))
    except (RecursionError, UnicodeError) as exc:
        raise ValueError('JSON invalide') from exc


def fields(data, keys):
    require(isinstance(data, dict) and set(data) == set(keys))


def number(v, lo, hi):
    require(type(v) in (int, float) and lo <= v <= hi and math.isfinite(v))
    return v


def vector(v, n, lo, hi):
    require(isinstance(v, list) and len(v) == n)
    return [number(x, lo, hi) for x in v]


def safe_text(v, limit=200):
    require(isinstance(v, str) and 1 <= len(v) <= limit and all(ord(c) >= 32 and not 127 <= ord(c) <= 159 and not 0xD800 <= ord(c) <= 0xDFFF and ord(c) not in (0xFFFE, 0xFFFF) for c in v))
    return v


def config(fmt, data):
    require(isinstance(data, dict) and 1 <= len(data) <= 32)
    lines = []
    for section, values in data.items():
        require(KEY.fullmatch(section) and isinstance(values, dict) and 1 <= len(values) <= 64)
        require(fmt != 'ini' or section != 'DEFAULT')
        lines.append('[' + section + ']')
        for key, value in values.items():
            require(KEY.fullmatch(key) and (fmt != 'ini' or key == key.lower()))
            if isinstance(value, str):
                safe_text(value, 2000)
                if fmt == 'ini':
                    require(value == value.strip())
                    encoded = value
                else:
                    encoded = json.dumps(value, ensure_ascii=False)
            else:
                require(fmt != 'ini')
                if type(value) is bool:
                    encoded = 'true' if value else 'false'
                else:
                    number(value, -(2**53-1), 2**53-1)
                    encoded = repr(value)
            lines.append(key + ' = ' + encoded)
        lines.append('')
    if fmt == 'plist':
        return plistlib.dumps(data, fmt=plistlib.FMT_BINARY, sort_keys=True)
    return ('\n'.join(lines) + '\n').encode('utf-8')


def route(fmt, data):
    fields(data, ('name', 'points'))
    name = safe_text(data['name'])
    points = data['points']
    require(isinstance(points, list) and 2 <= len(points) <= 2000)
    for p in points:
        require(isinstance(p, list) and len(p) == 2)
        number(p[0], -180, 180)
        number(p[1], -90, 90)
        require(fmt != 'gpx' or float(f'{p[0]:.8f}') < 180)
    if fmt == 'geojson':
        return json.dumps({'type': 'Feature', 'properties': {'name': name}, 'geometry': {'type': 'LineString', 'coordinates': points}}, ensure_ascii=False, allow_nan=False).encode('utf-8')
    if fmt == 'gpx':
        root = ET.Element('gpx', {'xmlns': 'http://www.topografix.com/GPX/1/1', 'version': '1.1', 'creator': 'Studio Niko Design'})
        trk = ET.SubElement(root, 'trk')
        ET.SubElement(trk, 'name').text = name
        seg = ET.SubElement(trk, 'trkseg')
        for lon, lat in points:
            ET.SubElement(seg, 'trkpt', {'lat': f'{lat:.8f}', 'lon': f'{lon:.8f}'})
    else:
        root = ET.Element('kml', {'xmlns': 'http://www.opengis.net/kml/2.2'})
        mark = ET.SubElement(root, 'Placemark')
        ET.SubElement(mark, 'name').text = name
        line = ET.SubElement(mark, 'LineString')
        ET.SubElement(line, 'coordinates').text = ' '.join(f'{lon:.8f},{lat:.8f}' for lon, lat in points)
    return ET.tostring(root, encoding='utf-8', xml_declaration=True)


def cube(data):
    fields(data, ('size', 'gamma'))
    n = data['size']
    require(type(n) is int and 2 <= n <= 33)
    g = vector(data['gamma'], 3, 0.1, 5)
    tables = [[(i/(n-1))**(1/v) for i in range(n)] for v in g]
    lines = [f'LUT_3D_SIZE {n}', 'DOMAIN_MIN 0 0 0', 'DOMAIN_MAX 1 1 1']
    for b in tables[2]:
        for green in tables[1]:
            for r in tables[0]:
                lines.append(f'{r:.8f} {green:.8f} {b:.8f}')
    return ('\n'.join(lines) + '\n').encode('ascii')


def edl(data):
    fields(data, ('fps', 'record_start', 'shots'))
    fps, pos, shots = data['fps'], data['record_start'], data['shots']
    require(type(fps) is int and fps in (24, 25, 30) and type(pos) is int and 0 <= pos < 86400*fps)
    require(isinstance(shots, list) and 1 <= len(shots) <= 200)
    def tc(v):
        sec, frame = divmod(v, fps)
        minute, sec = divmod(sec, 60)
        hour, minute = divmod(minute, 60)
        return f'{hour:02}:{minute:02}:{sec:02}:{frame:02}'
    lines = ['TITLE: NIKO', 'FCM: NON-DROP FRAME', f'* FRAME RATE: {fps}', '']
    for i, shot in enumerate(shots, 1):
        fields(shot, ('reel', 'start', 'end'))
        reel, start, end = shot['reel'], shot['start'], shot['end']
        require(isinstance(reel, str) and re.fullmatch(r'[A-Z0-9_]{1,8}', reel))
        require(type(start) is int and type(end) is int and 0 <= start < end < 86400*fps and pos+end-start < 86400*fps)
        lines.append(f'{i:03}  {reel:8} V     C        {tc(start)} {tc(end)} {tc(pos)} {tc(pos+end-start)}')
        pos += end-start
    return ('\n'.join(lines) + '\n').encode('ascii')


def off(data):
    fields(data, ('vertices', 'faces'))
    v, f = data['vertices'], data['faces']
    require(isinstance(v, list) and 3 <= len(v) <= 2000 and isinstance(f, list) and 1 <= len(f) <= 4000)
    lines = ['OFF', f'{len(v)} {len(f)} 0']
    for p in v:
        lines.append(' '.join(str(x) for x in vector(p, 3, -1000000, 1000000)))
    for face in f:
        require(isinstance(face, list) and len(face) == 3 and all(type(i) is int and 0 <= i < len(v) for i in face) and len(set(face)) == 3)
        lines.append('3 ' + ' '.join(map(str, face)))
    return ('\n'.join(lines) + '\n').encode('ascii')


def mtl(data):
    fields(data, ('name', 'diffuse', 'specular', 'shininess', 'opacity'))
    name = data['name']
    require(isinstance(name, str) and KEY.fullmatch(name))
    kd = ' '.join(map(str, vector(data['diffuse'], 3, 0, 1)))
    ks = ' '.join(map(str, vector(data['specular'], 3, 0, 1)))
    ns = number(data['shininess'], 0, 1000)
    d = number(data['opacity'], 0, 1)
    return f'newmtl {name}\nKa 0 0 0\nKd {kd}\nKs {ks}\nNs {ns}\nd {d}\nillum 2\n'.encode('ascii')


def create(fmt, text):
    require(fmt in FORMATS)
    data = load(text)
    if fmt in ('ini', 'toml', 'plist'):
        return config(fmt, data)
    if fmt in ('gpx', 'kml', 'geojson'):
        return route(fmt, data)
    return {'cube': cube, 'edl': edl, 'off': off, 'mtl': mtl}[fmt](data)
