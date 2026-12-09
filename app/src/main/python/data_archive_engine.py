"""Local read-only structured data profiling and bounded archive verification."""
import bz2
import csv
import hashlib
import io
import json
import lzma
import math
import re
import stat
import struct
import zipfile
import zlib
from pathlib import PurePosixPath

FORMATS=frozenset(('csv','tsv','json','jsonl','zip','tar','tar.gz','tar.xz','tar.bz2','gz','xz','bz2'))
INPUT=16*1024*1024
DATA=4*1024*1024
TOTAL=32*1024*1024
ENTRIES=512
ROWS=20000
CELLS=200000
TEXT=16000
NODES=100000
NUM=re.compile(r'[+-]?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)(?:[eE][+-]?[0-9]+)?\Z')

def sha(raw):return hashlib.sha256(raw).hexdigest()
def fail(message):raise ValueError(message)
def text_input(raw):
    text=raw.decode('utf-8-sig',errors='strict')
    if any(ord(c)<32 and c not in '\r\n\t' for c in text):fail('Texte UTF-8 invalide')
    return text

def numeric(value):
    if len(value)>128 or not NUM.fullmatch(value):return None
    try:v=float(value)
    except ValueError:return None
    return v if math.isfinite(v) else None

def profile_table(raw,fmt):
    reader=csv.reader(io.StringIO(text_input(raw),newline=''),delimiter=',' if fmt=='csv' else '\t',strict=True)
    header=next(reader,None)
    if not header or len(header)>64 or any(not h.strip() or len(h)>128 for h in header) or len(set(header))!=len(header):fail('En-têtes uniques non vides requis (64 colonnes maximum)')
    cols=[{'name':h,'missing':0,'numeric':0,'text':0,'min':None,'max':None} for h in header]
    sample=[];n=0
    for row in reader:
        n+=1
        if n>ROWS or n*len(header)>CELLS:fail('Budget lignes/cellules dépassé')
        if len(row)!=len(header) or any(len(v)>8192 for v in row):fail('Ligne non rectangulaire ou cellule trop longue')
        if n<=5:sample.append([v[:120] for v in row])
        for c,v in zip(cols,row):
            if not v.strip():c['missing']+=1;continue
            val=numeric(v.strip())
            if val is None:c['text']+=1;continue
            c['numeric']+=1
            c['min']=val if c['min'] is None else min(c['min'],val)
            c['max']=val if c['max'] is None else max(c['max'],val)
    return {'rows':n,'columns':len(header),'profiles':cols,'sample':sample,'sampleCellsMaxChars':120,'numericInterpretation':'finite decimal, dot separator, no formula evaluation'}

def pairs(items):
    result={}
    for k,v in items:
        if k in result:fail('Clé JSON dupliquée')
        result[k]=v
    return result
def j_int(s):
    if len(s)>128:fail('Entier JSON trop long')
    return int(s)
def j_float(s):
    if len(s)>128:fail('Nombre JSON trop long')
    v=float(s)
    if not math.isfinite(v):fail('Nombre JSON non fini')
    return v
def check_depth(text):
    depth=0;quoted=False;escaped=False
    for c in text:
        if quoted:
            if escaped:escaped=False
            elif c=='\\':escaped=True
            elif c=='"':quoted=False
        elif c=='"':quoted=True
        elif c in '[{':
            depth+=1
            if depth>64:fail('Profondeur JSON excessive')
        elif c in ']}':depth-=1
def parse_json(text):
    check_depth(text)
    return json.loads(text,object_pairs_hook=pairs,parse_int=j_int,parse_float=j_float,parse_constant=lambda _:fail('Constante JSON non standard'))
