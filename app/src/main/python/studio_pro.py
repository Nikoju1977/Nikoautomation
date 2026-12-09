"""Twelve bounded deterministic studio workbenches. No network, eval or file writes."""
import hashlib
import json
import math
import re
import statistics
from decimal import Decimal, ROUND_HALF_UP, localcontext
from collections import Counter

def fail(message):raise ValueError(message)
def fields(d,*names):
    if not isinstance(d,dict) or set(d)!=set(names):fail('Paramètres attendus : '+', '.join(names))
def number(v,lo=-1e12,hi=1e12):
    if type(v) not in (int,float) or not lo<=v<=hi:fail('Nombre hors limites')
    return float(v)
def integer(v,lo,hi):
    if type(v) is not int or not lo<=v<=hi:fail('Entier hors limites')
    return v
def string(v,limit=4000,empty=False):
    if not isinstance(v,str) or len(v)>limit or (not empty and not v.strip()) or any(ord(c)<32 and c not in '\n\r\t' for c in v):fail('Texte invalide')
    return v
def rounded(x):
    if not math.isfinite(x):fail('Résultat non fini')
    return round(x,10)
def sequence(v,limit=200):
    if not isinstance(v,list) or not 1<=len(v)<=limit:fail('Liste hors limites')
    return v
def decimal_number(v):
    if not isinstance(v,str) or not re.fullmatch(r'[+-]?\d{1,12}(?:\.\d{1,8})?',v):fail('Décimal sous forme de chaîne, 12 chiffres entiers et 8 décimales au maximum')
    return Decimal(v)
def decstr(v):return format(v,'f')
def money(v):
    d=decimal_number(v)
    if d<0 or d!=d.quantize(Decimal('.01')):fail('Montant positif ou nul, deux décimales maximum')
    return d

def calculator(d):
    fields(d,'a','b','operation')
    a,b=decimal_number(d['a']),decimal_number(d['b'])
    op=d['operation']
    with localcontext() as ctx:
        ctx.prec=40
        if op=='+':r=a+b
        elif op=='-':r=a-b
        elif op=='*':r=a*b
        elif op=='/':
            if not b:fail('Division par zéro')
            r=a/b
        elif op=='%':
            if not b:fail('Modulo par zéro')
            r=a%b
        else:fail('Opération non autorisée')
        return {'result':decstr(r),'precisionDigits':40,'operation':op}

def budget(d):
    fields(d,'income','fixed','variable','reserve','days')
    income,fixed,variable,reserve=[money(d[k]) for k in ('income','fixed','variable','reserve')]
    days=integer(d['days'],1,366)
    remaining=income-fixed-variable-reserve
    daily=(remaining/days).quantize(Decimal('.01'),rounding=ROUND_HALF_UP)
    return {'incomeEUR':decstr(income.quantize(Decimal('.01'))),'expensesEUR':decstr((fixed+variable).quantize(Decimal('.01'))),'reserveEUR':decstr(reserve.quantize(Decimal('.01'))),'remainingEUR':decstr(remaining.quantize(Decimal('.01'))),'dailyEUR':decstr(daily),'deficit':remaining<0,'days':days}

def tasks(d):
    fields(d,'capacityMinutes','tasks')
    capacity=integer(d['capacityMinutes'],1,1440)
    rows=sequence(d['tasks'],100);ready=[];blocked=[];done=[]
    seen=set()
    for i,t in enumerate(rows):
        fields(t,'title','minutes','priority','blocked','done')
        name=string(t['title'],160).strip()
        if name.casefold() in seen:fail('Titre de tâche dupliqué')
        seen.add(name.casefold())
        if type(t['blocked']) is not bool or type(t['done']) is not bool:fail('État booléen requis')
        record={'title':name,'minutes':integer(t['minutes'],1,1440),'priority':integer(t['priority'],1,5),'position':i}
        (done if t['done'] else blocked if t['blocked'] else ready).append(record)
    ready.sort(key=lambda t:(-t['priority'],t['position']))
    selected=[];deferred=[];used=0
    for t in ready:
        if used+t['minutes']<=capacity:selected.append(t);used+=t['minutes']
        else:deferred.append(t)
    return {'scheduled':selected,'deferred':deferred,'blocked':blocked,'doneCount':len(done),'usedMinutes':used,'remainingMinutes':capacity-used,'strategy':'priority-descending then input order; greedy, not an optimal scheduler'}

