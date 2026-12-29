"""Download pinned Android libraries for local TLS pairing. Preserve their notices."""
from pathlib import Path
from urllib.request import urlopen
from concurrent.futures import ThreadPoolExecutor
from zipfile import ZipFile, ZIP_DEFLATED
from hashlib import sha256
import sys, io
out=Path(sys.argv[1])
cache=out.parent/'deps'
cache.mkdir(exist_ok=True)
maven='https://repo.maven.apache.org/maven2/'
jit='https://jitpack.io/com/github/MuntashirAkon/'
artifacts={
 'libadb':(jit+'libadb-android/3.1.1/libadb-android-3.1.1.aar','e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58'),
 'spake':(jit+'spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar','8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb'),
 'conscrypt':(maven+'org/conscrypt/conscrypt-android/2.5.3/conscrypt-android-2.5.3.aar','551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1'),
 'bc':(maven+'org/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar','0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e')
}
def download(name):
    url,digest=artifacts[name]
    target=cache/url.split('/')[-1]
    if not target.exists():
        with urlopen(url,timeout=45) as src:
            data=src.read()
    else:data=target.read_bytes()
    if sha256(data).hexdigest()!=digest:raise ValueError(name)
    if not target.exists():target.write_bytes(data)
    if url.endswith('.aar'):
        with ZipFile(io.BytesIO(data)) as archive:
            for n in archive.namelist():
                if n.startswith('jni/') and n.endswith('.so'):
                    f=out/'lib'/Path(n).parent.name/Path(n).name
                    f.parent.mkdir(exist_ok=True,parents=True)
                    f.write_bytes(archive.read(n))
            data=archive.read('classes.jar')
    (out/(name+'.jar')).write_bytes(data)
if len(sys.argv)==2:
    with ThreadPoolExecutor(4) as pool:list(pool.map(download,artifacts))
else:
    with ZipFile(out/'unsigned.apk','a',ZIP_DEFLATED) as z:
        for lib in sorted((out/'lib').glob('*/*.so')):z.write(lib,lib.relative_to(out).as_posix())
        for dex in sorted(out.glob('classes*.dex')):z.write(dex,dex.name)
        for notice in sorted(Path('notices').glob('*.txt')):z.write(notice,notice.name)
