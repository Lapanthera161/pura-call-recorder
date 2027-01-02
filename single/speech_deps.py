"""Verify every local attachment. Never ship call audio or test fixtures."""
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile, ZIP_STORED
import sys, os, shutil
folder = Path(os.environ.get("PURA_SPEECH","../pura-asr-trial"))
out = Path(sys.argv[1])
def checked(path, expected):
    digest=sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda:f.read(1024*1024),b""):
            digest.update(chunk)
    if digest.hexdigest()!=expected:
        raise ValueError(f"wrong speech dependency: {path.name}")
    return path

checked(Path(sys.argv[2]),"8910cc238807d86ef550cb1f0b10dd5ed40b35a4ec1a52525f760aede84ead37")
api=checked(folder/"classes.jar","f50069b580d2584fb58b66f37c796adc690d46b239de7720da0d5c9588f2ca1f")
files={
 "lib/arm64-v8a/libonnxruntime.so":("trial/droid/libonnxruntime.so","4d2318b3849abb8862133d3068fc7e807ed8b2671cc6d83657fff2fcb9e1caad"),
 "lib/arm64-v8a/libsherpa-onnx-jni.so":("trial/droid/libsherpa-onnx-jni.so","abbca18d0336eb7964bbe6deb658c1c4006228620de483e58535a9a8b4d96274"),
 "assets/speech/giga.onnx":("trial/giga/model.int8.onnx","f86ebfa0429ced91be6054fc344827e9c6c2572f3c318416cd974b06f66437ec"),
 "assets/speech/tokens.txt":("trial/giga/tokens.txt","17cc514451bcceac9c280068c71502f8448f99e9fb1456b8d0761651fd0392f2"),
 "assets/speech/segment.onnx":("diarization/sherpa-onnx-pyannote-segmentation-3-0/model.onnx","220ad67ca923bef2fa91f2390c786097bf305bceb5e261d4af67b38e938e1079"),
 "assets/speech/voice.onnx":("diarization/nemo_en_titanet_small.onnx","ad4a1802485d8b34c722d2a9d04249662f2ece5d28a7a039063ca22f515a789e")
}
for source,digest in files.values():
    checked(folder/source,digest)
if sys.argv[3:]==["package"]:
    with ZipFile(out/"unsigned.apk","a",ZIP_STORED) as apk:
        for name,(source,_) in files.items():
            apk.write(folder/source,name)
else:
    shutil.copyfile(api,out/"sherpa.jar")
