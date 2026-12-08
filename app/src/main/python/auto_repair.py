"""Bounded HTML diagnostics and conservative repair proposals. Never execute source."""
import hashlib
import re
from html.parser import HTMLParser
from local_document import validate_html

class HeadInfo(HTMLParser):
    def __init__(self,source):
        super().__init__(convert_charrefs=True)
        self.offsets=[0]
        for m in re.finditer('\n',source):self.offsets.append(m.end())
        self.heads=[];self.in_head=False;self.viewports=[];self.charset=[];self.doctypes=[]
        self.structure=[];self.ids={};self.labels=[];self.body_start=None
    # HTMLParser inherits an integer attribute named offset.
    def source_offset(self):
        line,col=self.getpos()
        return self.offsets[line-1]+col
    def verify(self):
        allowed=[('start','html'),('start','head'),('end','head'),('start','body'),('end','body'),('end','html')]
        if self.structure!=allowed or self.body_start is None:
            raise ValueError('Structure html/head/body ambiguë : correction manuelle requise')
        for target in self.labels:
            if self.ids.get(target) not in ('input','select','textarea','button','meter','output','progress'):
                raise ValueError('Label sans contrôle valide : '+target[:80])
    def handle_decl(self,decl):
        self.doctypes.append(decl.lower())
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        if len(a)!=len(attrs):raise ValueError('Attribut HTML dupliqué : '+tag)
        if tag in ('html','head','body'):self.structure.append(('start',tag))
        if tag=='head':
            self.heads.append(self.source_offset()+len(self.get_starttag_text()));self.in_head=True
        if tag=='body':self.in_head=False;self.body_start=self.source_offset()
        if 'id' in a:
            ident=a['id']
            if not ident or ident in self.ids or any(c.isspace() for c in ident):
                raise ValueError('Identifiant HTML vide, dupliqué ou invalide')
            self.ids[ident]=tag
        if tag=='label' and 'for' in a:self.labels.append(a['for'] or '')
        if tag=='meta':
            if (a.get('name') or '').lower()=='viewport':self.viewports.append(self.in_head)
            if 'charset' in a or (a.get('http-equiv') or '').lower()=='content-type':self.charset.append(self.in_head)
    def handle_endtag(self,tag):
        if tag in ('html','head','body'):self.structure.append(('end',tag))
        if tag=='head':self.in_head=False

def inspect(source):
    info=HeadInfo(source);info.feed(source);info.close();info.verify()
    return info

def digest(s):return hashlib.sha256(s.encode('utf-8')).hexdigest()

def propose(source,audit):
    if not isinstance(source,str) or len(source)>80000:raise ValueError('Document invalide ou trop volumineux')
    before=digest(source);changes=[];body_preserved=False
    def result(status,findings,candidate=None):
        return {'status':status,'findings':findings,'changes':changes,'candidate':candidate,'before_sha256':before,'after_sha256':digest(candidate) if candidate is not None else None,'saved':False,'body_preserved':body_preserved,'verification':'static-only'}
    try:
        doc=validate_html(source)
        if doc!=source:changes.append('Retrait des espaces externes ou de la clôture Markdown')
        info=inspect(doc)
        original_body=doc[info.body_start:]
        if len(info.heads)>1 or len(info.viewports)>1 or len(info.charset)>1:
            raise ValueError('Métadonnées ambiguës : intervention manuelle requise')
        if any(not x for x in info.viewports+info.charset):raise ValueError('Métadonnées hors du head')
        # Insert only fixed markup at an actual parsed head start. Never edit script bodies.
        insertion=''
        if not info.charset:
            insertion+='<meta charset="utf-8">';changes.append('Déclaration UTF-8 ajoutée')
        if not info.viewports:
            insertion+='<meta name="viewport" content="width=device-width,initial-scale=1">';changes.append('Viewport mobile ajouté')
        if insertion:
            if len(info.heads)!=1:raise ValueError('Head absent : intervention manuelle requise')
            p=info.heads[0];doc=doc[:p]+insertion+doc[p:]
        if not info.doctypes:
            doc='<!doctype html>'+doc;changes.append('Doctype HTML5 ajouté')
        elif info.doctypes!=['doctype html']:raise ValueError('Doctype non standard : intervention manuelle requise')
        if len(doc)>80000:raise ValueError('Correction hors limites')
        doc=validate_html(doc)
        final=inspect(doc)
        if len(final.heads)!=1 or len(final.viewports)!=1 or len(final.charset)!=1 or final.doctypes!=['doctype html']:
            raise ValueError('Vérification finale des métadonnées échouée')
        if any(not x for x in final.viewports+final.charset):raise ValueError('Métadonnées hors du head')
        if doc[final.body_start:]!=original_body:
            raise ValueError('Intégrité du corps HTML compromise')
        checks=audit(doc)
        body_preserved=True
        return result('proposed' if doc!=source else 'clean',checks+['Corps HTML conservé à l’identique (contrôle statique)'],doc)
    except (ValueError,TypeError,RecursionError) as e:
        changes.clear()
        return result('blocked',[str(e)])
