"""산타 모자의 그림 (모양은 client/SantaHatModel.java 가 만든다). 사람 스킨과 어울리게 점이 굵다 (한 점 = 머리 픽셀의 절반).

fluff.png  32 x 32: 흰 테와 방울. 사방으로 이어진다.
cloth.png  64 x 32: 붉은 천 (가로 = 둘레, 세로 = 테에서 방울까지).

    python tools/modelgen/santa_hat.py
"""
import os
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'newyearcountdown', 'textures', 'entity', 'santa_hat')


def soft(rng, w, h):
    """이웃과 이어지는 얼룩 (0..1)."""
    a = rng.random((h, w))
    b = (a * 2 + np.roll(a, 1, 0) + np.roll(a, -1, 0) + np.roll(a, 1, 1) + np.roll(a, -1, 1)) / 6
    return (b - b.min()) / (b.max() - b.min())


def paint(tones, pick):
    img = np.zeros(pick.shape + (4,), np.uint8)
    img[..., :3] = np.array(tones, np.uint8)[pick]
    img[..., 3] = 255
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    rng = np.random.default_rng(24)
    white = [(226, 232, 242), (240, 244, 250), (250, 251, 254), (255, 255, 255)]
    pick = np.clip((soft(rng, 32, 32) * 4).astype(int), 0, 3)
    Image.fromarray(paint(white, pick), 'RGBA').save(os.path.join(OUT, 'fluff.png'))
    n = soft(rng, 64, 32)
    red = [(186, 24, 36), (200, 30, 42), (212, 38, 48)]
    pick = np.digitize(n, [0.30, 0.72])
    pick[:4] = 0                                    # 테 바로 위는 그늘
    Image.fromarray(paint(red, pick), 'RGBA').save(os.path.join(OUT, 'cloth.png'))


if __name__ == '__main__':
    main()
    print('santa_hat')
