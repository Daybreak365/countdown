"""산타 모자의 털과 천 그림 (모양은 client/SantaHatModel.java 가 만든다).

fur.png   64 x (64 * SHELLS): 털을 뿌리부터 끝까지 얇게 썬 그림. 위로 갈수록 가늘어지고 결을 따라 휜다. 이어 붙일 수 있다.
fuzz.png  128 x (128 * 3): 붉은 천의 짧은 보풀을 같은 방식으로 썬 것.
cloth.png 128 x 128: 붉은 천 (가로 = 둘레, 세로 = 테에서 방울까지).

    python tools/modelgen/santa_hat.py
"""
import os
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'newyearcountdown', 'textures', 'entity', 'santa_hat')
SHELLS = 14


def smooth(rng, w, h, cells):
    """이어지는 부드러운 얼룩 (-1..1)."""
    out = np.zeros((h, w))
    ys, xs = np.mgrid[0:h, 0:w]
    for _ in range(10):
        kx, ky = rng.integers(-cells, cells + 1), rng.integers(-cells, cells + 1)
        if kx == 0 and ky == 0:
            continue
        out += np.sin(2 * np.pi * (kx * xs / w + ky * ys / h) + rng.uniform(0, 2 * np.pi))
    return out / max(1e-6, np.abs(out).max())


def shells(rng, w, h, layers, spacing, r0, r1, curl, low):
    """털을 layers 겹으로 썬다: (겹, h, w) 의 밝기(0 = 빈 곳)."""
    clump, fx, fy = smooth(rng, w, h, 3), smooth(rng, w, h, 2), smooth(rng, w, h, 2)
    strands = []
    for cy in np.arange(0, h, spacing):
        for cx in np.arange(0, w, spacing):
            x, y = (cx + rng.uniform(0, spacing)) % w, (cy + rng.uniform(0, spacing)) % h
            i, j = int(y) % h, int(x) % w
            tall = np.clip(low + (1 - low) * (0.55 + 0.45 * clump[i, j]) + rng.uniform(-0.15, 0.15), 0.25, 1.0)
            strands.append((x, y, tall, fx[i, j] * curl + rng.uniform(-0.5, 0.5), fy[i, j] * curl + rng.uniform(-0.5, 0.5), rng.uniform(0.93, 1.04)))
    ys, xs = np.mgrid[0:h, 0:w] + 0.5
    out = np.zeros((layers, h, w))
    for k in range(layers):
        t = (k + 0.5) / layers
        best = np.full((h, w), -1.0)
        for x, y, tall, dx, dy, tone in strands:
            if t > tall:
                continue
            u = t / tall
            px, py, r = x + dx * u * u, y + dy * u * u, r0 + (r1 - r0) * u
            ax = np.abs((xs - px + w / 2) % w - w / 2)
            ay = np.abs((ys - py + h / 2) % h - h / 2)
            hit = (ax * ax + ay * ay <= r * r) & (tall > best)
            best[hit] = tall
            out[k][hit] = tone * (0.80 + 0.20 * t ** 0.7) * (0.96 + 0.04 * u)
    return out


def save(name, lum, tint, floor=None):
    n, h, w = lum.shape
    a = lum.reshape(n * h, w)
    img = np.zeros((n * h, w, 4), np.uint8)
    for c in range(3):
        img[..., c] = np.clip(a * tint[c] * 255, 0, 255)
    img[..., 3] = np.where(a > 0, 255, 0)
    # 빈 점에도 비슷한 색을 넣어 가장자리가 검게 번지지 않게
    for c in range(3):
        img[..., c][a <= 0] = int((floor or tint)[c] * 200)
    Image.fromarray(img, 'RGBA').save(os.path.join(OUT, name))


def cloth(rng):
    w = h = 128
    ys, xs = np.mgrid[0:h, 0:w]
    v = 0.90 + 0.05 * smooth(rng, w, h, 4) + 0.035 * smooth(rng, w, h, 14) + rng.uniform(-0.035, 0.035, (h, w))
    v *= np.where((xs + ys) % 4 < 2, 1.012, 0.988)      # 아주 옅은 능직
    v *= 0.80 + 0.20 * np.clip(ys / 26, 0, 1)            # 테 속으로 들어가는 곳은 그늘
    img = np.stack([np.clip(v * c, 0, 255) for c in (196, 22, 32)] + [np.full((h, w), 255)], -1).astype(np.uint8)
    Image.fromarray(img, 'RGBA').save(os.path.join(OUT, 'cloth.png'))


def main():
    os.makedirs(OUT, exist_ok=True)
    rng = np.random.default_rng(2027)
    save('fur.png', shells(rng, 64, 64, SHELLS, 2.7, 1.75, 0.55, 5.0, 0.45), (1.0, 0.992, 0.975), (0.9, 0.89, 0.87))
    save('fuzz.png', shells(rng, 128, 128, 3, 2.6, 0.95, 0.5, 1.2, 0.5), (0.86, 0.11, 0.15))
    cloth(rng)


if __name__ == '__main__':
    main()
    print('santa_hat')