def portfolio(d):
    fields(d,'name','bio','projects','contact')
    name=string(d['name'],80).strip();bio=string(d['bio'],2000).strip()
    contact=string(d['contact'],200,True).strip()
    rows=sequence(d['projects'],20);projects=[]
    for p in rows:
        fields(p,'title','description','role','year')
        projects.append({'title':string(p['title'],100).strip(),'description':string(p['description'],1000).strip(),'role':string(p['role'],100).strip(),'year':integer(p['year'],1900,2100)})
    projects.sort(key=lambda p:-p['year'])
    # Plain text draft only. No raw HTML, mail transmission or external links.
    draft=name+'\n\n'+bio+'\n\n'+'\n\n'.join(f"{p['year']} — {p['title']}\nRôle : {p['role']}\n{p['description']}" for p in projects)
    if contact:draft+='\n\nContact : '+contact
    return {'projectCount':len(projects),'projects':projects,'draft':draft}

def text(d):
    fields(d,'source','wordsPerMinute')
    source=string(d['source'],12000,True);speed=integer(d['wordsPerMinute'],60,500)
    tokens=re.findall(r"\b[^\W_]+(?:['’\-][^\W_]+)*\b",source,re.UNICODE)
    freq=Counter(t.casefold() for t in tokens)
    return {'characters':len(source),'words':len(tokens),'distinctWords':len(freq),'lines':len(source.splitlines()),'readingMinutes':rounded(len(tokens)/speed),'topWords':[{'word':k,'count':v} for k,v in sorted(freq.items(),key=lambda x:(-x[1],x[0]))[:10]]}

UNITS={'length':{'m':1,'km':1000,'cm':.01,'mm':.001,'in':.0254,'ft':.3048},
       'mass':{'kg':1,'g':.001,'mg':.000001,'lb':.45359237,'oz':.028349523125},
       'area':{'m2':1,'cm2':.0001,'ha':10000,'ft2':.09290304},
       'volume':{'L':1,'mL':.001,'m3':1000,'cm3':.001},
       'time':{'s':1,'ms':.001,'min':60,'h':3600,'day':86400},
       'speed':{'m/s':1,'km/h':1/3.6,'mph':.44704}}
def units(d):
    fields(d,'value','from','to')
    v=number(d['value']);a,b=d['from'],d['to']
    if not isinstance(a,str) or not isinstance(b,str):fail('Unités invalides')
    for family,table in UNITS.items():
        if a in table and b in table:return {'value':rounded(v*table[a]/table[b]),'unit':b,'family':family}
    if a in ('C','F','K') and b in ('C','F','K'):
        c=v if a=='C' else (v-32)*5/9 if a=='F' else v-273.15
        if c< -273.150000001:fail('Température sous le zéro absolu')
        return {'value':rounded(c if b=='C' else c*9/5+32 if b=='F' else c+273.15),'unit':b,'family':'temperature'}
    fail('Unités incompatibles ou inconnues')

