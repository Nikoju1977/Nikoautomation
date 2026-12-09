"""Streaming snapshot of user databases and verified inbox. No model duplication.
Restore only into a new isolated directory; never replace the active workspace.
"""
from contextlib import closing
import hashlib,json,os,re,sqlite3,tempfile,zipfile,shutil,struct,stat
from data_archive_engine import parse_json
from pathlib import Path
from file_inbox import FileInbox
DB_NAMES=('native-v3.sqlite3','team.sqlite3')
MAX_BYTES=512*1024*1024
CHUNK=65536

def valid_name(name):
    return name in DB_NAMES or re.fullmatch(r'inbox/[a-f0-9]{32}/(?:meta|payload)',name) is not None

def copy_hash(src,dst,limit):
    h=hashlib.sha256();n=0
    while True:
        block=src.read(CHUNK)
        if not block:break
        n+=len(block)
        if n>limit:raise ValueError('Sauvegarde trop volumineuse')
        h.update(block);dst.write(block)
    return {'size':n,'sha256':h.hexdigest()}

def create_snapshot(root,dest):
    root=Path(root);dest=Path(dest)
    records={};total=0
    def add(z,name,path):
        nonlocal total
        if path.is_symlink() or not path.is_file():raise ValueError('Fichier indisponible')
        with path.open('rb') as src,z.open(name,'w') as dst:r=copy_hash(src,dst,MAX_BYTES-total)
        records[name]=r;total+=r['size']
        return r
    with tempfile.TemporaryDirectory(prefix='niko-snapshot-',dir=root) as temp:
        with zipfile.ZipFile(dest,'w',compression=zipfile.ZIP_STORED) as z:
            for name in DB_NAMES:
                source=root/name;target=Path(temp)/name
                if not source.is_file() or source.is_symlink():raise ValueError('Base locale absente')
                with closing(sqlite3.connect(source,timeout=5)) as src,closing(sqlite3.connect(target)) as dst:src.backup(dst,pages=128,sleep=.05)
                add(z,name,target)
            inbox=FileInbox(root/'inbox')
            ids=sorted(p.name for p in inbox.root.iterdir() if re.fullmatch('[a-f0-9]{32}',p.name))
            if len(ids)>200:raise ValueError('Dépôt hors limites')
            for ident in ids:
                entry,payload=inbox.entry(ident)
                r=add(z,'inbox/'+ident+'/payload',payload)
                if r['sha256']!=entry['sha256'] or r['size']!=entry['bytes']:raise ValueError('Document modifié ou corrompu')
                add(z,'inbox/'+ident+'/meta',payload.parent/'meta')
            z.writestr('manifest.json',json.dumps({'version':1,'entries':records,'models_included':False},sort_keys=True))
    return {'entries':len(records),'bytes':total,'models_included':False}

def preflight(archive):
    path=Path(archive)
    if path.is_symlink() or not path.is_file() or not 22<=path.stat().st_size<=513*1024*1024:raise zipfile.BadZipFile('Archive hors limites')
    size=path.stat().st_size
    with path.open('rb') as f:
        start=max(0,size-65557);f.seek(start);tail=f.read()
    i=tail.rfind(b'PK\x05\x06')
    if i<0 or i+22>len(tail):raise zipfile.BadZipFile('Annuaire absent')
    disk,cd_disk,local,n,cd_size,cd_offset,comment=struct.unpack_from('<HHHHIIH',tail,i+4)
    if disk or cd_disk or local!=n or n>403 or cd_size>256*1024 or cd_offset+cd_size!=start+i or i+22+comment!=len(tail):raise ValueError('Annuaire ZIP hors limites')
    return n

def stage_snapshot(archive,parent):
    count=preflight(archive)
    parent=Path(parent);parent.mkdir(parents=True,exist_ok=True)
    stage=Path(tempfile.mkdtemp(prefix='recovery-',dir=parent))
    try:
        with zipfile.ZipFile(archive) as z:
            infos=z.infolist();names=[i.filename for i in infos]
            if len(names)!=count or any(i.orig_filename!=i.filename or i.flag_bits&1 or i.compress_type!=zipfile.ZIP_STORED or (i.create_system==3 and stat.S_IFMT(i.external_attr>>16) not in (0,stat.S_IFREG)) for i in infos):raise ValueError('ZIP non conforme au format de sauvegarde')
            if len(names)!=len(set(names)) or len(names)>403 or 'manifest.json' not in names:raise ValueError('Inventaire ZIP invalide')
            if any(not valid_name(n) for n in names if n!='manifest.json'):raise ValueError('Chemin interdit')
            if z.getinfo('manifest.json').file_size>131072:raise ValueError('Manifeste trop grand')
            manifest=parse_json(z.read('manifest.json').decode('utf-8'))
            if not isinstance(manifest,dict) or type(manifest.get('version')) is not int or manifest.get('version')!=1 or manifest.get('models_included') is not False:raise ValueError('Version incompatible')
            entries=manifest.get('entries')
            if not isinstance(entries,dict) or set(entries)!=set(names)-{'manifest.json'} or not set(DB_NAMES)<=set(entries):raise ValueError('Inventaire incohérent')
            total=0
            for name,expected in entries.items():
                info=z.getinfo(name)
                if not isinstance(expected,dict) or set(expected)!={'size','sha256'} or type(expected['size']) is not int or expected['size']!=info.file_size or not isinstance(expected['sha256'],str) or not re.fullmatch('[a-f0-9]{64}',expected['sha256']):raise ValueError('Métadonnées invalides')
                if not 0<=info.file_size<=MAX_BYTES-total:raise ValueError('Taille excessive')
                target=stage/name;target.parent.mkdir(parents=True,exist_ok=True)
                with z.open(info) as src,target.open('xb') as dst:r=copy_hash(src,dst,MAX_BYTES-total)
                if r!=expected:raise ValueError('Empreinte invalide')
                total+=r['size']
            # Validate pair structure and actual payload digest; never open untrusted SQLite here.
            inbox=FileInbox(stage/'inbox');listed=inbox.list()
            if sum(e['bytes'] for e in listed)>256*1024*1024:raise ValueError('Dépôt hors limites')
            if len(listed)*2!=len(entries)-len(DB_NAMES):raise ValueError('Dépôt incomplet')
            for e in listed:
                if entries['inbox/'+e['id']+'/payload']['sha256']!=e['sha256']:raise ValueError('Empreinte dépôt incohérente')
            return stage
    except Exception:
        shutil.rmtree(stage)
        raise
