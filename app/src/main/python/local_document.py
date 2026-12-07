"""Structural validation, not a correctness or security guarantee."""
import re
from html.parser import HTMLParser
class DocCheck(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True); self.tags=set(); self.closed=set()
    def handle_starttag(self,tag,attrs): self.tags.add(tag)
    def handle_endtag(self,tag): self.closed.add(tag)
def validate_html(source):
    if not isinstance(source,str) or len(source)>80000: raise ValueError('Sortie invalide')
    source=source.strip()
    # Native inference stops at the closing HTML tag; optional opening code fence.
    source=re.sub(r'^```(?:html)?\s*\n','',source,flags=re.I)
    source=re.sub(r'\n```$','',source).strip()
    if not re.match(r'(?is)(<!doctype\s+html\s*>\s*)?<html(?:\s[^>]*)?>',source): raise ValueError('Le modèle ne fournit pas un document HTML complet')
    p=DocCheck();p.feed(source);p.close()
    if not {'html','body'}<=p.tags or not {'html','body'}<=p.closed or not source.lower().endswith('</html>'): raise ValueError('Code incomplet : régénérer avec une demande plus courte')
    return source
