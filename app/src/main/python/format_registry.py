"""Conservative capability registry. Signatures are not codec support."""
from file_factory import FORMATS as CREATE, NATIVE
from document_engine import FORMATS as DOCUMENT
from data_archive_engine import FORMATS as DATA

# Derived from vendored Craft kind.rs; a host test compares every entry.
SIGNATURES = {
    'png': ("Image", ["Png"], ["image/png"]),
    'jpg': ("Image", ["Jpeg"], ["image/jpeg"]),
    'gif': ("Image", ["Gif"], ["image/gif"]),
    'webp': ("Image", ["WebP"], ["image/webp"]),
    'bmp': ("Image", ["Bmp"], ["image/bmp"]),
    'tif': ("Image", ["Tiff"], ["image/tiff"]),
    'ico': ("Image", ["Ico"], ["image/vnd.microsoft.icon"]),
    'heic': ("Image", ["Heif"], ["image/heif"]),
    'avif': ("Image", ["Avif"], ["image/avif"]),
    'jxl': ("Image", ["Jxl"], ["image/jxl"]),
    'psd': ("Image", ["Psd"], ["image/vnd.adobe.photoshop"]),
    'qoi': ("Image", ["Qoi"], ["image/qoi"]),
    'exr': ("Image", ["OpenExr"], ["image/x-exr"]),
    'ora': ("Image", ["Ora"], ["image/openraster"]),
    'mp3': ("Audio", ["Mp3"], ["audio/mpeg"]),
    'aac': ("Audio", ["Aac"], ["audio/aac"]),
    'flac': ("Audio", ["Flac"], ["audio/flac"]),
    'wav': ("Audio", ["Wav"], ["audio/wav"]),
    'aiff': ("Audio", ["Aiff"], ["audio/aiff"]),
    'ogg': ("Audio", ["Ogg"], ["audio/ogg"]),
    'opus': ("Audio", ["Opus"], ["audio/opus"]),
    'm4a': ("Audio", ["M4a"], ["audio/mp4"]),
    'mid': ("Audio", ["Midi"], ["audio/midi"]),
    'amr': ("Audio", ["Amr"], ["audio/amr"]),
    'mp4': ("Video", ["Mp4"], ["video/mp4"]),
    'mov': ("Video", ["QuickTime"], ["video/quicktime"]),
    '3gp': ("Video", ["ThreeGp"], ["video/3gpp"]),
    'webm': ("Video", ["WebM"], ["video/webm"]),
    'mkv': ("Video", ["Matroska"], ["video/x-matroska"]),
    'ogv': ("Video", ["OggVideo"], ["video/ogg"]),
    'avi': ("Video", ["Avi"], ["video/x-msvideo"]),
    'flv': ("Video", ["Flv"], ["video/x-flv"]),
    'mpg': ("Video", ["MpegPs"], ["video/mpeg"]),
    'ts': ("Video", ["MpegTs"], ["video/mp2t"]),
    'glb': ("Model", ["Glb"], ["model/gltf-binary"]),
    'fbx': ("Model", ["Fbx"], ["model/fbx"]),
    'ply': ("Model", ["Ply"], ["model/ply"]),
    'zip': ("Archive", ["Zip"], ["application/zip"]),
    'tar': ("Archive", ["Tar"], ["application/x-tar"]),
    'cpio': ("Archive", ["Cpio"], ["application/x-cpio"]),
    '7z': ("Archive", ["SevenZip"], ["application/x-7z-compressed"]),
    'rar': ("Archive", ["Rar"], ["application/vnd.rar"]),
    'gz': ("Compressed", ["Gzip"], ["application/gzip"]),
    'bz2': ("Compressed", ["Bzip2"], ["application/x-bzip2"]),
    'xz': ("Compressed", ["Xz"], ["application/x-xz"]),
    'zst': ("Compressed", ["Zstd"], ["application/zstd"]),
    'elf': ("Executable", ["Elf"], ["application/x-elf"]),
    'exe': ("Executable", ["Pe","DosExecutable"], ["application/vnd.microsoft.portable-executable","application/x-msdownload"]),
    'macho': ("Executable", ["MachO","MachOFat"], ["application/x-mach-binary"]),
    'class': ("Executable", ["JavaClass"], ["application/java-vm"]),
    'wasm': ("Executable", ["Wasm"], ["application/wasm"]),
    'dex': ("Executable", ["Dex"], ["application/vnd.android.dex"]),
    'sqlite': ("Database", ["Sqlite"], ["application/vnd.sqlite3"]),
    'plist': ("Database", ["BinaryPlist"], ["application/x-bplist"]),
    'pdf': ("Document", ["Pdf"], ["application/pdf"]),
    'studio': ("Document", ["Studio"], ["application/x-silhouette-studio"]),
}
# Listed only when an explicit existing operation supports the format.
# Android containers/decoders remain dependent on device and track codec.
TEXT = frozenset(('txt','md','html','py','js','css','sql','json','jsonl','csv','tsv','svg'))
IMAGE = frozenset(('jpg','png','webp','bmp','heic','avif','gif'))
PHOTO = IMAGE-{'gif'}
PCM = frozenset(('wav','aiff'))
STREAM = frozenset(('wav','flac','mp3','aac','ogg','opus','m4a'))
VIDEO = frozenset(('mp4','mkv'))
MESH = frozenset(('obj','stl','ply','gltf','glb'))
ALIASES = {'jpeg':'jpg','tiff':'tif','aif':'aiff','midi':'mid','heif':'heic','tgz':'tar.gz','tbz2':'tar.bz2','txz':'tar.xz'}
FAMILIES = {'txt':'Document','md':'Document','html':'Document','docx':'Document','odt':'Document','pptx':'Document','odp':'Document','xlsx':'Data','ods':'Data','json':'Data','jsonl':'Data','csv':'Data','tsv':'Data','py':'Source','js':'Source','css':'Source','sql':'Source','svg':'Image','obj':'Model','stl':'Model','gltf':'Model','tar.gz':'Archive','tar.xz':'Archive','tar.bz2':'Archive'}

