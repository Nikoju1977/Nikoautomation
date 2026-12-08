"""Bounded local skills. Data only: no shell, arbitrary execution or network."""
import ast
import base64
import binascii
import csv
import hashlib
import html
import io
import json
import math
import re
import statistics
import sys
import unicodedata
from collections import Counter
from datetime import date
from urllib.parse import quote, unquote, urlsplit

LIMIT=16000
SKILLS={}

def skill(key, name, category, sample, description):
    def add(fn):
        if key in SKILLS:raise ValueError('Identifiant de compétence dupliqué : '+key)
        SKILLS[key]={'id':key,'label':name,'category':category,'example':sample,'description':description,'fn':fn}
        return fn
    return add

def dump(value):
    return json.dumps(value,ensure_ascii=False,indent=2,allow_nan=False)

def read_json(value):
    def reject(s): raise ValueError('Nombre JSON non fini : '+s)
    return json.loads(value,parse_constant=reject)

def obj(value,keys):
    result=read_json(value)
    if not isinstance(result,dict) or set(result)!=set(keys): raise ValueError('Objet JSON attendu : '+', '.join(keys))
    return result

def number(v, positive=False):
    if type(v) not in (int,float) or abs(v)>1e100 or not math.isfinite(v) or (positive and v<=0): raise ValueError('Nombre invalide ou hors limites')
    return float(v)

def numbers(v):
    a=read_json(v)
    if not isinstance(a,list) or not a or len(a)>1000: raise ValueError('Tableau de 1 à 1000 nombres attendu')
    return [number(x) for x in a]

def rounded(v):
    if not math.isfinite(v): raise ValueError('Résultat non fini')
    return round(v,9)

def rows(v):
    records=list(csv.reader(io.StringIO(v),strict=True))
    if not records or len(records)>1000 or not records[0] or len(records[0])>100:raise ValueError('CSV : 1 à 1000 lignes, maximum 100 colonnes')
    if any(len(r)!=len(records[0]) for r in records):raise ValueError('CSV non rectangulaire')
    return records

@skill('normalize','Nettoyer le texte','Texte','  bonjour   Niko  ','Normalise les espaces.')
def normalize(v):return ' '.join(v.split())
@skill('uppercase','Majuscules','Texte','Studio Niko','Convertit en majuscules Unicode.')
def uppercase(v):return v.upper()
@skill('lowercase','Minuscules','Texte','STUDIO NIKO','Convertit en minuscules Unicode.')
def lowercase(v):return v.lower()
@skill('words','Compter les mots','Texte','Un deux trois','Compte les mots séparés par des espaces.')
def words(v):return str(len(v.split()))
@skill('lines','Trier les lignes','Texte','z\na\nb','Trie les lignes.')
def lines(v):return '\n'.join(sorted(v.splitlines()))
@skill('reverse','Inverser le texte','Texte','Niko','Inverse les caractères.')
def reverse(v):return v[::-1]
@skill('unique_lines','Lignes uniques','Texte','a\nb\na','Retire les doublons en conservant l’ordre.')
def unique_lines(v):return '\n'.join(dict.fromkeys(v.splitlines()))
@skill('text_metrics','Statistiques du texte','Texte','Bonjour le monde','Compte caractères, mots, lignes et octets.')
def text_metrics(v):return dump({'characters':len(v),'words':len(v.split()),'lines':len(v.splitlines()),'bytes_utf8':len(v.encode())})
@skill('frequency','Fréquence des mots','Texte','acid techno acid','Compte les 30 mots les plus fréquents.')
def frequency(v):return dump(dict(Counter(re.findall(r'\w+',v.casefold())).most_common(30)))
@skill('slug','Identifiant URL','Texte','Été Studio Niko !','Produit un slug ASCII.')
def slug(v):return re.sub(r'[^a-z0-9]+','-',unicodedata.normalize('NFKD',v).encode('ascii','ignore').decode().lower()).strip('-')
@skill('replace','Remplacer du texte','Texte','{"text":"abc abc","old":"abc","new":"Niko"}','Remplacement littéral, sans expression régulière.')
def replace(v):
    a=obj(v,['text','old','new'])
    if any(not isinstance(x,str) for x in a.values()) or not a['old']:raise ValueError('Champs texte requis ; old non vide')
    if a['text'].count(a['old'])*len(a['new'])>LIMIT:raise ValueError('Résultat trop grand')
    return a['text'].replace(a['old'],a['new'])
