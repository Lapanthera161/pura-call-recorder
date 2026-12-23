"""Use unmodified classes.jar from pinned Shizuku API AARs on Maven Central."""
import hashlib
import io
from pathlib import Path
from urllib.request import urlopen
import zipfile

VERSION = '13.1.5'
SHA256 = {
    'aidl': '33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963',
    'api': '4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b',
    'provider': 'b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3',
    'shared': '4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635',
}
lib = Path(__file__).resolve().parent / 'lib'
lib.mkdir(exist_ok=True)
if {p.stem for p in lib.glob('*.jar')} - SHA256.keys():
    raise SystemExit('Unexpected JAR in lib')
for name, digest in SHA256.items():
    path = f'{name}/{VERSION}/{name}-{VERSION}.aar'
    with urlopen('https://repo.maven.apache.org/maven2/dev/rikka/shizuku/' + path, timeout=30) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise SystemExit(f'Unexpected SHA-256 for {name}')
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        (lib / (name + '.jar')).write_bytes(archive.read('classes.jar'))
