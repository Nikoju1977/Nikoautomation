"""Bounded creative exchange writers using only Python's standard library."""
import io
import math
import struct
import xml.etree.ElementTree as ET
import zipfile
import zlib
from exchange_writers import load, fields, require, safe_text, vector

RGB = '{"width":2,"height":1,"samples":[255,0,0,0,0,255]}'
FORMATS = {
    'hdr': ('Radiance RGBE, lumière linéaire', 'image/vnd.radiance', '{"width":8,"height":1,"samples":[1,0.5,2,1,0.5,2,1,0.5,2,1,0.5,2,1,0.5,2,1,0.5,2,1,0.5,2,1,0.5,2]}'),
    'ora': ('OpenRaster, un calque RGB', 'image/openraster', RGB),
    'fits': ('FITS, image scientifique UINT8', 'image/fits', '{"width":2,"height":2,"samples":[0,64,128,255]}'),
    'icns': ('ICNS, icône PNG 16x16 unie', 'image/icns', '{"color":[24,72,128]}'),
    'xml': ('XML, enregistrements texte', 'application/xml', '{"records":[{"name":"Studio Niko","mode":"local"}]}'),
    'rtf': ('RTF, texte Unicode simple', 'application/rtf', '{"text":"Studio Niko\\nCréation"}'),
    'xmp': ('XMP RDF, titre et description', 'application/rdf+xml', '{"title":"Studio Niko","description":"Image originale"}'),
    'dxf': ('DXF R12 ASCII, segments 3D', 'image/vnd.dxf', '{"lines":[[[0,0,0],[1,1,0]]]}'),
}


def raster(data, channels, maximum, integer=True):
    fields(data, ('width','height','samples'))
    w,h,s = data['width'],data['height'],data['samples']
    require(type(w) is int and type(h) is int and 1 <= w <= 128 and 1 <= h <= 128)
    require(isinstance(s,list) and len(s)==w*h*channels)
    require(all(type(x) in ((int,) if integer else (int,float)) and 0 <= x <= maximum for x in s))
    return w,h,s


def png(w,h,s):
    def chunk(tag,raw):
        return struct.pack('>I',len(raw))+tag+raw+struct.pack('>I',zlib.crc32(tag+raw)&0xffffffff)
    raw=bytes(s)
    rows=b''.join(b'\0'+raw[y*w*3:(y+1)*w*3] for y in range(h))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(rows))+chunk(b'IEND',b'')


def hdr(data):
    w,h,s=raster(data,3,65536,False)
    require(w>=8)
    out=bytearray(f'#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y {h} +X {w}\n'.encode('ascii'))
    for y in range(h):
        out.extend((2,2,w>>8,w&255))
        scan=[]
        for i in range(y*w*3,(y+1)*w*3,3):
            v=s[i:i+3];m=max(v)
            if m<1e-32: scan.append((0,0,0,0));continue
            f,e=math.frexp(m);scale=f*256/m
            scan.append(tuple(min(255,int(x*scale)) for x in v)+(e+128,))
        for c in range(4):
            for i in range(0,w,128):
                part=scan[i:i+128];out.append(len(part));out.extend(p[c] for p in part)
    return bytes(out)


def ora(data):
    w,h,s=raster(data,3,255)
    raw=png(w,h,s)
    root=ET.Element('image',{'version':'0.0.3','w':str(w),'h':str(h),'name':'Studio Niko'})
    stack=ET.SubElement(root,'stack')
    ET.SubElement(stack,'layer',{'name':'Image','src':'data/layer.png','opacity':'1.0','visibility':'visible','composite-op':'svg:src-over','x':'0','y':'0'})
    b=io.BytesIO()
    with zipfile.ZipFile(b,'w') as z:
        z.writestr('mimetype',b'image/openraster',compress_type=zipfile.ZIP_STORED)
        z.writestr('stack.xml',ET.tostring(root,encoding='utf-8',xml_declaration=True))
        for path in ('data/layer.png','mergedimage.png','Thumbnails/thumbnail.png'):z.writestr(path,raw)
    return b.getvalue()


def fits(data):
    w,h,s=raster(data,1,255)
    cards=[f'{key:8}= {val:>20}'.ljust(80) for key,val in [('SIMPLE','T'),('BITPIX',8),('NAXIS',2),('NAXIS1',w),('NAXIS2',h)]]
    header=(''.join(cards)+'END'.ljust(80)).encode('ascii')
    raw=bytes(s)
    return header+b' '*(-len(header)%2880)+raw+b'\0'*(-len(raw)%2880)


def icns(data):
    fields(data,('color',));c=data['color']
    require(isinstance(c,list) and len(c)==3 and all(type(x) is int and 0<=x<=255 for x in c))
    raw=png(16,16,c*256)
    return b'icns'+struct.pack('>I',16+len(raw))+b'icp4'+struct.pack('>I',8+len(raw))+raw


def xml(data):
    fields(data,('records',));records=data['records']
    require(isinstance(records,list) and 1<=len(records)<=200)
    root=ET.Element('records')
    for record in records:
        require(isinstance(record,dict) and 1<=len(record)<=64)
        node=ET.SubElement(root,'record')
        for key,value in record.items():ET.SubElement(node,'field',{'name':safe_text(key,100)}).text=safe_text(value,2000)
    return ET.tostring(root,encoding='utf-8',xml_declaration=True)


def rtf(data):
    fields(data,('text',));s=data['text']
    require(isinstance(s,str) and 1<=len(s)<=16000)
    out=['{\\rtf1\\ansi\\ansicpg1252\\uc1\\deff0{\\fonttbl{\\f0 Arial;}}\\f0\\fs24 ']
    for c in s:
        if c=='\n':out.append('\\par\n');continue
        safe_text(c,1)
        if c in '\\{}':out.append('\\'+c)
        elif ord(c)<127:out.append(c)
        else:
            raw=c.encode('utf-16-le')
            out.extend(f'\\u{v}?' for v in struct.unpack('<'+'h'*(len(raw)//2),raw))
    return (''.join(out)+'}').encode('ascii')


def xmp(data):
    fields(data,('title','description'))
    root=ET.Element('x:xmpmeta',{'xmlns:x':'adobe:ns:meta/','xmlns:rdf':'http://www.w3.org/1999/02/22-rdf-syntax-ns#','xmlns:dc':'http://purl.org/dc/elements/1.1/'})
    desc=ET.SubElement(ET.SubElement(root,'rdf:RDF'),'rdf:Description',{'rdf:about':''})
    for key in ('title','description'):
        alt=ET.SubElement(ET.SubElement(desc,'dc:'+key),'rdf:Alt')
        ET.SubElement(alt,'rdf:li',{'xml:lang':'x-default'}).text=safe_text(data[key],2000)
    return ET.tostring(root,encoding='utf-8',xml_declaration=True)


def dxf(data):
    fields(data,('lines',));lines=data['lines']
    require(isinstance(lines,list) and 1<=len(lines)<=2000)
    out=['0','SECTION','2','HEADER','9','$ACADVER','1','AC1009','0','ENDSEC','0','SECTION','2','ENTITIES']
    for line in lines:
        require(isinstance(line,list) and len(line)==2)
        a,b=[vector(v,3,-1000000,1000000) for v in line]
        require(a!=b)
        out.extend(['0','LINE','8','0'])
        for code,value in zip((10,20,30,11,21,31),a+b):out.extend([str(code),str(value)])
    return ('\n'.join(out+['0','ENDSEC','0','EOF'])+'\n').encode('ascii')


def create(fmt,text):
    require(fmt in FORMATS)
    return globals()[fmt](load(text))