@skill('sha256','Empreinte SHA-256','Encodage','abc','Empreinte du texte UTF-8 (pas un chiffrement).')
def sha256(v):return hashlib.sha256(v.encode()).hexdigest()
@skill('base64_encode','Encoder Base64','Encodage','Bonjour','Encode du texte UTF-8.')
def base64_encode(v):return base64.b64encode(v.encode()).decode('ascii')
@skill('base64_decode','Décoder Base64','Encodage','Qm9uam91cg==','Décode strictement un texte UTF-8 encodé.')
def base64_decode(v):
    try:return base64.b64decode(v,validate=True).decode('utf-8')
    except (binascii.Error,UnicodeError) as e:raise ValueError('Base64 ou UTF-8 invalide') from e
@skill('url_encode','Encoder URL','Encodage','Studio Niko & cinéma','Encode une valeur URL, sans accès Internet.')
def url_encode(v):return quote(v,safe='')
@skill('url_decode','Décoder URL','Encodage','Studio%20Niko','Décode les échappements URL UTF-8.')
def url_decode(v):return unquote(v,errors='strict')
@skill('html_escape','Échapper HTML','Encodage','<h1>Niko</h1>','Échappe les caractères HTML.')
def html_escape(v):return html.escape(v,quote=True)
@skill('url_parts','Analyser une URL','Encodage','https://example.org/a?q=1','Décompose une URL sans la visiter.')
def url_parts(v):
    p=urlsplit(v)
    return dump({'scheme':p.scheme,'host':p.hostname,'path':p.path,'query':p.query,'fragment':p.fragment})
@skill('json','Formater JSON','Données','{"x":1}','Valide et indente du JSON.')
def format_json(v):return dump(read_json(v))
@skill('json_minify','Compacter JSON','Données','{ "x": 1 }','Valide et compacte du JSON.')
def json_minify(v):return json.dumps(read_json(v),ensure_ascii=False,separators=(',',':'),allow_nan=False)
@skill('json_keys','Clés JSON','Données','{"a":1,"b":2}','Liste les clés d’un objet JSON.')
def json_keys(v):
    a=read_json(v)
    if not isinstance(a,dict):raise ValueError('Objet JSON attendu')
    return dump(list(a))
@skill('json_select','Sélection JSON','Données','{"data":{"a":{"b":42}},"path":["a","b"]}','Sélectionne un chemin explicite dans un document JSON.')
def json_select(v):
    a=obj(v,['data','path']);x=a['data'];p=a['path']
    if not isinstance(p,list) or len(p)>20:raise ValueError('Chemin de 20 éléments maximum')
    for k in p:
        if isinstance(x,dict) and isinstance(k,str) and k in x:x=x[k]
        elif isinstance(x,list) and type(k) is int and 0<=k<len(x):x=x[k]
        else:raise ValueError('Chemin introuvable')
    return dump(x)
@skill('json_to_csv','JSON vers CSV','Données','[{"nom":"Niko","score":10},{"nom":"Léo","score":8}]','Convertit un tableau d’objets homogènes en CSV.')
def json_to_csv(v):
    a=read_json(v)
    if not isinstance(a,list) or not a or len(a)>1000 or not isinstance(a[0],dict) or not a[0] or len(a[0])>100:raise ValueError('Tableau d’objets attendu')
    keys=list(a[0]);out=io.StringIO();w=csv.DictWriter(out,keys);w.writeheader()
    for row in a:
        if not isinstance(row,dict) or set(row)!=set(keys) or any(isinstance(x,(list,dict)) for x in row.values()):raise ValueError('Objets plats homogènes attendus')
        # Neutralize spreadsheet formula injection in text cells and header below.
        w.writerow({k:csv_safe(x) for k,x in row.items()})
    if any(csv_safe(k)!=k for k in keys):raise ValueError('Nom de colonne potentiellement dangereux')
    return out.getvalue()

