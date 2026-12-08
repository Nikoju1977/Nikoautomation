"""Code Mode mobile: bounded tools, deterministic builders, actual checks, SQLite history.
The optional Qwen router selects one allowlisted builder; it never runs arbitrary code.
"""
import html
import json
import re
import sqlite3
import time
import uuid
from contextlib import closing
from local_document import validate_html

KINDS = {'calculator':'Calculatrice', 'portfolio':'Portfolio', 'tasks':'Gestionnaire de tâches', 'budget':'Calculateur de budget'}
MAX_PROMPT=1200
MAX_HISTORY=50
MAX_VERSIONS=30
CSS='''*{box-sizing:border-box}body{margin:0;background:#111719;color:#e9f4f1;font:16px system-ui,sans-serif;line-height:1.55}main{max-width:760px;margin:auto;padding:24px}header{border-bottom:1px solid #3b5551;margin-bottom:24px}h1{font-size:clamp(26px,7vw,48px);line-height:1.1}section{background:#1b2828;border:1px solid #36524e;border-radius:16px;padding:20px;margin:16px 0}label{display:block;margin:10px 0}input,button,select{font:inherit;border:1px solid #55736d;border-radius:8px;padding:12px;width:100%;margin:5px 0;background:#101b1a;color:inherit}button{background:#9ee3c9;color:#10271e;font-weight:700;cursor:pointer}output{display:block;overflow-wrap:anywhere;font-size:1.5rem;color:#9ee3c9;margin:12px 0}small{color:#b4c5c2}li{margin:8px 0}.row{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}a{color:#9ee3c9}'''
CALC_JS='''function calculate(a,b,op){if(!Number.isFinite(a)||!Number.isFinite(b))return 'Entrée invalide';let r;switch(op){case '+':r=a+b;break;case '-':r=a-b;break;case '*':r=a*b;break;case '/':if(b===0)return 'Division par zéro';r=a/b;break;default:return 'Opération inconnue'}return Number.isFinite(r)?String(Number(r.toPrecision(12))):'Résultat hors limites'}const $=id=>document.getElementById(id);$('compute').onclick=()=>{$('result').textContent=calculate($('a').valueAsNumber,$('b').valueAsNumber,$('op').value)};'''
BUDGET_JS='''function balance(income,expense){return Number.isFinite(income)&&Number.isFinite(expense)&&income>=0&&expense>=0?(income-expense).toFixed(2)+' €':'Entrée invalide'}const $=id=>document.getElementById(id);$('compute').onclick=()=>{$('result').textContent=balance($('income').valueAsNumber,$('expense').valueAsNumber)};'''
TASK_JS='''const $=id=>document.getElementById(id);let count=0;function addTask(){const value=$('task').value.trim();if(!value||count>=100)return;const li=document.createElement('li'),label=document.createElement('span'),remove=document.createElement('button');label.textContent=value;remove.textContent='Terminer / supprimer';remove.onclick=()=>{li.remove();count--;update()};li.append(label,remove);$('tasks').append(li);count++;$('task').value='';update()}function update(){$('result').textContent=count+' tâche(s)'}$('add').onclick=addTask;'''

def build(kind,title):
    if kind not in KINDS: raise ValueError('Type de projet non pris en charge')
    name=html.escape(title,quote=True)
    if kind=='calculator':
        body='<section><label for="a">Premier nombre</label><input id="a" type="number" step="any" value="12"><label for="b">Second nombre</label><input id="b" type="number" step="any" value="7"><label for="op">Opération</label><select id="op"><option>+</option><option>-</option><option>*</option><option>/</option></select><button id="compute">Calculer</button><output id="result" aria-live="polite"></output></section>'; script=CALC_JS
    elif kind=='budget':
        body='<section><label for="income">Revenus (€)</label><input id="income" type="number" min="0" step=".01" value="0"><label for="expense">Dépenses (€)</label><input id="expense" type="number" min="0" step=".01" value="0"><button id="compute">Calculer le solde</button><output id="result" aria-live="polite"></output></section>';script=BUDGET_JS
    elif kind=='tasks':
        body='<section><label for="task">Nouvelle tâche</label><input id="task" maxlength="200"><button id="add">Ajouter</button><output id="result" aria-live="polite">0 tâche(s)</output><ul id="tasks"></ul><small>Liste en mémoire pour cet aperçu. Non persistante.</small></section>';script=TASK_JS
    else:
        body='<section><h2>À propos</h2><p>Un espace pour présenter votre démarche et votre univers créatif.</p></section><section id="projects"><h2>Projets</h2><p>Ajoutez vos réalisations et descriptions ici.</p></section><section><h2>Contact</h2><p>Ajoutez vos coordonnées professionnelles.</p></section>';script=''
    return '<!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>'+name+'</title><style>'+CSS+'</style></head><body><main><header><small>STUDIO NIKO · CODE MODE</small><h1>'+name+'</h1></header>'+body+'</main>'+('<script>'+script+'</script>' if script else '')+'</body></html>'

