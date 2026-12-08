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
    def handle_decl(self,decl):
        self.doctypes.append(decl.lower())
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        if tag=='head':
            line,col=self.getpos();self.heads.append(self.offsets[line-1]+col+len(self.get_starttag_text()));self.in_head=True
        if tag=='body':self.in_head=False
        if tag=='meta':
            if (a.get('name') or '').lower()=='viewport':self.viewports.append(self.in_head)
            if 'charset' in a or (a.get('http-equiv') or '').lower()=='content-type':self.charset.append(self.in_head)
    def handle_endtag(self,tag):
        if tag=='head':self.in_head=False

def digest(s):return hashlib.sha256(s.encode('utf-8')).hexdigest()

def propose(source,audit):
    if not isinstance(source,str) or len(source)>80000:raise ValueError('Document invalide ou trop volumineux')
    before=digest(source);changes=[]
    def result(status,findings,candidate=None):
        return {'status':status,'findings':findings,'changes':changes,'candidate':candidate,'before_sha256':before,'after_sha256':digest(candidate) if candidate is not None else None,'saved':False}
    try:
        doc=validate_html(source)
        if doc!=source:changes.append('Retrait des espaces externes ou de la clôture Markdown')
        info=HeadInfo(doc);info.feed(doc);info.close()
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
        doc=validate_html(doc);checks=audit(doc)
        return result('proposed' if doc!=source else 'clean',checks,doc)
    except (ValueError,TypeError,RecursionError) as e:
        changes.clear()
        return result('blocked',[str(e)])
