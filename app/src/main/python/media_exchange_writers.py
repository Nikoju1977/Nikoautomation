"""Bounded media and personal-information exchange generators; no I/O."""
import datetime as dt
import struct
import re
from exchange_writers import load, fields, require, safe_text

CUES = '[{"start_ms":0,"end_ms":1500,"text":"Bonjour Niko"}]'
PCM = '{"rate":8000,"samples":[0,1000,-1000,32767,-32768]}'
PIXELS = '{"width":2,"height":1,"samples":[255,0,0,0,0,255]}'
FORMATS = {
    'ass': ('ASS, sous-titres texte avec style fixe', 'text/x-ssa', CUES),
    'lrc': ('LRC, paroles horodatées', 'text/plain', CUES),
    'au': ('Sun AU, PCM16 mono', 'audio/basic', PCM),
    'caf': ('Apple CAF, PCM16 mono', 'audio/x-caf', PCM),
    'pam': ('Netpbm PAM RGB8', 'image/x-portable-arbitrarymap', PIXELS),
    'xpm': ('X PixMap RGB, palette limitée', 'image/x-xpixmap', PIXELS),
    'ics': ('iCalendar, événement UTC', 'text/calendar', '{"uid":"event-1@niko.local","summary":"Studio Niko","stamp":"20261210T120000Z","start":"20261211T120000Z","end":"20261211T130000Z"}'),
    'vcf': ('vCard 3.0, contact simple', 'text/vcard', '{"given":"Niko","family":"Studio","email":"contact@example.org"}'),
}


def cues(fmt, data):
    require(isinstance(data, list) and 1 <= len(data) <= 200)
    last = 0
    rows = []
    def stamp(ms, ass):
        cs = ms // 10
        minute, cs = divmod(cs, 6000)
        second, cs = divmod(cs, 100)
        hour, minute2 = divmod(minute, 60)
        return f'{hour}:{minute2:02}:{second:02}.{cs:02}' if ass else f'{minute:02}:{second:02}.{cs:02}'
    for c in data:
        fields(c, ('start_ms','end_ms','text'))
        a, b = c['start_ms'], c['end_ms']
        require(type(a) is int and type(b) is int and last <= a < b < 36000000 and a % 10 == b % 10 == 0)
        text = safe_text(c['text'], 250)
        require(not any(ch in text for ch in '{}\\[]'))
        rows.append(f'Dialogue: 0,{stamp(a, True)},{stamp(b, True)},Default,,0,0,0,,{text}' if fmt == 'ass' else f'[{stamp(a, False)}]{text}')
        last = b
    header = ('[Script Info]\nScriptType: v4.00+\nPlayResX: 1920\nPlayResY: 1080\n\n[V4+ Styles]\n'
              'Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n'
              'Style: Default,Arial,48,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,0,2,40,40,40,1\n\n[Events]\n'
              'Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n') if fmt == 'ass' else ''
    return (header + '\n'.join(rows) + '\n').encode('utf-8')


def audio(fmt, data):
    fields(data, ('rate','samples'))
    rate, samples = data['rate'], data['samples']
    require(type(rate) is int and rate in (8000,16000,22050,44100,48000))
    require(isinstance(samples,list) and 1 <= len(samples) <= 16000 and all(type(x) is int and -32768 <= x <= 32767 for x in samples))
    pcm = struct.pack('>' + 'h'*len(samples), *samples)
    if fmt == 'au':
        return struct.pack('>4sIIIII',b'.snd',24,len(pcm),3,rate,1) + pcm
    desc = struct.pack('>d4sIIIII',float(rate),b'lpcm',0,2,1,1,16)
    return b'caff\x00\x01\x00\x00' + b'desc' + struct.pack('>q',len(desc)) + desc + b'data' + struct.pack('>qI',len(pcm)+4,0) + pcm


def image(fmt, data):
    fields(data, ('width','height','samples'))
    w,h,s = data['width'],data['height'],data['samples']
    require(type(w) is int and type(h) is int and 1 <= w <= 128 and 1 <= h <= 128)
    require(isinstance(s,list) and len(s)==w*h*3 and all(type(x) is int and 0 <= x <= 255 for x in s))
    if fmt == 'pam':
        return f'P7\nWIDTH {w}\nHEIGHT {h}\nDEPTH 3\nMAXVAL 255\nTUPLTYPE RGB\nENDHDR\n'.encode('ascii') + bytes(s)
    colors = [tuple(s[i:i+3]) for i in range(0,len(s),3)]
    palette = dict.fromkeys(colors)
    require(len(palette) <= 256)
    for i,c in enumerate(palette): palette[c] = f'{i:02x}'
    lines = [f'"{w} {h} {len(palette)} 2"']
    lines += [f'"{k} c #{r:02X}{g:02X}{b:02X}"' for (r,g,b),k in palette.items()]
    lines += ['"'+''.join(palette[c] for c in colors[y*w:(y+1)*w])+'"' for y in range(h)]
    return ('/* XPM */\nstatic char *niko_xpm[] = {\n'+',\n'.join(lines)+'\n};\n').encode('ascii')


def escaped(s):
    return s.replace('\\','\\\\').replace(';','\\;').replace(',','\\,')


def folded(lines):
    result = []
    for line in lines:
        b = bytearray()
        for c in line:
            raw = c.encode('utf-8')
            if len(b)+len(raw)>75:
                result.append(bytes(b)); b=bytearray(b' ')
            b.extend(raw)
        result.append(bytes(b))
    return b'\r\n'.join(result)+b'\r\n'


def utc(s):
    require(isinstance(s,str) and re.fullmatch(r'[0-9]{8}T[0-9]{6}Z',s))
    return dt.datetime.strptime(s,'%Y%m%dT%H%M%SZ')


def calendar(data):
    fields(data, ('uid','summary','stamp','start','end'))
    uid = data['uid']
    require(isinstance(uid,str) and re.fullmatch(r'[A-Za-z0-9_.@-]{1,128}',uid))
    summary = escaped(safe_text(data['summary'],200))
    utc(data['stamp']); require(utc(data['start']) < utc(data['end']))
    return folded(['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Studio Niko Design//NIKOautomation//FR','BEGIN:VEVENT','UID:'+uid,'DTSTAMP:'+data['stamp'],'DTSTART:'+data['start'],'DTEND:'+data['end'],'SUMMARY:'+summary,'END:VEVENT','END:VCALENDAR'])


def contact(data):
    fields(data, ('given','family','email'))
    given,family = (safe_text(data[x],100) for x in ('given','family'))
    email = data['email']
    require(isinstance(email,str) and len(email)<=254 and re.fullmatch(r'[A-Za-z0-9_.+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,63}',email))
    return folded(['BEGIN:VCARD','VERSION:3.0','N:'+escaped(family)+';'+escaped(given)+';;;','FN:'+escaped(given+' '+family),'EMAIL;TYPE=INTERNET:'+email,'END:VCARD'])


def create(fmt,text):
    require(fmt in FORMATS)
    data=load(text)
    if fmt in ('ass','lrc'): return cues(fmt,data)
    if fmt in ('au','caf'): return audio(fmt,data)
    if fmt in ('pam','xpm'): return image(fmt,data)
    return calendar(data) if fmt=='ics' else contact(data)
