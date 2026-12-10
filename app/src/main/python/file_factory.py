"""Bounded offline file writers. No network, arbitrary paths or code execution."""
import bz2, lzma, csv, gzip, html, io, json, math, re, struct, tarfile, wave, zipfile, zlib
from xml.sax.saxutils import escape
from format_extensions import FORMATS as EXTENDED_FORMATS, create as create_extended
from image_writers import FORMATS as IMAGE_WRITERS, create as create_image
from raster_writers import FORMATS as RASTER_WRITERS, create as create_raster
from exchange_writers import FORMATS as EXCHANGE_WRITERS, create as create_exchange
from media_exchange_writers import FORMATS as MEDIA_EXCHANGE_WRITERS, create as create_media_exchange
from creative_writers import FORMATS as CREATIVE_WRITERS, create as create_creative
from cinema_binary_writers import FORMATS as CINEMA_BINARY_WRITERS, create as create_cinema_binary

MAX_INPUT=80000
MAX_OUTPUT=8_000_000
FORMATS={
 'txt':('Texte UTF-8','text/plain','Bonjour Studio Niko'),
 'md':('Markdown','text/markdown','# Studio Niko\nUn projet créatif.'),
 'html':('Document HTML depuis Markdown','text/html','# Studio Niko\nUn projet créatif.'),
 'json':('JSON validé','application/json','{"studio":"Niko","score":10}'),
 'csv':('CSV depuis tableau JSON','text/csv','[["Nom","Score"],["Niko",10]]'),
 'tsv':('TSV depuis tableau JSON','text/tab-separated-values','[["Nom","Score"],["Niko",10]]'),
 'xlsx':('Classeur Excel (openpyxl)','application/vnd.openxmlformats-officedocument.spreadsheetml.sheet','[["Nom","Score"],["Niko",10]]'),
 'docx':('Document Word simple','application/vnd.openxmlformats-officedocument.wordprocessingml.document','Studio Niko\nNote de production'),
 'odt':('Document OpenDocument texte','application/vnd.oasis.opendocument.text','Studio Niko\nNote de production'),
 'py':('Source Python, non exécutée','text/x-python','print("Studio Niko")'),
 'js':('Source JavaScript, non exécutée','text/javascript','console.log("Studio Niko");'),
 'css':('Feuille CSS','text/css','body { color: #222; }'),
 'sql':('Script SQL, non exécuté','application/sql','SELECT 1;'),
 'zip':('Archive ZIP de fichiers texte','application/zip','{"README.md":"# Studio Niko","main.py":"print(1)"}'),
 'tar.gz':('Archive TAR compressée','application/gzip','{"README.md":"# Studio Niko","main.py":"print(1)"}'),
 'gz':('Texte compressé GZIP','application/gzip','Studio Niko'),
 'jsonl':('JSON Lines depuis une liste JSON','application/x-ndjson','[{"studio":"Niko"},{"studio":"Automation"}]'),
 'tar':('Archive TAR USTAR de fichiers texte','application/x-tar','{"README.md":"# Studio Niko","main.py":"print(1)"}'),
 'tar.xz':('Archive TAR USTAR compressée XZ','application/x-xz','{"README.md":"# Studio Niko","main.py":"print(1)"}'),
 'tar.bz2':('Archive TAR USTAR compressée BZIP2','application/x-bzip2','{"README.md":"# Studio Niko","main.py":"print(1)"}'),
 'xz':('Texte compressé XZ','application/x-xz','Studio Niko'),
 'bz2':('Texte compressé BZIP2','application/x-bzip2','Studio Niko'),
 'mid':('Séquence MIDI (Mido)','audio/midi','{"bpm":122,"notes":[60,64,67,72]}'),
 'wav':('Audio PCM : son synthétique','audio/wav','{"hz":440,"seconds":2}'),
 'svg':('QR code vectoriel (qrcode)','image/svg+xml','Studio Niko'),
 'png':('QR code bitmap (qrcode + zlib)','image/png','Studio Niko'),
 'pdf':('Document PDF texte (Android)','application/pdf','Studio Niko\nNote de production'),
 'mp4':('Animation vidéo H.264 (Android, encodeur requis)','video/mp4','Studio Niko'),
 'm4a':('Audio AAC (Android, encodeur requis)','audio/mp4','{"hz":440,"seconds":2}'),
}
FORMATS.update(EXTENDED_FORMATS)
FORMATS.update(IMAGE_WRITERS)
FORMATS.update(RASTER_WRITERS)
FORMATS.update(EXCHANGE_WRITERS)
FORMATS.update(MEDIA_EXCHANGE_WRITERS)
FORMATS.update(CREATIVE_WRITERS)
FORMATS.update(CINEMA_BINARY_WRITERS)
NATIVE={'pdf','mp4','m4a'}

