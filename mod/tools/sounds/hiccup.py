"""짠 딸꾹질 소리: 녹음(ElevenLabs로 만든 mp3 세 개, tools/sounds/recorded/hiccup_*.mp3)을 게임용 ogg 로 다듬는다.

- 모노로 합친다 (머리 위치에서 나는 소리라 Minecraft 는 모노여야 거리·방향이 들린다)
- 앞뒤 무음·잔향을 잘라 바로 "딸꾹" 하게 하고, 시작과 끝은 짧게 줄여 딸깍 소리 없이 닫는다
- 세 소리의 최대 음량을 같게(-3 dBFS, 예전 합성 딸꾹질과 같은 크기) 맞춘다
게임은 sounds.json 의 jjan_hiccup 에 넣은 세 개 중 하나를 무작위로 튼다.

    python3 tools/sounds/hiccup.py   # src/main/resources/assets/newyearcountdown/sounds/jjan_hiccup_{1,2,3}.ogg (ffmpeg 필요)
"""
import glob
import os
import subprocess
import numpy as np
from clock import SR, OUT, HERE, write_ogg

PEAK_DB = -3.0
GATE_DB = -30.0      # 최대보다 이만큼 작으면 잔향·잡음으로 본다 (몸통은 0~-25, 꼬리는 -35~-45)
PRE, TAIL = 0.02, 0.04     # 소리 앞·뒤에 남길 시간 (초)
FADE_IN, FADE_OUT = 0.005, 0.03


def load(path):
    """mp3 → 모노 float (SR)."""
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype=np.float32).astype(np.float64)


def tidy(y):
    gate = 10 ** (GATE_DB / 20) * np.max(np.abs(y))
    loud = np.nonzero(np.abs(y) > gate)[0]
    a = max(0, loud[0] - int(PRE * SR))
    b = min(len(y), loud[-1] + int(TAIL * SR))
    y = y[a:b].copy()
    fi, fo = int(FADE_IN * SR), int(FADE_OUT * SR)
    y[:fi] *= np.linspace(0, 1, fi)
    y[-fo:] *= np.linspace(1, 0, fo)
    return y * (10 ** (PEAK_DB / 20) / np.max(np.abs(y)))


if __name__ == '__main__':
    files = sorted(glob.glob(os.path.join(HERE, 'recorded', 'hiccup_*.mp3')))
    for i, path in enumerate(files, 1):
        y = tidy(load(path))
        out = os.path.join(OUT, 'jjan_hiccup_%d.ogg' % i)
        write_ogg(y, out)
        print('%s -> %s (%.3fs)' % (os.path.basename(path), os.path.basename(out), len(y) / SR))