def csv_safe(v):
    if isinstance(v,str) and (v.lstrip().startswith(('=','+','-','@')) or v.startswith(('\t','\r','\n'))):return "'"+v
    return v
@skill('csv_to_json','CSV vers JSON','Données','nom,score\nNiko,10\nLéo,8','Convertit un CSV avec en-têtes uniques en objets JSON.')
def csv_to_json(v):
    a=rows(v);headers=a[0]
    if any(not k for k in headers) or len(set(headers))!=len(headers):raise ValueError('En-têtes uniques et non vides requis')
    return dump([dict(zip(headers,row)) for row in a[1:]])
@skill('csv_profile','Profil CSV','Données','nom,score\nNiko,10\nLéo,','Compte lignes, colonnes et valeurs manquantes.')
def csv_profile(v):
    a=rows(v)
    return dump({'rows':len(a)-1,'columns':len(a[0]),'missing_by_column':[sum(not r[i].strip() for r in a[1:]) for i in range(len(a[0]))],'header':a[0]})
@skill('list_unique','Valeurs JSON uniques','Données','[1,2,1,"a","a"]','Déduplique un tableau JSON de manière stable.')
def list_unique(v):
    a=read_json(v)
    if not isinstance(a,list) or len(a)>1000:raise ValueError('Tableau attendu')
    seen=set();out=[]
    for x in a:
        k=json.dumps(x,sort_keys=True,allow_nan=False)
        if k not in seen:seen.add(k);out.append(x)
    return dump(out)
@skill('stats','Statistiques descriptives','Calcul','[2,4,6,8]','Somme, moyenne, médiane, extrêmes et écart-type population.')
def stats(v):
    a=numbers(v)
    return dump({'count':len(a),'sum':math.fsum(a),'mean':statistics.mean(a),'median':statistics.median(a),'min':min(a),'max':max(a),'stddev_population':statistics.pstdev(a)})
@skill('sort_numbers','Trier les nombres','Calcul','[3,1,2]','Trie un tableau de nombres.')
def sort_numbers(v):return dump(sorted(numbers(v)))
@skill('percent_change','Variation en pourcentage','Calcul','{"before":80,"after":100}','Calcule la variation relative ; référence positive.')
def percent_change(v):
    a=obj(v,['before','after']);b=number(a['before'],True);c=number(a['after'])
    return dump({'percent':rounded(100*(c-b)/b)})
@skill('vat','TVA','Calcul','{"net":100,"rate":20}','Calcule le montant de taxe et TTC à partir du HT.')
def vat(v):
    a=obj(v,['net','rate']);n=number(a['net']);r=number(a['rate'])
    if n<0 or not 0<=r<=100:raise ValueError('Montant positif et taux entre 0 et 100 requis')
    from decimal import Decimal, ROUND_HALF_UP
    net=Decimal(str(a['net']));tax=(net*Decimal(str(a['rate']))/100).quantize(Decimal('.01'),rounding=ROUND_HALF_UP)
    return dump({'tax':str(tax),'total':str((net+tax).quantize(Decimal('.01'),rounding=ROUND_HALF_UP))})
@skill('budget_balance','Solde budgétaire','Calcul','{"income":700,"expenses":[50,8,30]}','Total des dépenses et reste disponible.')
def budget_balance(v):
    a=obj(v,['income','expenses']);inc=number(a['income']);e=a['expenses']
    if not isinstance(e,list) or len(e)>1000:raise ValueError('Liste de dépenses attendue')
    e=[number(x) for x in e]
    if inc<0 or any(x<0 for x in e):raise ValueError('Montants positifs requis')
    from decimal import Decimal
    total=sum((Decimal(str(x)) for x in a['expenses']),Decimal(0))
    return dump({'expenses':str(total),'balance':str(Decimal(str(a['income']))-total)})
