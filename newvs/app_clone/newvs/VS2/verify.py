from pathlib import Path
import zipfile,struct,re,hashlib
from os import chdir
chdir(Path(__file__).resolve().parent)
def inventory(path):
    names=set()
    with zipfile.ZipFile(path) as z:
        assert z.testzip() is None
        for name in z.namelist():
            if not re.fullmatch(r'classes\d*\.dex',name): continue
            d=z.read(name)
            def u(i):return struct.unpack_from('<I',d,i)[0]
            for i in range(u(96)):
                idx=u(u(100)+32*i)
                s=u(u(60)+4*u(u(68)+4*idx))
                while d[s]&128:s+=1
                names.add(d[s+1:d.index(b'\0',s+1)])
        assets={n:hashlib.sha256(z.read(n)).digest() for n in z.namelist() if n.startswith('assets/') and not n.endswith('/')}
        return names,assets
before,assets=inventory('../DataloggerSSALAB.apk')
after,newassets=inventory('out/Human-Activity-VS2.apk')
print('Classes:',len(before),'->',len(after),'missing:',len(before-after),'added:',len(after-before))
print('Assets unchanged:',assets==newassets,len(assets))
assert before<=after and b'Lcom/ssalab/extra/Studio;' in after
assert all(newassets.get(n)==v for n,v in assets.items())
