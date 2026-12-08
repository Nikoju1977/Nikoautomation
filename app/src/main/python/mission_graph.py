"""Bounded, deterministic agent tools. No arbitrary execution, network or file access."""
import hashlib
import json
import re
import sqlite3
import time
from contextlib import closing
from native_worker import ACTIONS, LIMIT
from smart_core import SmartCore

MAX_NODES=12

class MissionGraph:
    def __init__(self, db):
        self.db=str(db)
        self.core=SmartCore()
        with closing(sqlite3.connect(self.db,timeout=5)) as c, c:
            c.execute('CREATE TABLE IF NOT EXISTS mission_skill_memory (action TEXT PRIMARY KEY, success INTEGER NOT NULL, failure INTEGER NOT NULL, total_ms INTEGER NOT NULL)')

    @staticmethod
    def plan(nodes):
        if not isinstance(nodes,list) or not 1<=len(nodes)<=MAX_NODES:
            raise ValueError('Mission : 1 à 12 étapes')
        indexed={}
        for n in nodes:
            if not isinstance(n,dict) or not {'id','action'}<=n.keys() or not n.keys()<={'id','action','input','source','after','expected'}:
                raise ValueError('Étape invalide')
            ident=n['id'];action=n['action']
            if not isinstance(ident,str) or not re.fullmatch('[a-zA-Z][a-zA-Z0-9_-]{0,31}',ident) or ident in indexed:
                raise ValueError('Identifiant invalide ou dupliqué')
            if not isinstance(action,str) or action not in ACTIONS:raise ValueError('Compétence inconnue')
            if ('input' in n)==('source' in n):raise ValueError('Entrée ou source unique requise')
            for k in ('input','expected'):
                if k in n and (not isinstance(n[k],str) or len(n[k])>LIMIT):raise ValueError('Texte hors limites')
            after=n.get('after',[])
            if not isinstance(after,list) or len(after)>MAX_NODES or any(not isinstance(x,str) or len(x)>32 for x in after):raise ValueError('Dépendances invalides')
            if 'source' in n and (not isinstance(n['source'],str) or len(n['source'])>32):raise ValueError('Source invalide')
            indexed[ident]=dict(n)
        deps={k:set(n.get('after',[]))|({n['source']} if 'source' in n else set()) for k,n in indexed.items()}
        if any(not v<=indexed.keys() for v in deps.values()):raise ValueError('Dépendance inconnue')
        order=[];done=set()
        while len(order)<len(indexed):
            ready=[k for k in indexed if k not in done and deps[k]<=done]
            if not ready:raise ValueError('Cycle dans la mission')
            order.extend(ready);done.update(ready)
        return [indexed[k] for k in order]

    def remember(self,action,ok,ms):
        with closing(sqlite3.connect(self.db,timeout=5)) as c,c:
            c.execute('INSERT INTO mission_skill_memory(action,success,failure,total_ms) VALUES(?,?,?,?) ON CONFLICT(action) DO UPDATE SET success=success+excluded.success,failure=failure+excluded.failure,total_ms=total_ms+excluded.total_ms',(action,int(ok),int(not ok),ms))

    def memory(self):
        with closing(sqlite3.connect(self.db,timeout=5)) as c:
            return [{'action':a,'success':s,'failure':f,'total_ms':t} for a,s,f,t in c.execute('SELECT action,success,failure,total_ms FROM mission_skill_memory ORDER BY action') if a in ACTIONS]

    def run(self,nodes):
        order=self.plan(nodes);outputs={};results=[];ok=True
        for n in order:
            start=time.monotonic_ns()
            try:
                value=n['input'] if 'input' in n else outputs[n['source']]
                output=self.core.run(n['action'],value)
                if 'expected' in n and output!=n['expected']:raise ValueError('Résultat différent de la valeur attendue')
                outputs[n['id']]=output
                row={'id':n['id'],'action':n['action'],'ok':True,'output':output,'sha256':hashlib.sha256(output.encode()).hexdigest(),'expected_checked':'expected' in n}
            except (ValueError,TypeError,KeyError,UnicodeError,RecursionError) as exc:
                ok=False;row={'id':n['id'],'action':n['action'],'ok':False,'error':str(exc)}
            ms=max(0,(time.monotonic_ns()-start)//1000000);row['ms']=ms
            self.remember(n['action'],ok,ms);results.append(row)
            if not ok:break
        return {'ok':ok,'results':results,'skipped':[n['id'] for n in order[len(results):]],'llm_calls':0}