@skill('date_diff','Écart entre dates','Calcul','{"start":"2026-12-08","end":"2027-01-06"}','Nombre de jours entre deux dates ISO.')
def date_diff(v):
    a=obj(v,['start','end'])
    return dump({'days':(date.fromisoformat(a['end'])-date.fromisoformat(a['start'])).days})
@skill('unit_length','Conversion de longueur','Calcul','{"value":25.4,"from":"mm","to":"in"}','Convertit mm, cm, m, km, in, ft.')
def unit_length(v):
    a=obj(v,['value','from','to']);units={'mm':.001,'cm':.01,'m':1,'km':1000,'in':.0254,'ft':.3048}
    return dump({'value':rounded(number(a['value'])*units[a['from']]/units[a['to']]),'unit':a['to']})
@skill('tolerance','Contrôle dimensionnel','Ingénierie','{"nominal":20,"lower":-0.02,"upper":0.03,"measured":20.02}','Vérifie une mesure par rapport aux limites spécifiées.')
def tolerance(v):
    a=obj(v,['nominal','lower','upper','measured']);n,l,u,m=[number(a[k]) for k in ('nominal','lower','upper','measured')]
    from decimal import Decimal
    n,l,u,m=[Decimal(str(a[k])) for k in ('nominal','lower','upper','measured')]
    if l>u:raise ValueError('Tolérance inférieure > supérieure')
    return dump({'min':str(n+l),'max':str(n+u),'deviation':str(m-n),'within_spec':n+l<=m<=n+u})
@skill('ohm','Loi d’Ohm','Ingénierie','{"voltage":12,"resistance":6}','Calcule courant et puissance pour une résistance positive.')
def ohm(v):
    a=obj(v,['voltage','resistance']);u=number(a['voltage']);r=number(a['resistance'],True)
    return dump({'ampere':rounded(u/r),'watt':rounded(u*u/r)})
@skill('audio_delay','Tempo et delay','Musique','{"bpm":145}','Durée des subdivisions d’un temps musical.')
def audio_delay(v):
    bpm=number(obj(v,['bpm'])['bpm'],True)
    if not 1<=bpm<=1000:raise ValueError('BPM entre 1 et 1000')
    q=60000/bpm
    return dump({'quarter_ms':rounded(q),'eighth_ms':rounded(q/2),'sixteenth_ms':rounded(q/4),'dotted_eighth_ms':rounded(q*.75),'triplet_eighth_ms':rounded(q/3)})
@skill('midi_pitch','Note MIDI vers fréquence','Musique','{"note":69,"a4":440}','Calcule la fréquence en tempérament égal.')
def midi_pitch(v):
    a=obj(v,['note','a4']);n=number(a['note']);f=number(a['a4'],True)
    if not 0<=n<=127 or not n.is_integer() or not 100<=f<=1000:raise ValueError('Note MIDI entière 0–127, A4 100–1000 Hz')
    return dump({'hz':rounded(f*2**((n-69)/12))})
@skill('db_gain','Gain dB vers amplitude','Musique','{"db":-6}','Rapport d’amplitude et de puissance, pas une mesure acoustique.')
def db_gain(v):
    d=number(obj(v,['db'])['db'])
    if not -120<=d<=120:raise ValueError('Gain hors limites')
    return dump({'amplitude_ratio':10**(d/20),'power_ratio':10**(d/10)})
@skill('track_duration','Durée musicale','Musique','{"bpm":145,"bars":256,"beats_per_bar":4}','Calcule la durée de mesures à tempo constant.')
def track_duration(v):
    a=obj(v,['bpm','bars','beats_per_bar']);b,n,t=[number(a[k],True) for k in ('bpm','bars','beats_per_bar')]
    if not 1<=b<=1000 or n>100000 or not n.is_integer() or not 1<=t<=32 or not t.is_integer():raise ValueError('Mesures, tempo ou métrique invalides')
    s=n*t*60/b
    return dump({'seconds':rounded(s),'minutes':rounded(s/60)})
