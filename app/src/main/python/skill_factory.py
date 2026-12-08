"""Skill Factory RC9. Pure, bounded calculations and data transforms.
Registered before ACTIONS is constructed; no filesystem, network or code execution.
"""
import csv
import io
import math
import statistics
from datetime import date,timedelta

def register(skill,obj,number,numbers,dump,rounded,read_json,rows,csv_safe):
    R=rounded
    def bounded(x,positive=False):
        x=number(x)
        if abs(x)>1e9 or (positive and x<1e-9):raise ValueError('Valeur hors limites')
        return x
    def series(v,positive=False):
        return [bounded(x,positive) for x in numbers(v)]
    @skill("bpm_from_beats","Tempo mesuré","Musique","{\"beats\":16,\"seconds\":8}","Tempo à partir d’un nombre de temps et d’une durée.")
    def bpm_from_beats(v):
        x=obj(v,["beats","seconds"])
        a,b=[bounded(x[k],p) for k,p in zip(["beats","seconds"],[True,True])]
        return dump({'bpm': R(a*60/b)})
    @skill("loop_bars","Mesures d’une boucle","Musique","{\"bpm\":120,\"seconds\":8,\"beats_per_bar\":4}","Nombre de mesures à tempo constant.")
    def loop_bars(v):
        x=obj(v,["bpm","seconds","beats_per_bar"])
        a,b,c=[bounded(x[k],p) for k,p in zip(["bpm","seconds","beats_per_bar"],[True,False,True])]
        return dump({'bars': R(a*b/(60*c))})
    @skill("tempo_ratio","Ratio de tempo","Musique","{\"source\":120,\"target\":150}","Facteur de vitesse et de durée pour un changement de tempo.")
    def tempo_ratio(v):
        x=obj(v,["source","target"])
        a,b=[bounded(x[k],p) for k,p in zip(["source","target"],[True,True])]
        return dump({'speed': R(b/a),'duration_ratio': R(a/b)})
    @skill("pitch_shift","Transposition fréquence","Musique","{\"hz\":440,\"semitones\":12}","Fréquence transposée en demi-tons, de -120 à 120.")
    def pitch_shift(v):
        x=obj(v,["hz","semitones"])
        a,b=[bounded(x[k],p) for k,p in zip(["hz","semitones"],[True,False])]
        if abs(b)>120:raise ValueError('Transposition hors limites')
        return dump({'hz': R(a*2**(b/12))})
    @skill("audio_pcm_size","Taille audio PCM","Musique","{\"seconds\":10,\"rate\":48000,\"bits\":16,\"channels\":2}","Volume PCM brut sans compression ni en-tête.")
    def audio_pcm_size(v):
        x=obj(v,["seconds","rate","bits","channels"])
        a,b,c,d=[bounded(x[k],p) for k,p in zip(["seconds","rate","bits","channels"],[False,True,True,True])]
        if a<0 or a>86400 or b>384000 or not b.is_integer() or c not in (8,16,24,32) or d not in (1,2,4,6,8):raise ValueError('Format PCM invalide')
        return dump({'bytes': round(a*b)*int(c)*int(d)//8})
    @skill("nyquist","Fréquence de Nyquist","Musique","{\"rate\":48000}","Fréquence maximale théorique pour un échantillonnage uniforme.")
    def nyquist(v):
        x=obj(v,["rate"])
        a,=[bounded(x[k],p) for k,p in zip(["rate"],[True])]
        return dump({'hz': R(a/2)})
    @skill("cents_offset","Écart de hauteur","Musique","{\"reference\":440,\"measured\":880}","Écart logarithmique en cents entre deux fréquences.")
    def cents_offset(v):
        x=obj(v,["reference","measured"])
        a,b=[bounded(x[k],p) for k,p in zip(["reference","measured"],[True,True])]
        return dump({'cents': R(1200*math.log2(b/a))})
    @skill("db_from_ratio","Rapport amplitude vers dB","Musique","{\"ratio\":2}","Calcule 20 log10 du rapport d’amplitude.")
    def db_from_ratio(v):
        x=obj(v,["ratio"])
        a,=[bounded(x[k],p) for k,p in zip(["ratio"],[True])]
        return dump({'db': R(20*math.log10(a))})
    @skill("video_bitrate","Débit vidéo estimé","Cinéma","{\"megabytes\":750,\"seconds\":60}","Débit moyen en Mbit/s, mégaoctets décimaux.")
    def video_bitrate(v):
        x=obj(v,["megabytes","seconds"])
        a,b=[bounded(x[k],p) for k,p in zip(["megabytes","seconds"],[True,True])]
        return dump({'mbps': R(a*8/b)})
    @skill("video_duration","Durée par nombre d’images","Cinéma","{\"frames\":250,\"fps\":25}","Durée vidéo pour une cadence constante.")
    def video_duration(v):
        x=obj(v,["frames","fps"])
        a,b=[bounded(x[k],p) for k,p in zip(["frames","fps"],[False,True])]
        if a<0 or not a.is_integer():raise ValueError('Nombre d’images entier positif requis')
        return dump({'seconds': R(a/b)})
    @skill("timelapse","Planification timelapse","Cinéma","{\"frames\":300,\"interval_seconds\":2,\"fps\":25}","Durée de capture entre première et dernière image et durée de lecture.")
    def timelapse(v):
        x=obj(v,["frames","interval_seconds","fps"])
        a,b,c=[bounded(x[k],p) for k,p in zip(["frames","interval_seconds","fps"],[True,True,True])]
        if a<1 or not a.is_integer():raise ValueError('Nombre entier d’images requis')
        return dump({'capture_seconds': R((a-1)*b),'playback_seconds': R(a/c)})
    @skill("slow_motion","Ralentissement vidéo","Cinéma","{\"capture_fps\":100,\"playback_fps\":25}","Facteur de ralenti et vitesse relative.")
    def slow_motion(v):
        x=obj(v,["capture_fps","playback_fps"])
        a,b=[bounded(x[k],p) for k,p in zip(["capture_fps","playback_fps"],[True,True])]
        return dump({'duration_factor': R(a/b),'speed_percent': R(100*b/a)})
    @skill("pixel_pitch","Pas de pixel","Photographie","{\"sensor_mm\":36,\"pixels\":6000}","Pas horizontal en micromètres.")
    def pixel_pitch(v):
        x=obj(v,["sensor_mm","pixels"])
        a,b=[bounded(x[k],p) for k,p in zip(["sensor_mm","pixels"],[True,True])]
        if not b.is_integer():raise ValueError('Pixels entiers requis')
        return dump({'micrometers': R(a*1000/b)})
    @skill("print_ppi","Résolution impression","Photographie","{\"pixels\":3000,\"width_cm\":25.4}","Densité de pixels imprimés par pouce.")
    def print_ppi(v):
        x=obj(v,["pixels","width_cm"])
        a,b=[bounded(x[k],p) for k,p in zip(["pixels","width_cm"],[True,True])]
        if not a.is_integer():raise ValueError('Pixels entiers requis')
        return dump({'ppi': R(a*2.54/b)})
    @skill("fov","Champ angulaire","Photographie","{\"sensor_mm\":36,\"focal_mm\":18}","Champ horizontal rectilinéaire en degrés.")
    def fov(v):
        x=obj(v,["sensor_mm","focal_mm"])
        a,b=[bounded(x[k],p) for k,p in zip(["sensor_mm","focal_mm"],[True,True])]
        return dump({'degrees': R(math.degrees(2*math.atan(a/(2*b))))})
    @skill("exposure_iso","Temps équivalent ISO","Photographie","{\"seconds\":0.01,\"old_iso\":100,\"new_iso\":400}","Temps de pose équivalent si ouverture et éclairage restent constants.")
    def exposure_iso(v):
        x=obj(v,["seconds","old_iso","new_iso"])
        a,b,c=[bounded(x[k],p) for k,p in zip(["seconds","old_iso","new_iso"],[True,True,True])]
        return dump({'seconds': R(a*b/c)})
    @skill("power_dc","Puissance électrique DC","Ingénierie","{\"voltage\":12,\"current\":2}","Puissance en watts à tension et courant continus.")
    def power_dc(v):
        x=obj(v,["voltage","current"])
        a,b=[bounded(x[k],p) for k,p in zip(["voltage","current"],[False,False])]
        return dump({'watts': R(a*b)})
    @skill("pressure","Pression moyenne","Ingénierie","{\"force_n\":100,\"area_m2\":0.5}","Pression en pascals (force normale / surface).")
    def pressure(v):
        x=obj(v,["force_n","area_m2"])
        a,b=[bounded(x[k],p) for k,p in zip(["force_n","area_m2"],[False,True])]
        if a<0:raise ValueError('Force positive requise')
        return dump({'pa': R(a/b)})
    @skill("density","Masse volumique","Ingénierie","{\"mass_kg\":2,\"volume_m3\":0.001}","Masse volumique en kg/m³.")
    def density(v):
        x=obj(v,["mass_kg","volume_m3"])
        a,b=[bounded(x[k],p) for k,p in zip(["mass_kg","volume_m3"],[False,True])]
        if a<0:raise ValueError('Masse positive requise')
        return dump({'kg_m3': R(a/b)})
    @skill("circle_area","Surface circulaire","Ingénierie","{\"radius\":2}","Surface dans l’unité de longueur au carré.")
    def circle_area(v):
        x=obj(v,["radius"])
        a,=[bounded(x[k],p) for k,p in zip(["radius"],[False])]
        if a<0:raise ValueError('Rayon positif requis')
        return dump({'area': R(math.pi*a*a)})
    @skill("cylinder_volume","Volume cylindrique","Ingénierie","{\"radius\":1,\"height\":2}","Volume d’un cylindre droit, unités cohérentes.")
    def cylinder_volume(v):
        x=obj(v,["radius","height"])
        a,b=[bounded(x[k],p) for k,p in zip(["radius","height"],[False,False])]
        if min(a,b)<0:raise ValueError('Dimensions positives requises')
        return dump({'volume': R(math.pi*a*a*b)})
    @skill("linear_interp","Interpolation linéaire","Ingénierie","{\"x0\":0,\"x1\":10,\"y0\":20,\"y1\":40,\"x\":5}","Interpolation entre deux points, sans extrapolation.")
    def linear_interp(v):
        x=obj(v,["x0","x1","y0","y1","x"])
        a,b,c,d,e=[bounded(x[k],p) for k,p in zip(["x0","x1","y0","y1","x"],[False,False,False,False,False])]
        if not a<b or not a<=e<=b:raise ValueError('Intervalle invalide')
        return dump({'y': R(c+(d-c)*(e-a)/(b-a))})
    @skill("torque","Couple mécanique","Ingénierie","{\"force_n\":50,\"lever_m\":0.2}","Moment d’une force perpendiculaire au bras de levier.")
    def torque(v):
        x=obj(v,["force_n","lever_m"])
        a,b=[bounded(x[k],p) for k,p in zip(["force_n","lever_m"],[False,False])]
        if min(a,b)<0:raise ValueError('Valeurs positives requises')
        return dump({'nm': R(a*b)})
    @skill("resistance_parallel","Résistances en parallèle","Ingénierie","[6,3]","Résistance équivalente, valeurs strictement positives.")
    def resistance_parallel(v):
        return dump({'ohms':R(1/math.fsum(1/x for x in series(v,True)))})
    @skill("capacitance_series","Condensateurs en série","Ingénierie","[6,3]","Capacité équivalente en série, unités cohérentes.")
    def capacitance_series(v):
        return dump({'capacitance':R(1/math.fsum(1/x for x in series(v,True)))})
    @skill("capacitance_parallel","Condensateurs en parallèle","Ingénierie","[6,3]","Capacité équivalente en parallèle, unités cohérentes.")
    def capacitance_parallel(v):
        return dump({'capacitance':R(math.fsum(series(v,True)))})
    @skill("json_merge","Fusion JSON superficielle","Données","{\"left\":{\"a\":1},\"right\":{\"b\":2}}","Fusionne deux objets sans écraser une clé contradictoire.")
    def json_merge(v):
        a=obj(v,['left','right']);l=a['left'];r=a['right']
        if not isinstance(l,dict) or not isinstance(r,dict):raise ValueError('Deux objets requis')
        if set(l)&set(r):raise ValueError('Clé dupliquée : fusion refusée')
        return dump({**l,**r})
    @skill("json_pick","Sélection de clés JSON","Données","{\"data\":{\"a\":1,\"b\":2},\"keys\":[\"b\"]}","Extrait les clés explicitement demandées.")
    def json_pick(v):
        a=obj(v,['data','keys']);d=a['data'];k=a['keys']
        if not isinstance(d,dict) or not isinstance(k,list) or not 1<=len(k)<=100 or any(not isinstance(x,str) or x not in d for x in k) or len(set(k))!=len(k):raise ValueError('Clés invalides')
        return dump({x:d[x] for x in k})
    @skill("csv_column","Extraire colonne CSV","Données","{\"csv\":\"a,b\\nx,2\\ny,3\",\"column\":\"b\"}","Extrait une colonne CSV en tableau JSON.")
    def csv_column(v):
        a=obj(v,['csv','column']);data=rows(a['csv']);header=data[0]
        if len(set(header))!=len(header) or a['column'] not in header:raise ValueError('Colonne invalide')
        i=header.index(a['column']);return dump([row[i] for row in data[1:]])
    @skill("csv_transpose","Transposer CSV","Données","a,b\n1,2","Transpose les cellules et neutralise les formules CSV.")
    def csv_transpose(v):
        data=rows(v);out=io.StringIO();w=csv.writer(out)
        for col in zip(*data):w.writerow([csv_safe(x) for x in col])
        return out.getvalue()
    @skill("histogram","Histogramme numérique","Calcul","{\"values\":[0,1,2,3],\"bins\":2}","Compte les observations dans des intervalles de largeur égale.")
    def histogram(v):
        a=obj(v,['values','bins']);x=series(dump(a['values']));n=a['bins']
        if type(n) is not int or not 1<=n<=100 or min(x)==max(x):raise ValueError('Classes ou étendue invalides')
        lo,hi=min(x),max(x);counts=[0]*n
        for t in x:counts[min(n-1,int((t-lo)/(hi-lo)*n))]+=1
        return dump({'min':lo,'max':hi,'counts':counts})
    @skill("moving_average","Moyenne mobile","Calcul","{\"values\":[1,3,5,7],\"window\":2}","Moyenne glissante sur fenêtre complète.")
    def moving_average(v):
        a=obj(v,['values','window']);x=series(dump(a['values']));n=a['window']
        if type(n) is not int or not 1<=n<=len(x):raise ValueError('Fenêtre invalide')
        return dump([R(math.fsum(x[i:i+n])/n) for i in range(len(x)-n+1)])
    @skill("quantile","Quantile interpolé","Calcul","{\"values\":[0,10,20,30],\"q\":0.25}","Quantile par interpolation linéaire (indice q*(n-1)).")
    def quantile(v):
        a=obj(v,['values','q']);x=sorted(series(dump(a['values'])));q=bounded(a['q'])
        if not 0<=q<=1:raise ValueError('Quantile entre 0 et 1')
        i=q*(len(x)-1);j=int(i)
        return dump({'quantile':R(x[j]+(x[min(j+1,len(x)-1)]-x[j])*(i-j))})
    @skill("pearson","Corrélation de Pearson","Calcul","{\"x\":[1,2,3],\"y\":[2,4,6]}","Coefficient de corrélation, sans interprétation causale.")
    def pearson(v):
        a=obj(v,['x','y']);x=series(dump(a['x']));y=series(dump(a['y']))
        if len(x)!=len(y) or len(x)<2 or min(x)==max(x) or min(y)==max(y):raise ValueError('Séries incompatibles ou constantes')
        return dump({'r':R(statistics.correlation(x,y))})
    @skill("linear_fit","Régression linéaire simple","Calcul","{\"x\":[1,2,3],\"y\":[3,5,7]}","Ajustement des moindres carrés y = pente*x + intercept.")
    def linear_fit(v):
        a=obj(v,['x','y']);x=series(dump(a['x']));y=series(dump(a['y']))
        if len(x)!=len(y) or len(x)<2 or min(x)==max(x):raise ValueError('Séries incompatibles ou x constant')
        slope,intercept=statistics.linear_regression(x,y)
        return dump({'slope':R(slope),'intercept':R(intercept)})
    @skill("weighted_mean","Moyenne pondérée","Calcul","{\"values\":[10,20],\"weights\":[1,3]}","Moyenne avec poids non négatifs et somme positive.")
    def weighted_mean(v):
        a=obj(v,['values','weights']);x=series(dump(a['values']));w=series(dump(a['weights']))
        if len(x)!=len(w) or min(w)<0 or math.fsum(w)<=0:raise ValueError('Poids incompatibles')
        return dump({'mean':R(math.fsum(t*p for t,p in zip(x,w))/math.fsum(w))})
    @skill("date_add","Décalage de date","Calcul","{\"date\":\"2026-12-08\",\"days\":24}","Ajoute un nombre entier de jours à une date ISO.")
    def date_add(v):
        a=obj(v,['date','days']);n=a['days']
        if type(n) is not int or abs(n)>365000:raise ValueError('Nombre de jours hors limites')
        return dump({'date':(date.fromisoformat(a['date'])+timedelta(days=n)).isoformat()})
    @skill("date_weekday","Jour de la semaine","Calcul","2026-12-08","Jour ISO (lundi=1) et nom français.")
    def date_weekday(v):
        i=date.fromisoformat(v).isoweekday()
        return dump({'iso':i,'day':['lundi','mardi','mercredi','jeudi','vendredi','samedi','dimanche'][i-1]})