def contrast(d):
    fields(d,'foreground','background')
    def luminance(s):
        if not isinstance(s,str) or not re.fullmatch('#[0-9a-fA-F]{6}',s):fail('Couleur #RRGGBB requise')
        rgb=[int(s[i:i+2],16)/255 for i in (1,3,5)]
        r,g,b=[x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4 for x in rgb]
        return .2126*r+.7152*g+.0722*b
    a,b=luminance(d['foreground']),luminance(d['background'])
    ratio=(max(a,b)+.05)/(min(a,b)+.05)
    return {'ratio':rounded(ratio),'aaNormal':ratio>=4.5,'aaLarge':ratio>=3,'aaaNormal':ratio>=7,'aaaLarge':ratio>=4.5,'nonTextContrast3to1':ratio>=3,'scope':'contrast ratio only; not a complete accessibility audit'}

def rhythm(d):
    fields(d,'bpm','beatsPerBar','bars','sampleRate')
    bpm=number(d['bpm'],20,400);beats=integer(d['beatsPerBar'],1,16);bars=integer(d['bars'],1,1024)
    sr=integer(d['sampleRate'],8000,192000);quarter=60000/bpm
    return {'quarterMs':rounded(quarter),'eighthMs':rounded(quarter/2),'sixteenthMs':rounded(quarter/4),'dottedEighthMs':rounded(quarter*.75),'eighthTripletMs':rounded(quarter/3),'barMs':rounded(quarter*beats),'durationSeconds':rounded(quarter*beats*bars/1000),'quarterSamples':round(quarter*sr/1000),'sampleRate':sr,'meter':'quarter-note beat'}

def exposure(d):
    fields(d,'aperture','shutterSeconds','iso','targetIso','ndStops')
    a=number(d['aperture'],.5,128);t=number(d['shutterSeconds'],.000001,3600)
    iso=number(d['iso'],12,409600);target=number(d['targetIso'],12,409600);nd=number(d['ndStops'],0,20)
    ev=2*math.log2(a)-math.log2(t)-math.log2(iso/100)
    equivalent=t*iso/target*(2**nd)
    return {'ev100':rounded(ev),'equivalentShutterSeconds':rounded(equivalent),'targetIso':target,'ndStops':nd,'scope':'same aperture, equal ideal exposure; no reciprocity or sensor calibration'}

def video(d):
    fields(d,'videoMbps','audioKbps','minutes','fps','capacityGB','overheadPercent')
    v=number(d['videoMbps'],0,10000);a=number(d['audioKbps'],0,100000);mins=number(d['minutes'],0,1440);fps=number(d['fps'],1,240)
    cap=number(d['capacityGB'],0,100000);overhead=number(d['overheadPercent'],0,30)
    total=(v+a/1000)*(1+overhead/100)
    if total<=0:fail('Débit total nul')
    size=total*mins*60/8000
    return {'totalMbps':rounded(total),'storageGB':rounded(size),'storageGiB':rounded(size*1e9/2**30),'estimatedFrames':round(mins*60*fps),'recordingMinutes':rounded(cap*8000/total/60),'fitsCapacity':size<=cap,'scope':'constant average bitrate estimate; not a codec benchmark'}

def stats(d):
    fields(d,'values')
    a=sorted(number(v,-1e9,1e9) for v in sequence(d['values'],1000))
    n=len(a)
    return {'count':n,'mean':rounded(statistics.fmean(a)),'median':rounded(statistics.median(a)),'min':a[0],'max':a[-1],'range':rounded(a[-1]-a[0]),'populationStdDev':rounded(statistics.pstdev(a)),'sampleStdDev':rounded(statistics.stdev(a)) if n>1 else None,'sum':rounded(math.fsum(a))}

def geometry(d):
    fields(d,'shape','width','height','depth')
    shape=d['shape'];w=number(d['width'],.000001,1e4);h=number(d['height'],.000001,1e4);z=number(d['depth'],0,1e4)
    if shape=='rectangle':area=w*h;perimeter=2*(w+h);method='exact rectangle'
    elif shape=='ellipse':
        a,b=w/2,h/2;area=math.pi*a*b;q=((a-b)/(a+b))**2
        perimeter=math.pi*(a+b)*(1+3*q/(10+math.sqrt(4-3*q)));method='Ramanujan II perimeter approximation'
    else:fail('Forme invalide')
    return {'areaM2':rounded(area),'perimeterM':rounded(perimeter),'extrusionVolumeM3':rounded(area*z),'extrusionSurfaceM2':rounded(2*area+perimeter*z),'method':method,'scope':'ideal geometry; no manufacturing tolerance or structural validation'}

