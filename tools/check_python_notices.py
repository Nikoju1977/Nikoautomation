#!/usr/bin/env python3
"""Pin observed Python distribution metadata and notices; not legal clearance."""
import argparse
import json
from pathlib import Path
import re
import sys

DIGEST = re.compile(r'[0-9a-f]{64}')


def index(report):
    p = report['python']
    if p['state'] != 'observed' or type(p['archives_observed']) is not int or not 1 <= p['archives_observed'] <= 16:
        raise ValueError('Python archives or metadata not observed')
    packages = p['packages']
    if not isinstance(packages, list) or not 1 <= len(packages) <= 500:
        raise ValueError('Invalid Python package count')
    result = {}
    for item in packages:
        key = tuple(item[k] for k in ('archive', 'name', 'version'))
        if not all(isinstance(s, str) and s for s in key) or key in result:
            raise ValueError('Invalid or duplicate package identity')
        digest = item['metadata_sha256']
        if not DIGEST.fullmatch(digest):
            raise ValueError('Invalid metadata digest')
        notices = {}
        for n in item['notices']:
            path, sha = n['path'], n['sha256']
            if not isinstance(path, str) or not path or path in notices or not DIGEST.fullmatch(sha):
                raise ValueError('Invalid or duplicate notice')
            notices[path] = sha
        if not notices:
            raise ValueError('Package notices missing: ' + key[1])
        result[key] = (digest, notices)
    return p['archives_observed'], result


def verify(expected, actual):
    count, old = index(expected)
    observed, new = index(actual)
    if count != observed or old.keys() != new.keys():
        raise ValueError('Python archive or package inventory changed; review required')
    for key in old:
        if old[key] != new[key]:
            raise ValueError('Python metadata or notices changed: ' + key[1])
    return {'python_packages_verified': len(old), 'python_notices_verified': sum(len(v[1]) for v in old.values()),
            'full_license_clearance': False, 'distribution_authorized': False}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--expected', required=True, type=Path)
    parser.add_argument('--actual', required=True, type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(verify(json.loads(args.expected.read_text(encoding='utf-8')), json.loads(args.actual.read_text(encoding='utf-8')))))
    except (OSError, ValueError, KeyError, TypeError) as exc:
        print('BLOCKED: ' + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
