"""실제 인코더의 시각 변환과 2배 해상도 설정으로 대표 프레임을 검사한다."""
import sys
import wave
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "replay"))
import encode
import numpy as np

preview = encode.ROOT / "preview"
preview.mkdir(exist_ok=True)
for game, shots in {
    "crash": [1.5, 26, 46.6, 54, 72],
    "pinball": [3, 19, 37.7, 46, 78],
    "seotda": [1.5, 25, 61, 73, 82],
}.items():
    m = encode.adj[game]
    encode.preload(game)
    with wave.open(str(encode.HERE / (game + ".wav")), "rb") as track:
        assert track.getframerate() == 44100
        assert track.getnframes() == track.getframerate() * m["duration"]
    for t in shots:
        source = float(np.interp(t, m.get("dst", m["starts"]), m.get("src", m["starts"])))
        img = encode.make(game, source, aa=2)
        assert img.size == (1280, 720) and np.asarray(img).std() > 5
        img.save(preview / f"{game}-{t}.png")
    print(game, m["duration"], "초, 음원 및 장면 5개 확인")
