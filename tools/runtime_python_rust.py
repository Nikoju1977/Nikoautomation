#!/usr/bin/env python3
"""Collect Python package metadata in Chaquopy APK archives and Cargo license declarations.
Evidence only: neither a complete SBOM nor distribution approval.
"""
import argparse
from email.parser import BytesParser
from email.policy import compat32
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import sys
import zipfile

MAX_ARCHIVE = 128 * 1024 * 1024
MAX_TEXT = 1024 * 1024
MAX_ENTRIES = 20000
MAX_REPORT = 500


def notice_name(path):
    p = PurePosixPath(path)
    return 'licenses' in p.parts or bool(re.match(r'^(license|licence|notice|copying)([._-]|$)', p.name, re.I))


def read_entry(z, info, limit):
    if info.file_size > limit:
        raise ValueError('Oversized evidence entry: ' + info.filename[:200])
    return z.read(info)


def python_evidence(apk):
    results = []
    with zipfile.ZipFile(apk) as outer:
        archives = [i for i in outer.infolist() if i.filename.startswith('assets/chaquopy/requirements-') and i.filename.endswith('.imy')]
        if len(archives) > 16 or len({i.filename for i in archives}) != len(archives):
            raise ValueError('Duplicate or excessive Python archives')
        for item in archives:
            with zipfile.ZipFile(io.BytesIO(read_entry(outer, item, MAX_ARCHIVE))) as inner:
                entries = inner.infolist()
                if len(entries) > MAX_ENTRIES:
                    raise ValueError('Too many Python archive entries')
                metadata = [i for i in entries if i.filename.endswith('.dist-info/METADATA')]
                names = [i.filename for i in metadata]
                if len(set(names)) != len(names):
                    raise ValueError('Duplicate package metadata')
                for info in metadata:
                    raw = read_entry(inner, info, MAX_TEXT)
                    msg = BytesParser(policy=compat32).parsebytes(raw, headersonly=True)
                    name, version = msg.get('Name'), msg.get('Version')
                    if not name or not version or len(name) > 200 or len(version) > 100:
                        raise ValueError('Invalid package metadata identity')
                    prefix = info.filename.rsplit('/', 1)[0] + '/'
                    notices = []
                    seen = set()
                    for entry in entries:
                        if entry.is_dir() or not entry.filename.startswith(prefix) or not notice_name(entry.filename[len(prefix):]):
                            continue
                        if entry.filename in seen or len(notices) >= 50:
                            raise ValueError('Duplicate or excessive Python notices')
                        seen.add(entry.filename)
                        notices.append({'path': entry.filename, 'sha256': hashlib.sha256(read_entry(inner, entry, MAX_TEXT)).hexdigest()})
                    results.append({'archive': item.filename, 'name': name, 'version': version,
                                    'metadata_sha256': hashlib.sha256(raw).hexdigest(),
                                    'license_expression': str(msg.get('License-Expression', ''))[:500],
                                    'license': str(msg.get('License', ''))[:500],
                                    'license_classifiers': [str(x)[:300] for x in msg.get_all('Classifier', []) if str(x).startswith('License ::')][:32],
                                    'notices': sorted(notices, key=lambda x: x['path'])})
                    if len(results) > MAX_REPORT:
                        raise ValueError('Too many Python metadata entries')
    return {'archives_observed': len(archives), 'packages': sorted(results, key=lambda x: (x['archive'], x['name'], x['version'])),
            'state': 'observed' if results else 'metadata-not-observed'}


def rust_evidence(metadata):
    if metadata.stat().st_size > 16 * MAX_TEXT:
        raise ValueError('Cargo metadata too large')
    data = json.loads(metadata.read_text(encoding='utf-8'))
    packages = data['packages']
    if not isinstance(packages, list) or not 1 <= len(packages) <= MAX_REPORT:
        raise ValueError('Invalid Cargo package count')
    seen, report = set(), []
    for p in packages:
        ident = p['id']
        if not isinstance(ident, str) or ident in seen:
            raise ValueError('Duplicate Cargo package identity')
        seen.add(ident)
        folder = Path(p['manifest_path']).resolve(strict=True).parent
        paths = {f for f in folder.iterdir() if f.is_file() and notice_name(f.name)}
        explicit = p.get('license_file')
        if explicit:
            paths.add(folder / explicit)
        notices = []
        for path in sorted(paths):
            resolved = path.resolve(strict=True)
            if not resolved.is_relative_to(folder) or not resolved.is_file() or resolved.stat().st_size > MAX_TEXT:
                raise ValueError('Unsafe Cargo notice path')
            notices.append({'path': str(resolved.relative_to(folder)), 'sha256': hashlib.sha256(resolved.read_bytes()).hexdigest()})
        report.append({'name': p['name'], 'version': p['version'], 'source': p.get('source') or 'local/vendored',
                       'declared_license': p.get('license'), 'notices': notices})
    return sorted(report, key=lambda x: (x['name'], x['version'], x['source']))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', type=Path, required=True)
    parser.add_argument('--cargo-metadata', type=Path, required=True)
    a = parser.parse_args()
    try:
        report = {'python': python_evidence(a.apk), 'cargo': rust_evidence(a.cargo_metadata),
                  'scope': 'Visible Chaquopy distribution metadata and Cargo resolved packages; Cargo may include build-only or target-specific packages',
                  'full_license_clearance': False, 'distribution_authorized': False}
        print(json.dumps(report, indent=2, ensure_ascii=True))
    except (ValueError, KeyError, TypeError, OSError, zipfile.BadZipFile) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