@skill('shutter_angle','Angle d’obturateur','Cinéma','{"fps":25,"angle":180}','Calcule le temps d’exposition pour une cadence et un angle.')
def shutter_angle(v):
    a=obj(v,['fps','angle']);f=number(a['fps'],True);angle=number(a['angle'],True)
    if not 1<=f<=10000 or angle>360:raise ValueError('Cadence ou angle invalide')
    return dump({'seconds':angle/(360*f),'reciprocal':360*f/angle})
@skill('video_size','Volume vidéo estimé','Cinéma','{"mbps":100,"minutes":7}','Estime le volume vidéo au débit constant (hors overhead).')
def video_size(v):
    a=obj(v,['mbps','minutes']);b=number(a['mbps'],True);t=number(a['minutes'],True)
    return dump({'MB':rounded(b*t*60/8),'GB':rounded(b*t*60/8000)})
@skill('aspect_ratio','Ratio image','Cinéma','{"width":3840,"height":2160}','Réduit le ratio de dimensions entières.')
def aspect_ratio(v):
    a=obj(v,['width','height']);w,h=[number(a[k],True) for k in ('width','height')]
    if not w.is_integer() or not h.is_integer() or max(w,h)>100000:raise ValueError('Dimensions entières positives attendues')
    w,h=int(w),int(h);g=math.gcd(w,h)
    return dump({'ratio':f'{w//g}:{h//g}','decimal':rounded(w/h)})
@skill('exposure_ev','Exposition EV100','Photographie','{"aperture":2.8,"seconds":0.01}','Calcule EV100 = log2(N²/t).')
def exposure_ev(v):
    a=obj(v,['aperture','seconds']);n=number(a['aperture'],True);t=number(a['seconds'],True)
    return dump({'ev100':rounded(2*math.log2(n)-math.log2(t))})
@skill('python_syntax','Syntaxe Python','Développement','def hello():\n    return "Niko"','Analyse la syntaxe sans exécuter le code.')
def python_syntax(v):
    try:tree=ast.parse(v)
    except SyntaxError as e:return dump({'valid':False,'line':e.lineno,'message':e.msg})
    return dump({'valid':True,'nodes':sum(1 for _ in ast.walk(tree)),'executed':False})
@skill('python_inventory','Inventaire Python','Développement','import math\ndef f(x):\n    return math.sqrt(x)','Liste imports, fonctions et classes, sans exécution.')
def python_inventory(v):
    try:tree=ast.parse(v)
    except SyntaxError as e:raise ValueError('Syntaxe Python invalide : '+e.msg) from e
    return dump({'imports':[n.module if isinstance(n,ast.ImportFrom) else ','.join(a.name for a in n.names) for n in ast.walk(tree) if isinstance(n,(ast.Import,ast.ImportFrom))],'functions':[n.name for n in ast.walk(tree) if isinstance(n,(ast.FunctionDef,ast.AsyncFunctionDef))],'classes':[n.name for n in ast.walk(tree) if isinstance(n,ast.ClassDef)],'executed':False})
@skill('html_structure','Structure HTML','Développement','<!doctype html><html><body><h1>Niko</h1></body></html>','Vérifie la structure de document, sans exécution ni audit complet.')
def html_structure(v):
    from local_document import validate_html
    validate_html(v)
    return dump({'structure_valid':True,'functional_test':False})
@skill('code_metrics','Métriques du code','Développement','def f():\n    # test\n    return 1','Compte lignes, lignes non vides et caractères (pas de complexité).')
def code_metrics(v):
    a=v.splitlines()
    return dump({'lines':len(a),'nonblank':sum(bool(x.strip()) for x in a),'characters':len(v)})
