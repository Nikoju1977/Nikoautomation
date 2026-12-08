"""Bounded read-only HTML diagnostics. No JavaScript execution or network."""
from html.parser import HTMLParser
from local_document import validate_html
import hashlib

LIMIT=80000
MAX_FINDINGS=100
REFERENCE_ATTRIBUTES=('aria-labelledby','aria-describedby','aria-controls','aria-owns','aria-errormessage','aria-details','headers')

class DebugInventory(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.ids={};self.references=[];self.findings=[];self.total=0;self.errors=0;self.warnings=0
        self.scripts=0;self.controls=0;self.labeled=set()
    def report(self,code,severity,pos,message):
        self.total+=1
        if severity=='error':self.errors+=1
        else:self.warnings+=1
        if len(self.findings)<MAX_FINDINGS:
            self.findings.append({'code':code,'severity':severity,'line':pos[0],'column':pos[1]+1,'message':message[:240]})
    def handle_starttag(self,tag,attrs):
        pos=self.getpos();a=dict(attrs)
        if len(a)!=len(attrs):self.report('duplicate_attribute','error',pos,'Attribut HTML dupliqué : '+tag)
        if 'id' in a:
            ident=a['id']
            if not ident or any(c.isspace() for c in ident):
                self.report('invalid_id','error',pos,'Identifiant vide ou contenant un espace')
            elif ident in self.ids:
                self.report('duplicate_id','error',pos,'Identifiant dupliqué : '+ident[:80]+' (première ligne '+str(self.ids[ident][1][0])+')')
            else:self.ids[ident]=(tag,pos)
        if tag=='script':self.scripts+=1
        if tag in ('input','select','textarea','button'):self.controls+=1
        if tag=='label' and 'for' in a:
            target=a['for'] or ''
            self.references.append((target,'label',pos))
            self.labeled.add(target)
        if tag=='a' and (a.get('href') or '').startswith('#') and len(a['href'])>1:
            self.references.append((a['href'][1:],'fragment',pos))
        if tag=='input' and 'list' in a:self.references.append((a['list'] or '','datalist',pos))
        for name in REFERENCE_ATTRIBUTES:
            if name in a:
                for target in (a[name] or '').split():self.references.append((target,name,pos))
        if tag=='img' and 'alt' not in a:
            self.report('missing_alt','warning',pos,'Image sans attribut alt ; ajouter une alternative adaptée')
        if tag=='button' and a.get('type') not in ('button','submit','reset',None):
            self.report('button_type','warning',pos,'Type de bouton inconnu')
        if tag in ('iframe','object','embed','base') or tag=='script' and 'src' in a:
            self.report('external_element','error',pos,'Élément non autorisé par le diagnostic local : '+tag)
    def finish(self):
        for target,kind,pos in self.references:
            found=self.ids.get(target)
            if found is None:
                self.report('missing_reference','warning' if kind=='fragment' else 'error',pos,'Référence '+kind+' non trouvée dans le HTML statique : '+target[:80])
            elif kind=='label' and found[0] not in ('button','input','meter','output','progress','select','textarea'):
                self.report('invalid_label_target','error',pos,'Le label cible un élément non reconnu comme contrôle : '+target[:80])
            elif kind=='datalist' and found[0]!='datalist':
                self.report('invalid_datalist_target','error',pos,'La référence list ne cible pas un datalist : '+target[:80])

def diagnose(source):
    if not isinstance(source,str) or len(source)>LIMIT:raise ValueError('Document invalide ou trop volumineux')
    if '\x00' in source:raise ValueError('Caractère nul interdit')
    fingerprint=hashlib.sha256(source.encode('utf-8')).hexdigest()
    p=DebugInventory()
    try:
        # Validate completeness without altering the line positions of the submitted source.
        validate_html(source)
    except ValueError as e:
        p.report('incomplete_document','error',(1,0),str(e))
    p.feed(source);p.close();p.finish()
    return {'verification':'static-only','sha256':fingerprint,'saved':False,
            'findings':p.findings,'total':p.total,'errors':p.errors,'warnings':p.warnings,
            'truncated':p.total>MAX_FINDINGS,'scripts':p.scripts,'controls':p.controls,
            'ids':len(p.ids),'lines':source.count('\n')+1,
            'status':'errors' if p.errors else 'warnings' if p.warnings else 'no_static_findings'}
