#!/usr/bin/env python3
"""Verify a reviewed subset of license notices, in source or in a built APK.
A pass is not a complete license or distribution clearance.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile


def git_blob(data):
    return hashlib.sha1(b'blob ' + str(len(data)).encode('ascii') + b'\0' + data).hexdigest()


def check(root, manifest, apk=None):
    entries = json.loads(manifest.read_text(encoding='utf-8'))['notices']
    if not isinstance(entries, list) or not entries:
        raise ValueError('Empty notice inventory')
    seen, assets = set(), set()
    archive = zipfile.ZipFile(apk) if apk is not None else None
    try:
        for entry in entries:
            source, expected = entry['source'], entry['blob']
            target = entry.get('apk')
            if not isinstance(source, str) or source in seen or not re.fullmatch('[0-9a-f]{40}', expected):
                raise ValueError('Invalid or duplicate notice entry')
            seen.add(source)
            path = (root / source).resolve(strict=True)
            if not path.is_relative_to(root.resolve()) or not path.is_file() or path.stat().st_size > 1024 * 1024:
                raise ValueError('Invalid notice path: ' + source)
            data = path.read_bytes()
            if not data or git_blob(data) != expected:
                raise ValueError('Notice changed: ' + source)
            if target is not None:
                if not isinstance(target, str) or not target.startswith('assets/licenses/') or target in assets:
                    raise ValueError('Invalid or duplicate APK notice')
                assets.add(target)
                if archive is not None:
                    if archive.namelist().count(target) != 1:
                        raise ValueError('Missing or duplicate APK notice: ' + target)
                    info = archive.getinfo(target)
                    if info.file_size != len(data) or archive.read(info) != data:
                        raise ValueError('APK notice mismatch: ' + target)
        return {'reviewed_notices': len(seen), 'apk_notices_checked': len(assets) if archive else 0,
                'notice_gate': 'pass', 'full_license_clearance': False, 'distribution_authorized': False}
    finally:
        if archive is not None:
            archive.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path('.'))
    parser.add_argument('--manifest', type=Path, default=Path('qualification/license-notices.json'))
    parser.add_argument('--apk', type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(check(args.root, args.manifest, args.apk), indent=2))
    except (OSError, ValueError, KeyError, TypeError, zipfile.BadZipFile) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