TOOLS={
'calculator':('Calcul décimal de précision',calculator,{'a':'0.1','b':'0.2','operation':'+'},'Décimaux saisis comme chaînes, opérations + - * / %.'),
'budget':('Budget prévisionnel',budget,{'income':'700.00','fixed':'50.00','variable':'100.00','reserve':'50.00','days':20},'Montants EUR non négatifs, chaînes décimales ; pas de conseil financier.'),
'tasks':('Planification de production',tasks,{'capacityMinutes':90,'tasks':[{'title':'Montage','minutes':60,'priority':5,'blocked':False,'done':False},{'title':'Export','minutes':30,'priority':3,'blocked':False,'done':False}]},'Priorité 1–5, capacité en minutes, tâches bloquées exclues.'),
'portfolio':('Dossier créatif',portfolio,{'name':'Studio Niko','bio':'Cinéma et arts numériques','projects':[{'title':'Projet 01','description':'Une création originale','role':'Réalisation','year':2026}],'contact':''},'Dossier texte éditable ; aucune publication.'),
'text':('Analyse éditoriale',text,{'source':'Studio Niko crée des films. Studio Niko.','wordsPerMinute':200},'Fréquences de mots Unicode et estimation de lecture.'),
'units':('Métrologie et unités',units,{'value':100,'from':'km/h','to':'m/s'},'Longueur, masse, aire, volume, temps, vitesse, température C/F/K.'),
'contrast':('Audit colorimétrique WCAG',contrast,{'foreground':'#ffffff','background':'#101820'},'Contraste sRGB WCAG ; pas un audit complet.'),
'rhythm':('Audio et synchronisation',rhythm,{'bpm':122,'beatsPerBar':4,'bars':64,'sampleRate':48000},'Délais droits, pointés, triolets et durée de séquence.'),
'exposure':('Photographie et exposition',exposure,{'aperture':4,'shutterSeconds':0.015625,'iso':100,'targetIso':200,'ndStops':3},'EV100 et compensation ISO/ND à ouverture fixe.'),
'video':('Cinéma et budget de stockage',video,{'videoMbps':100,'audioKbps':320,'minutes':60,'fps':25,'capacityGB':128,'overheadPercent':2},'Go décimaux et Gio binaires ; débit moyen estimé.'),
'statistics':('Science et statistiques',stats,{'values':[2,4,6,8]},'Écart-type population et échantillon, n≤1000.'),
'geometry':('Ingénierie et géométrie',geometry,{'shape':'rectangle','width':4,'height':3,'depth':0.2},'Rectangle/ellipse, extrusion idéale en mètres.')
}

def catalog():
    return [{'id':k,'label':v[0],'example':v[2],'description':v[3]} for k,v in TOOLS.items()]

def run(kind,parameters):
    if not isinstance(kind,str) or kind not in TOOLS:fail('Studio inconnu')
    if not isinstance(parameters,dict):fail('Objet paramètres requis')
    raw=json.dumps(parameters,sort_keys=True,ensure_ascii=True,allow_nan=False,separators=(',',':'))
    if len(raw)>60000:fail('Budget paramètres dépassé')
    result=TOOLS[kind][1](parameters)
    encoded=json.dumps(result,ensure_ascii=True,allow_nan=False,sort_keys=True)
    if len(encoded)>60000:fail('Rapport trop volumineux')
    return {'studio':kind,'engineVersion':1,'mode':'deterministic-offline','inputSha256':hashlib.sha256(raw.encode()).hexdigest(),'result':result,'limitations':TOOLS[kind][3]}