FAMILIES.update({'srt':'Document','vtt':'Document','pbm':'Image','pgm':'Image','ppm':'Image'})

FAMILIES.update({'tga':'Image','xbm':'Image','pcx':'Image','sgi':'Image','dds':'Image'})

FAMILIES.update({'ini':'Data','toml':'Data','gpx':'Geospatial','kml':'Geospatial','geojson':'Geospatial','cube':'Image','edl':'Video','off':'Model','mtl':'Model'})

FAMILIES.update({'ass':'Document','lrc':'Document','au':'Audio','caf':'Audio','pam':'Image','xpm':'Image','ics':'Document','vcf':'Document'})

FAMILIES.update({'hdr':'Image','fits':'Image','icns':'Image','xml':'Data','rtf':'Document','xmp':'Data','dxf':'Model'})

def registry():
    ids=set(SIGNATURES)|set(CREATE)|DOCUMENT|DATA|TEXT|IMAGE|PCM|STREAM|VIDEO|MESH
    rows=[]
    for fmt in sorted(ids):
        family,kinds,mimes=SIGNATURES.get(fmt,(FAMILIES.get(fmt,'Other'),[],[]))
        ops=[]
        def add(kind,engine,limit,conditional=False):
            ops.append({'kind':kind,'engine':engine,'scope':limit,'conditional':conditional})
        if fmt in CREATE:add('create','Android MediaFiles' if fmt in NATIVE else 'FileFactory',CREATE[fmt][0],fmt in {'mp4','m4a'})
        if fmt in TEXT:add('read','FileInbox','UTF-8 brut, 16 000 caractères maximum ; aucune exécution')
        if fmt in {'srt','vtt'}:add('read','SubtitleReader','UTF-8 texte brut, 200 cues maximum, 64 000 octets, rapport 16 000 caractères')
        if fmt in DOCUMENT:add('read','DocumentEngine','Texte / cellules / diapositives uniquement ; 16 Mio')
        if fmt in DATA:add('analyze','DataArchiveEngine','Profilage ou contrôle d’intégrité, sans extraction sur disque')
        if fmt in {'tga','tif','qoi'}:add('convert-in','ExtendedRaster / CraftImage','RGB8 opaque, sous-ensemble strict, 4 MP et 21 Mo ; JPEG/PNG/WebP',True)
        if fmt in {'pbm','pgm','ppm'}:add('convert-in','NetpbmImage / CraftImage','P4/P5/P6 binaire, 8 bits max, 4 MP, 13 Mo ; JPEG/PNG/WebP',True)
        if fmt in IMAGE:add('convert-in','CraftImage','Image fixe compatible ; sortie JPEG/PNG/WebP ; 32 Mio',True)
        if fmt in {'jpg','png','webp'}:add('convert-out','CraftImage','JPEG, PNG ou WebP lossless ; limites image',True)
        if fmt in PHOTO:add('transform','DepthEngine / MaterialEngine','Profondeur relative, relief 2,5D et GLB texturé',True)
        if fmt in PCM:add('convert-in','CraftAudio','PCM16 mono/stéréo ; 30 s maximum')
        if fmt in PCM:add('convert-out','CraftAudio','PCM16 44,1/48 kHz ; 30 s maximum')
        if fmt in STREAM:add('convert-in','StreamAudio','Piste audio compatible MediaExtractor/MediaCodec ; 64 Mio, 10 min',True)
        if fmt in {'wav','flac'}:add('convert-out','StreamAudio','PCM16 ou FLAC ; encodeur compatible',fmt=='flac')
        if fmt in VIDEO:add('convert-in','VideoPro / VideoTranscode','Pistes et codecs compatibles ; remux H.264/H.265 + AAC ; SDR pour transcodage',True)
        if fmt=='mp4':add('convert-out','VideoPro / VideoTranscode','MP4 AVC/HEVC avec AAC facultatif ; encodeur selon appareil',True)
        if fmt in MESH:add('convert-in','CraftMesh','Géométrie uniquement, sans ressources externes ; 8 Mio')
        if fmt in {'obj','stl','glb'}:add('convert-out','CraftMesh','Géométrie uniquement ; 16 Mio')
        if fmt=='glb':add('transform','MaterialEngine / Filament','Export relief texturé et aperçu dédié ; pas de scan 360°')
        mime=list(mimes)
        if fmt in CREATE and CREATE[fmt][1] not in mime:mime.append(CREATE[fmt][1])
        rows.append({'id':fmt,'family':family,'signatureKinds':list(kinds),'mime':mime,'aliases':sorted(k for k,v in ALIASES.items() if v==fmt),'operations':ops,'tier':'operational' if ops else 'signature-only'})
    summary={'target':100,'registered':len(rows),'signatureKinds':sum(len(r['signatureKinds']) for r in rows),
             'signatureExtensions':sum(bool(r['signatureKinds']) for r in rows),
             'operational':sum(bool(r['operations']) for r in rows),'signatureOnly':sum(not r['operations'] for r in rows)}
    summary['remainingOperational']=max(0,summary['target']-summary['operational'])
    summary['conditionalOnly']=sum(bool(r['operations']) and all(o['conditional'] for o in r['operations']) for r in rows)
    summary['creation']=sum(any(o['kind']=='create' for o in r['operations']) for r in rows)
    return {'version':1,'summary':summary,'formats':rows,'counting':'Canonical format IDs only; aliases and signatures alone do not count toward operational target. Operations are bounded, not full format support or a device certification.'}
