"""Bounded read-only extraction of Office/OpenDocument packages. No external I/O."""
import hashlib
import io
import re
import zipfile
import xml.etree.ElementTree as ET
from pathlib import PurePosixPath

INPUT=16*1024*1024
TOTAL=32*1024*1024
XML=2*1024*1024
ENTRIES=512
NODES=40000
TEXT=16000
NS={
 'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main',
 'a':'http://schemas.openxmlformats.org/drawingml/2006/main',
 's':'http://schemas.openxmlformats.org/spreadsheetml/2006/main',
 'office':'urn:oasis:names:tc:opendocument:xmlns:office:1.0',
 'text':'urn:oasis:names:tc:opendocument:xmlns:text:1.0',
 'table':'urn:oasis:names:tc:opendocument:xmlns:table:1.0',
 'draw':'urn:oasis:names:tc:opendocument:xmlns:drawing:1.0',
 'p':'http://schemas.openxmlformats.org/presentationml/2006/main',
}
ODF={'odt':'text','ods':'spreadsheet','odp':'presentation'}
FORMATS={'docx','pptx','xlsx',*ODF}
def tag(ns,name):return '{'+NS[ns]+'}'+name
def children(root,ns,name):return root.iter(tag(ns,name))

class Output:
    def __init__(self):self.parts=[];self.length=0;self.truncated=False;self.nodes=0
    def add(self,text):
        if not text:return
        text=''.join(c for c in text if ord(c)>=32 or c in '\t\n\r')
        rem=TEXT-self.length
        if not rem:self.truncated=True;return
        item=(text+'\n')[:rem];self.parts.append(item);self.length+=len(item)
        if len(item)<len(text)+1:self.truncated=True
    def result(self):return ''.join(self.parts).rstrip('\n')

class Package:
    def __init__(self,z,out):
        self.z=z;self.out=out;self.names={}
        infos=z.infolist()
        if len(infos)>ENTRIES:raise ValueError('Trop de composants ZIP')
        total=0
        for e in infos:
            name=e.filename
            p=PurePosixPath(name)
            if not name or len(name)>240 or '\\' in name or p.is_absolute() or '..' in p.parts or name in self.names:
                raise ValueError('Nom de composant ZIP invalide')
            if e.flag_bits&1 or e.compress_type not in (zipfile.ZIP_STORED,zipfile.ZIP_DEFLATED):
                raise ValueError('ZIP chiffré ou compression non prise en charge')
            if e.file_size<0 or e.file_size>TOTAL:raise ValueError('Composant ZIP trop volumineux')
            total+=e.file_size
            if total>TOTAL:raise ValueError('Budget ZIP décompressé dépassé')
            self.names[name]=e
    def read(self,name,limit):
        e=self.names.get(name)
        if e is None or e.is_dir() or e.file_size>limit:raise ValueError('Composant absent ou trop volumineux : '+name)
        with self.z.open(e) as f:raw=f.read(limit+1)
        if len(raw)!=e.file_size or len(raw)>limit:raise ValueError('Taille ZIP incohérente')
        return raw
    def xml(self,name):
        text=self.read(name,XML).decode('utf-8-sig',errors='strict')
        # UTF-8 only; reject declarations that can expand entities before parsing.
        if '\x00' in text or re.search(r'<!\s*(?:DOCTYPE|ENTITY)\b',text,re.I):
            raise ValueError('DTD ou entité XML interdite')
        # Parse a bounded tree; count elements and depth during parsing.
        depth=0;root=None
        for event,elem in ET.iterparse(io.StringIO(text),events=('start','end')):
            if event=='start':
                depth+=1;self.out.nodes+=1
                if root is None:root=elem
                if depth>64 or self.out.nodes>NODES or len(elem.attrib)>64:raise ValueError('Budget structure XML dépassé')
            else:depth-=1
        if root is None:raise ValueError('XML vide')
        return root
    def numbered(self,prefix):
        pattern=re.compile(re.escape(prefix)+r'([1-9][0-9]{0,5})\.xml$')
        matches=[(int(m[1]),n) for n in self.names if (m:=pattern.fullmatch(n))]
        if not matches or len(matches)>100:raise ValueError('Nombre de sections non pris en charge')
        return sorted(matches)

def runs(root,ns):return ''.join(t.text or '' for t in children(root,ns,'t'))
def paragraphs(root,out,ns):
    for p in children(root,ns,'p'):
        out.add(runs(p,ns))
def odf_text(elem):
    parts=[]
    def visit(node):
        if node.text:parts.append(node.text)
        for c in node:
            if c.tag==tag('text','s'):
                # Repeated spaces are bounded, never expand arbitrarily.
                raw=c.get(tag('text','c'),'1')
                if not raw.isdigit() or len(raw)>4:raise ValueError('Répétition ODF invalide')
                parts.append(' '*min(100,int(raw)))
            elif c.tag==tag('text','tab'):parts.append('\t')
            elif c.tag==tag('text','line-break'):parts.append('\n')
            else:visit(c)
            if c.tail:parts.append(c.tail)
    visit(elem)
    return ''.join(parts)