def catalog():
    return [{'id':k,'label':v[0],'mime':v[1],'example':v[2],'native':k in NATIVE} for k,v in FORMATS.items()]

def parse(s):
    return json.loads(s,parse_constant=lambda _: (_ for _ in ()).throw(ValueError('JSON non fini')))

def table(s):
    rows=parse(s)
    if not isinstance(rows,list) or not 1<=len(rows)<=1000 or not isinstance(rows[0],list) or not 1<=len(rows[0])<=40:raise ValueError('Tableau de lignes attendu (1000 x 40 maximum)')
    n=len(rows[0]);out=[]
    for row in rows:
        if not isinstance(row,list) or len(row)!=n:raise ValueError('Lignes de même largeur requises')
        if any(type(x) not in (str,int,float,bool,type(None)) or (isinstance(x,str) and len(x)>4000) for x in row):raise ValueError('Cellule invalide')
        # Do not export spreadsheet formulas supplied by untrusted inputs.
        out.append([("'"+x if isinstance(x,str) and x.lstrip().startswith(('=','+','-','@')) else x) for x in row])
    return out

def files(s):
    d=parse(s)
    if not isinstance(d,dict) or not 1<=len(d)<=30:raise ValueError('Objet JSON nom: contenu, 1 à 30 fichiers')
    for k,v in d.items():
        if not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9_.-]{0,80}',k) or '..' in k or not isinstance(v,str):raise ValueError('Nom simple ou contenu invalide')
    return d

def zip_bytes(entries):
    b=io.BytesIO()
    with zipfile.ZipFile(b,'w',zipfile.ZIP_DEFLATED) as z:
        for name,value in entries.items():z.writestr(name,value)
    return b.getvalue()

def xml_text(s):
    if any(ord(c)<32 and c not in '\t\n\r' for c in s):raise ValueError('Caractère XML interdit')
    return escape(s)

def docx(s):
    w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'
    p=''.join('<w:p><w:r><w:t xml:space="preserve">'+xml_text(line)+'</w:t></w:r></w:p>' for line in s.split('\n'))
    return zip_bytes({'[Content_Types].xml':'<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>', '_rels/.rels':'<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>', 'word/document.xml':'<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="'+w+'"><w:body>'+p+'<w:sectPr/></w:body></w:document>'})

def odt(s):
    b=io.BytesIO();mime=FORMATS['odt'][1];p=''.join('<text:p>'+xml_text(l)+'</text:p>' for l in s.split('\n'))
    with zipfile.ZipFile(b,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('mimetype',mime,compress_type=zipfile.ZIP_STORED)
        z.writestr('content.xml','<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2"><office:body><office:text>'+p+'</office:text></office:body></office:document-content>')
        z.writestr('META-INF/manifest.xml','<?xml version="1.0"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="'+mime+'"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>')
    return b.getvalue()

def tone(s):
    a=parse(s)
    if not isinstance(a,dict) or set(a)!={'hz','seconds'} or any(type(a[k]) not in (int,float) or not math.isfinite(a[k]) for k in a) or not 20<=a['hz']<=15000 or not .1<=a['seconds']<=10:raise ValueError('hz 20–15000, seconds 0.1–10')
    return a

def qr(s,fmt):
    import qrcode
    if not 1<=len(s.encode())<=500:raise ValueError('QR : 1 à 500 octets UTF-8')
    q=qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M,box_size=1,border=4);q.add_data(s);q.make(fit=True);matrix=q.get_matrix();n=len(matrix)
    if fmt=='svg':
        path=''.join(f'M{x} {y}h1v1h-1z' for y,row in enumerate(matrix) for x,v in enumerate(row) if v)
        return f'<svg xmlns="http://www.w3.org/2000/svg" width="{n*8}" height="{n*8}" viewBox="0 0 {n} {n}" shape-rendering="crispEdges"><rect width="100%" height="100%" fill="white"/><path d="{path}" fill="black"/></svg>'.encode()
    scale=6;size=n*scale
    raw=b''.join((b'\0'+b''.join((b'\0' if v else b'\xff')*scale for v in row))*scale for row in matrix)
    def chunk(t,d):return struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)&0xffffffff)
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',size,size,8,0,0,0,0))+chunk(b'IDAT',zlib.compress(raw))+chunk(b'IEND',b'')

