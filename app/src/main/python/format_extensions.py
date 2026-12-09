"""Bounded subtitle and Netpbm writers, no external dependencies or I/O."""
import json
import re

EXAMPLE_CUES = '[{"start_ms":0,"end_ms":1500,"text":"Bonjour Niko"},{"start_ms":2000,"end_ms":3500,"text":"Studio Niko"}]'
FORMATS = {
    'srt': ('Sous-titres SubRip UTF-8 (sans styles)', 'application/x-subrip', EXAMPLE_CUES),
    'vtt': ('Sous-titres WebVTT UTF-8 (sans styles)', 'text/vtt', EXAMPLE_CUES),
    'pbm': ('Bitmap Netpbm P4 (1 bit, 128 x 128 max)', 'image/x-portable-bitmap', '{"width":3,"height":2,"samples":[1,0,1,0,1,0]}'),
    'pgm': ('Image Netpbm P5 (gris 8 bits, 128 x 128 max)', 'image/x-portable-graymap', '{"width":2,"height":2,"samples":[0,64,128,255]}'),
    'ppm': ('Image Netpbm P6 (RGB 8 bits, 128 x 128 max)', 'image/x-portable-pixmap', '{"width":2,"height":1,"samples":[255,0,0,0,0,255]}'),
}


def _pairs(pairs):
    out = {}
    for key, value in pairs:
        if key in out:
            raise ValueError('Clé JSON dupliquée')
        out[key] = value
    return out


def _reject_constant(_):
    raise ValueError('JSON non fini')


def _load(text):
    if not isinstance(text, str) or not 1 <= len(text) <= 80000:
        raise ValueError('Contenu hors limites')
    try:
        return json.loads(text, object_pairs_hook=_pairs, parse_constant=_reject_constant)
    except (RecursionError, UnicodeError) as exc:
        raise ValueError('JSON invalide') from exc


def _timestamp(ms, separator):
    hours, ms = divmod(ms, 3600000)
    minutes, ms = divmod(ms, 60000)
    seconds, ms = divmod(ms, 1000)
    return f'{hours:02}:{minutes:02}:{seconds:02}{separator}{ms:03}'


def _subtitles(fmt, cues):
    if not isinstance(cues, list) or not 1 <= len(cues) <= 200:
        raise ValueError('1 à 200 sous-titres requis')
    previous_end = 0
    blocks = []
    for number, cue in enumerate(cues, 1):
        if not isinstance(cue, dict) or set(cue) != {'start_ms', 'end_ms', 'text'}:
            raise ValueError('Champs de sous-titre invalides')
        start, end, text = cue['start_ms'], cue['end_ms'], cue['text']
        if type(start) is not int or type(end) is not int or not previous_end <= start < end <= 86399999:
            raise ValueError('Temps entiers en ms, ordonnés sans chevauchement, moins de 24 h')
        if not isinstance(text, str) or not 1 <= len(text) <= 1000 or re.search(r'[\x00-\x09\x0b-\x1f\x7f-\x9f<>&]', text):
            raise ValueError('Texte brut sans balises ni caractères de contrôle requis')
        lines = text.split('\n')
        if len(lines) > 4 or any(not line.strip() or len(line) > 250 for line in lines):
            raise ValueError('1 à 4 lignes non vides, 250 caractères par ligne')
        sep = ',' if fmt == 'srt' else '.'
        timing = _timestamp(start, sep) + ' --> ' + _timestamp(end, sep)
        blocks.append((str(number) + '\n' if fmt == 'srt' else '') + timing + '\n' + text)
        previous_end = end
    body = '\n\n'.join(blocks) + '\n\n'
    try:
        return (('WEBVTT\n\n' if fmt == 'vtt' else '') + body).encode('utf-8')
    except UnicodeError as exc:
        raise ValueError('Texte Unicode invalide') from exc


def _netpbm(fmt, data):
    if not isinstance(data, dict) or set(data) != {'width', 'height', 'samples'}:
        raise ValueError('width, height et samples requis')
    w, h, samples = data['width'], data['height'], data['samples']
    channels = 3 if fmt == 'ppm' else 1
    maximum = 1 if fmt == 'pbm' else 255
    if type(w) is not int or type(h) is not int or not 1 <= w <= 128 or not 1 <= h <= 128:
        raise ValueError('Dimensions de 1 à 128 pixels')
    if not isinstance(samples, list) or len(samples) != w*h*channels or any(type(v) is not int or not 0 <= v <= maximum for v in samples):
        raise ValueError('Nombre ou valeur des échantillons invalide')
    if fmt == 'pbm':
        stride = (w+7)//8
        packed = bytearray(stride*h)
        for y in range(h):
            for x in range(w):
                packed[y*stride+x//8] |= samples[y*w+x] << (7-x%8)
        return f'P4\n{w} {h}\n'.encode('ascii') + packed
    magic = 'P6' if fmt == 'ppm' else 'P5'
    return f'{magic}\n{w} {h}\n255\n'.encode('ascii') + bytes(samples)


def create(fmt, text):
    if fmt not in FORMATS:
        raise ValueError('Format inconnu')
    data = _load(text)
    return _subtitles(fmt, data) if fmt in {'srt', 'vtt'} else _netpbm(fmt, data)
