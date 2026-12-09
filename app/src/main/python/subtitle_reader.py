"""Bounded plain-text subtitle import, preserving millisecond cue timing."""
import hashlib
import json
import re
from format_extensions import _subtitles

FORMATS = frozenset(('srt', 'vtt'))
LIMIT = 64000
REPORT_LIMIT = 16000


def _time(value, fmt):
    sep = ',' if fmt == 'srt' else r'\.'
    pattern = (r'([0-9]{2}):' if fmt == 'srt' else r'(?:([0-9]{2}):)?') + r'([0-5][0-9]):([0-5][0-9])' + sep + r'([0-9]{3})'
    m = re.fullmatch(pattern, value)
    if not m:
        raise ValueError('Horodatage invalide')
    h, minutes, seconds, ms = (int(x or 0) for x in m.groups())
    return ((h*60+minutes)*60+seconds)*1000+ms


def parse(raw, fmt):
    if fmt not in FORMATS or not isinstance(raw, bytes) or not 1 <= len(raw) <= LIMIT:
        raise ValueError('Format ou taille de sous-titres invalide')
    try:
        text = raw.decode('utf-8-sig', errors='strict').replace('\r\n', '\n')
    except UnicodeError as exc:
        raise ValueError('Sous-titres UTF-8 requis') from exc
    if '\r' in text or '\x00' in text:
        raise ValueError('Caractère interdit')
    text = text.strip('\n')
    if fmt == 'vtt':
        if not text.startswith('WEBVTT\n\n'):
            raise ValueError('WebVTT simple sans métadonnées requis')
        text = text[len('WEBVTT\n\n'):].strip('\n')
    blocks = re.split(r'\n{2,}', text)
    if not 1 <= len(blocks) <= 200:
        raise ValueError('1 à 200 sous-titres requis')
    cues = []
    for i, block in enumerate(blocks, 1):
        lines = block.split('\n')
        if fmt == 'srt':
            if not lines or lines.pop(0) != str(i):
                raise ValueError('Numérotation SRT séquentielle requise')
        if len(lines) < 2:
            raise ValueError('Bloc de sous-titre incomplet')
        timing = re.fullmatch(r'(\S+) --> (\S+)', lines[0])
        if not timing:
            raise ValueError('Timing simple sans position ni style requis')
        cues.append({'start_ms': _time(timing[1], fmt), 'end_ms': _time(timing[2], fmt), 'text': '\n'.join(lines[1:])})
    _subtitles(fmt, cues)  # same strict cue semantics as the existing writer
    return cues


def extract(inbox, ident, fmt):
    if fmt not in FORMATS:
        raise ValueError('Format non pris en charge')
    meta, path = inbox.entry(ident)
    if not 1 <= meta['bytes'] <= LIMIT:
        raise ValueError('Sous-titres limités à 64 000 octets')
    with path.open('rb') as stream:
        raw = stream.read(LIMIT+1)
    if len(raw) != meta['bytes'] or hashlib.sha256(raw).hexdigest() != meta['sha256']:
        raise ValueError('Empreinte invalide')
    cues = parse(raw, fmt)
    text = json.dumps(cues, ensure_ascii=False, separators=(',', ':'))
    if len(text) > REPORT_LIMIT:
        raise ValueError('Rapport supérieur à 16 000 caractères : segmenter le fichier')
    return {'format': fmt, 'text': text, 'truncated': False, 'sourceSha256': meta['sha256'], 'originalPreserved': True, 'extraction': 'subtitle-cues', 'cueCount': len(cues)}