@skill('project_manifest','Manifeste de projet','Développement','{"index.html":"<h1>Niko</h1>","app.js":"console.log(1)"}','Inventorie des sources texte et leurs empreintes ; aucun fichier écrit.')
def project_manifest(v):
    a=read_json(v)
    if not isinstance(a,dict) or not 1<=len(a)<=30:raise ValueError('Objet de 1 à 30 fichiers texte attendu')
    out=[]
    for k,x in a.items():
        if not re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.-]{0,80}',k) or '..' in k or not isinstance(x,str):raise ValueError('Nom simple ou contenu invalide')
        out.append({'name':k,'bytes':len(x.encode()),'sha256':hashlib.sha256(x.encode()).hexdigest()})
    return dump(out)
@skill('secret_scan','Détection indicative de secrets','Qualité','const token = "example";','Signale des motifs suspects sans révéler leur valeur ; non exhaustif.')
def secret_scan(v):
    patterns=[r'-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----',r'\b(?:ghp_|github_pat_|sk-)[A-Za-z0-9_-]{16,}',r'\b(?:api[_-]?key|password|secret|token)\s*[:=]\s*["\'][^"\'\n]{16,}']
    return dump({'findings':[{'line':i,'kind':'possible_secret'} for i,line in enumerate(v.splitlines(),1) if any(re.search(p,line,re.I) for p in patterns)][:100],'exhaustive':False})
@skill('check_sha256','Vérifier SHA-256','Qualité','{"text":"abc","sha256":"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"}','Compare une empreinte attendue au texte UTF-8.')
def check_sha256(v):
    a=obj(v,['text','sha256']);text=a['text'];expected=a['sha256']
    if not isinstance(text,str) or not isinstance(expected,str) or not re.fullmatch('[a-fA-F0-9]{64}',expected):raise ValueError('Texte et empreinte hexadécimale requis')
    return dump({'match':hashlib.sha256(text.encode()).hexdigest()==expected.lower()})

@skill('hex_encode','Encoder hexadécimal','Encodage','Niko','Encode le texte UTF-8 en hexadécimal.')
def hex_encode(v):return v.encode('utf-8').hex()
@skill('hex_decode','Décoder hexadécimal','Encodage','4e696b6f','Décode strictement un texte hexadécimal UTF-8.')
def hex_decode(v):
    if not re.fullmatch(r'(?:[a-fA-F0-9]{2})*',v):raise ValueError('Hexadécimal invalide')
    return bytes.fromhex(v).decode('utf-8')
@skill('sha512','Empreinte SHA-512','Encodage','abc','Calcule SHA-512 sur UTF-8.')
def sha512(v):return hashlib.sha512(v.encode()).hexdigest()
@skill('json_type','Type JSON','Données','[1,2]','Identifie la nature et la taille d’une valeur JSON.')
def json_type(v):
    x=read_json(v);kind={dict:'object',list:'array',str:'string',int:'number',float:'number',bool:'boolean',type(None):'null'}[type(x)]
    return dump({'type':kind,'length':len(x) if isinstance(x,(dict,list,str)) else None})
@skill('rms','Valeur efficace RMS','Ingénierie','[3,4]','Calcule la racine de la moyenne des carrés.')
def rms(v):
    a=numbers(v);return dump({'rms':rounded(math.sqrt(math.fsum(x*x for x in a)/len(a)))})
@skill('temperature_convert','Conversion de température','Ingénierie','{"value":32,"from":"F","to":"C"}','Convertit Celsius, Fahrenheit, Kelvin ; refuse le sous-zéro absolu.')
def temperature_convert(v):
    a=obj(v,['value','from','to']);x=number(a['value']);src=a['from'];dst=a['to']
    if src not in ('C','F','K') or dst not in ('C','F','K'):raise ValueError('Unité C, F ou K requise')
    k=x+273.15 if src=='C' else (x-32)*5/9+273.15 if src=='F' else x
    if k<0:raise ValueError('Température sous le zéro absolu')
    return dump({'value':rounded(k-273.15 if dst=='C' else (k-273.15)*9/5+32 if dst=='F' else k),'unit':dst})
