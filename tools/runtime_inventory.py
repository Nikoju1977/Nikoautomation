#!/usr/bin/env python3
"""Collect observed Gradle coordinates, cached POM license metadata and APK notices.
Not a complete SBOM or a redistribution approval. No network or extraction.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

TOKEN = re.compile(r'[A-Za-z0-9][A-Za-z0-9_.+~-]{0,199}')
LIMIT = 2 * 1024 * 1024


def coordinate(value):
    if not isinstance(value, str):
        raise ValueError('Invalid Maven coordinate')
    fields = value.split(':')
    if len(fields) != 3 or not all(TOKEN.fullmatch(x) and '..' not in x for x in fields):
        raise ValueError('Invalid Maven coordinate: ' + value[:200])
    return fields


def pom_evidence(cache, value):
    group, name, version = coordinate(value)
    folder = cache / group / name / version
    candidates = {}
    for path in folder.glob('*/*.pom'):
        if path.is_file() and path.stat().st_size <= LIMIT:
            raw = path.read_bytes()
            candidates[hashlib.sha256(raw).hexdigest()] = raw
        if len(candidates) > 1:
            return {'state': 'ambiguous', 'licenses': []}
    if not candidates:
        return {'state': 'missing', 'licenses': []}
    digest, raw = next(iter(candidates.items()))
    try:
        # Do not expand any document type or entity declarations.
        if re.search(br'<!\s*(DOCTYPE|ENTITY)', raw, re.I):
            raise ValueError('DTD prohibited')
        root = ET.fromstring(raw)
        licenses = []
        for item in root.findall('{*}licenses/{*}license'):
            name = (item.findtext('{*}name') or '').strip()[:300]
            url = (item.findtext('{*}url') or '').strip()[:500]
            if name or url:
                licenses.append({'name': name, 'url': url})
        if len(licenses) > 32:
            raise ValueError('Too many license declarations')
        return {'state': 'declared' if licenses else 'not-declared', 'pom_sha256': digest, 'licenses': licenses}
    except (ET.ParseError, ValueError):
        return {'state': 'unreadable', 'pom_sha256': digest, 'licenses': []}


def apk_notices(apk):
    result, seen = [], set()
    with zipfile.ZipFile(apk) as archive:
        for info in archive.infolist():
            path = info.filename
            if info.is_dir():
                continue
            base = path.rsplit('/', 1)[-1]
            if not (path.startswith('assets/licenses/') or re.match(r'^(LICENSE|LICENCE|NOTICE|COPYING)(?:[._-]|$)', base, re.I)):
                continue
            if path in seen or len(result) >= 500 or len(path) > 500:
                raise ValueError('Duplicate or excessive APK notice entries')
            seen.add(path)
            item = {'path': path, 'bytes': info.file_size}
            if info.file_size <= LIMIT:
                item.update(state='observed', sha256=hashlib.sha256(archive.read(info)).hexdigest())
            else:
                item['state'] = 'oversized-unread'
            result.append(item)
    return sorted(result, key=lambda x: x['path'])


def collect(graph, cache, apk):
    data = json.loads(graph.read_text(encoding='utf-8'))
    modules = data['modules']
    if data.get('configuration') != 'debugRuntimeClasspath' or not isinstance(modules, list) or not 1 <= len(modules) <= 1000:
        raise ValueError('Invalid or empty resolved runtime graph')
    for value in modules:
        coordinate(value)
    if len(set(modules)) != len(modules):
        raise ValueError('Duplicate resolved modules')
    evidence = [{'coordinate': v, **pom_evidence(cache, v)} for v in sorted(modules)]
    return {'scope': 'Resolved Gradle debug runtime modules and visible APK notices only',
            'modules': evidence, 'apk_notices': apk_notices(apk),
            'full_license_clearance': False, 'distribution_authorized': False,
            'limitations': ['POM licenses are declarations, not license texts', 'Parent POM inheritance not evaluated', 'Nested Python archives and native dependencies not enumerated']}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--graph', required=True, type=Path)
    p.add_argument('--cache', required=True, type=Path)
    p.add_argument('--apk', required=True, type=Path)
    args = p.parse_args()
    try:
        print(json.dumps(collect(args.graph, args.cache, args.apk), indent=2, ensure_ascii=True))
    except (OSError, ValueError, KeyError, TypeError, zipfile.BadZipFile) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
