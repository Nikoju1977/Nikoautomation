#!/usr/bin/env python3
"""Package exact Rust notices observed in the qualified RC59 build."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile

PREFIX = 'assets/licenses/rust/'
LIMIT = 1024 * 1024
TOKEN = re.compile(r'[A-Za-z0-9][A-Za-z0-9_.+-]{0,199}')


def identity(p):
    name, version = p['name'], p['version']
    if not all(isinstance(s, str) and TOKEN.fullmatch(s) and '..' not in s for s in (name, version)):
        raise ValueError('Unsafe package identity')
    return name, version, p.get('source') or 'local/vendored'


def plan(report):
    packages = report['cargo']
    if not isinstance(packages, list) or not 1 <= len(packages) <= 500:
        raise ValueError('Invalid package inventory')
    seen, files = {}, {}
    for p in packages:
        key = identity(p)
        if key in seen:
            raise ValueError('Duplicate package identity')
        seen[key] = p.get('declared_license')
        for n in p['notices']:
            path, digest = n['path'], n['sha256']
            if not isinstance(path, str) or not path or any(not TOKEN.fullmatch(s) or '..' in s for s in path.split('/')):
                raise ValueError('Unsafe notice path')
            if not re.fullmatch('[0-9a-f]{64}', digest):
                raise ValueError('Invalid notice digest')
            dest = '/'.join((key[0] + '-' + key[1], path))
            if dest in files or len(files) >= 500:
                raise ValueError('Duplicate or excessive notices')
            files[dest] = (key, path, digest)
    if not files:
        raise ValueError('No notices to package')
    return seen, files


def prepare(report, metadata, output):
    expected, files = plan(report)
    actual = {}
    for p in metadata['packages']:
        key = identity(p)
        if key in actual:
            raise ValueError('Duplicate Cargo identity')
        actual[key] = p
    if {k: p.get('license') for k, p in actual.items()} != expected:
        raise ValueError('Cargo package or license declaration changed; review required')
    payload = {}
    for dest, (key, path, digest) in files.items():
        root = Path(actual[key]['manifest_path']).resolve(strict=True).parent
        source = (root / path).resolve(strict=True)
        if not source.is_relative_to(root) or not source.is_file() or source.stat().st_size > LIMIT:
            raise ValueError('Unsafe notice source')
        raw = source.read_bytes()
        if not raw or hashlib.sha256(raw).hexdigest() != digest:
            raise ValueError('Notice digest changed: ' + dest)
        payload[dest] = raw
    output.mkdir(parents=True, exist_ok=False)
    for dest, raw in payload.items():
        path = output / dest
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(raw)
    return len(payload)


def verify(report, apk):
    _, files = plan(report)
    with zipfile.ZipFile(apk) as z:
        entries = [i for i in z.infolist() if not i.is_dir() and i.filename.startswith(PREFIX)]
        if len(entries) != len(files) or {i.filename for i in entries} != {PREFIX + p for p in files}:
            raise ValueError('Missing, duplicate or unexpected Rust APK notices')
        for i in entries:
            digest = files[i.filename[len(PREFIX):]][2]
            if i.file_size > LIMIT or hashlib.sha256(z.read(i)).hexdigest() != digest:
                raise ValueError('APK notice digest mismatch: ' + i.filename)
    return len(entries)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--report', required=True, type=Path)
    p.add_argument('--metadata', type=Path)
    p.add_argument('--output', type=Path)
    p.add_argument('--apk', type=Path)
    a = p.parse_args()
    try:
        report = json.loads(a.report.read_text(encoding='utf-8'))
        if a.apk and not a.metadata and not a.output:
            result = {'rust_apk_notices_verified': verify(report, a.apk)}
        elif a.metadata and a.output and not a.apk:
            result = {'rust_notices_prepared': prepare(report, json.loads(a.metadata.read_text(encoding='utf-8')), a.output)}
        else:
            p.error('Choose --metadata and --output, or --apk')
        print(json.dumps({**result, 'full_license_clearance': False, 'distribution_authorized': False}))
    except (ValueError, KeyError, TypeError, OSError, zipfile.BadZipFile) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
