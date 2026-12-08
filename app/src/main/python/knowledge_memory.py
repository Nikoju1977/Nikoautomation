"""Explicit local knowledge notes. No prompt injection or model calls."""
import sqlite3,time,uuid,re,unicodedata,json
from contextlib import closing

MAX_NOTES=200
MAX_BODY=4000
MAX_RESULTS=20
def normalize(s):
    return ''.join(c for c in unicodedata.normalize('NFKD',s.casefold()) if not unicodedata.combining(c))
def bounded_text(value,limit):
    if not isinstance(value,str) or not 1<=len(value.strip())<=limit or len(value)>limit or '\x00' in value:
        raise ValueError('Texte vide ou hors limites')
    return value.strip()
def identifier(value):
    if not isinstance(value,str) or not re.fullmatch('[a-f0-9]{32}',value):
        raise ValueError('Identifiant invalide')
    return value

class KnowledgeMemory:
    def __init__(self,db):
        self.db=str(db)
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('CREATE TABLE IF NOT EXISTS knowledge_notes(id TEXT PRIMARY KEY, project_id TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, created REAL NOT NULL, UNIQUE(project_id,title,body))')
    def add(self,project_id,title,body):
        project_id=identifier(project_id);title=bounded_text(title,100);body=bounded_text(body,MAX_BODY)
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('BEGIN IMMEDIATE')
            if not c.execute('SELECT 1 FROM team_missions WHERE id=?',(project_id,)).fetchone():
                raise ValueError('Projet introuvable')
            existing=c.execute('SELECT id,created FROM knowledge_notes WHERE project_id=? AND title=? AND body=?',(project_id,title,body)).fetchone()
            if existing:
                return {'id':existing[0],'project_id':project_id,'title':title,'body':body,'created':existing[1],'duplicate':True}
            if c.execute('SELECT COUNT(*) FROM knowledge_notes').fetchone()[0]>=MAX_NOTES:
                raise ValueError('Limite de 200 notes atteinte ; aucune suppression automatique')
            ident=uuid.uuid4().hex;created=time.time()
            c.execute('INSERT INTO knowledge_notes VALUES(?,?,?,?,?)',(ident,project_id,title,body,created))
            return {'id':ident,'project_id':project_id,'title':title,'body':body,'created':created,'duplicate':False}
    def search(self,query,project_id=None):
        if not isinstance(query,str) or len(query)>200 or '\x00' in query:raise ValueError('Recherche invalide')
        if project_id is not None:identifier(project_id)
        tokens=normalize(query).split()
        if len(tokens)>12:raise ValueError('Recherche limitée à 12 termes')
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            sql='SELECT n.id,n.project_id,n.title,n.body,n.created FROM knowledge_notes n'
            args=()
            if project_id is not None:sql+=' WHERE n.project_id=?';args=(project_id,)
            sql+=' ORDER BY n.created DESC,n.id LIMIT ?'
            rows=c.execute(sql,args+(MAX_NOTES,)).fetchall()
            titles={ident:json.loads(payload)['title'] for ident,payload in c.execute('SELECT id,payload FROM team_missions LIMIT 50')}
        found=[]
        for ident,pid,title,body,created in rows:
            if pid not in titles:continue
            project_title=titles[pid]
            h=normalize(title+' '+project_title);b=normalize(body)
            if all(t in h or t in b for t in tokens):
                found.append((sum(t in h for t in tokens),{'id':ident,'project_id':pid,'project_title':project_title,'title':title,'body':body,'created':created}))
        found.sort(key=lambda x:x[0],reverse=True)
        return {'notes':[r for _,r in found[:MAX_RESULTS]],'matched':len(found),'limit':MAX_NOTES}
    def delete(self,note_id):
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('BEGIN IMMEDIATE')
            if c.execute('DELETE FROM knowledge_notes WHERE id=?',(identifier(note_id),)).rowcount!=1:
                raise ValueError('Note introuvable')
        return {'deleted':True}
