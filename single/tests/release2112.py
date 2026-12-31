"""Verify the 2112 distribution. Run with python single/tests/release2112.py ASSETS [DOCS]."""
from hashlib import sha256
from pathlib import Path
import re
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[2]
BASE = "https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.1.1/"
APK = "Pura-2.1.1.apk"
ZIP = "PuraStart-2.1.1-Windows-x64.zip"
SRC = "spake2-android-2.2.1-source.zip"
SUMS = "SHA256SUMS.txt"
PDF = {f"Pura-2.1.1-Setup-{lang}.pdf" for lang in ("RU", "EN")}
PINS = {
    APK: "349ed2af8b8f89d66c5bc8948e246ae1ff3e32626b1bea1ed037579c221e2110",
    ZIP: "0ff8865b5e1d0cafb31863a52e64c15ff917e134766fb3208d3edf305fbb34f9",
    SRC: "0d387605fcd7d33bf2fbd22fddc2764376f1021d37df61cfa01c95d502ec3f57",
}


def verify(assets, docs):
    # // TEST: keep the exact phone-tested binaries and the optional desktop update check.
    for name, pin in PINS.items():
        assert sha256((assets / name).read_bytes()).hexdigest() == pin, name
    with zipfile.ZipFile(assets / APK) as package:
        assert package.testzip() is None
        for notice in ("Shizuku-API-MIT.txt", "Shizuku-Apache-2.0.txt", "Pura-Wifi.txt"):
            assert package.read(notice) == (ROOT / "notices" / notice).read_bytes()
        dex = package.read("classes.dex")
        for item in (b"enable_record_auto_key", b"IShizukuServiceConnection", b"CREATED", b"REMOVED"):
            assert item in dex, item
    with zipfile.ZipFile(assets / ZIP) as bundle:
        assert bundle.testzip() is None and len(bundle.namelist()) == 4
        assert sorted(bundle.read(SUMS).decode("utf-8-sig").splitlines()) == sorted(
            sha256(bundle.read(n)).hexdigest() + "  " + n for n in bundle.namelist() if n != SUMS)
        exe = bundle.read("PuraStart.exe")
        for item in (PINS[APK], "При запуске раз в сутки", "Once a day at startup",
                     "https://api.github.com/repos/Lapanthera161/pura-call-recorder/releases/latest"):
            assert item.encode("utf-16le") in exe, item
    with zipfile.ZipFile(assets / SRC) as sources:
        assert sources.testzip() is None and any("/spake2-c/" in n for n in sources.namelist())
        assert sources.read("Pura-Wifi.txt") == (ROOT / "notices/Pura-Wifi.txt").read_bytes()
        # // TEST: instructions inside the source archive must target the same release.
        assert b"/tree/v2.1.1" in sources.read("BUILD-RU.txt")
    # // TEST: About in the already signed app links to 2.1.0. Publish the new guides separately.
    assert 'GUIDE="2.1.0"' in (ROOT / "single/src/Session.java").read_text("utf8")
    for doc in docs:
        for name in ("README.md", "README.en.md", "VERSIONS.md", "TEST.md"):
            content = (doc / name).read_text("utf8")
            assert "2112" in content and "2.1.1" in content, name
            if name.startswith("README"):
                assert "2112" in content.splitlines()[0], name
                for term in ("Mate 80 Pro", "nova", "enable_record_auto_key", "Shizuku-API",
                             "MIT", "Apache", "2.1.0", "thedjchi", "RikkaW"):
                    assert term in content, (name, term)
                for item in (APK, ZIP, SUMS, *PDF):
                    assert BASE + item in content, (name, item)
            for path in re.findall(r'(?:\]\(|<img src=")([^"\s)#]+)', content):
                if not path.startswith("https://"):
                    assert (doc / path).exists(), (name, path)
        for name in PDF:
            data = (assets / name).read_bytes()
            assert data.startswith(b"%PDF-") and data == (doc / "docs" / name).read_bytes()
        report = (doc / "TEST.md").read_text("utf8")
        assert all(PINS[n] in report for n in (APK, ZIP))
    payload = set(PINS) | PDF
    assert {p.name for p in assets.iterdir()} == payload | {SUMS}
    assert sorted((assets / SUMS).read_text("utf8").splitlines()) == sorted(
        sha256((assets / n).read_bytes()).hexdigest() + "  " + n for n in payload)
    print("PASS: 2112 APK, notices, Pura Start updates, Wi-Fi source, PDF, links, SHA-256")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O")
    verify(Path(sys.argv[1]), [ROOT, *map(Path, sys.argv[2:])])
