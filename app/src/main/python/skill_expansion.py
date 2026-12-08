"""RC10: fifty bounded, offline calculations, registered in the existing allowlist."""
import math

def register(skill,obj,number,dump,rounded):
    def bounded(value,kind):
        n=number(value)
        if abs(n)>1e9 or (kind in ('p','i') and n<=0) or (kind in ('n','j') and n<0):
            raise ValueError('Valeur hors limites')
        if kind in ('i','j') and not n.is_integer():
            raise ValueError('Entier requis')
        return n

    @skill("beat_period","Période d’un temps","Musique","{\"bpm\":120}","Durée d’un temps en millisecondes.")
    def beat_period(v):
        x=obj(v,["bpm"])
        a,=[bounded(x[k],kind) for k,kind in zip(["bpm"],"p")]
        return dump({"ms":rounded(60000/a)})

    @skill("beats_elapsed","Temps musicaux écoulés","Musique","{\"bpm\":120,\"seconds\":30}","Nombre de temps à tempo constant.")
    def beats_elapsed(v):
        x=obj(v,["bpm","seconds"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["bpm","seconds"],"pn")]
        return dump({"beats":rounded(a*b/60)})

    @skill("bar_duration","Durée d’une mesure","Musique","{\"bpm\":120,\"beats_per_bar\":4}","Durée d’une mesure à tempo constant.")
    def bar_duration(v):
        x=obj(v,["bpm","beats_per_bar"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["bpm","beats_per_bar"],"pi")]
        return dump({"seconds":rounded(60*b/a)})

    @skill("period_frequency","Fréquence par période","Musique","{\"period_seconds\":0.01}","Inverse de la période en secondes.")
    def period_frequency(v):
        x=obj(v,["period_seconds"])
        a,=[bounded(x[k],kind) for k,kind in zip(["period_seconds"],"p")]
        return dump({"hz":rounded(1/a)})

    @skill("frequency_period","Période par fréquence","Musique","{\"hz\":50}","Période du signal en millisecondes.")
    def frequency_period(v):
        x=obj(v,["hz"])
        a,=[bounded(x[k],kind) for k,kind in zip(["hz"],"p")]
        return dump({"ms":rounded(1000/a)})

    @skill("filter_rc_cutoff","Coupure filtre RC","Musique","{\"ohms\":1000,\"farads\":0.000001}","Fréquence de coupure théorique d’un filtre RC.")
    def filter_rc_cutoff(v):
        x=obj(v,["ohms","farads"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["ohms","farads"],"pp")]
        return dump({"hz":rounded(1/(2*math.pi*a*b))})

    @skill("filter_q","Facteur de qualité filtre","Musique","{\"center_hz\":1000,\"bandwidth_hz\":100}","Rapport fréquence centrale sur largeur de bande.")
    def filter_q(v):
        x=obj(v,["center_hz","bandwidth_hz"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["center_hz","bandwidth_hz"],"pp")]
        return dump({"q":rounded(a/b)})

    @skill("sample_time","Position temporelle audio","Musique","{\"sample_index\":48000,\"rate\":48000}","Position d’un échantillon à partir de zéro.")
    def sample_time(v):
        x=obj(v,["sample_index","rate"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["sample_index","rate"],"ji")]
        return dump({"seconds":rounded(a/b)})

    @skill("pcm_bitrate","Débit PCM brut","Musique","{\"rate\":48000,\"bits\":24,\"channels\":2}","Débit PCM sans compression ni en-tête.")
    def pcm_bitrate(v):
        x=obj(v,["rate","bits","channels"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["rate","bits","channels"],"iii")]
        if b not in (8,16,24,32) or a>384000 or c>32:raise ValueError('Paramètres incompatibles')
        return dump({"bps":rounded(a*b*c)})

    @skill("db_power","Rapport de puissance en dB","Musique","{\"power_ratio\":100}","Décibels pour un rapport de puissance.")
    def db_power(v):
        x=obj(v,["power_ratio"])
        a,=[bounded(x[k],kind) for k,kind in zip(["power_ratio"],"p")]
        return dump({"db":rounded(10*math.log10(a))})

    @skill("aperture_area","Surface ouverture idéale","Photographie","{\"focal_mm\":50,\"f_number\":2}","Surface géométrique de la pupille d’entrée idéale.")
    def aperture_area(v):
        x=obj(v,["focal_mm","f_number"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["focal_mm","f_number"],"pp")]
        return dump({"mm2":rounded(math.pi*(a/(2*b))**2)})

    @skill("exposure_stops","Écart de pose en stops","Photographie","{\"old_seconds\":0.01,\"new_seconds\":0.04}","Écart d’exposition dû au seul temps de pose.")
    def exposure_stops(v):
        x=obj(v,["old_seconds","new_seconds"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["old_seconds","new_seconds"],"pp")]
        return dump({"stops":rounded(math.log2(b/a))})

    @skill("aperture_stops","Écart de diaphragme","Photographie","{\"old_f_number\":2,\"new_f_number\":4}","Nombre de stops de fermeture du diaphragme.")
    def aperture_stops(v):
        x=obj(v,["old_f_number","new_f_number"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["old_f_number","new_f_number"],"pp")]
        return dump({"stops":rounded(2*math.log2(b/a))})

    @skill("hyperfocal","Distance hyperfocale","Photographie","{\"focal_mm\":50,\"f_number\":5,\"coc_mm\":0.05}","Hyperfocale selon le modèle géométrique simplifié.")
    def hyperfocal(v):
        x=obj(v,["focal_mm","f_number","coc_mm"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["focal_mm","f_number","coc_mm"],"ppp")]
        return dump({"mm":rounded(a*a/(b*c)+a)})

    @skill("print_width","Largeur de tirage","Photographie","{\"pixels\":3000,\"ppi\":300}","Largeur imprimée à densité constante.")
    def print_width(v):
        x=obj(v,["pixels","ppi"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["pixels","ppi"],"ip")]
        return dump({"cm":rounded(a*2.54/b)})

    @skill("image_resize","Hauteur proportionnelle","Photographie","{\"width\":4000,\"height\":3000,\"target_width\":2000}","Hauteur arrondie conservant le ratio d’image.")
    def image_resize(v):
        x=obj(v,["width","height","target_width"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["width","height","target_width"],"iii")]
        return dump({"height_px":rounded(round(b*c/a))})

    @skill("raw_image_bytes","Taille image brute","Photographie","{\"width\":1920,\"height\":1080,\"channels\":3,\"bits\":8}","Taille théorique de pixels compactés sans métadonnées.")
    def raw_image_bytes(v):
        x=obj(v,["width","height","channels","bits"])
        a,b,c,d=[bounded(x[k],kind) for k,kind in zip(["width","height","channels","bits"],"iiii")]
        if c>16 or d>32:raise ValueError('Paramètres incompatibles')
        return dump({"bytes":rounded(math.ceil(a*b*c*d/8))})

    @skill("sensor_diagonal","Diagonale capteur","Photographie","{\"width_mm\":36,\"height_mm\":27}","Diagonale géométrique du capteur.")
    def sensor_diagonal(v):
        x=obj(v,["width_mm","height_mm"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["width_mm","height_mm"],"pp")]
        return dump({"mm":rounded(math.hypot(a,b))})

    @skill("frame_period","Période image","Cinéma","{\"fps\":25}","Intervalle entre images à cadence constante.")
    def frame_period(v):
        x=obj(v,["fps"])
        a,=[bounded(x[k],kind) for k,kind in zip(["fps"],"p")]
        return dump({"ms":rounded(1000/a)})

    @skill("frame_timestamp","Position image","Cinéma","{\"frame_index\":250,\"fps\":25}","Instant d’une image numérotée à partir de zéro.")
    def frame_timestamp(v):
        x=obj(v,["frame_index","fps"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["frame_index","fps"],"jp")]
        return dump({"seconds":rounded(a/b)})

    @skill("video_pixel_rate","Débit de pixels vidéo","Cinéma","{\"width\":1920,\"height\":1080,\"fps\":25}","Nombre de pixels par seconde avant compression.")
    def video_pixel_rate(v):
        x=obj(v,["width","height","fps"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["width","height","fps"],"iip")]
        return dump({"pixels_per_second":rounded(a*b*c)})

    @skill("video_storage_hours","Autonomie de stockage vidéo","Cinéma","{\"gigabytes\":45,\"mbps\":100}","Durée à débit constant, unités décimales.")
    def video_storage_hours(v):
        x=obj(v,["gigabytes","mbps"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["gigabytes","mbps"],"np")]
        return dump({"hours":rounded(a*8000/b/3600)})

    @skill("video_speed_percent","Vitesse de lecture vidéo","Cinéma","{\"original_seconds\":10,\"target_seconds\":20}","Vitesse relative pour une durée cible.")
    def video_speed_percent(v):
        x=obj(v,["original_seconds","target_seconds"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["original_seconds","target_seconds"],"pp")]
        return dump({"percent":rounded(100*a/b)})

    @skill("screen_diagonal","Diagonale écran en pouces","Cinéma","{\"width_cm\":40.64,\"height_cm\":30.48}","Diagonale en pouces à partir de dimensions en cm.")
    def screen_diagonal(v):
        x=obj(v,["width_cm","height_cm"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["width_cm","height_cm"],"pp")]
        return dump({"inches":rounded(math.hypot(a,b)/2.54)})

    @skill("battery_energy","Énergie nominale batterie","Ingénierie","{\"voltage\":12,\"amp_hours\":10}","Énergie nominale, hors pertes et variation de tension.")
    def battery_energy(v):
        x=obj(v,["voltage","amp_hours"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["voltage","amp_hours"],"pn")]
        return dump({"wh":rounded(a*b)})

    @skill("battery_runtime","Autonomie idéale batterie","Ingénierie","{\"wh\":120,\"watts\":20}","Autonomie idéale à puissance constante.")
    def battery_runtime(v):
        x=obj(v,["wh","watts"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["wh","watts"],"np")]
        return dump({"hours":rounded(a/b)})

    @skill("electrical_energy","Énergie électrique","Ingénierie","{\"watts\":100,\"hours\":5}","Énergie consommée à puissance constante.")
    def electrical_energy(v):
        x=obj(v,["watts","hours"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["watts","hours"],"nn")]
        return dump({"kwh":rounded(a*b/1000)})

    @skill("energy_cost","Coût énergie estimé","Calcul","{\"kwh\":20,\"price_per_kwh\":0.25}","Coût estimé hors frais fixes.")
    def energy_cost(v):
        x=obj(v,["kwh","price_per_kwh"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["kwh","price_per_kwh"],"nn")]
        return dump({"cost":rounded(a*b)})

    @skill("resistive_power","Puissance résistive","Ingénierie","{\"current\":2,\"resistance\":6}","Dissipation dans une résistance idéale.")
    def resistive_power(v):
        x=obj(v,["current","resistance"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["current","resistance"],"sp")]
        return dump({"watts":rounded(a*a*b)})

    @skill("voltage_divider","Pont diviseur idéal","Ingénierie","{\"voltage\":12,\"r1\":1000,\"r2\":2000}","Tension à vide du pont diviseur.")
    def voltage_divider(v):
        x=obj(v,["voltage","r1","r2"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["voltage","r1","r2"],"spp")]
        return dump({"voltage":rounded(a*c/(b+c))})

    @skill("rc_time_constant","Constante de temps RC","Ingénierie","{\"ohms\":1000,\"farads\":0.000001}","Produit résistance-capacité.")
    def rc_time_constant(v):
        x=obj(v,["ohms","farads"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["ohms","farads"],"pp")]
        return dump({"seconds":rounded(a*b)})

    @skill("inductive_reactance","Réactance inductive","Ingénierie","{\"hz\":50,\"henries\":0.1}","Réactance d’une inductance idéale.")
    def inductive_reactance(v):
        x=obj(v,["hz","henries"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["hz","henries"],"nn")]
        return dump({"ohms":rounded(2*math.pi*a*b)})

    @skill("capacitive_reactance","Réactance capacitive","Ingénierie","{\"hz\":50,\"farads\":0.001}","Module de la réactance d’un condensateur idéal.")
    def capacitive_reactance(v):
        x=obj(v,["hz","farads"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["hz","farads"],"pp")]
        return dump({"ohms":rounded(1/(2*math.pi*a*b))})

    @skill("kinetic_energy","Énergie cinétique","Ingénierie","{\"mass_kg\":2,\"speed_m_s\":3}","Énergie cinétique classique non relativiste.")
    def kinetic_energy(v):
        x=obj(v,["mass_kg","speed_m_s"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["mass_kg","speed_m_s"],"nn")]
        return dump({"joules":rounded(0.5*a*b*b)})

    @skill("potential_energy","Énergie potentielle gravitationnelle","Ingénierie","{\"mass_kg\":2,\"height_m\":5,\"gravity\":9.81}","Variation d’énergie potentielle à gravité constante.")
    def potential_energy(v):
        x=obj(v,["mass_kg","height_m","gravity"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["mass_kg","height_m","gravity"],"nsp")]
        return dump({"joules":rounded(a*b*c)})

    @skill("mechanical_power","Puissance mécanique","Ingénierie","{\"work_j\":100,\"seconds\":5}","Travail par unité de temps.")
    def mechanical_power(v):
        x=obj(v,["work_j","seconds"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["work_j","seconds"],"sp")]
        return dump({"watts":rounded(a/b)})

    @skill("linear_speed","Vitesse linéaire","Ingénierie","{\"distance_m\":100,\"seconds\":20}","Vitesse moyenne en mètres par seconde.")
    def linear_speed(v):
        x=obj(v,["distance_m","seconds"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["distance_m","seconds"],"np")]
        return dump({"m_s":rounded(a/b)})

    @skill("angular_velocity","Vitesse angulaire","Ingénierie","{\"rpm\":60}","Vitesse angulaire en rad/s à partir de tours/min.")
    def angular_velocity(v):
        x=obj(v,["rpm"])
        a,=[bounded(x[k],kind) for k,kind in zip(["rpm"],"s")]
        return dump({"rad_s":rounded(a*2*math.pi/60)})

    @skill("rectangle_area","Surface rectangulaire","Ingénierie","{\"width\":3,\"length\":4}","Surface en unités carrées.")
    def rectangle_area(v):
        x=obj(v,["width","length"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["width","length"],"nn")]
        return dump({"area":rounded(a*b)})

    @skill("box_volume","Volume parallélépipède","Ingénierie","{\"width\":2,\"length\":3,\"height\":4}","Volume en unités cubes.")
    def box_volume(v):
        x=obj(v,["width","length","height"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["width","length","height"],"nnn")]
        return dump({"volume":rounded(a*b*c)})

    @skill("triangle_area","Surface triangulaire","Ingénierie","{\"base\":6,\"height\":4}","Surface calculée avec hauteur perpendiculaire.")
    def triangle_area(v):
        x=obj(v,["base","height"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["base","height"],"nn")]
        return dump({"area":rounded(a*b/2)})

    @skill("sphere_volume","Volume sphérique","Ingénierie","{\"radius\":3}","Volume théorique d’une sphère.")
    def sphere_volume(v):
        x=obj(v,["radius"])
        a,=[bounded(x[k],kind) for k,kind in zip(["radius"],"n")]
        return dump({"volume":rounded(4*math.pi*a**3/3)})

    @skill("measurement_error","Erreur de mesure signée","Ingénierie","{\"measured\":20.2,\"reference\":20}","Écart signé mesure moins référence.")
    def measurement_error(v):
        x=obj(v,["measured","reference"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["measured","reference"],"ss")]
        return dump({"error":rounded(a-b)})

    @skill("relative_error","Erreur relative signée","Ingénierie","{\"measured\":102,\"reference\":100}","Erreur relative en pourcentage, référence positive.")
    def relative_error(v):
        x=obj(v,["measured","reference"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["measured","reference"],"sp")]
        return dump({"percent":rounded(100*(a-b)/b)})

    @skill("tolerance_width","Largeur de tolérance","Ingénierie","{\"lower\":19.98,\"upper\":20.03}","Écart entre limites supérieure et inférieure.")
    def tolerance_width(v):
        x=obj(v,["lower","upper"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["lower","upper"],"ss")]
        if b<a:raise ValueError('Paramètres incompatibles')
        return dump({"width":rounded(b-a)})

    @skill("uncertainty_rss","Incertitude combinée indépendante","Ingénierie","{\"u1\":3,\"u2\":4}","Somme quadratique de deux incertitudes indépendantes.")
    def uncertainty_rss(v):
        x=obj(v,["u1","u2"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["u1","u2"],"nn")]
        return dump({"uncertainty":rounded(math.hypot(a,b))})

    @skill("expanded_uncertainty","Incertitude élargie","Ingénierie","{\"standard_uncertainty\":0.05,\"factor\":2}","Produit de l’incertitude type par le facteur de couverture.")
    def expanded_uncertainty(v):
        x=obj(v,["standard_uncertainty","factor"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["standard_uncertainty","factor"],"np")]
        return dump({"uncertainty":rounded(a*b)})

    @skill("discount_total","Prix après remise","Calcul","{\"price\":100,\"discount_percent\":20}","Prix après remise en pourcentage.")
    def discount_total(v):
        x=obj(v,["price","discount_percent"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["price","discount_percent"],"nn")]
        if b>100:raise ValueError('Paramètres incompatibles')
        return dump({"total":rounded(a*(1-b/100))})

    @skill("margin_percent","Taux de marge sur vente","Calcul","{\"sale\":100,\"cost\":60}","Marge rapportée au prix de vente, avant autres charges.")
    def margin_percent(v):
        x=obj(v,["sale","cost"])
        a,b=[bounded(x[k],kind) for k,kind in zip(["sale","cost"],"pn")]
        return dump({"percent":rounded(100*(a-b)/a)})

    @skill("proportional_share","Part proportionnelle","Calcul","{\"total\":100,\"part\":2,\"weight_sum\":5}","Allocation proportionnelle à un poids non négatif.")
    def proportional_share(v):
        x=obj(v,["total","part","weight_sum"])
        a,b,c=[bounded(x[k],kind) for k,kind in zip(["total","part","weight_sum"],"nnp")]
        if b>c:raise ValueError('Paramètres incompatibles')
        return dump({"share":rounded(a*b/c)})
