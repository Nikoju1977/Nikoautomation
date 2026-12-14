"""Resolve Maven license declarations from a local repository, not legal clearance."""
from pathlib import Path
import xml.etree.ElementTree as ET
import re

def resolve(repo, group, artifact, version, seen=None):
    seen = set() if seen is None else seen
    key = (group, artifact, version)
    if key in seen or len(seen) >= 32:
        raise ValueError("Parent cycle or depth limit")
    if not all(re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.+-]*", x or "") and ".." not in x for x in key):
        raise ValueError("Unresolved or unsafe Maven coordinate")
    seen.add(key)
    root = Path(repo).resolve()
    path = (root / group.replace(".", "/") / artifact / version / (artifact + "-" + version + ".pom")).resolve()
    if not path.is_relative_to(root):
        raise ValueError("POM outside repository")
    node = ET.parse(path).getroot()
    for element in node.iter():
        element.tag = element.tag.rsplit("}", 1)[-1]
    licenses = [{"name": x.findtext("name"), "url": x.findtext("url")} for x in node.findall("licenses/license")]
    if licenses:
        return {"declared_by": key, "licenses": licenses, "requires_text_review": True}
    parent = node.find("parent")
    if parent is None:
        return {"declared_by": key, "licenses": [], "requires_text_review": True}
    return resolve(root, parent.findtext("groupId"), parent.findtext("artifactId"), parent.findtext("version"), seen)
