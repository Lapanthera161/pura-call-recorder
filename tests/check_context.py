from pathlib import Path
src=(Path(__file__).parent.parent/'src'/'AudioWorker.java').read_text(encoding="utf-8")
# TEST: only use the shell process own identity and check its actual package UID.
assert "android.os.Process.myUid()" in src and "getApplicationInfo(shell" in src and "getAttributionSource()" in src
assert "MediaRecorder.AudioSource.VOICE_CALL" in src and "AudioSource.MIC" not in src
print("PASS: verified audio client identity and source")
