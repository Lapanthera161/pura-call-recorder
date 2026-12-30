"""Run with python single/tests/release2103.py ASSETS [MAIN_DOCS]."""
from hashlib import sha256
from pathlib import Path
import re
import sys
import zipfile


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def verify(assets, docs):
    # // TEST: verify the exact signed 2103 and the helper bound to it.
    root = Path(__file__).resolve().parents[2]
    base = 'https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.1.0/'
    apk = 'Pura-2.1.0.apk'
    win = 'PuraStart-2.1.0-Windows-x64.zip'
    source = 'spake2-android-2.2.1-source.zip'
    sums = 'SHA256SUMS.txt'
    pdf = ['Pura-2.1.0-Setup-' + lang + '.pdf' for lang in ('RU', 'EN')]
    names = {apk, win, source, *pdf}
    assert {p.name for p in assets.iterdir()} == names | {sums}
    assert digest(assets / apk) == '22286475a6ccb746af955b62c465f995b86e2bf6f5435bfa6cfe050791d65d21'
    assert digest(assets / win) == 'd69b21c304ae595bd1f5f9a90a63401b25099fbcb7247fdf3b549ed11c37d672'
    assert digest(assets / source) == '0cc519809483146b2fe3ba0a83d945d573c495a590eccdb40dee8d907c78e7d8'
    assert sorted((assets / sums).read_text('utf8').splitlines()) == sorted(
        digest(assets / n) + '  ' + n for n in names)
    with zipfile.ZipFile(assets / win) as z:
        assert not z.testzip() and len(z.namelist()) == 4
        assert digest(assets / apk).encode('utf-16le') in z.read('PuraStart.exe')
        assert sorted(z.read(sums).decode('utf-8-sig').splitlines()) == sorted(
            sha256(z.read(n)).hexdigest() + '  ' + n for n in z.namelist() if n != sums)
    with zipfile.ZipFile(assets / source) as z:
        assert not z.testzip() and any('/spake2-c/' in n for n in z.namelist())
        assert z.read('Pura-Wifi.txt') == (root / 'notices/Pura-Wifi.txt').read_bytes()

    # // TEST: About must use the current build's version and active UI language.
    about = (root / 'single/src/About.java').read_text('utf8')
    assert '1.9.0' not in about and 'REPO+UiText.guidePath(Session.NAME)' in about
    assert 'UiText.guideTitle(Session.NAME)' in about
    with zipfile.ZipFile(assets / apk) as z:
        dex = z.read('classes.dex')
        assert b'Pura-1.9.0-Setup' not in dex and b'guidePath' in dex and b'guideTitle' in dex
    for doc in docs:
        for name in pdf:
            assert digest(doc / 'docs' / name) == digest(assets / name)
            assert (assets / name).read_bytes().startswith(b'%PDF-')
        for name in ('README.md', 'README.en.md', 'TEST.md', 'VERSIONS.md'):
            s = (doc / name).read_text('utf8')
            assert '2103' in s and '2.1.0' in s
            if name.startswith('README'):
                assert '2103' in s.splitlines()[0] and 'Pre-release' not in s.splitlines()[0]
                for n in [apk, win, sums, *pdf]:
                    assert base + n in s, (name, n)
            for path in re.findall(r'(?:\]\(|<img src=")([^"\s)#]+)', s):
                if not path.startswith('https://'):
                    assert (doc / path).exists(), (name, path)
        report = (doc / 'TEST.md').read_text('utf8')
        assert all(digest(assets / n) in report for n in (apk, win))
    print('PASS: stable 2103 artifacts, both guides, About, SHA-256, source, local links')


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Run without -O')
    verify(Path(sys.argv[1]), [Path(__file__).resolve().parents[2], *map(Path, sys.argv[2:])])
