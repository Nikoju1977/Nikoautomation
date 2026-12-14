#!/usr/bin/env python3
"""Read-only APK evidence inventory. Never grants distribution clearance."""
import argparse
import hashlib
import io
import json
import zipfile
from pathlib import Path

MAX_NESTED = 64 * 1024 * 1024
MAX_DEPTH = 4

def inventory(archive, prefix="", depth=0):
    entries, gaps = [], []
    seen = set()
    for item in archive.infolist():
        if item.is_dir():
            continue
        name = prefix + item.filename
        if item.filename in seen:
            gaps.append({"path": name, "reason": "duplicate archive entry"})
            continue
        seen.add(item.filename)
        lower = item.filename.lower()
        nested = lower.endswith((".zip", ".whl", ".jar", ".aar", ".imy"))
        native = lower.endswith(".so")
        notice = any(x in lower.rsplit("/", 1)[-1] for x in ("license", "notice", "copying"))
        metadata = lower.endswith(("/metadata", "/pkg-info", ".pom"))
        if not (nested or native or notice or metadata):
            continue
        h = hashlib.sha256()
        with archive.open(item) as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                h.update(chunk)
        entries.append({"path": name, "bytes": item.file_size, "sha256": h.hexdigest(),
                        "kind": "archive" if nested else "native" if native else "notice" if notice else "metadata"})
        if native:
            gaps.append({"path": name, "reason": "ELF dependencies and provenance require review"})
        if metadata:
            gaps.append({"path": name, "reason": "resolve upstream license texts and inheritance"})
        if nested:
            if depth >= MAX_DEPTH or item.file_size > MAX_NESTED:
                gaps.append({"path": name, "reason": "nested archive exceeds inspection limit"})
                continue
            try:
                with zipfile.ZipFile(io.BytesIO(archive.read(item))) as child:
                    e, g = inventory(child, name + "!/", depth + 1)
                    entries.extend(e)
                    gaps.extend(g)
            except (zipfile.BadZipFile, RuntimeError, OSError) as exc:
                gaps.append({"path": name, "reason": "nested archive unreadable: " + str(exc)})
    return entries, gaps

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    with zipfile.ZipFile(args.apk) as archive:
        entries, gaps = inventory(archive)
    print(json.dumps({"entries": entries, "review_required": gaps,
                      "full_license_clearance": False, "distribution_authorized": False}, indent=2))
if __name__ == "__main__":
    main()
