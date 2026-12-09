"""Deterministic tiny ONNX probes, no external Python dependencies."""
from pathlib import Path
import struct
def varint(n):
    b=bytearray()
    while n>127:b.append((n&127)|128);n>>=7
    b.append(n);return bytes(b)
def integer(f,n):return varint(f*8)+varint(n)
def blob(f,b):
    if isinstance(b,str):b=b.encode()
    return varint(f*8+2)+varint(len(b))+b
def tensor(name,dims,dtype,raw):
    return b''.join(integer(1,d) for d in dims)+integer(2,dtype)+blob(8,name)+blob(9,raw)
def value(name,dims,dtype=1):
    shape=b''.join(blob(1,integer(1,d)) for d in dims)
    return blob(1,name)+blob(2,blob(1,integer(1,dtype)+blob(2,shape)))
def node(op,inputs,outputs):
    return b''.join(blob(1,i) for i in inputs)+b''.join(blob(2,o) for o in outputs)+blob(4,op)
def model(name,nodes,weights):
    graph=b''.join(blob(1,n) for n in nodes)+blob(2,name)+b''.join(blob(5,t) for t in weights)+blob(11,value('x',[1,4]))+blob(12,value('y',[1,2]))
    return integer(1,8)+blob(2,'Studio Niko')+blob(7,graph)+blob(8,integer(2,13))
def float32(*v):return struct.pack('<'+'f'*len(v),*v)
def models():
    yield 'float.onnx',model('float_probe',[node('MatMul',['x','w'],['y'])],[tensor('w',[4,2],1,float32(1,0,0,1,1,0,0,1))])
    weights=[tensor('s',[],1,float32(.5)),tensor('z',[],2,bytes([128])),tensor('ys',[],1,float32(.25)),tensor('yz',[],2,bytes([128])),tensor('w',[4,2],2,bytes([130,128,128,130,130,128,128,130]))]
    nodes=[node('QuantizeLinear',['x','s','z'],['qx']),node('QLinearMatMul',['qx','s','z','w','s','z','ys','yz'],['qy']),node('DequantizeLinear',['qy','ys','yz'],['y'])]
    yield 'quant.onnx',model('uint8_probe',nodes,weights)
if __name__=='__main__':
    folder=Path(__file__).resolve().parents[1]/'app/src/main/assets/neural';folder.mkdir(parents=True,exist_ok=True)
    for name,data in models():(folder/name).write_bytes(data)
