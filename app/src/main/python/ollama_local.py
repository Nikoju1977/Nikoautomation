"""Local Ollama API, never a cloud client. No automatic model downloads."""
import http.client
import json
import re
import threading
import time
from pathlib import Path
from html.parser import HTMLParser

HOST = '127.0.0.1'
PORT = 11434
# Exact model names and official digest prefixes. No cloud models or arbitrary tags.
MODELS = {'qwen2.5-coder:1.5b': 'd7372fd82851', 'qwen2.5-coder:0.5b': '4ff64a7f502a', 'qwen2.5-coder:3b': 'f72c60cabf62'}
MAX_PROMPT = 4000
MAX_RESPONSE = 262144
MAX_HTML = 80000
SYSTEM = ('Tu es un développeur web. Génère une application autonome fonctionnelle pour la demande. '
          'Retourne uniquement un document HTML complet, avec CSS et JavaScript intégrés, '
          'sans Markdown ni commentaire hors HTML. Mobile-first. Aucune dépendance externe, '
          'aucune requête réseau, aucun iframe, aucun stockage sensible, aucun eval ni Function. '
          'Pour une calculatrice, prévois les quatre opérations, les décimales, les erreurs, '
          'et des boutons ou champs utilisables. Ne simule pas de résultat: implémente les calculs.')

class OllamaError(RuntimeError):
    pass

def request(path, data=None, timeout=5):
    # Fixed endpoint, no proxies, no redirect following, no configurable host.
    if path not in ('/api/tags', '/api/generate'):
        raise OllamaError('Route Ollama interdite')
    if (path == '/api/generate') != (data is not None):
        raise OllamaError('Méthode Ollama interdite')
    conn = http.client.HTTPConnection(HOST, PORT, timeout=timeout)
    try:
        payload = None if data is None else json.dumps(data, ensure_ascii=False).encode('utf-8')
        conn.request('GET' if data is None else 'POST', path, body=payload,
                     headers={'Accept': 'application/json', 'Content-Type': 'application/json'})
        with conn.getresponse() as response:
            if response.status != 200:
                raise OllamaError(f'Ollama HTTP {response.status} — vérifier le serveur et le modèle local.')
            raw = response.read(MAX_RESPONSE + 1)
            if len(raw) > MAX_RESPONSE:
                raise OllamaError('Réponse Ollama trop volumineuse')
        result = json.loads(raw)
        if not isinstance(result, dict):
            raise OllamaError('Réponse Ollama invalide')
        return result
    except (OSError, http.client.HTTPException, ValueError, UnicodeError) as exc:
        raise OllamaError('Ollama local indisponible ou réponse invalide. Démarre OllamaServer sur ce téléphone.') from exc
    finally:
        conn.close()

def installed_models(transport=request):
    rows = transport('/api/tags').get('models')
    if not isinstance(rows, list):
        raise OllamaError('Catalogue Ollama invalide')
    found = []
    for row in rows:
        if not isinstance(row, dict): continue
        name = row.get('name') or row.get('model')
        digest = row.get('digest')
        if (isinstance(name, str) and name in MODELS and isinstance(digest, str)
            and digest.removeprefix('sha256:').startswith(MODELS[name])
            and not row.get('remote_model') and not row.get('remote_host') and not row.get('cloud')):
            if name not in found: found.append(name)
    return found

class DocCheck(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.tags = set()
        self.closed = set()
    def handle_starttag(self, tag, attrs):
        self.tags.add(tag)
    def handle_endtag(self, tag):
        self.closed.add(tag)

def validate_html(source):
    if not isinstance(source, str): raise OllamaError('Le modèle ne retourne pas de code')
    source = source.strip()
    fenced = re.fullmatch(r'```(?:html)?\s*\n(.*?)\n```', source, re.I | re.S)
    if fenced: source = fenced.group(1).strip()
    if len(source) > MAX_HTML or not re.match(r'(?is)(<!doctype\s+html\s*>\s*)?<html(?:\s[^>]*)?>', source):
        raise OllamaError('Le modèle doit fournir un document HTML complet')
    parser = DocCheck()
    parser.feed(source); parser.close()
    if not {'html', 'body'} <= parser.tags or not {'html', 'body'} <= parser.closed or not source.lower().endswith('</html>'):
        raise OllamaError('Document HTML incomplet; génération interrompue ou tronquée')
    # Structural check only. No claim of semantic correctness or complete sanitization.
    return source

def generate(prompt, model, transport=request):
    if not isinstance(prompt, str) or not prompt.strip() or len(prompt) > MAX_PROMPT:
        raise ValueError('Demande vide ou trop longue (4000 caractères maximum)')
    if not isinstance(model, str) or model not in MODELS:
        raise ValueError('Modèle non autorisé; aucun modèle Cloud')
    if model not in installed_models(transport):
        raise OllamaError('Modèle local autorisé absent ou empreinte inattendue. Installe le modèle dans OllamaServer.')
    response = transport('/api/generate', {'model':model, 'prompt':prompt.strip(), 'system':SYSTEM,
        'stream':False, 'keep_alive':0, 'options':{'num_ctx':4096, 'num_predict':3000, 'temperature':0.15}}, timeout=240)
    if response.get('model') != model or response.get('done') is not True or response.get('done_reason') == 'length':
        raise OllamaError('Réponse incomplète ou modèle différent; aucun résultat déclaré valide')
    if response.get('remote_model') or response.get('remote_host'):
        raise OllamaError('Réponse distante refusée')
    return validate_html(response.get('response'))

class OllamaJobs:
    def __init__(self, root, transport=request):
        self.root=Path(root); self.transport=transport; self.lock=threading.Lock()
        self.job={'state':'idle'}; self.thread=None
    def models(self):
        return {'models':installed_models(self.transport), 'endpoint':f'http://{HOST}:{PORT}'}
    def snapshot(self):
        with self.lock: return dict(self.job)
    def start(self, data):
        if not isinstance(data,dict) or set(data)!={'prompt','model'}: raise ValueError('Format invalide')
        prompt,model=data['prompt'],data['model']
        if not isinstance(prompt,str) or not prompt.strip() or len(prompt)>MAX_PROMPT: raise ValueError('Demande invalide')
        if not isinstance(model,str) or model not in MODELS: raise ValueError('Modèle non autorisé')
        with self.lock:
            if self.job['state']=='running': raise OllamaError('Une génération est déjà en cours')
            self.job={'state':'running','model':model,'started':time.time()}
            self.thread=threading.Thread(target=self._run,args=(prompt,model),daemon=True)
            self.thread.start()
        return self.snapshot()
    def _run(self,prompt,model):
        try:
            html=generate(prompt,model,self.transport)
            file=self.root/'ollama-last.html'; tmp=self.root/'ollama-last.tmp'
            tmp.write_text(html,encoding='utf-8'); tmp.replace(file)
            result={'state':'done','model':model,'html':html,'validation':'Structure HTML uniquement; tester les fonctions dans l’aperçu.'}
        except Exception as exc:
            result={'state':'error','model':model,'error':str(exc)[:500]}
        with self.lock: self.job=result
