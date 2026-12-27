import hashlib, json, pathlib, shutil, struct, sys, zlib, zipfile
from pathlib import Path
src=Path(__file__).parent
out=Path(sys.argv[1])
npm=Path(sys.argv[2])
apk=Path(sys.argv[3])
def check(p,h):
    assert hashlib.sha256(p.read_bytes()).hexdigest()==h, f"SHA-256 mismatch: {p}"
check(apk,"bbd010423aec5253f23439fdd09ffb21ad3f7cd0f2467483609e0ff1c483e198")
out.mkdir(parents=True,exist_ok=True)
for name in ("index.html","styles.css","app.mjs","manifest.webmanifest","sw.js"):
    shutil.copyfile(src/name,out/name)
with zipfile.ZipFile(apk) as z:
    (out/"reference.bin").write_bytes(z.read("assets/reference.bin"))
check(out/"reference.bin","452c76cba3a4b9fabf5af65a45e035b7b0302fe261187acdf80a006285fc1619")
vendor=out/"vendor"
vendor.mkdir(exist_ok=True)
for name in ["ort.wasm.min.mjs","ort-wasm-simd-threaded.mjs","ort-wasm-simd-threaded.wasm"]:
    shutil.copyfile(npm/"dist"/name,vendor/name)
for name in ("LICENSE","LICENSE.txt","ThirdPartyNotices.txt","README.md"):
    if (npm/name).is_file(): shutil.copyfile(npm/name,vendor/name)
def icon(n):
    def chunk(t,x):return struct.pack(">I",len(x))+t+x+struct.pack(">I",zlib.crc32(t+x)&0xffffffff)
    rows=[]
    for y in range(n):
        row=bytearray()
        for x in range(n):
            u,v=x/n,y/n
            line=(.28<u<.38 and .24<v<.76) or (.62<u<.72 and .24<v<.76) or (.34<u<.66 and abs(v-(.24+(u-.34)*1.6))<.055)
            c=(118,239,210) if line else (17,27,41)
            row.extend(c)
        rows.append(b'\x00'+row)
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack(">IIBBBBB",n,n,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows)))+chunk(b'IEND',b'')
for n in (192,512): (out/f"icon-{n}.png").write_bytes(icon(n))
assets=sorted(p.relative_to(out).as_posix() for p in out.rglob("*") if p.is_file() and p.name not in ("assets.js",))
version=hashlib.sha256(b''.join(hashlib.sha256((out/p).read_bytes()).digest() for p in assets)).hexdigest()[:20]
(out/"assets.js").write_text("self.NIKO_VERSION="+json.dumps(version)+";\nself.NIKO_ASSETS="+json.dumps(assets)+";\n")
print("Packaged",len(assets),"assets. Version",version)
