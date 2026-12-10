"""Bounded OpenEXR and AVI writers, without native codecs or file access."""
import json
import math
import struct

FORMATS = {
    'exr': ('OpenEXR RGB FLOAT non compressé', 'image/x-exr', '{"width":2,"height":1,"samples":[1,0.5,2,0,1,0]}'),
    'avi': ('AVI RGB24 non compressé, sans audio', 'video/x-msvideo', '{"width":2,"height":1,"fps":24,"frames":[[255,0,0,0,255,0],[0,0,255,255,255,255]]}'),
}


def require(ok):
    if not ok:
        raise ValueError('Paramètres hors limites ou incompatibles')


def pairs(items):
    out = {}
    for key, value in items:
        require(key not in out)
        out[key] = value
    return out


def dimensions(data, keys):
    require(isinstance(data, dict) and set(data) == set(keys))
    w, h = data['width'], data['height']
    require(type(w) is int and type(h) is int and 1 <= w <= 128 and 1 <= h <= 128)
    return w, h


def exr(data):
    w, h = dimensions(data, ('width', 'height', 'samples'))
    s = data['samples']
    require(isinstance(s, list) and len(s) == w*h*3)
    require(all(type(v) in (int, float) and -65536 <= v <= 65536 and math.isfinite(v) for v in s))
    def attr(name, kind, value):
        return name.encode('ascii')+b'\0'+kind.encode('ascii')+b'\0'+struct.pack('<I', len(value))+value
    channels = b''.join(c+b'\0'+struct.pack('<iB3xii', 2, 0, 1, 1) for c in (b'B', b'G', b'R'))+b'\0'
    box = struct.pack('<4i', 0, 0, w-1, h-1)
    header = struct.pack('<II', 20000630, 2)+b''.join((
        attr('channels', 'chlist', channels), attr('compression', 'compression', b'\0'),
        attr('dataWindow', 'box2i', box), attr('displayWindow', 'box2i', box),
        attr('lineOrder', 'lineOrder', b'\0'), attr('pixelAspectRatio', 'float', struct.pack('<f', 1)),
        attr('screenWindowCenter', 'v2f', struct.pack('<2f', 0, 0)),
        attr('screenWindowWidth', 'float', struct.pack('<f', 1)),
    ))+b'\0'
    offset = len(header)+8*h
    table = b''.join(struct.pack('<Q', offset+y*(8+w*12)) for y in range(h))
    blocks = []
    for y in range(h):
        row = s[y*w*3:(y+1)*w*3]
        payload = struct.pack('<'+'f'*(w*3), *(row[2::3]+row[1::3]+row[0::3]))
        blocks.append(struct.pack('<iI', y, len(payload))+payload)
    return header+table+b''.join(blocks)


def chunk(tag, payload):
    return tag+struct.pack('<I', len(payload))+payload+(b'\0' if len(payload)%2 else b'')


def avi(data):
    w, h = dimensions(data, ('width', 'height', 'fps', 'frames'))
    fps, frames = data['fps'], data['frames']
    require(type(fps) is int and fps in (12, 15, 24, 25, 30))
    require(isinstance(frames, list) and 1 <= len(frames) <= 120)
    require(len(frames)*w*h*3 <= 48000)
    stride = (w*3+3)&~3
    size = stride*h
    payloads = []
    for frame in frames:
        require(isinstance(frame, list) and len(frame) == w*h*3)
        require(all(type(v) is int and 0 <= v <= 255 for v in frame))
        rows = []
        for y in range(h-1, -1, -1):
            row = frame[y*w*3:(y+1)*w*3]
            rows.append(bytes(v for i in range(0,len(row),3) for v in (row[i+2],row[i+1],row[i]))+b'\0'*(stride-w*3))
        payloads.append(b''.join(rows))
    n = len(frames)
    avih = struct.pack('<14I', round(1000000/fps), size*fps, 0, 0x10, n, 0, 1, size, w, h, 0, 0, 0, 0)
    strh = struct.pack('<4s4sIHH8I4h', b'vids', b'DIB ', 0, 0, 0, 0, 1, fps, 0, n, size, 0xffffffff, 0, 0, 0, w, h)
    strf = struct.pack('<IiiHHIIiiII', 40, w, h, 1, 24, 0, size, 0, 0, 0, 0)
    hdrl = chunk(b'LIST', b'hdrl'+chunk(b'avih', avih)+chunk(b'LIST', b'strl'+chunk(b'strh', strh)+chunk(b'strf', strf)))
    movi = bytearray(b'movi')
    index = []
    for p in payloads:
        index.append(struct.pack('<4sIII', b'00db', 0x10, len(movi), len(p)))
        movi.extend(chunk(b'00db', p))
    return chunk(b'RIFF', b'AVI '+hdrl+chunk(b'LIST', bytes(movi))+chunk(b'idx1', b''.join(index)))


def create(fmt, text):
    require(fmt in FORMATS and isinstance(text, str) and 1 <= len(text) <= 80000)
    try:
        data = json.loads(text, object_pairs_hook=pairs, parse_constant=lambda _: require(False))
    except (RecursionError, UnicodeError) as exc:
        raise ValueError('JSON invalide') from exc
    return {'exr': exr, 'avi': avi}[fmt](data)
