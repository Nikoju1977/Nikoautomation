#!/usr/bin/env python3
"""Verify byte-exact upstream notices in source and APK (not legal clearance)."""
import argparse, hashlib, json, pathlib, zipfile
def digest(raw):
    return hashlib.sha1(b'blob '+str(len(raw)).encode()+b'\0'+raw).hexdigest()
def check(root, apk=None):
    rows=json.loads((root/'qualification/rc78-upstream-notices.json').read_text())
    for item in rows:
        path=item['path']
        raw=(root/path).read_bytes()
        if digest(raw)!=item['git_blob']:
            raise ValueError('Upstream notice mismatch: '+path)
        if apk:
            asset=path.removeprefix('app/src/main/')
            with zipfile.ZipFile(apk) as z:
                if z.namelist().count(asset)!=1 or z.read(asset)!=raw:
                    raise ValueError('APK notice mismatch: '+asset)
    print(f'PASS: {len(rows)} exact upstream notices'+(' in APK' if apk else ' in sources'))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('--apk',type=pathlib.Path)
    check(pathlib.Path(__file__).resolve().parents[1],p.parse_args().apk)
