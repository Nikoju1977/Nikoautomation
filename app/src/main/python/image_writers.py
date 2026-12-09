"""Small, dependency-free image writers. No file or network access."""
import json
import struct
import zlib

RGB = '{"width":2,"height":2,"samples":[255,0,0,0,255,0,0,0,255,255,255,255]}'
FORMATS = {
    'tga': ('Targa RGB24 non compressé', 'image/x-tga', RGB),
    'tif': ('TIFF RGB8 non compressé, une image', 'image/tiff', RGB),
    'qoi': ('Quite OK Image RGB8', 'image/qoi', RGB),
    'ico': ('Icône ICO, une image PNG RGB8', 'image/vnd.microsoft.icon', RGB),
    'xbm': ('X Bitmap monochrome', 'image/x-xbitmap', '{"width":3,"height":2,"samples":[1,0,1,0,1,0]}'),
}


def _pairs(pairs):
    data = {}
    for key, value in pairs:
        if key in data:
            raise ValueError('Clé dupliquée')
        data[key] = value
    return data


def _bad_constant(value):
    raise ValueError('Nombre non fini')


def _png(w, h, raw):
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag+data)&0xffffffff)
    scan = b''.join(b'\0'+raw[y*w*3:(y+1)*w*3] for y in range(h))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(scan))+chunk(b'IEND',b'')


def _tiff(w, h, raw):
    # Little-endian baseline TIFF, single strip, chunky RGB, top-left orientation.
    count = 11
    bits_offset = 8+2+count*12+4
    pixel_offset = bits_offset+6
    entries = [(256,4,1,w),(257,4,1,h),(258,3,3,bits_offset),
               (259,3,1,1),(262,3,1,2),(273,4,1,pixel_offset),(274,3,1,1),
               (277,3,1,3),(278,4,1,h),(279,4,1,len(raw)),(284,3,1,1)]
    return b'II'+struct.pack('<HIH',42,8,count)+b''.join(struct.pack('<HHII',*e) for e in entries)+struct.pack('<IHHH',0,8,8,8)+raw


def create(fmt, text):
    if fmt not in FORMATS or not isinstance(text,str) or not 1<=len(text)<=80000:
        raise ValueError('Format ou contenu invalide')
    try:
        data=json.loads(text,object_pairs_hook=_pairs,parse_constant=_bad_constant)
    except RecursionError as exc:
        raise ValueError('JSON trop profond') from exc
    if not isinstance(data,dict) or set(data)!={'width','height','samples'}:
        raise ValueError('width, height et samples requis')
    w,h,s=data['width'],data['height'],data['samples']
    mono=fmt=='xbm'
    if type(w) is not int or type(h) is not int or not 1<=w<=128 or not 1<=h<=128:
        raise ValueError('Dimensions 1 à 128 pixels')
    if not isinstance(s,list) or len(s)!=w*h*(1 if mono else 3) or any(type(v) is not int or not 0<=v<=(1 if mono else 255) for v in s):
        raise ValueError('Échantillons invalides')
    if mono:
        stride=(w+7)//8; packed=bytearray(stride*h)
        for y in range(h):
            for x in range(w):packed[y*stride+x//8] |= s[y*w+x]<<(x%8)
        values=', '.join(f'0x{v:02x}' for v in packed)
        return f'#define niko_width {w}\n#define niko_height {h}\nstatic unsigned char niko_bits[] = {{ {values} }};\n'.encode('ascii')
    raw=bytes(s)
    if fmt=='tga':
        bgr=bytes(v for i in range(0,len(raw),3) for v in (raw[i+2],raw[i+1],raw[i]))
        return struct.pack('<BBBHHBHHHHBB',0,0,2,0,0,0,0,0,w,h,24,32)+bgr
    if fmt=='tif':return _tiff(w,h,raw)
    if fmt=='qoi':
        return b'qoif'+struct.pack('>IIBB',w,h,3,0)+b''.join(b'\xfe'+raw[i:i+3] for i in range(0,len(raw),3))+b'\0'*7+b'\1'
    png=_png(w,h,raw)
    return struct.pack('<HHHBBBBHHII',0,1,1,w,h,0,0,1,24,len(png),22)+png
