"""Embedded Python orchestrator with bounded transformations and SQLite."""
import json
from contextlib import contextmanager
import sqlite3
import threading
import time
from pathlib import Path
from native_worker import ACTIONS, LIMIT, transform
from catalog import CATALOG

NATIVE='niko-python'
COLORS=['#f39a44','#70d4c8','#aebf63','#ac90dd','#db7386','#e1b45d','#6ca9de','#c7a2d9','#82ab70','#d58d68']

def validate(steps, allow_empty=False):
    if not isinstance(steps,list) or not (0 if allow_empty else 1)<=len(steps)<=12:
        raise ValueError('1 à 12 étapes requises (0 pour une sauvegarde vide)')
    for s in steps:
        if not isinstance(s,dict) or not {'tool','action'}<=s.keys() or not s.keys()<={'tool','action','input'}:
            raise ValueError('Étape invalide')
        if s['tool']!=NATIVE or not isinstance(s['action'],str) or s['action'] not in ACTIONS:
            raise ValueError('Moteur ou action non disponible en mode natif')
        if 'input' in s and (not isinstance(s['input'],str) or len(s['input'])>LIMIT):
            raise ValueError('Entrée invalide ou trop longue')
    if steps and 'input' not in steps[0]: raise ValueError('La première étape exige une entrée')
    return steps

class NativeCockpit:
    def __init__(self,db=None):
        if db is None:
            folder=Path.home()/'.nikoautomation'; folder.mkdir(mode=0o700,parents=True,exist_ok=True)
            db=folder/'native-v3.sqlite3'
        self.db=str(db); self.lock=threading.Lock(); self.busy=False
        with self.connect() as c:
            c.execute('CREATE TABLE IF NOT EXISTS logs(id INTEGER PRIMARY KEY, payload TEXT NOT NULL)')
            c.execute('CREATE TABLE IF NOT EXISTS workflow(id INTEGER PRIMARY KEY CHECK(id=1), steps TEXT NOT NULL)')
    @contextmanager
    def connect(self):
        c=sqlite3.connect(self.db,timeout=5)
        try:
            with c: yield c
        finally: c.close()
    def saved(self):
        with self.connect() as c:
            row=c.execute('SELECT steps FROM workflow WHERE id=1').fetchone()
        return {'steps':json.loads(row[0]) if row else []}
    def save(self,steps):
        validate(steps,True)
        with self.connect() as c:
            c.execute('INSERT OR REPLACE INTO workflow(id,steps) VALUES(1,?)',(json.dumps(steps,ensure_ascii=False),))
        return {'steps':steps}
    def status(self):
        with self.connect() as c:
            logs=[json.loads(r[0]) for r in c.execute('SELECT payload FROM logs ORDER BY id DESC LIMIT 80')]
        with self.lock: busy=self.busy
        tools=[{'id':k,'name':'trigger.dev' if k=='trigger' else k,'repo':v[0],'guide':None,'direct':False,'state':'non adapté','color':COLORS[i],'last':None} for i,(k,v) in enumerate(CATALOG.items())]
        tools.append({'id':NATIVE,'name':'Niko Python','repo':'Moteur natif hors ligne','guide':None,'direct':True,'state':'actif' if busy else 'prêt','color':'#70d4c8','last':logs[0] if logs else None})
        return {'mode':'native','ready':True,'docker':False,'error':None,'busy':busy,'tools':tools,'logs':logs,'actions':ACTIONS,'budget':{'limit':0,'external_billing_verified':False}}
    def log(self,step,ok,output):
        item={'time':time.strftime('%H:%M:%S'),'tool':NATIVE,'action':step['action'],'ok':ok,'output':output[:3000]}
        with self.connect() as c:
            c.execute('INSERT INTO logs(payload) VALUES(?)',(json.dumps(item,ensure_ascii=False),))
            c.execute('DELETE FROM logs WHERE id NOT IN (SELECT id FROM logs ORDER BY id DESC LIMIT 80)')
        return item
    def execute(self,steps):
        validate(steps)
        with self.lock:
            if self.busy: raise RuntimeError('Une exécution est déjà en cours')
            self.busy=True
        results=[]; value=''
        try:
            for s in steps:
                value=s.get('input',value)
                try:
                    value=transform(s['action'],value)
                    results.append(self.log(s,True,value))
                except (OSError,ValueError,KeyError,TypeError,RecursionError,UnicodeError) as e:
                    results.append(self.log(s,False,str(e)));break
            return {'ok':all(r['ok'] for r in results),'results':results,'output':value if all(r['ok'] for r in results) else None}
        finally:
            with self.lock: self.busy=False
