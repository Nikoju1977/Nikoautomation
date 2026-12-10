"""Bounded RGB8 raster writers, no external dependencies or file access."""
import json
import struct


def _pairs(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Clé dupliquée')
        result[key] = value
    return result


def _constant(value):
    raise ValueError('Nombre non fini')


def _load(text):
    if not isinstance(text, str) or not 1 <= len(text) <= 80000:
        raise ValueError('Contenu hors limites')
    try:
        return json.loads(text, object_pairs_hook=_pairs, parse_constant=_constant)
    except RecursionError as exc:
        raise ValueError('JSON trop profond') from exc

RGB = '{"width":2,"height":2,"samples":[255,0,0,0,255,0,0,0,255,255,255,255]}'
FORMATS = {
    'psd': ('Photoshop PSD composite RGB8, sans calques', 'image/vnd.adobe.photoshop', RGB),
    'pcx': ('PCX RGB24 RLE', 'image/x-pcx', RGB),
    'sgi': ('SGI RGB8 non compressé', 'image/sgi', RGB),
    'dds': ('DirectDraw Surface RGB24 non compressé', 'image/vnd-ms.dds', RGB),
}


def _psd(w, h, raw):
    header = struct.pack('>4sH6xHIIHH', b'8BPS', 1, 3, h, w, 8, 3)
    return header + b'\0' * 14 + b''.join(raw[c::3] for c in range(3))


def _pcx(w, h, raw):
    stride = (w + 1) & ~1
    header = bytearray(128)
    struct.pack_into('<4B6H', header, 0, 10, 5, 1, 8, 0, 0, w-1, h-1, 72, 72)
    struct.pack_into('<BHH', header, 65, 3, stride, 1)
    body = bytearray()
    for y in range(h):
        row = raw[y*w*3:(y+1)*w*3]
        for c in range(3):
            plane = row[c::3] + b'\0' * (stride-w)
            # A legal RLE stream with one-sample runs for bytes >= 0xc0.
            for v in plane:
                if v >= 192:
                    body.append(193)
                body.append(v)
    return bytes(header) + body


def _sgi(w, h, raw):
    header = struct.pack('>HBBHHHHII4x80sI', 474, 0, 1, 3, w, h, 3, 0, 255, b'Studio Niko', 0)
    rows = [raw[y*w*3:(y+1)*w*3] for y in range(h-1, -1, -1)]
    return header.ljust(512, b'\0') + b''.join(row[c::3] for c in range(3) for row in rows)


def _dds(w, h, raw):
    header = struct.pack('<7I11I8I5I', 124, 0x100f, h, w, w*3, 0, 0,
                         *([0]*11), 32, 0x40, 0, 24, 0xff0000, 0xff00, 0xff, 0,
                         0x1000, 0, 0, 0, 0)
    bgr = bytes(v for i in range(0, len(raw), 3) for v in (raw[i+2], raw[i+1], raw[i]))
    return b'DDS ' + header + bgr


def create(fmt, text):
    if fmt not in FORMATS:
        raise ValueError('Format inconnu')
    data = _load(text)
    if not isinstance(data, dict) or set(data) != {'width', 'height', 'samples'}:
        raise ValueError('width, height et samples requis')
    w, h, s = data['width'], data['height'], data['samples']
    if type(w) is not int or type(h) is not int or not 1 <= w <= 128 or not 1 <= h <= 128:
        raise ValueError('Dimensions 1 à 128 pixels')
    if not isinstance(s, list) or len(s) != w*h*3 or any(type(v) is not int or not 0 <= v <= 255 for v in s):
        raise ValueError('Échantillons RGB8 invalides')
    return {'psd': _psd, 'pcx': _pcx, 'sgi': _sgi, 'dds': _dds}[fmt](w, h, bytes(s))
