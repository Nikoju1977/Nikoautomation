"""Read-only inventory of explicitly deposited private documents. No arbitrary paths."""
import re
import hashlib
from pathlib import Path

TEXT_LIMIT=16000
class FileInbox:
    def __init__(self,root):
        self.root=Path(root);self.root.mkdir(parents=True,exist_ok=True)
    def entry(self,ident):
        if not isinstance(ident,str) or not re.fullmatch('[a-f0-9]{32}',ident):raise ValueError('Identifiant invalide')
        folder=self.root/ident;p=folder/'payload';m=folder/'meta'
        if any(x.is_symlink() for x in (folder,p,m)) or not p.is_file() or not m.is_file() or m.stat().st_size>2000:raise ValueError('Document indisponible')
        try:name,mime,n,digest=m.read_text(encoding='utf-8').splitlines();size=int(n)
        except (ValueError,UnicodeError,OSError) as exc:raise ValueError('Métadonnées invalides') from exc
        if not 0<=size<=64*1024*1024 or p.stat().st_size!=size or not re.fullmatch('[a-f0-9]{64}',digest):raise ValueError('Métadonnées incohérentes')
        return {'id':ident,'name':name,'mime':mime,'bytes':size,'sha256':digest},p
    def list(self):
        result=[]
        for p in sorted(self.root.iterdir()):
            if len(result)>=200:break
            try:r,_=self.entry(p.name);result.append(r)
            except (ValueError,OSError):continue
        return result
    def read(self,ident):
        r,p=self.entry(ident)
        if r['bytes']>TEXT_LIMIT*4:raise ValueError('Document trop volumineux pour la lecture texte ; original conservé')
        try:
            with p.open('rb') as f:raw=f.read(TEXT_LIMIT*4+1)
            if hashlib.sha256(raw).hexdigest()!=r['sha256']:raise ValueError('Empreinte du fichier incohérente')
            text=raw.decode('utf-8-sig',errors='strict')
        except UnicodeError as exc:raise ValueError('Fichier binaire ou encodage non UTF-8 ; original conservé') from exc
        if len(text)>TEXT_LIMIT or any(ord(c)<32 and c not in '\t\r\n' for c in text):raise ValueError('Document binaire ou texte trop long')
        return {**r,'text':text}
    def search(self,query):
        if not isinstance(query,str) or not 1<=len(query.strip())<=120:raise ValueError('Recherche : 1 à 120 caractères')
        needle=query.strip().casefold();results=[]
        for r in self.list():
            try:doc=self.read(r['id'])
            except (ValueError,OSError):continue
            for i,line in enumerate(doc['text'].splitlines(),1):
                if needle in line.casefold():
                    results.append({'id':r['id'],'name':r['name'],'line':i,'excerpt':line[:250]})
                    if len(results)>=20:return results
        return results
