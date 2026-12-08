"""Agent Fusion: 11 fixed, bounded local stages + transactional archivist in AgentTeam.
No model calls, shell, network, arbitrary execution or autonomous actions.
Shared mission state exists only for the duration of a run.
"""
import hashlib
from types import MappingProxyType
from collections import namedtuple
from html.parser import HTMLParser
from local_document import validate_html

class Inventory(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.ids={};self.labels=[];self.nodes=[];self.scripts=0
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        self.nodes.append((tag,a))
        if 'id' in a:
            ident=a['id']
            if not ident or ident in self.ids:raise ValueError('Identifiant HTML dupliqué ou vide')
            self.ids[ident]=tag
        if tag=='label' and 'for' in a:self.labels.append(a['for'])
        if tag=='script':self.scripts+=1

CONTRACTS={
 'calculator':{'a':'input','b':'input','op':'select','compute':'button','result':'output'},
 'budget':{'income':'input','expense':'input','compute':'button','result':'output'},
 'tasks':{'task':'input','add':'button','tasks':'ul','result':'output'},
 'portfolio':{'projects':'section'},
}

OWNERS=MappingProxyType({'title':'Analyste','contract':'Architecte','doc':'Développeur','inventory':'Structure','sha256':'Intégrité'})
FrozenInventory=namedtuple('FrozenInventory','ids labels nodes scripts')

class StageState:
    """One writer per artifact; immutable results handed to later stages."""
    def __init__(self):
        self._data={};self._role=None
    def __getitem__(self,key):return self._data[key]
    def __setitem__(self,key,value):
        if key in self._data or OWNERS.get(key)!=self._role or key not in OWNERS:
            raise ValueError('Conflit agentique : écriture non autorisée')
        self._data[key]=value
    def run(self,role,fn):
        if self._role is not None:raise ValueError('Conflit agentique : étape imbriquée')
        self._role=role
        try:
            result=fn()
            if any(owner==role and key not in self._data for key,owner in OWNERS.items()):
                raise ValueError('Artefact attendu absent')
            return result
        finally:self._role=None

def run_fusion(kind,prompt,kinds,build,audit):
    journal=[];state=StageState()
    def step(role,fn):
        result=state.run(role,fn)
        if not isinstance(result,str) or not result:raise ValueError('Résultat agent absent : '+role)
        journal.append({'role':role,'result':result,'ok':True})
    def analyst():
        if not isinstance(prompt,str) or not 1<=len(prompt.strip())<=1200:raise ValueError('Mission : 1 à 1200 caractères')
        state['title']=' '.join(prompt.split())[:80]
        return 'Mission bornée, titre normalisé ('+str(len(state['title']))+' caractères)'
    def architect():
        if kind not in kinds or kind not in CONTRACTS:raise ValueError('Type non pris en charge')
        state['contract']=MappingProxyType(dict(CONTRACTS[kind]))
        return kinds[kind]+' · constructeur local autorisé'
    def developer():
        state['doc']=build(kind,state['title'])
        return str(len(state['doc']))+' caractères construits'
    def structure():
        if validate_html(state['doc'])!=state['doc']:raise ValueError('Document non canonique : correction explicite requise')
        p=Inventory();p.feed(state['doc']);p.close()
        state['inventory']=FrozenInventory(MappingProxyType(dict(p.ids)),tuple(p.labels),tuple((t,MappingProxyType(dict(a))) for t,a in p.nodes),p.scripts)
        return 'Document complet, '+str(len(p.ids))+' identifiants uniques'
    def security():
        return '; '.join(audit(state['doc']))
    def responsive():
        p=state['inventory']
        if not any(t=='meta' and a.get('name')=='viewport' and 'width=device-width' in a.get('content','') for t,a in p.nodes):raise ValueError('Viewport mobile absent')
        return 'Viewport mobile présent (contrôle statique)'
    def accessibility():
        p=state['inventory']
        for target in p.labels:
            if p.ids.get(target) not in ('input','select','textarea','button'):raise ValueError('Label sans contrôle valide')
        for ident,tag in p.ids.items():
            if tag in ('input','select','textarea') and ident not in p.labels:raise ValueError('Contrôle sans label')
        return str(len(p.labels))+' labels associés à leurs contrôles'
    def offline():
        p=state['inventory']
        for tag,a in p.nodes:
            if tag in ('iframe','object','embed','base','link'):raise ValueError('Élément externe non autorisé dans le constructeur')
            if any(k in a for k in ('src','href','action','formaction','srcset','poster','ping')):raise ValueError('Attribut de ressource interdit dans le constructeur')
        return 'Aucune référence HTML de ressource externe détectée'
    def contract():
        p=state['inventory']
        if any(p.ids.get(i)!=t for i,t in state['contract'].items()):raise ValueError('Contrat de composants incomplet')
        if p.scripts!=(0 if kind=='portfolio' else 1):raise ValueError('Nombre de scripts inattendu')
        return str(len(state['contract']))+' composants attendus présents (pas un test JavaScript)'
    def integrity():
        state['sha256']=hashlib.sha256(state['doc'].encode('utf-8')).hexdigest()
        return 'SHA-256 : '+state['sha256']
    def supervisor():
        if len(journal)!=10 or not all(item['ok'] for item in journal):raise ValueError('Chaîne de contrôle incomplète')
        if hashlib.sha256(state['doc'].encode('utf-8')).hexdigest()!=state['sha256']:raise ValueError('Document modifié après contrôle')
        return '10 étapes validées; test fonctionnel dans aperçu requis'
    for role,fn in [('Analyste',analyst),('Architecte',architect),('Développeur',developer),('Structure',structure),('Sécurité',security),('UX mobile',responsive),('Accessibilité',accessibility),('Hors ligne',offline),('Contrat fonctionnel',contract),('Intégrité',integrity),('Superviseur',supervisor)]:
        step(role,fn)
    return state['title'],state['doc'],journal,state['sha256']
