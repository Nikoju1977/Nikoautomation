#!/usr/bin/env python3
"""Check the reviewed input snapshot; not a resolved SBOM or license clearance."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys


def verify(root, manifest):
    root = root.resolve()
    data = json.loads(manifest.read_text(encoding='utf-8'))
    entries = data['source_inputs']
    if data.get('schema') != 1 or data.get('distribution_authorized') is not False or not isinstance(entries, list) or not entries:
        raise ValueError('Invalid inventory or unsupported clearance claim')
    seen = set()
    for entry in entries:
        name, digest = entry['path'], entry['git_blob']
        if not isinstance(name, str) or name in seen or not re.fullmatch('[0-9a-f]{40}', digest):
            raise ValueError('Invalid or duplicate inventory input')
        seen.add(name)
        path = (root / name).resolve(strict=True)
        if not path.is_relative_to(root) or not path.is_file() or path.stat().st_size > 4 * 1024 * 1024:
            raise ValueError('Invalid input path: ' + name)
        content = path.read_bytes()
        actual = hashlib.sha1(b'blob ' + str(len(content)).encode('ascii') + b'\0' + content).hexdigest()
        if actual != digest:
            raise ValueError('Dependency input changed; review inventory: ' + name)
    return {'snapshot_inputs_verified': len(seen), 'full_license_clearance': False, 'distribution_authorized': False}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path('.'))
    parser.add_argument('--manifest', type=Path, default=Path('qualification/dependency-inventory.json'))
    args = parser.parse_args()
    try:
        print(json.dumps(verify(args.root, args.manifest), indent=2))
    except (OSError, ValueError, KeyError, TypeError) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
