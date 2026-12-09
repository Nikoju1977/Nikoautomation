"""Recover a verified backup into a second workspace; never overwrite active data.
Untrusted SQLite is read-only, with exact schema checks, then rebuilt into fresh databases.
Only a durable atomic selection marker is switched; both workspaces are retained.
"""
import json,math,os,re,sqlite3,tempfile,shutil,time
from pathlib import Path
from contextlib import closing
from snapshot import stage_snapshot,MAX_BYTES
from native_backend import NativeCockpit,validate
from agent_team import AgentTeam,KINDS,audit
from knowledge_memory import KnowledgeMemory
from data_archive_engine import parse_json
from file_inbox import FileInbox

RECOVERED='recovered-v1'
MARKER='workspace-selection'
READY='recovery-ready'
ID=re.compile(r'[a-f0-9]{32}\Z')
DB_LIMIT=128*1024*1024
SCHEMAS={'native-v3.sqlite3':{'logs':('id','payload'),'workflow':('id','steps')},'team.sqlite3':{'team_missions':('id','created','payload'),'team_versions':('id','revision','created','html'),'knowledge_notes':('id','project_id','title','body','created')}}
LIMITS={'logs':80,'workflow':1,'team_missions':50,'team_versions':1500,'knowledge_notes':200}

def require(condition,message):
    if not condition:raise ValueError(message)
def sync_dir(path):
    fd=os.open(path,os.O_RDONLY)
    try:os.fsync(fd)
    finally:os.close(fd)
def sync_tree(path):
    for base,dirs,files in os.walk(path,topdown=False):
        for name in files:
            with open(Path(base)/name,'rb') as f:os.fsync(f.fileno())
        sync_dir(base)
def recovered_ready(base):
    p=Path(base)/RECOVERED
    return p.is_dir() and not p.is_symlink() and (p/READY).is_file() and not (p/READY).is_symlink() and (p/READY).stat().st_size==3 and (p/READY).read_bytes()==b'v1\n'
def active_workspace(base):
    base=Path(base).resolve();marker=base/MARKER
    if not marker.exists() and not marker.is_symlink():return str(base)
    require(not marker.is_symlink() and marker.is_file() and marker.stat().st_size<=16,'Sélection de workspace invalide')
    choice=marker.read_text(encoding='ascii')
    if choice=='original\n':return str(base)
    require(choice=='recovered\n' and recovered_ready(base),'Workspace restauré indisponible ; original conservé')
    return str(base/RECOVERED)
def status(base):
    base=Path(base).resolve()
    return {'active':'original' if active_workspace(base)==str(base) else 'recovered','recoveryAvailable':recovered_ready(base),'originalRetained':True,'modelsIncluded':False}
def select_workspace(base,choice):
    base=Path(base).resolve()
    require(choice in ('original','recovered'),'Workspace inconnu')
    require(choice!='recovered' or recovered_ready(base),'Restauration absente')
    with tempfile.NamedTemporaryFile(prefix='.workspace-',dir=base,delete=False) as f:
        temp=Path(f.name)
        try:
            f.write((choice+'\n').encode('ascii'));f.flush();os.fsync(f.fileno())
            os.replace(temp,base/MARKER);sync_dir(base)
        finally:
            if temp.exists():temp.unlink()
    return status(base)

def text(value,maxlen,empty=False):
    require(isinstance(value,str) and len(value)<=maxlen and '\x00' not in value and (empty or bool(value.strip())),'Texte restauré invalide')
    return value
def ident(value):
    require(isinstance(value,str) and ID.fullmatch(value),'Identifiant restauré invalide')
    return value
def timestamp(value):
    require(type(value) in (float,int) and math.isfinite(value) and 0<=value<=1e12,'Horodatage invalide')
    return value
def object_json(raw,maxlen):
    v=parse_json(text(raw,maxlen))
    require(isinstance(v,dict),'Objet JSON attendu')
    return v

def read_rows(source,reference,name):
    require(source.stat().st_size<=DB_LIMIT,'Base SQLite trop volumineuse')
    deadline=time.monotonic()+15
    with closing(sqlite3.connect(source.resolve().as_uri()+'?mode=ro&immutable=1',uri=True,timeout=1)) as src,closing(sqlite3.connect(reference)) as dst:
        src.execute('PRAGMA trusted_schema=OFF')
        src.execute('PRAGMA query_only=ON')
        src.setlimit(sqlite3.SQLITE_LIMIT_LENGTH,2*1024*1024)
        src.set_progress_handler(lambda:int(time.monotonic()>deadline),1000)
        expected={r[0]:r[1] for r in dst.execute("SELECT name,sql FROM sqlite_master WHERE type='table'")}
        objects=src.execute("SELECT type,name,tbl_name,sql FROM sqlite_master LIMIT 32").fetchall()
        allowed=SCHEMAS[name]
        tables={}
        for typ,tbl,owner,sql in objects:
            if typ=='table':
                require(tbl in allowed and sql==expected[tbl],'Schéma SQLite inconnu : '+tbl)
                tables[tbl]=sql
            else:
                require(typ=='index' and owner in allowed and tbl.startswith('sqlite_autoindex_') and sql is None,'Objet SQLite non autorisé')
        require(set(tables)==set(allowed),'Tables SQLite manquantes')
        require(src.execute('PRAGMA quick_check(1)').fetchone()==('ok',),'Intégrité SQLite invalide')
        result={}
        for tbl,cols in allowed.items():
            require(tuple(r[1] for r in src.execute('PRAGMA table_info('+tbl+')'))==cols,'Colonnes SQLite incompatibles')
            rows=src.execute('SELECT '+','.join(cols)+' FROM '+tbl+' LIMIT '+str(LIMITS[tbl]+1)).fetchall()
            require(len(rows)<=LIMITS[tbl],'Limite de lignes dépassée')
            result[tbl]=rows
        return result