def profile_json(raw,fmt):
    text=text_input(raw)
    kinds={'object':0,'array':0,'string':0,'number':0,'boolean':0,'null':0}
    count=0;maxdepth=0
    def visit(root):
        nonlocal count,maxdepth
        stack=[(root,0)]
        while stack:
            v,d=stack.pop()
            count+=1;maxdepth=max(maxdepth,d)
            if count>NODES or len(stack)>NODES:fail('Budget noeuds JSON dépassé')
            if isinstance(v,dict):
                kinds['object']+=1
                if len(v)>NODES-count-len(stack):fail('Budget noeuds JSON dépassé')
                stack.extend((x,d+1) for x in v.values())
            elif isinstance(v,list):
                kinds['array']+=1
                if len(v)>NODES-count-len(stack):fail('Budget noeuds JSON dépassé')
                stack.extend((x,d+1) for x in v)
            elif v is None:kinds['null']+=1
            elif isinstance(v,bool):kinds['boolean']+=1
            elif isinstance(v,str):kinds['string']+=1
            else:kinds['number']+=1
    if fmt=='json':
        root=parse_json(text);visit(root)
        keys=[k[:120] for k in list(root)[:64]] if isinstance(root,dict) else []
        return {'root':'object' if isinstance(root,dict) else 'array' if isinstance(root,list) else 'scalar','topLevelItems':len(root) if isinstance(root,(dict,list)) else 1,'topLevelKeys':keys,'nodes':count,'depth':maxdepth,'types':kinds}
    n=0
    for line in io.StringIO(text):
        if not line.strip():fail('Ligne JSONL vide')
        n+=1
        if n>ROWS:fail('Budget lignes JSONL dépassé')
        visit(parse_json(line))
    if not n:fail('JSONL vide')
    return {'records':n,'nodes':count,'depth':maxdepth,'types':kinds}

def safe_name(name,seen):
    p=PurePosixPath(name)
    if not name or len(name)>240 or any(ord(c)<32 or ord(c)==127 for c in name) or '\\' in name or ':' in name or p.is_absolute() or '..' in p.parts:
        fail('Chemin archive refusé')
    canonical=str(p)
    if canonical=='.' or canonical in seen:fail('Nom archive dupliqué ou vide')
    seen.add(canonical);return canonical

def archive_result(entries,total,kind):
    return {'archive':kind,'entries':len(entries),'uncompressedFileBytes':total,'filesVerified':sum(e['kind']=='file' for e in entries),'inventory':entries[:60],'inventoryLimited':len(entries)>60,'extracted':False}
def inspect_zip(raw):
    # Bound central directory before ZipFile eagerly allocates records.
    tail=raw.rfind(b'PK\x05\x06',max(0,len(raw)-65557))
    if tail<0 or tail+22>len(raw):fail('Annuaire ZIP absent')
    disk,cd_disk,local,n,cd_size,cd_offset,comment=struct.unpack_from('<HHHHIIH',raw,tail+4)
    if disk or cd_disk or local!=n or n>ENTRIES or cd_size>256*1024 or cd_offset+cd_size!=tail or tail+22+comment!=len(raw):fail('Annuaire ZIP hors limites')
    entries=[];seen=set();total=0
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        infos=z.infolist()
        if len(infos)!=n:fail('Nombre de composants ZIP incohérent')
        for e in infos:
            name=safe_name(e.orig_filename,seen)
            mode=(e.external_attr>>16)&0xffff
            kind=stat.S_IFMT(mode) if e.create_system==3 else 0
            if kind not in (0,stat.S_IFREG,stat.S_IFDIR) or (kind==stat.S_IFDIR and not e.is_dir()) or (kind==stat.S_IFREG and e.is_dir()):fail('Lien ou fichier spécial ZIP refusé')
            if e.flag_bits&1 or e.compress_type not in (zipfile.ZIP_STORED,zipfile.ZIP_DEFLATED):fail('ZIP chiffré ou codec non pris en charge')
            if e.file_size<0 or total+e.file_size>TOTAL:fail('Budget ZIP décompressé dépassé')
            if e.is_dir() and e.file_size:fail('Dossier ZIP incohérent')
            digest=hashlib.sha256();size=0
            with z.open(e) as f:
                while True:
                    data=f.read(65536)
                    if not data:break
                    size+=len(data)
                    if size>e.file_size or total+size>TOTAL:fail('Taille ZIP incohérente')
                    digest.update(data)
            if size!=e.file_size:fail('Taille ZIP incohérente')
            total+=size
            entries.append({'name':name,'kind':'directory' if e.is_dir() else 'file','bytes':size,'sha256':None if e.is_dir() else digest.hexdigest()})
    return archive_result(entries,total,'zip')