@skill('sample_count','Échantillons audio','Musique','{"seconds":2,"rate":48000}','Calcule le nombre d’échantillons mono par canal.')
def sample_count(v):
    a=obj(v,['seconds','rate']);s=number(a['seconds']);r=number(a['rate'],True)
    if not 0<=s<=86400 or not 1<=r<=384000 or not r.is_integer():raise ValueError('Durée ou taux invalide')
    return dump({'samples':round(s*r),'rate':int(r)})
@skill('frequency_midi','Fréquence vers note MIDI','Musique','{"hz":440,"a4":440}','Calcule la note MIDI réelle et la note entière la plus proche.')
def frequency_midi(v):
    a=obj(v,['hz','a4']);hz=number(a['hz'],True);ref=number(a['a4'],True);m=69+12*(math.log2(hz)-math.log2(ref))
    if not 0<=m<=127:raise ValueError('Fréquence hors plage MIDI')
    return dump({'note':rounded(m),'nearest':round(m)})
@skill('frame_count','Nombre d’images vidéo','Cinéma','{"seconds":10,"fps":25}','Calcule les images correspondant à une durée au taux constant.')
def frame_count(v):
    a=obj(v,['seconds','fps']);s=number(a['seconds']);f=number(a['fps'],True)
    if not 0<=s<=86400 or f>240:raise ValueError('Durée ou cadence hors limites')
    return dump({'frames':round(s*f)})
@skill('pixels_megapixels','Résolution mégapixels','Cinéma','{"width":4000,"height":3000}','Calcule pixels et mégapixels.')
def pixels_megapixels(v):
    a=obj(v,['width','height']);w=a['width'];h=a['height']
    if type(w) is not int or type(h) is not int or not 1<=w<=100000 or not 1<=h<=100000:raise ValueError('Dimensions entières positives requises')
    return dump({'pixels':w*h,'megapixels':rounded(w*h/1e6)})
@skill('crop_factor','Focale équivalente','Cinéma','{"focal_mm":35,"crop":1.5}','Calcule la focale équivalente plein format.')
def crop_factor(v):
    a=obj(v,['focal_mm','crop']);return dump({'equivalent_mm':rounded(number(a['focal_mm'],True)*number(a['crop'],True))})
@skill('resistance_series','Résistances en série','Ingénierie','[10,20,30]','Somme les résistances non négatives en série.')
def resistance_series(v):
    a=numbers(v)
    if any(x<0 for x in a):raise ValueError('Résistance négative')
    return dump({'ohms':rounded(math.fsum(a))})

from skill_factory import register as register_factory
register_factory(skill,obj,number,numbers,dump,rounded,read_json,rows,csv_safe)

from skill_expansion import register as register_expansion
register_expansion(skill,obj,number,dump,rounded)

from skill_master import register as register_master
register_master(skill,obj,number,numbers,dump,rounded,read_json,rows)

ACTIONS={key:item['label'] for key,item in SKILLS.items()}
def catalog():return [{k:v for k,v in item.items() if k!='fn'} for item in SKILLS.values()]
def parse_skill_plan(raw):
    if not isinstance(raw,str) or len(raw)>100:raise ValueError('Proposition de compétence invalide')
    key=raw.strip().lower()
    if key not in SKILLS:raise ValueError('Aucune compétence reconnue. Choisis manuellement.')
    return key

# A small, deterministic shortlist limits prefill on mobile. No skill is executed here.
ROUTE_ALIASES = {'stats':'statistics descriptive mean median standard deviation moyenne médiane écart-type',
    'weighted_mean':'weighted mean average weights moyenne ponderee poids ponderation',
    'audio_delay':'tempo delay bpm subdivision', 'budget_balance':'budget expenses balance dépenses solde',
    'words':'count words compter mots', 'python_syntax':'python syntax parse syntaxe',
    'secret_scan':'secret credentials password clé mot de passe', 'tolerance':'tolerance dimensional measurement tolérance cote mesure',
    'shutter_angle':'shutter angle exposure frame rate obturateur', 'video_size':'video file size bitrate débit poids vidéo'}