def validate_rows(native,team):
    for i,raw in native['logs']:
        require(type(i) is int and i>0,'Journal invalide')
        v=object_json(raw,16000)
        require(set(v)=={'time','tool','action','ok','output'} and v['tool']=='niko-python' and type(v['ok']) is bool,'Journal invalide')
        for k,n in [('time',64),('action',100),('output',3000)]:text(v[k],n,True)
    for i,raw in native['workflow']:
        require(i==1,'Workflow invalide')
        validate(parse_json(text(raw,300000)),True)
    projects={}
    for i,created,raw in team['team_missions']:
        ident(i);timestamp(created);p=object_json(raw,240000)
        require(p.get('id')==i and isinstance(p.get('kind'),str) and p['kind'] in set(KINDS)|{'custom'},'Projet invalide')
        text(p.get('title'),80);text(p.get('validation'),300)
        doc=text(p.get('html'),80000);audit(doc)
        rev=p.get('revision',1)
        require(type(rev) is int and 1<=rev<=30,'Version invalide')
        journal=p.get('journal')
        require(isinstance(journal,list) and len(journal)<=20,'Journal projet invalide')
        for row in journal:
            require(isinstance(row,dict) and type(row.get('ok')) is bool,'Journal projet invalide')
            text(row.get('role'),100);text(row.get('result'),2000,True)
        projects[i]=(rev,doc)
    seen=set()
    for i,rev,created,doc in team['team_versions']:
        ident(i);timestamp(created);require(i in projects and type(rev) is int and 1<=rev<=projects[i][0],'Version orpheline')
        audit(text(doc,80000));seen.add((i,rev))
        if rev==projects[i][0]:require(doc==projects[i][1],'Version active incohérente')
    for i,(rev,doc) in projects.items():
        # Legacy initial projects may have no version row until first revision.
        if rev>1:require((i,rev) in seen,'Version active absente')
    for i,pid,title,body,created in team['knowledge_notes']:
        ident(i);ident(pid);timestamp(created);require(pid in projects,'Note orpheline')
        text(title,100);text(body,4000)
    return {'projects':len(projects),'versions':len(team['team_versions']),'notes':len(team['knowledge_notes']),'logs':len(native['logs']),'workflows':len(native['workflow'])}

def prepare_recovery(base,archive):
    base=Path(base).resolve();target=base/RECOVERED
    require(not target.exists() and not target.is_symlink(),'Un workspace restauré est déjà conservé ; aucun écrasement')
    require(shutil.disk_usage(base).free>=2*Path(archive).stat().st_size+32*1024*1024,'Espace disque insuffisant')
    with tempfile.TemporaryDirectory(prefix='.recovery-',dir=base) as temp:
        stage=stage_snapshot(archive,temp);clean=Path(temp)/'clean';clean.mkdir()
        NativeCockpit(clean/'native-v3.sqlite3');AgentTeam(clean/'team.sqlite3');KnowledgeMemory(clean/'team.sqlite3')
        native=read_rows(stage/'native-v3.sqlite3',clean/'native-v3.sqlite3','native-v3.sqlite3')
        team=read_rows(stage/'team.sqlite3',clean/'team.sqlite3','team.sqlite3')
        report=validate_rows(native,team)
        for db,rows in [('native-v3.sqlite3',native),('team.sqlite3',team)]:
            with closing(sqlite3.connect(clean/db)) as dest,dest:
                for tbl,records in rows.items():
                    cols=SCHEMAS[db][tbl]
                    dest.executemany('INSERT INTO '+tbl+' ('+','.join(cols)+') VALUES ('+','.join('?' for _ in cols)+')',records)
        shutil.move(str(stage/'inbox'),str(clean/'inbox'))
        report['documents']=len(FileInbox(clean/'inbox').list())
        (clean/READY).write_bytes(b'v1\n')
        sync_tree(clean)
        require(not target.exists(),'Workspace déjà présent')
        os.rename(clean,target);sync_dir(base)
        return {**report,'prepared':True,'activated':False,'originalRetained':True}