def parse_plan(raw):
    if not isinstance(raw,str) or len(raw)>100:raise ValueError('Plan IA invalide')
    kind=raw.strip().lower()
    if kind not in KINDS:raise ValueError('Mission non reconnue par le routeur IA ; choisissez un type ou le mode libre')
    return kind

def audit(doc):
    validate_html(doc)
    findings=[]
    for pat,label in [(r'<script\b[^>]*\bsrc\s*=', 'script externe'),(r'\b(?:fetch|eval|Function)\s*\(', 'appel interdit'),(r'<(?:iframe|object|embed)\b','contenu externe')]:
        if re.search(pat,doc,re.I): findings.append(label)
    if findings:raise ValueError('Audit refusé : '+', '.join(findings))
    if 'name="viewport"' not in doc:raise ValueError('Viewport absent')
    return ['HTML complet','Viewport responsive','Aucun script externe ou appel interdit détecté']

class AgentTeam:
    def __init__(self,db):
        self.db=str(db)
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('CREATE TABLE IF NOT EXISTS team_missions(id TEXT PRIMARY KEY, created REAL NOT NULL, payload TEXT NOT NULL)')
            c.execute('CREATE TABLE IF NOT EXISTS team_versions(id TEXT NOT NULL, revision INTEGER NOT NULL, created REAL NOT NULL, html TEXT NOT NULL, PRIMARY KEY(id,revision))')
    def execute(self,kind,prompt):
        if not isinstance(prompt,str) or not 1<=len(prompt.strip())<=MAX_PROMPT:raise ValueError('Mission : 1 à 1200 caractères')
        if kind not in KINDS:raise ValueError('Type non pris en charge')
        # Title is the first 80 characters of the user's brief, escaped by the builder.
        title=' '.join(prompt.split())[:80]
        journal=[{'role':'Architecte','result':KINDS[kind]+' · modèle natif choisi','ok':True}]
        doc=build(kind,title)
        journal.append({'role':'Développeur','result':str(len(doc))+' caractères HTML/CSS/JS construits','ok':True})
        checks=audit(doc)
        journal.append({'role':'Qualité','result':'; '.join(checks),'ok':True})
        journal.append({'role':'Superviseur','result':'Aperçu fonctionnel à tester par l’utilisateur','ok':True})
        result={'id':uuid.uuid4().hex,'kind':kind,'title':title,'html':doc,'journal':journal,'validation':'structurelle; fonctions à tester dans l’aperçu','source':'constructeur local; pas de génération intégrale par IA','revision':1}
        journal.append({'role':'Archiviste','result':'Projet enregistré dans SQLite','ok':True})
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('BEGIN IMMEDIATE')
            if c.execute('SELECT COUNT(*) FROM team_missions').fetchone()[0]>=MAX_HISTORY:
                raise ValueError('Limite de 50 projets atteinte. Aucun projet existant supprimé.')
            c.execute('INSERT INTO team_missions VALUES(?,?,?)',(result['id'],time.time(),json.dumps(result,ensure_ascii=False)))
            c.execute('INSERT INTO team_versions VALUES(?,?,?,?)',(result['id'],1,time.time(),doc))
        return result
    def history(self):
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            rows=[json.loads(r[0]) for r in c.execute('SELECT payload FROM team_missions ORDER BY created DESC LIMIT ?',(MAX_HISTORY,))]
        return [{k:r[k] for k in ('id','title','kind','validation')} for r in rows]
    def get(self,id):
        if not isinstance(id,str) or not re.fullmatch('[a-f0-9]{32}',id):raise ValueError('Identifiant invalide')
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            row=c.execute('SELECT payload FROM team_missions WHERE id=?',(id,)).fetchone()
        if not row:raise ValueError('Projet introuvable')
        result=json.loads(row[0]);result.setdefault('revision',1)
        return result
    def versions(self,id):
        current=self.get(id)
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            rows=c.execute('SELECT revision,created,length(html) FROM team_versions WHERE id=? ORDER BY revision DESC',(id,)).fetchall()
        return [{'revision':n,'created':t,'characters':size} for n,t,size in rows] or [{'revision':1,'created':None,'characters':len(current['html'])}]
    def version(self,id,revision):
        if type(revision) is not int or not 1<=revision<=MAX_VERSIONS:raise ValueError('Version invalide')
        current=self.get(id)
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            row=c.execute('SELECT html FROM team_versions WHERE id=? AND revision=?',(id,revision)).fetchone()
        if row:return row[0]
        if revision==1 and current['revision']==1:return current['html']
        raise ValueError('Version introuvable')
    def save_revision(self,id,base_revision,doc):
        if type(base_revision) is not int:raise ValueError('Version de départ invalide')
        if not isinstance(doc,str) or len(doc)>80000:raise ValueError('Document invalide ou trop volumineux')
        doc=validate_html(doc);checks=audit(doc);self.get(id)
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('BEGIN IMMEDIATE')
            current=json.loads(c.execute('SELECT payload FROM team_missions WHERE id=?',(id,)).fetchone()[0]);rev=current.get('revision',1)
            if rev!=base_revision:raise ValueError('Projet modifié : recharge la version actuelle')
            if current['html']==doc:current.setdefault('revision',1);return current
            if rev>=MAX_VERSIONS:raise ValueError('Limite de 30 versions atteinte. Aucune version supprimée.')
            c.execute('INSERT OR IGNORE INTO team_versions VALUES(?,?,?,?)',(id,rev,time.time(),current['html']))
            current.update(html=doc,revision=rev+1,validation='structurelle; fonctions à tester dans l’aperçu')
            current['journal']=[{'role':'Développeur','result':'Code modifié explicitement','ok':True},{'role':'Qualité','result':'; '.join(checks),'ok':True},{'role':'Archiviste','result':'Version '+str(rev+1)+' sauvegardée ; précédentes conservées','ok':True}]
            c.execute('INSERT INTO team_versions VALUES(?,?,?,?)',(id,rev+1,time.time(),doc))
            c.execute('UPDATE team_missions SET payload=? WHERE id=?',(json.dumps(current,ensure_ascii=False),id))
            return current
    def adopt(self,prompt,doc):
        if not isinstance(prompt,str) or not 1<=len(prompt.strip())<=MAX_PROMPT:raise ValueError('Titre invalide')
        if not isinstance(doc,str) or len(doc)>80000:raise ValueError('Document invalide ou trop volumineux')
        doc=validate_html(doc);checks=audit(doc)
        result={'id':uuid.uuid4().hex,'kind':'custom','title':' '.join(prompt.split())[:80],'html':doc,'revision':1,'source':'Code IA adopté explicitement','validation':'structurelle; fonctions à tester dans l’aperçu','journal':[{'role':'Qualité','result':'; '.join(checks),'ok':True},{'role':'Archiviste','result':'Projet IA enregistré dans SQLite','ok':True}]}
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('BEGIN IMMEDIATE')
            if c.execute('SELECT COUNT(*) FROM team_missions').fetchone()[0]>=MAX_HISTORY:raise ValueError('Limite de 50 projets atteinte. Aucun projet supprimé.')
            c.execute('INSERT INTO team_missions VALUES(?,?,?)',(result['id'],time.time(),json.dumps(result,ensure_ascii=False)))
            c.execute('INSERT INTO team_versions VALUES(?,?,?,?)',(result['id'],1,time.time(),doc))
        return result