def create(fmt,s):
    if fmt not in FORMATS or fmt in NATIVE or not isinstance(s,str) or not 1<=len(s)<=MAX_INPUT:raise ValueError('Format ou contenu invalide')
    if fmt in CINEMA_BINARY_WRITERS:out=create_cinema_binary(fmt,s)
    elif fmt in CREATIVE_WRITERS:out=create_creative(fmt,s)
    elif fmt in MEDIA_EXCHANGE_WRITERS:out=create_media_exchange(fmt,s)
    elif fmt in EXCHANGE_WRITERS:out=create_exchange(fmt,s)
    elif fmt in RASTER_WRITERS:out=create_raster(fmt,s)
    elif fmt in IMAGE_WRITERS:out=create_image(fmt,s)
    elif fmt in EXTENDED_FORMATS:out=create_extended(fmt,s)
    elif fmt in {'txt','md','py','js','css','sql'}:out=s.encode()
    elif fmt=='json':out=json.dumps(parse(s),ensure_ascii=False,indent=2,allow_nan=False).encode()
    elif fmt=='jsonl':
        from data_archive_engine import parse_json
        rows=parse_json(s)
        if not isinstance(rows,list) or not 1<=len(rows)<=1000:raise ValueError('Liste JSON de 1 à 1000 enregistrements requise')
        out=('\n'.join(json.dumps(row,ensure_ascii=True,allow_nan=False,separators=(',',':')) for row in rows)+'\n').encode('utf-8')
    elif fmt=='html':
        from markdown_it import MarkdownIt
        out=('<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Studio Niko</title></head><body>'+MarkdownIt('commonmark',{'html':False}).render(s)+'</body></html>').encode()
    elif fmt in {'csv','tsv','xlsx'}:
        rows=table(s);b=io.StringIO(newline='')
        if fmt=='xlsx':
            from openpyxl import Workbook
            book=Workbook();sheet=book.active;sheet.title='Données'
            for row in rows:sheet.append(row)
            bb=io.BytesIO();book.save(bb);out=bb.getvalue()
        else:csv.writer(b,delimiter='\t' if fmt=='tsv' else ',').writerows(rows);out=b.getvalue().encode('utf-8-sig')
    elif fmt=='docx':out=docx(s)
    elif fmt=='odt':out=odt(s)
    elif fmt=='zip':out=zip_bytes(files(s))
    elif fmt in {'tar','tar.gz','tar.xz','tar.bz2'}:
        b=io.BytesIO()
        mode={'tar':'w:','tar.gz':'w:gz','tar.xz':'w:xz','tar.bz2':'w:bz2'}[fmt]
        with tarfile.open(fileobj=b,mode=mode,format=tarfile.USTAR_FORMAT) as t:
            for name,val in files(s).items():
                d=val.encode();info=tarfile.TarInfo(name);info.size=len(d);t.addfile(info,io.BytesIO(d))
        out=b.getvalue()
    elif fmt=='gz':out=gzip.compress(s.encode(),mtime=0)
    elif fmt=='xz':out=lzma.compress(s.encode(),format=lzma.FORMAT_XZ,preset=3)
    elif fmt=='bz2':out=bz2.compress(s.encode(),compresslevel=5)
    elif fmt=='mid':
        import mido
        d=parse(s)
        if not isinstance(d,dict) or set(d)!={'bpm','notes'} or type(d['bpm']) not in (int,float) or not 30<=d['bpm']<=300 or not isinstance(d['notes'],list) or not 1<=len(d['notes'])<=128 or any(type(n) is not int or not 0<=n<=127 for n in d['notes']):raise ValueError('bpm 30–300, notes MIDI 0–127, max 128')
        f=mido.MidiFile();t=f.add_track();t.append(mido.MetaMessage('set_tempo',tempo=mido.bpm2tempo(d['bpm'])))
        for n in d['notes']:t.extend([mido.Message('note_on',note=n,velocity=80,time=0),mido.Message('note_off',note=n,velocity=0,time=240)])
        b=io.BytesIO();f.save(file=b);out=b.getvalue()
    elif fmt=='wav':
        d=tone(s);rate=44100;n=int(rate*d['seconds']);b=io.BytesIO();samples=bytearray()
        for i in range(n):samples+=struct.pack('<h',int(8000*math.sin(2*math.pi*d['hz']*i/rate)*min(1,i/220,(n-1-i)/220)))
        with wave.open(b,'wb') as w:w.setparams((1,2,rate,n,'NONE','not compressed'));w.writeframes(samples)
        out=b.getvalue()
    else:out=qr(s,fmt)
    if not out or len(out)>MAX_OUTPUT:raise ValueError('Fichier vide ou trop volumineux')
    return out
