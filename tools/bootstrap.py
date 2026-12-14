#!/usr/bin/env python3
"""Download pinned native runtime/models needed to build the APK. No user data."""
import hashlib
import io
import pathlib
import tarfile
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]


def fetch(relative, url, sha256, member=None):
    destination = ROOT / relative
    if destination.exists() and hashlib.sha256(destination.read_bytes()).hexdigest() == sha256:
        print(f"Verified {relative}")
        return
    destination.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "LiveLingo-build/1.0"})
    with urllib.request.urlopen(request, timeout=120) as response:
        payload = response.read()
    if member:
        with tarfile.open(fileobj=io.BytesIO(payload), mode="r:bz2") as archive:
            # Read an exact member; never extract archive paths onto the filesystem.
            payload = archive.extractfile(member).read()
    if hashlib.sha256(payload).hexdigest() != sha256:
        raise RuntimeError(f"Checksum mismatch: {relative}")
    temporary = destination.with_suffix(destination.suffix + ".part")
    temporary.write_bytes(payload)
    temporary.replace(destination)
    print(f"Downloaded and verified {relative}")


if __name__ == "__main__":
    base = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
    fetch("app/libs/sherpa-onnx-1.12.20.aar", base + "v1.12.20/sherpa-onnx-1.12.20.aar",
          "e3905b1258b577d8d374db798618602ceaaff5805cbf9b356ab25267cd98144d")
    fetch("app/src/main/assets/silero_vad.onnx", base + "asr-models/silero_vad.onnx",
          "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6")
    fetch("app/src/main/assets/speaker-segmentation.onnx",
          base + "speaker-segmentation-models/sherpa-onnx-pyannote-segmentation-3-0.tar.bz2",
          "d582f4b4c6b48205de7e0643c57df0df5615a3c176189be3fc461e9d18827b5d",
          "sherpa-onnx-pyannote-segmentation-3-0/model.int8.onnx")
    fetch("app/src/main/assets/nemo_en_titanet_small.onnx",
          base + "speaker-recongition-models/nemo_en_titanet_small.onnx",
          "ad4a1802485d8b34c722d2a9d04249662f2ece5d28a7a039063ca22f515a789e")