def octal(field):
    value=field.strip(b' \0')
    if not value:return 0
    if not re.fullmatch(b'[0-7]{1,12}',value):fail('Champ TAR non octal')
    return int(value,8)
def tar_string(field):
    a,sep,b=field.partition(b'\0')
    if sep and any(b):fail('Nom TAR ambigu')
    return a.decode('utf-8',errors='strict')
def inspect_tar(raw,fmt):
    if len(raw)<1024 or len(raw)%512:fail('TAR tronqué')
    entries=[];seen=set();total=0;pos=0
    while pos+512<=len(raw):
        header=raw[pos:pos+512];pos+=512
        if not any(header):
            if pos+512>len(raw) or any(raw[pos:]):fail('Fin TAR invalide')
            return archive_result(entries,total,fmt)
        if len(entries)>=ENTRIES:fail('Trop de composants TAR')
        if header[257:263]!=b'ustar\0' or header[263:265]!=b'00':fail('USTAR POSIX simple requis (PAX/GNU non pris en charge)')
        checksum=sum(header[:148])+8*32+sum(header[156:])
        if octal(header[148:156])!=checksum:fail('Somme de contrôle TAR invalide')
        prefix=tar_string(header[345:500]);name=tar_string(header[:100])
        name=safe_name(prefix+'/'+name if prefix else name,seen)
        t=header[156:157];size=octal(header[124:136])
        if t not in (b'0',b'\0',b'5') or (t==b'5' and size):fail('Lien, extension ou fichier spécial TAR refusé')
        end=pos+size;next_pos=pos+((size+511)//512)*512
        if total+size>TOTAL or next_pos>len(raw):fail('Budget ou taille TAR invalide')
        if any(raw[end:next_pos]):fail('Bourrage TAR invalide')
        entries.append({'name':name,'kind':'directory' if t==b'5' else 'file','bytes':size,'sha256':None if t==b'5' else sha(memoryview(raw)[pos:end])})
        total+=size;pos=next_pos
    fail('Fin TAR absente')

def decompress(raw,kind):
    # One stream only: explicit rejection of trailing/concatenated members.
    if kind=='gz':d=zlib.decompressobj(16+zlib.MAX_WBITS)
    elif kind=='bz2':d=bz2.BZ2Decompressor()
    elif kind=='xz':d=lzma.LZMADecompressor(format=lzma.FORMAT_XZ,memlimit=64*1024*1024)
    else:fail('Codec inconnu')
    data=d.decompress(raw,TOTAL+1)
    if len(data)>TOTAL or not d.eof or d.unused_data or getattr(d,'unconsumed_tail',b''):fail('Flux compressé tronqué, concaténé ou hors budget')
    return data

def extract(inbox,ident,fmt):
    if not isinstance(fmt,str) or fmt not in FORMATS:fail('Format données/archive inconnu')
    meta,path=inbox.entry(ident);limit=DATA if fmt in ('csv','tsv','json','jsonl') else INPUT
    if not 1<=meta['bytes']<=limit:fail('Taille de source hors budget')
    with path.open('rb') as f:raw=f.read(limit+1)
    if len(raw)!=meta['bytes'] or sha(raw)!=meta['sha256']:fail('Empreinte source invalide')
    try:
        if fmt in ('csv','tsv'):report=profile_table(raw,fmt)
        elif fmt in ('json','jsonl'):report=profile_json(raw,fmt)
        elif fmt=='zip':report=inspect_zip(raw)
        elif fmt=='tar':report=inspect_tar(raw,fmt)
        else:
            data=decompress(raw,fmt.split('.')[-1])
            report=inspect_tar(data,fmt) if fmt.startswith('tar.') else {'stream':fmt,'uncompressedBytes':len(data),'sha256':sha(data),'extracted':False}
        text=json.dumps(report,ensure_ascii=True,allow_nan=False,indent=2)
    except (csv.Error,zipfile.BadZipFile,UnicodeError,OverflowError,OSError,EOFError,RuntimeError,zlib.error,lzma.LZMAError,RecursionError) as exc:raise ValueError('Données ou archive illisibles / non prises en charge') from exc
    return {'format':fmt,'text':text[:TEXT],'truncated':len(text)>TEXT,'sourceSha256':meta['sha256'],'originalPreserved':True,'reportType':'data-archive-read-only'}