ROUTE_STOP = set('a an the to of and or in for from with compute calculate create please de du des le la les un une et ou en pour avec calculer calcule calcul faire fais veux moi'.split())
def route_words(value):
    value=unicodedata.normalize('NFKD',value.casefold())
    value=''.join(c for c in value if not unicodedata.combining(c))
    return set(re.findall(r'[a-z0-9]+',value))-ROUTE_STOP

# Static catalog: normalize each skill once, rather than 400 strings per mission.
# Immutable token sets are shared by all requests; no user prompt is cached.
ROUTE_INDEX=tuple((key,frozenset(route_words(key+' '+s['label']+' '+ROUTE_ALIASES.get(key,''))),
                   frozenset(route_words(s['description']))) for key,s in SKILLS.items())

def route_payload(choices,exact=False):
    system='Select the best skill for the request. Return one digit only. 0=unsupported; '+ '; '.join(str(i)+'='+key for i,key in enumerate(choices,1))
    return json.dumps({'system':system,'choices':choices,'exact':exact})

def skill_route(request):
    if not isinstance(request,str) or not 1<=len(request.strip())<=400:raise ValueError('Mission skill invalide')
    exact=request.strip().casefold()
    if exact in SKILLS:return route_payload([exact],True)
    words=route_words(request)
    scores=[]
    for key,primary,secondary in ROUTE_INDEX:
        score=3*len(words & primary)+len(words & (secondary-primary))
        if score:scores.append((-score,key))
    choices=[key for _,key in sorted(scores)[:6]]
    # Restrict only explicit, unambiguous intents. A broad lexical overlap such
    # as "mean" must not offer a weighted mean for a descriptive-statistics task.
    # Mixed intents retain the shortlist; the model may reject with 0.
    weighted=bool(words & {'weighted','weight','weights','pondere','ponderee','ponderes','ponderees','poids','ponderation'})
    descriptive=({'descriptive','statistics'}<=words or
                 {'statistiques','descriptives'}<=words or
                 bool(words & {'median','mediane'}) and
                 bool(words & {'mean','moyenne','deviation','ecart'}))
    # Do not constrain a multi-operation prompt to one statistical operation.
    competing=bool(words & {'pearson','correlation','regression','histogram','histogramme','quantile','rms','moving','mobile','variance','covariance','compare','versus','comparaison','comparer'})
    if not competing and descriptive and not weighted:
        choices=['stats']
    elif not competing and weighted and not descriptive and bool(words & {'mean','average','moyenne'}):
        choices=['weighted_mean']
    if not choices:raise ValueError('Aucune compétence présélectionnée : choisis manuellement.')
    return route_payload(choices)

def parse_route_choice(raw, choices_json):
    choices=json.loads(choices_json)
    if not isinstance(choices,list) or not 1<=len(choices)<=6 or any(not isinstance(k,str) or k not in SKILLS for k in choices) or len(set(choices))!=len(choices):raise ValueError('Présélection invalide')
    if not isinstance(raw,str) or not re.fullmatch(r'[0-6]',raw.strip()):raise ValueError('Réponse Qwen invalide : choix manuel requis')
    i=int(raw.strip())
    if not 1<=i<=len(choices):raise ValueError('Aucune compétence reconnue par Qwen : choisis manuellement.')
    return parse_skill_plan(choices[i-1])

def transform(action,value):
    if not isinstance(action,str) or action not in SKILLS or not isinstance(value,str) or len(value)>LIMIT:raise ValueError('Action ou entrée invalide')
    try:result=SKILLS[action]['fn'](value)
    except (ArithmeticError,KeyError,TypeError,RecursionError,UnicodeError,csv.Error) as e:raise ValueError('Entrée invalide ou calcul hors limites') from e
    if not isinstance(result,str) or len(result)>LIMIT:raise ValueError('Résultat trop volumineux')
    return result

def main():
    try:
        data=json.loads(sys.stdin.buffer.read(200000));print(json.dumps({'output':transform(data['action'],data['input'])},ensure_ascii=False))
    except (ValueError,TypeError,KeyError,RecursionError,UnicodeError) as e:print(str(e),file=sys.stderr);sys.exit(1)
if __name__=='__main__':main()
