"""Run with python single/tests/release2000.py <unpacked GitHub assets> [documentation root]."""
# // TEST: check stable links and the actual tested binaries, including the nested Windows helper.
import hashlib
from pathlib import Path
import re
import sys
import zipfile


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify(assets, root):
    base = 'https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.0.0/'
    apk = 'Pura-2.0.0.apk'
    win = 'PuraStart-2.0.0-Windows-x64.zip'
    pdf = 'Pura-2.0.0-Setup-RU.pdf'
    spake = 'spake2-android-2.2.1-source.zip'
    readme = (root / 'README.md').read_text('utf-8')
    for name in (apk, win, pdf, 'SHA256SUMS.txt'):
        assert base + name in readme, name
    for term in ('четыре точки → Настройки', 'Сведения → Все записи номера',
                 'Только зарядка', 'Huawei PC Manager', 'MatePad Mini с HarmonyOS 7'):
        assert term in readme, term
    for name in ('README.md', 'VERSIONS.md', 'TEST.md'):
        text = (root / name).read_text('utf-8')
        assert '2.0.0' in text and '2000' in text
        for path in re.findall(r'(?:\]\(|<img src=")([^"\s)#]+)', text):
            if not path.startswith('https://'):
                assert (root / path).exists(), (name, path)
    assert digest(assets / apk) == 'a8c3d381ee927c104c319f909a2570a69e2f8b065d98e4c71d7009684fdcede4'
    assert digest(assets / win) == '6b2222728e4ff593ba195801fbbf766f72c658a20eec7fd8737b53c293fda688'
    assert digest(root / 'docs' / pdf) == digest(assets / pdf)
    with zipfile.ZipFile(assets / win) as z:
        assert not z.testzip() and len(z.namelist()) == 4
        exe = z.read('PuraStart.exe')
        assert digest(assets / apk).encode('utf-16le') in exe.lower()
        for line in z.read('SHA256SUMS.txt').decode('utf-8-sig').splitlines():
            sha, name = line.split(None, 1)
            assert hashlib.sha256(z.read(name)).hexdigest() == sha
    with zipfile.ZipFile(assets / spake) as z:
        assert not z.testzip() and b'v2.0.0' in z.read('BUILD-RU.txt')
        assert any('/spake2-c/' in name for name in z.namelist())
    sums = (assets / 'SHA256SUMS.txt').read_text('utf-8').splitlines()
    assert len(sums) == 4 and set(sums) == {digest(assets / n) + '  ' + n for n in (apk, win, pdf, spake)}
    assert {f.name for f in assets.iterdir()} == {apk, win, pdf, spake, 'SHA256SUMS.txt'}
    print('PASS: 2000 release, documentation, exact binaries, sources and checksums')


if __name__ == '__main__':
    verify(Path(sys.argv[1]), Path(sys.argv[2]) if len(sys.argv) > 2 else Path.cwd())
