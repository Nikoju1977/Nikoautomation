"""RC11: bounded offline text, data and calculation skills. No I/O or dynamic code."""
import math
import re
import statistics
import unicodedata
from collections import Counter

def register(skill,obj,number,numbers,dump,rounded,read_json,rows):
    def string(x):
        if not isinstance(x,str):raise ValueError('Texte requis')
        return x
    def array(x):
        if not isinstance(x,list) or len(x)>1000:raise ValueError('Tableau de 0 à 1000 éléments requis')
        return x
    def mapping(x):
        if not isinstance(x,dict) or len(x)>1000:raise ValueError('Objet JSON borné requis')
        return x
    def keys(x):
        a=array(x)
        if len(a)>100 or any(not isinstance(s,str) for s in a) or len(set(a))!=len(a):raise ValueError('Clés texte uniques requises')
        return a
    def integer(x,lo,hi):
        if type(x) is not int or not lo<=x<=hi:raise ValueError('Entier hors limites')
        return x
    def bounded(x):
        n=number(x)
        if abs(n)>1e9:raise ValueError('Nombre hors limites')
        return n
    def series(v):return [bounded(x) for x in numbers(v)]
    def pair(v,k1,k2):
        x=obj(v,[k1,k2]); a=series(dump(x[k1])); b=series(dump(x[k2]))
        if len(a)!=len(b):raise ValueError('Longueurs incompatibles')
        return a,b
    def table(v):
        a=rows(string(v)); h=a[0]
        if any(not x for x in h) or len(set(h))!=len(h):raise ValueError('En-têtes uniques et non vides requis')
        return a
    def quantile(a,p):
        i=p*(len(a)-1); j=int(i)
        return a[j]+(a[min(j+1,len(a)-1)]-a[j])*(i-j)

    @skill("text_casefold","Casse Unicode normalisée","Texte","Straße","Normalise la casse pour comparaison Unicode.")
    def text_casefold(v):
        return dump({'text':v.casefold()})

    @skill("text_title","Capitalisation des mots","Texte","studio niko","Met en capitale le début des mots selon Unicode.")
    def text_title(v):
        return dump({'text':v.title()})

    @skill("text_capitalize","Capitalisation de phrase","Texte","bonjour NIKO","Capitalise le premier caractère et minuscule le reste.")
    def text_capitalize(v):
        return dump({'text':v.capitalize()})

    @skill("text_trim_lines","Nettoyer les bords de lignes","Texte","  a \n b  ","Retire les espaces aux extrémités de chaque ligne.")
    def text_trim_lines(v):
        return dump({'text':'\n'.join(x.strip() for x in v.splitlines())})

    @skill("text_nonempty_lines","Lignes non vides","Texte","a\n \nb","Extrait les lignes non blanches.")
    def text_nonempty_lines(v):
        return dump({'lines':[x for x in v.splitlines() if x.strip()]})

    @skill("text_line_lengths","Longueurs de lignes","Texte","abc\nx","Compte les caractères Unicode de chaque ligne.")
    def text_line_lengths(v):
        return dump({'lengths':[len(x) for x in v.splitlines()]})

    @skill("text_longest_line","Ligne la plus longue","Texte","a\nabc\nab","Identifie la première ligne de longueur maximale.")
    def text_longest_line(v):
        x=max(v.splitlines(),key=len,default='')
        return dump({'line':x,'length':len(x)})

    @skill("text_char_frequency","Fréquence de caractères","Texte","aab","Compte les 30 caractères les plus fréquents, espaces compris.")
    def text_char_frequency(v):
        return dump({'counts':dict(Counter(v).most_common(30))})

    @skill("text_unique_words","Mots distincts","Texte","Acid techno acid","Extrait les mots Unicode distincts en casse normalisée.")
    def text_unique_words(v):
        return dump({'words':list(dict.fromkeys(re.findall(r'\w+',v.casefold())))})

    @skill("text_word_lengths","Longueurs de mots","Texte","abc x","Compte les caractères de chaque mot Unicode.")
    def text_word_lengths(v):
        return dump({'lengths':[len(x) for x in re.findall(r'\w+',v)]})

    @skill("text_ascii","Translittération ASCII simple","Texte","Été","Décompose les accents et élimine les caractères non ASCII, sans traduction.")
    def text_ascii(v):
        return dump({'text':unicodedata.normalize('NFKD',v).encode('ascii','ignore').decode()})

    @skill("text_nfc","Normalisation NFC","Texte","é","Normalise le texte en Unicode NFC.")
    def text_nfc(v):
        return dump({'text':unicodedata.normalize('NFC',v)})

    @skill("text_nfd","Normalisation NFD","Texte","é","Décompose le texte en Unicode NFD.")
    def text_nfd(v):
        return dump({'text':unicodedata.normalize('NFD',v)})

    @skill("text_prefix_lines","Préfixer les lignes","Texte","{\"text\":\"a\\nb\",\"prefix\":\"> \"}","Ajoute un préfixe littéral à chaque ligne.")
    def text_prefix_lines(v):
        x=obj(v,['text','prefix']); a,b=string(x['text']),string(x['prefix'])
        ls=a.splitlines()
        if len(ls)*len(b)+len(a)>16000:raise ValueError('Résultat trop long')
        return dump({'text':'\n'.join(b+s for s in ls)})

    @skill("text_find_literal","Recherche littérale","Texte","{\"text\":\"banana\",\"needle\":\"ana\"}","Recherche sensible à la casse, chevauchements inclus, positions bornées à 100.")
    def text_find_literal(v):
        x=obj(v,['text','needle']); a,b=string(x['text']),string(x['needle'])
        if not b:raise ValueError('Motif vide')
        positions=[]; count=0; start=0
        while True:
            i=a.find(b,start)
            if i<0:break
            count+=1
            if len(positions)<100:positions.append(i)
            start=i+1
        return dump({'positions':positions,'count':count,'truncated':count>100})

    @skill("json_reverse_array","Inverser tableau JSON","Données","[1,2,3]","Inverse l’ordre d’un tableau JSON.")
    def json_reverse_array(v):
        return dump(array(read_json(v))[::-1])

    @skill("json_slice_array","Tranche de tableau JSON","Données","{\"data\":[1,2,3,4],\"start\":1,\"end\":3}","Extrait une tranche à indices non négatifs.")
    def json_slice_array(v):
        x=obj(v,['data','start','end']); a=array(x['data']); i=integer(x['start'],0,len(a)); j=integer(x['end'],i,len(a))
        return dump(a[i:j])

    @skill("json_concat_arrays","Concaténer tableaux JSON","Données","{\"left\":[1,2],\"right\":[3]}","Concatène deux tableaux sans modifier les valeurs.")
    def json_concat_arrays(v):
        x=obj(v,['left','right']); a=array(x['left'])+array(x['right'])
        return dump(array(a))

    @skill("json_invert_strings","Inverser dictionnaire de chaînes","Données","{\"a\":\"x\",\"b\":\"y\"}","Inverse un objet si ses valeurs texte sont uniques.")
    def json_invert_strings(v):
        a=mapping(read_json(v)); out={}
        for k,x in a.items():
            if not isinstance(x,str) or x in out:raise ValueError('Valeurs texte uniques requises')
            out[x]=k
        return dump(out)

    @skill("json_has_keys","Présence de clés JSON","Données","{\"data\":{\"a\":1},\"keys\":[\"a\",\"b\"]}","Teste la présence des clés demandées.")
    def json_has_keys(v):
        x=obj(v,['data','keys']); a=mapping(x['data']); k=keys(x['keys'])
        return dump({s:s in a for s in k})

    @skill("json_omit_keys","Omettre des clés JSON","Données","{\"data\":{\"a\":1,\"b\":2},\"keys\":[\"a\"]}","Retire les clés explicitement sélectionnées.")
    def json_omit_keys(v):
        x=obj(v,['data','keys']); a=mapping(x['data']); k=set(keys(x['keys']))
        if not k<=set(a):raise ValueError('Clé inconnue')
        return dump({s:t for s,t in a.items() if s not in k})

    @skill("json_object_entries","Objet JSON vers paires","Données","{\"a\":1,\"b\":2}","Transforme un objet JSON en liste de paires.")
    def json_object_entries(v):
        return dump([[k,x] for k,x in mapping(read_json(v)).items()])

    @skill("json_from_entries","Paires vers objet JSON","Données","[[\"a\",1],[\"b\",2]]","Reconstruit un objet à clés texte uniques.")
    def json_from_entries(v):
        out={}
        for p in array(read_json(v)):
            if not isinstance(p,list) or len(p)!=2 or not isinstance(p[0],str) or p[0] in out:raise ValueError('Paires à clés uniques requises')
            out[p[0]]=p[1]
        return dump(out)

    @skill("json_array_chunk","Découper tableau en blocs","Données","{\"data\":[1,2,3,4,5],\"size\":2}","Découpe en blocs de taille positive.")
    def json_array_chunk(v):
        x=obj(v,['data','size']); a=array(x['data']); n=integer(x['size'],1,1000)
        return dump([a[i:i+n] for i in range(0,len(a),n)])

    @skill("json_flatten_one","Aplatir un niveau JSON","Données","[[1,2],[3]]","Aplatit un seul niveau de tableaux.")
    def json_flatten_one(v):
        out=[]
        for x in array(read_json(v)):
            out.extend(array(x))
            if len(out)>1000:raise ValueError('Tableau trop long')
        return dump(out)

    @skill("json_array_index","Valeur par indice JSON","Données","{\"data\":[\"a\",\"b\"],\"index\":1}","Lit un élément par indice non négatif.")
    def json_array_index(v):
        x=obj(v,['data','index']); a=array(x['data']); i=integer(x['index'],0,len(a)-1)
        return dump({'value':a[i]})

    @skill("csv_head","Premières lignes CSV","Données","{\"csv\":\"a,b\\n1,2\\n3,4\",\"count\":1}","Lit les premières lignes hors en-tête.")
    def csv_head(v):
        x=obj(v,['csv','count']); a=table(x['csv']); n=integer(x['count'],0,1000)
        return dump({'header':a[0],'rows':a[1:1+n]})

    @skill("csv_tail","Dernières lignes CSV","Données","{\"csv\":\"a,b\\n1,2\\n3,4\",\"count\":1}","Lit les dernières lignes hors en-tête.")
    def csv_tail(v):
        x=obj(v,['csv','count']); a=table(x['csv']); n=integer(x['count'],0,1000)
        return dump({'header':a[0],'rows':a[1:][-n:] if n else []})

    @skill("csv_select_columns","Sélection de colonnes CSV","Données","{\"csv\":\"a,b,c\\n1,2,3\",\"columns\":[\"c\",\"a\"]}","Extrait des colonnes dans l’ordre demandé, résultat JSON.")
    def csv_select_columns(v):
        x=obj(v,['csv','columns']); a=table(x['csv']); k=keys(x['columns'])
        if not k or not set(k)<=set(a[0]):raise ValueError('Colonnes inconnues')
        i=[a[0].index(s) for s in k]
        return dump({'header':k,'rows':[[row[j] for j in i] for row in a[1:]]})

    @skill("csv_filter_equal","Filtrer lignes CSV","Données","{\"csv\":\"a,b\\nx,1\\ny,2\",\"column\":\"a\",\"value\":\"y\"}","Filtre par égalité littérale d’une cellule, résultat JSON.")
    def csv_filter_equal(v):
        x=obj(v,['csv','column','value']); a=table(x['csv']); k=string(x['column']); z=string(x['value'])
        if k not in a[0]:raise ValueError('Colonne inconnue')
        i=a[0].index(k)
        return dump({'header':a[0],'rows':[row for row in a[1:] if row[i]==z]})

    @skill("geometric_mean","Moyenne géométrique","Calcul","[1,4]","Moyenne géométrique de valeurs strictement positives.")
    def geometric_mean(v):
        a=series(v)
        if min(a)<=0:raise ValueError('Valeurs positives requises')
        return dump({'mean':rounded(math.exp(math.fsum(math.log(x) for x in a)/len(a)))})

    @skill("harmonic_mean","Moyenne harmonique","Calcul","[2,6]","Moyenne harmonique de valeurs strictement positives.")
    def harmonic_mean(v):
        a=series(v)
        if min(a)<=0:raise ValueError('Valeurs positives requises')
        return dump({'mean':rounded(statistics.harmonic_mean(a))})

    @skill("sample_variance","Variance échantillonnale","Calcul","[1,2,3]","Variance avec dénominateur n−1.")
    def sample_variance(v):
        a=series(v)
        if len(a)<2:raise ValueError('Deux valeurs requises')
        return dump({'variance':rounded(statistics.variance(a))})

    @skill("interquartile_range","Écart interquartile","Calcul","[0,10,20,30]","Écart Q3−Q1, interpolation linéaire (n−1).")
    def interquartile_range(v):
        a=sorted(series(v))
        if len(a)<2:raise ValueError('Deux valeurs requises')
        return dump({'iqr':rounded(quantile(a,.75)-quantile(a,.25))})

    @skill("median_absolute_deviation","Écart absolu médian","Calcul","[1,2,3,100]","Médiane des écarts absolus à la médiane, non ajustée.")
    def median_absolute_deviation(v):
        a=series(v); m=statistics.median(a)
        return dump({'mad':rounded(statistics.median(abs(x-m) for x in a))})

    @skill("coefficient_variation","Coefficient de variation","Calcul","[2,2,6,6]","Écart-type population divisé par moyenne strictement positive.")
    def coefficient_variation(v):
        a=series(v); m=statistics.mean(a)
        if m<=0:raise ValueError('Moyenne positive requise')
        return dump({'percent':rounded(100*statistics.pstdev(a)/m)})

    @skill("mean_absolute_error","Erreur absolue moyenne","Calcul","{\"actual\":[1,4],\"predicted\":[2,2]}","Moyenne des écarts absolus de deux séries appariées.")
    def mean_absolute_error(v):
        a,b=pair(v,'actual','predicted')
        return dump({'mae':rounded(math.fsum(abs(x-y) for x,y in zip(a,b))/len(a))})

    @skill("root_mean_square_error","Erreur quadratique moyenne racine","Calcul","{\"actual\":[1,2],\"predicted\":[4,5]}","Racine de la moyenne des carrés des erreurs.")
    def root_mean_square_error(v):
        a,b=pair(v,'actual','predicted')
        return dump({'rmse':rounded(math.sqrt(math.fsum((x-y)**2 for x,y in zip(a,b))/len(a)))})

    @skill("vector_dot","Produit scalaire","Calcul","{\"x\":[1,2],\"y\":[3,4]}","Produit scalaire de deux vecteurs de même longueur.")
    def vector_dot(v):
        a,b=pair(v,'x','y')
        return dump({'dot':rounded(math.fsum(x*y for x,y in zip(a,b)))})

    @skill("vector_distance","Distance euclidienne","Calcul","{\"x\":[0,0],\"y\":[3,4]}","Distance euclidienne entre deux vecteurs.")
    def vector_distance(v):
        a,b=pair(v,'x','y')
        return dump({'distance':rounded(math.dist(a,b))})

    @skill("minmax_scale","Normalisation min-max","Calcul","[2,4,6]","Normalise une série sur [0,1], refuse les séries constantes.")
    def minmax_scale(v):
        a=series(v); lo,hi=min(a),max(a)
        if lo==hi:raise ValueError('Série constante')
        return dump([rounded((x-lo)/(hi-lo)) for x in a])

    @skill("zscore_population","Scores z population","Calcul","[1,1,3,3]","Normalise par moyenne et écart-type population non nul.")
    def zscore_population(v):
        a=series(v); m=statistics.mean(a); sd=statistics.pstdev(a)
        if sd==0:raise ValueError('Série constante')
        return dump([rounded((x-m)/sd) for x in a])

    @skill("cumulative_sum","Sommes cumulées","Calcul","[1,2,3]","Somme cumulée dans l’ordre d’entrée.")
    def cumulative_sum(v):
        a=series(v)
        return dump([rounded(math.fsum(a[:i])) for i in range(1,len(a)+1)])

    @skill("series_difference","Différences successives","Calcul","[2,5,4]","Calcule les différences successives.")
    def series_difference(v):
        a=series(v)
        if len(a)<2:raise ValueError('Deux valeurs requises')
        return dump([rounded(y-x) for x,y in zip(a,a[1:])])

    @skill("percent_of","Pourcentage d’une valeur","Calcul","{\"value\":80,\"percent\":25}","Applique un pourcentage signé à une valeur.")
    def percent_of(v):
        a=obj(v,['value','percent'])
        return dump({'result':rounded(bounded(a['value'])*bounded(a['percent'])/100)})

    @skill("percentage_points","Écart en points de pourcentage","Calcul","{\"before\":20,\"after\":35}","Différence entre deux taux exprimés en pourcentage.")
    def percentage_points(v):
        a=obj(v,['before','after'])
        return dump({'points':rounded(bounded(a['after'])-bounded(a['before']))})

    @skill("gcd_integer","Plus grand diviseur commun","Calcul","{\"a\":48,\"b\":18}","PGCD de deux entiers non négatifs.")
    def gcd_integer(v):
        a=obj(v,['a','b']); x,y=[integer(a[k],0,1000000000) for k in ('a','b')]
        if x==y==0:raise ValueError('Deux zéros interdits')
        return dump({'gcd':math.gcd(x,y)})

    @skill("lcm_integer","Plus petit multiple commun","Calcul","{\"a\":12,\"b\":18}","PPCM de deux entiers non négatifs.")
    def lcm_integer(v):
        a=obj(v,['a','b']); x,y=[integer(a[k],0,1000000000) for k in ('a','b')]
        return dump({'lcm':math.lcm(x,y)})

    @skill("quadratic_roots_real","Racines réelles du trinôme","Calcul","{\"a\":1,\"b\":-5,\"c\":6}","Racines réelles d’un polynôme du second degré, sans racines complexes.")
    def quadratic_roots_real(v):
        a=obj(v,['a','b','c']); x,y,z=[bounded(a[k]) for k in ('a','b','c')]
        if x==0:raise ValueError('Coefficient quadratique nul')
        d=y*y-4*x*z
        if d<0:return dump({'roots':[]})
        if d==0:return dump({'roots':[rounded(-y/(2*x))]})
        q=-.5*(y+math.copysign(math.sqrt(d),y))
        return dump({'roots':sorted([rounded(q/x),rounded(z/q)])})

    @skill("compound_growth","Croissance composée","Calcul","{\"initial\":100,\"rate_percent\":10,\"periods\":2}","Projection mathématique à taux constant, non prédictive.")
    def compound_growth(v):
        x=obj(v,['initial','rate_percent','periods']); a=bounded(x['initial']); r=bounded(x['rate_percent']); n=integer(x['periods'],0,1000)
        if a<0 or not -100<=r<=100:raise ValueError('Paramètres hors limites')
        return dump({'final':rounded(a*(1+r/100)**n)})
