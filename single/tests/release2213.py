"""Verify the public 2.2.1 bundle before publishing. Pass ASSETS [DOCS ...]."""
from hashlib import sha256
from pathlib import Path
import re
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[2]
BASE = "https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.1/"
APK = "Pura-2.2.1.apk"
ZIP = "PuraStart-2.2.1-Windows-x64.zip"
SRC = "spake2-android-2.2.1-source.zip"
SUMS = "SHA256SUMS.txt"
CREDITS = "Pura-2.2.1-Notices.zip"
PDF = {f"Pura-2.2.1-Setup-{lang}.pdf" for lang in ("RU", "EN")}
PINS = {
    APK: "12032d3e028d39507e4840257243f0f84571079775c73dc1286b49302c35a19a",
    ZIP: "911c0c473998bb344ced404a4aa53c6160b693370408b1eda409d1eef076ccc2",
}


def digest(path):
    h = sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            h.update(chunk)
    return h.hexdigest()


def verify(assets, docs):
    # // TEST: ship only the tested pair. No development recordings or extra files.
    payload = set(PINS) | PDF | {SRC, CREDITS, 'LICENSE.txt'}
    assert {p.name for p in assets.iterdir()} == payload | {SUMS}, "release files"
    checksums = {n: digest(assets / n) for n in payload}
    assert all(checksums[n] == pin for n, pin in PINS.items())
    assert sorted((assets / SUMS).read_text('utf8').splitlines()) == sorted(
        h + '  ' + n for n, h in checksums.items())
    terms = (ROOT / 'LICENSE').read_bytes()
    assert terms == (assets / 'LICENSE.txt').read_bytes()
    notices = {p.name: p.read_bytes() for p in (ROOT / 'notices').glob('*.txt')}
    assert {'GigaAM-LICENSE.txt', 'pyannote-LICENSE.txt', 'Speech-Components.txt',
            'ONNXRuntime-MIT.txt', 'Pura-Wifi.txt'} <= notices.keys()
    with zipfile.ZipFile(assets / CREDITS) as z, zipfile.ZipFile(assets / APK) as package:
        assert package.testzip() is None and z.testzip() is None
        assert set(z.namelist()) == set(notices) | {'LICENSE.txt'}
        assert z.read('LICENSE.txt') == terms
        for n, contents in notices.items():
            assert z.read(n) == package.read(n) == contents, n
        assert "classes2.dex" not in package.namelist()
        assert {n for n in package.namelist() if n.startswith('assets/speech/')} == {
            'assets/speech/' + n for n in ('giga.onnx', 'segment.onnx', 'voice.onnx', 'tokens.txt')}
    with zipfile.ZipFile(assets / ZIP) as z:
        assert z.testzip() is None and len(z.namelist()) == 4
        assert sorted(z.read(SUMS).decode("utf-8-sig").splitlines()) == sorted(
            sha256(z.read(n)).hexdigest() + "  " + n for n in z.namelist() if n != SUMS)
        exe = z.read("PuraStart.exe")
        for item in (PINS[APK], "Скачивать автоматически",
                     "https://api.github.com/repos/Lapanthera161/pura-call-recorder/releases/latest"):
            assert item.encode("utf-16le") in exe, item
    with zipfile.ZipFile(assets / SRC) as z:
        assert z.testzip() is None and any("/spake2-c/" in n for n in z.namelist())
        assert z.read("Pura-Wifi.txt") == notices['Pura-Wifi.txt']
        assert b"/tree/v2.2.1" in z.read("BUILD-RU.txt")
    # // TEST: prevent old helper links and missing permissions in either language.
    for doc in docs:
        assert (doc / 'LICENSE').read_text('utf8') == (ROOT / 'LICENSE').read_text('utf8')
        for n in ("README.md", "README.en.md", "VERSIONS.md", "TEST.md"):
            content = (doc / n).read_text("utf8")
            assert "2213" in content and "2.2.1" in content, n
            if n.startswith("README"):
                assert "2213" in content.splitlines()[0], n
                for term in ("Mate 80 Pro", "nova", "enable_record_auto_key", "Shizuku-API",
                             "MIT", "Apache", "GigaAM", "thedjchi", "RikkaW", "](LICENSE)"):
                    assert term in content, (n, term)
                # // TEST: readers can locate both actions, including on an older test build.
                labels = ("Текст → Начать расшифровку", "Настройки → Мой голос", "Конспект") if n == "README.md" else ("Text → Start transcription", "Settings → My voice", "Summary")
                assert all(label in content for label in (*labels, "2210", "2212")), n
                for item in (APK, ZIP, SUMS, SRC, CREDITS, *PDF):
                    assert BASE + item in content, (n, item)
            for path in re.findall(r'(?:\]\(|<img src=")([^"\s)#]+)', content):
                if not path.startswith("https://"):
                    assert (doc / path).exists(), (n, path)
        for n in PDF:
            data = (assets / n).read_bytes()
            assert data.startswith(b"%PDF-") and data == (doc / "docs" / n).read_bytes()
        report = (doc / "TEST.md").read_text("utf8")
        assert all(pin in report for pin in PINS.values())
    print("PASS: 2213 tested pair, models, notices, Wi-Fi source, PDF, links, SHA-256")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O")
    verify(Path(sys.argv[1]), [ROOT, *map(Path, sys.argv[2:])])