def extract_package(p,fmt,out):
    if fmt in ('docx','pptx','xlsx'):
        ct=p.xml('[Content_Types].xml')
        main={'docx':('word/document.xml','wordprocessingml.document.main+xml'),
              'pptx':('ppt/presentation.xml','presentationml.presentation.main+xml'),
              'xlsx':('xl/workbook.xml','spreadsheetml.sheet.main+xml')}[fmt]
        if not any(x.get('PartName')=='/'+main[0] and x.get('ContentType')=='application/vnd.openxmlformats-officedocument.'+main[1] for x in ct):
            raise ValueError('Type de document Office incohérent')
        if any('vbaproject' in n.lower() for n in p.names):raise ValueError('Projet VBA refusé')
    if fmt=='docx':
        root=p.xml('word/document.xml')
        if root.tag!=tag('w','document'):raise ValueError('Document Word invalide')
        body=root.find(tag('w','body'))
        if body is None:raise ValueError('Corps Word absent')
        paragraphs(body,out,'w')
    elif fmt=='pptx':
        if p.xml('ppt/presentation.xml').tag!=tag('p','presentation'):raise ValueError('Présentation invalide')
        for n,name in p.numbered('ppt/slides/slide'):
            root=p.xml(name)
            if root.tag!=tag('p','sld'):raise ValueError('Diapositive invalide')
            out.add('[Diapositive fichier '+str(n)+']');paragraphs(root,out,'a')
    elif fmt=='xlsx':
        if p.xml('xl/workbook.xml').tag!=tag('s','workbook'):raise ValueError('Classeur invalide')
        shared=[]
        if 'xl/sharedStrings.xml' in p.names:
            root=p.xml('xl/sharedStrings.xml')
            if root.tag!=tag('s','sst'):raise ValueError('Chaînes partagées invalides')
            shared=[runs(x,'s') for x in children(root,'s','si')]
        for n,name in p.numbered('xl/worksheets/sheet'):
            root=p.xml(name)
            if root.tag!=tag('s','worksheet'):raise ValueError('Feuille invalide')
            out.add('[Feuille fichier '+str(n)+']')
            for cell in children(root,'s','c'):
                ref=cell.get('r','?')[:24];kind=cell.get('t','n')
                v=cell.find(tag('s','v'));value=v.text or '' if v is not None else ''
                if kind=='s':
                    if not re.fullmatch(r'[0-9]{1,6}',value) or int(value)>=len(shared):raise ValueError('Index de chaîne invalide')
                    value=shared[int(value)]
                elif kind=='inlineStr':value=runs(cell,'s')
                if cell.find(tag('s','f')) is not None:
                    value='[valeur en cache : '+value+']' if value else '[formule sans cache]'
                if value:out.add(ref+'\t'+value)
    else:
        expected='application/vnd.oasis.opendocument.'+ODF[fmt]
        if p.read('mimetype',128).decode('ascii')!=expected:raise ValueError('Type OpenDocument incohérent')
        root=p.xml('content.xml')
        if root.tag!=tag('office','document-content'):raise ValueError('Contenu ODF invalide')
        body=root.find(tag('office','body'))
        if body is None:raise ValueError('Corps ODF absent')
        section=body.find(tag('office',ODF[fmt]))
        if section is None:raise ValueError('Section ODF absente')
        if fmt=='odt':
            for e in section.iter():
                if e.tag in (tag('text','p'),tag('text','h')):out.add(odf_text(e))
        elif fmt=='odp':
            for n,page in enumerate(children(section,'draw','page'),1):
                out.add('[Diapositive '+str(n)+']')
                for e in children(page,'text','p'):out.add(odf_text(e))
        else:
            for n,table in enumerate(children(section,'table','table'),1):
                out.add('[Feuille '+str(n)+']')
                for row in children(table,'table','table-row'):
                    values=[]
                    for cell in row:
                        if cell.tag!=tag('table','table-cell'):continue
                        text=' '.join(odf_text(e) for e in children(cell,'text','p'))
                        if cell.get(tag('table','formula')) is not None:text='[cache : '+text+']'
                        repeat=cell.get(tag('table','number-columns-repeated'),'1')
                        if repeat!='1':text+=' [répété '+repeat[:12]+']'
                        values.append(text)
                    if any(values):out.add('\t'.join(values))
                    repeat=row.get(tag('table','number-rows-repeated'),'1')
                    if repeat!='1' and any(values):out.add('[ligne répétée '+repeat[:12]+']')

def extract(inbox,ident,fmt):
    if not isinstance(fmt,str) or fmt not in FORMATS:raise ValueError('Format documentaire non pris en charge')
    meta,path=inbox.entry(ident)
    if meta['bytes']<1 or meta['bytes']>INPUT:raise ValueError('Document limité à 16 Mio')
    with path.open('rb') as f:raw=f.read(INPUT+1)
    if len(raw)!=meta['bytes'] or hashlib.sha256(raw).hexdigest()!=meta['sha256']:raise ValueError('Empreinte document invalide')
    out=Output()
    try:
        # ZipFile reads central-directory records eagerly: bound the count and directory first.
        tail=raw.rfind(b'PK\x05\x06',max(0,len(raw)-65557))
        if tail<0 or tail+22>len(raw):raise ValueError('ZIP invalide')
        import struct
        disk,cd_disk,local_count,count,cd_size,cd_offset,comment=struct.unpack_from('<HHHHIIH',raw,tail+4)
        if disk or cd_disk or local_count!=count or count>ENTRIES or cd_size>256*1024 or cd_offset+cd_size!=tail or tail+22+comment!=len(raw):raise ValueError('Annuaire ZIP hors limites')
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            p=Package(z,out);extract_package(p,fmt,out)
    except (zipfile.BadZipFile,ET.ParseError,UnicodeError,NotImplementedError,OverflowError,OSError) as exc:raise ValueError('Document illisible ou non pris en charge') from exc
    return {'format':fmt,'text':out.result(),'truncated':out.truncated,'sourceSha256':meta['sha256'],'extraction':'text-only','formulasEvaluated':False,'originalPreserved':True}
