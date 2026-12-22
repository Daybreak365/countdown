"""모델을 게임 없이 그려 보는 작은 렌더러 (아이템 그림과 모양 확인용)."""
import math

import numpy as np
from PIL import Image

from core import ASSETS

_tex = {}


def texture(name):
    if name not in _tex:
        im = Image.open(ASSETS / f"textures/block/decor/{name}.png").convert("RGBA")
        if im.height > im.width: im = im.crop((0, 0, im.width, im.width))
        _tex[name] = np.asarray(im, float) / 255
    return _tex[name]


def render(quads, size=256, yaw=30, pitch=25, bg=None, fit=None, tint=None, margin=0.04, persp=0):
    """quads: Mesh.quads() 결과. 앞면(+z 쪽을 보는 이) 기준으로 yaw 만큼 옆에서."""
    ss = 2
    n = size * ss
    y, p = math.radians(yaw), math.radians(pitch)
    R = np.array([[math.cos(y), 0, -math.sin(y)], [0, 1, 0], [math.sin(y), 0, math.cos(y)]])
    R = np.array([[1, 0, 0], [0, math.cos(p), -math.sin(p)], [0, math.sin(p), math.cos(p)]]) @ R
    P = [q[0] @ R.T for q in quads]
    if persp:
        P = [np.stack([v[:, 0] / (1 - v[:, 2] / persp), v[:, 1] / (1 - v[:, 2] / persp), v[:, 2]], 1) for v in P]
    allp = np.concatenate(P)
    lo, hi = fit or (allp.min(0), allp.max(0))
    s = n * (1 - 2 * margin) / max(hi[0] - lo[0], hi[1] - lo[1], 1e-6)
    cx, cy = (lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2
    col, z = np.zeros((n, n, 4)), np.full((n, n), -1e9)
    if bg is not None: col[:] = [*[c / 255 for c in bg], 1]
    L = np.array([-0.35, 0.8, 0.55]); L /= np.linalg.norm(L)
    order = sorted(range(len(quads)), key=lambda i: (bool(alpha_of(quads[i])), P[i][:, 2].mean() if alpha_of(quads[i]) else 0))
    for i in order:
        q, v = quads[i], P[i]
        tx = texture(q[1])
        N = np.cross(v[1] - v[0], v[2] - v[0]) + (np.cross(v[2] - v[0], v[3] - v[0]) if len(v) > 3 else 0)
        ln = np.linalg.norm(N)
        if ln < 1e-12: continue
        N /= ln
        sh = 1.08 if q[2] else 0.5 + 0.55 * max(0, N @ L)
        t = tint(q) if tint else None
        X, Y = (v[:, 0] - cx) * s + n / 2, n / 2 - (v[:, 1] - cy) * s
        for a, b, c in ((0, 1, 2), (0, 2, 3)):
            d = (X[b] - X[a]) * (Y[c] - Y[a]) - (X[c] - X[a]) * (Y[b] - Y[a])
            if d > -1e-9: continue     # 뒷면
            x0, x1 = max(0, int(min(X[a], X[b], X[c]))), min(n - 1, int(max(X[a], X[b], X[c])) + 1)
            y0, y1 = max(0, int(min(Y[a], Y[b], Y[c]))), min(n - 1, int(max(Y[a], Y[b], Y[c])) + 1)
            if x1 < x0 or y1 < y0: continue
            gy, gx = np.mgrid[y0:y1 + 1, x0:x1 + 1] + 0.5
            w1 = ((gx - X[a]) * (Y[c] - Y[a]) - (X[c] - X[a]) * (gy - Y[a])) / d
            w2 = ((X[b] - X[a]) * (gy - Y[a]) - (gx - X[a]) * (Y[b] - Y[a])) / d
            w0 = 1 - w1 - w2
            on = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
            zz = w0 * v[a, 2] + w1 * v[b, 2] + w2 * v[c, 2]
            zb = z[y0:y1 + 1, x0:x1 + 1]
            on &= zz > zb + 1e-7
            if not on.any(): continue
            u = w0 * q[3][a][0] + w1 * q[3][b][0] + w2 * q[3][c][0]
            w = w0 * q[3][a][1] + w1 * q[3][b][1] + w2 * q[3][c][1]
            h, ww = tx.shape[:2]
            c4 = tx[np.clip((w * h).astype(int), 0, h - 1), np.clip((u * ww).astype(int), 0, ww - 1)].copy()
            if t is not None: c4 *= t
            c4[..., :3] *= sh
            on &= c4[..., 3] > 0.1
            al = c4[..., 3:4]
            cb = col[y0:y1 + 1, x0:x1 + 1]
            out = np.concatenate([c4[..., :3] * al + cb[..., :3] * (1 - al), al + cb[..., 3:4] * (1 - al)], -1)
            cb[on] = out[on]
            if not alpha_of(q): zb[on] = zz[on]
    a = col.reshape(size, ss, size, ss, 4).mean((1, 3))
    a[..., :3] = np.where(a[..., 3:4] > 0, a[..., :3], 0)
    return Image.fromarray((np.clip(a, 0, 1) * 255).round().astype(np.uint8), "RGBA")


def alpha_of(q):
    return q[1] in ("mat/glass", "mat/ice", "mat/crystal", "mat/glass_amber", "mat/clear_ice", "mat/pane", "mat/mirror", "mat/water") or q[1].startswith("sky/")


def sheet(items, path, cols=4, size=256, **kw):
    from PIL import ImageDraw
    rows = -(-len(items) // cols)
    im = Image.new("RGB", (cols * size, rows * size), (118, 142, 168))
    d = ImageDraw.Draw(im)
    for i, (name, quads, *o) in enumerate(items):
        k = dict(kw, **(o[0] if o else {}))
        if quads:
            r = render(quads, size, **k)
            im.paste(r, (i % cols * size, i // cols * size), r)
        d.text((i % cols * size + 4, i // cols * size + 3), name, fill=(255, 255, 255))
    im.save(path)


def icon(quads, path, yaw=30, pitch=25, size=32, tint=None):
    """32×32 아이템 그림: 크게 그려 줄이고, 어두운 테두리를 두른다."""
    im = np.asarray(render(quads, size * 4, yaw, pitch, tint=tint, margin=0.05), float).reshape(size, 4, size, 4, 4)
    a = im[..., 3:4] / 255
    al = a.mean((1, 3))
    c = (im[..., :3] * a).sum((1, 3)) / np.maximum(a.sum((1, 3)), 1e-6)
    on = al[..., 0] > 0.35
    out = np.zeros((size, size, 4))
    c = np.clip((c - 128) * 1.12 + 134, 0, 255)
    out[on, :3], out[on, 3] = c[on], 255
    edge = np.zeros_like(on)
    for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        edge |= np.roll(np.roll(on, dy, 0), dx, 1)
    edge &= ~on
    out[edge] = [28, 22, 24, 255]
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(out.round().astype(np.uint8), "RGBA").save(path)
