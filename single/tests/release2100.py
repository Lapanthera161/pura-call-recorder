"""Run with python single/tests/release2100.py <preview assets> [archived preview source root]."""
from hashlib import sha256
from pathlib import Path
import re
import subprocess
import tempfile
import io
import sys
import zipfile


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def verify(assets, root):
    # // TEST: ship the exact signed APK and Windows ZIP checked on the C10.
    base = 'https://github.com/Lapanthera161/pura-call-recorder/releases/'
    apk = 'Pura-2.1.0.apk'
    win = 'PuraStart-2.1.0-Windows-x64.zip'
    source = 'spake2-android-2.2.1-source.zip'
    sums = 'SHA256SUMS.txt'
    assert {f.name for f in assets.iterdir()} == {apk, win, source, sums}
    assert digest(assets / apk) == 'fe2254855d19192d5fc95c5a8b50c106352b1303e134a4975004c4cd85b67dc9'
    assert digest(assets / win) == 'b45359942aff50443706aee7612747ad53513eb767e2a08af8739808f95796a0'
    checks = (assets / sums).read_text('utf-8').splitlines()
    assert len(checks) == 3 and set(checks) == {digest(assets / f) + '  ' + f for f in (apk, win, source)}
    with zipfile.ZipFile(assets / win) as z:
        assert not z.testzip() and len(z.namelist()) == 4
        exe = z.read('PuraStart.exe')
        assert digest(assets / apk).encode('utf-16le') in exe
        assert 'via=usb; if /system/bin/setsid'.encode('utf-16le') in exe
        inner = z.read(sums).decode('utf-8-sig').splitlines()
        assert len(inner) == 3 and set(inner) == {
            sha256(z.read(f)).hexdigest() + '  ' + f for f in z.namelist() if f != sums
        }
    with zipfile.ZipFile(assets / apk) as z:
        dex = z.read('classes.dex')
        assert b'via=wifi; if /system/bin/setsid' in dex and b'PURA_START=$via-$runner' in dex
    with zipfile.ZipFile(assets / source) as z:
        assert not z.testzip() and any('/spake2-c/' in f for f in z.namelist())
        assert z.read('Pura-Wifi.txt') == (root / 'notices/Pura-Wifi.txt').read_bytes()
        assert b'/tree/v2.1.0' in z.read('BUILD-RU.txt')

    # // TEST: the preview must not send testers to the stable APK by default.
    for file in ('README.md', 'VERSIONS.md', 'single/README.md'):
        text = (root / file).read_text('utf-8')
        assert base + 'tag/v2.1.0' in text and '2100' in text, file
        for path in re.findall(r'(?:\]\(|<img src=")([^"\s)#]+)', text):
            if not path.startswith('https://'):
                assert (root / file).parent.joinpath(path).exists(), (file, path)
    readme = (root / 'README.md').read_text('utf-8')
    assert readme.startswith('# Pura Запись 2.1.0') and 'Pre-release' in readme
    for name in (apk, win, sums):
        assert base + 'download/v2.1.0/' + name in readme.split('## ', 1)[0], name
    assert 'setsid' in readme and 'nohup' in readme and '2.0.0' in readme
    print('PASS: 2100 preview links, C10 binaries, launchers, sources and checksums')


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Run without -O')
    # // TEST: check preview links against the original 2100 tree even after promotion.
    if len(sys.argv) > 2:
        verify(Path(sys.argv[1]), Path(sys.argv[2]))
    else:
        with tempfile.TemporaryDirectory() as folder:
            data = subprocess.check_output(
                ['git', 'archive', '--format=zip', '4cae52b99b7d952661fd8beae2cce9183e0f3ea5'],
                cwd=Path(__file__).resolve().parents[2])
            with zipfile.ZipFile(io.BytesIO(data)) as archive:
                archive.extractall(folder)
            verify(Path(sys.argv[1]), Path(folder))
