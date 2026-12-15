#!/usr/bin/env python3
"""Compile the bootstrap and merge the original project-owned class files reproducibly."""
import base64, hashlib, io, json, pathlib, struct, subprocess, tempfile, zipfile
ROOT = pathlib.Path(__file__).resolve().parents[1]
VERSION = '0.1.0-alpha.1'
LEGACY = {
    'amarite': ('bea383fd88ca58dcfb2bc704eb8417c9e71846832527ae4eacdcef9d44e17c9a', {'AmariteBridge.class','AmariteBridge$State.class'}),
    'invictus': ('798b29134a7becfb5da79eb8443dea810bf4f36dddc00b0896b66613c24bfb5f', {'InvictusBridge.class','InvictusBridge$Api.class'}),
}
PACKAGE = 'dev/hafiz/cpvp/'

def major(data):
    assert data[:4] == b'\xca\xfe\xba\xbe', 'not a class file'
    return struct.unpack('>H', data[6:8])[0]

def main():
    entries = {}
    with tempfile.TemporaryDirectory() as td:
        tmp = pathlib.Path(td)
        api, classes = tmp/'api', tmp/'classes'
        api.mkdir(); classes.mkdir()
        subprocess.run(['javac','--release','17','-d',str(api),*map(str,sorted((ROOT/'compile-api').rglob('*.java')))],check=True)
        subprocess.run(['javac','--release','17','-cp',str(api),'-d',str(classes),*map(str,sorted((ROOT/'src/main/java').rglob('*.java')))],check=True)
        for p in classes.rglob('*.class'):
            entries[p.relative_to(classes).as_posix()] = p.read_bytes()
    for name,(sha,expected) in LEGACY.items():
        raw = base64.b64decode(b''.join((ROOT/f'legacy/{name}.jar.b64').read_bytes().split()),validate=True)
        assert hashlib.sha256(raw).hexdigest()==sha, f'{name}: original JAR SHA-256 mismatch'
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            found={n for n in z.namelist() if n.endswith('.class')}
            assert found=={PACKAGE+n for n in expected},f'{name}: unexpected classes'
            for n in found:
                assert n not in entries, f'duplicate class: {n}'
                entries[n]=z.read(n)
    metadata=(ROOT/'src/main/resources/fabric.mod.json').read_bytes()
    m=json.loads(metadata)
    assert m['id']=='cpvp_bridge' and m['version']==VERSION
    assert m['entrypoints']['main']==['dev.hafiz.cpvp.CPvPBridge']
    assert set(m['breaks'])=={'cpvp_amarite_bridge','cpvp_invictus_bridge'}
    assert len(entries)==5 and all(n.startswith(PACKAGE) and major(d)==61 for n,d in entries.items()),'unexpected classes or Java version'
    entries['fabric.mod.json']=metadata
    entries['META-INF/MANIFEST.MF']=b'Manifest-Version: 1.0\r\n\r\n'
    output=ROOT/'build/libs'/f'CPvP-Bridge-{VERSION}.jar'
    output.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(output,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
        for n,data in sorted(entries.items()):
            info=zipfile.ZipInfo(n,(1980,1,1,0,0,0)); info.compress_type=zipfile.ZIP_DEFLATED
            info.external_attr=0o100644<<16; z.writestr(info,data,compresslevel=9)
    with zipfile.ZipFile(output) as z:
        assert z.testzip() is None and set(z.namelist())==set(entries)
    print(f'Built {output.name}; sha256={hashlib.sha256(output.read_bytes()).hexdigest()}')

if __name__=='__main__': main()
