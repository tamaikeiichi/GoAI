"""合成の盤。YouTube に少ない見た目 (本や新聞の白黒の図、番号や記号の付いた石、解析の候補手の丸、暗い照明など) を補う。"""
import random

import cv2
import numpy as np


def text(img, s, p, h, col, rng):
    font = rng.choice([cv2.FONT_HERSHEY_SIMPLEX, cv2.FONT_HERSHEY_DUPLEX, cv2.FONT_HERSHEY_TRIPLEX])
    th = rng.choice([1, 2])
    (w, hh), _ = cv2.getTextSize(s, font, 1, th)
    k = min(h / hh, h * 1.5 / w)
    (w, hh), _ = cv2.getTextSize(s, font, k, th)
    cv2.putText(img, s, (int(p[0] - w / 2), int(p[1] + hh / 2)), font, k, col, th, cv2.LINE_AA)


def make(seed):
    """(画像 RGB, 四隅, 路数, 正解 n*n)"""
    rng = random.Random(seed); npr = np.random.default_rng(seed)
    n = rng.choice([9, 13, 19, 19]); cell = rng.uniform(16, 44); pad = cell * rng.uniform(1.6, 2.4)
    size = int(cell * (n - 1) + 2 * pad)
    diagram = rng.random() < 0.45
    if diagram:
        v = rng.randint(205, 255); board = np.array([v, v - rng.randint(0, 12), v - rng.randint(0, 30)], float)
        line = (rng.randint(0, 110),) * 3
    else:
        board = np.array(rng.choice([(222, 180, 95), (235, 195, 125), (205, 160, 90), (240, 190, 60), (190, 145, 95), (225, 205, 165), (150, 120, 80), (110, 140, 100)]), float) + npr.normal(0, 10, 3)
        line = tuple(int(c) for c in np.clip(board * rng.uniform(0.1, 0.6), 0, 255))
    img = np.ones((size, size, 3), np.float32) * board
    if not diagram and rng.random() < 0.7:
        g = npr.normal(0, 1, (1, size)); g = cv2.GaussianBlur(g, (0, 0), rng.uniform(1, 5)); g /= g.std() + 1e-6
        img *= 1 + (g * rng.uniform(0.01, 0.06))[..., None]
    img = np.ascontiguousarray(np.clip(img, 0, 255).astype(np.uint8))
    p = lambda i: pad + cell * i
    w = max(1, round(cell * rng.uniform(0.02, 0.07)))
    for i in range(n):
        ww = w * 2 if i in (0, n - 1) and rng.random() < 0.7 else w
        cv2.line(img, (round(p(i)), round(p(0))), (round(p(i)), round(p(n - 1))), line, ww, cv2.LINE_AA)
        cv2.line(img, (round(p(0)), round(p(i))), (round(p(n - 1)), round(p(i))), line, ww, cv2.LINE_AA)
    st = {9: (2, 4, 6), 13: (3, 6, 9), 19: (3, 9, 15)}[n]
    for a in st:
        for b in st:
            cv2.circle(img, (round(p(a)), round(p(b))), max(2, round(cell * rng.uniform(.07, .13))), line, -1, cv2.LINE_AA)
    fill = rng.choice([0.08, 0.3, 0.5, 0.75])
    lab = npr.choice(3, (n, n), p=[1 - fill, fill / 2, fill / 2])
    r0 = cell * rng.uniform(0.42, 0.5)
    style = rng.choice(["flat", "shade", "shade"]) if not diagram else rng.choice(["flat", "flat", "shade"])
    bl, wh = rng.randint(0, 60), rng.randint(215, 255)
    outline = diagram or rng.random() < 0.5
    marks = rng.choice([0, 0, 0.15, 0.8])
    jit = 0 if diagram else rng.uniform(0, 0.07) * cell
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    lx, ly = rng.uniform(-.5, .5), rng.uniform(-.6, .1)
    shadow = not diagram and rng.random() < 0.6
    for y in range(n):
        for x in range(n):
            c = (p(x) + rng.uniform(-jit, jit), p(y) + rng.uniform(-jit, jit))
            ci = (round(c[0]), round(c[1])); s = lab[y, x]; r = round(r0)
            if s:
                x0, x1, y0, y1 = ci[0] - r - 6, ci[0] + r + 7, ci[1] - r - 6, ci[1] + r + 7
                x0, y0 = max(0, x0), max(0, y0)
                sub = img[y0:y1, x0:x1].astype(np.float32); dx, dy = xx[y0:y1, x0:x1] - c[0], yy[y0:y1, x0:x1] - c[1]
                if shadow:
                    a = np.clip(r0 + .5 - np.hypot(dx - cell * .06, dy - cell * .07), 0, 1)[..., None]; sub *= 1 - 0.4 * a
                a = np.clip(r0 + .5 - np.hypot(dx, dy), 0, 1)[..., None]
                col = np.full_like(sub, bl if s == 1 else wh)
                if style == "shade":
                    h = np.clip(1 - np.hypot(dx / r0 - lx, dy / r0 - ly), 0, 1)[..., None]
                    col = col + h ** 2 * rng.uniform(60, 190) if s == 1 else col - (1 - h) * rng.uniform(10, 60)
                img[y0:y1, x0:x1] = np.clip(sub * (1 - a) + col * a, 0, 255).astype(np.uint8)
                if s == 2 and outline:
                    cv2.circle(img, ci, r, (rng.randint(0, 120),) * 3, max(1, w), cv2.LINE_AA)
            if rng.random() < marks * (1 if s else 0.25):
                fg = (255,) * 3 if s == 1 else (0,) * 3
                if rng.random() < 0.25: fg = rng.choice([(230, 30, 30), (30, 90, 230), (30, 170, 60)])
                k = rng.random()
                if not s and k < 0.6:  # 解析の候補手の丸や、半透明の印 (石ではない)
                    o = img.copy(); cv2.circle(o, ci, round(r * rng.uniform(.6, 1)), rng.choice([(70, 130, 230), (60, 190, 90), (240, 160, 40), (120, 200, 230), (230, 90, 90)]), -1, cv2.LINE_AA)
                    a = rng.uniform(.5, 1); img = cv2.addWeighted(o, a, img, 1 - a, 0)
                    text(img, str(rng.randint(1, 99)), ci, cell * .4, (0, 0, 0) if rng.random() < .5 else (255,) * 3, rng)
                elif k < 0.75:
                    if not s: cv2.circle(img, ci, round(cell * .3), tuple(int(v) for v in board.clip(0, 255)), -1)
                    text(img, rng.choice("ABCDEFabcdef") if not s else str(rng.randint(1, 250)), ci, cell * .4, fg, rng)
                elif k < 0.88: cv2.circle(img, ci, round(r * .5), fg, max(1, round(cell * .07)), cv2.LINE_AA)
                elif s: cv2.drawMarker(img, ci, fg, rng.choice([cv2.MARKER_SQUARE, cv2.MARKER_TRIANGLE_UP, cv2.MARKER_CROSS]), round(r * .9), max(1, w))
    # 斜め・ぼけ・明暗のむら・雑音
    c0 = np.float32([[pad, pad], [size - pad, pad], [size - pad, size - pad], [pad, size - pad]])
    if rng.random() < 0.6:
        t = rng.uniform(0, .1) * size
        s4 = np.float32([[0, 0], [size, 0], [size, size], [0, size]])
        m = cv2.getPerspectiveTransform(s4, s4 + npr.uniform(-t, t, (4, 2)).astype(np.float32))
        img = cv2.warpPerspective(img, m, (size, size), borderMode=cv2.BORDER_REPLICATE)
        c0 = cv2.perspectiveTransform(c0[None], m)[0]
    if rng.random() < 0.6: img = cv2.GaussianBlur(img, (0, 0), cell * rng.uniform(.01, .07))
    f = img.astype(np.float32)
    if rng.random() < 0.6:
        g = (xx * rng.uniform(-1, 1) + yy * rng.uniform(-1, 1)) / size
        f *= (rng.uniform(.5, 1.1) + g * rng.uniform(0, .4))[..., None]
        f *= np.float32([rng.uniform(.85, 1.1) for _ in range(3)])
    f += npr.normal(0, rng.uniform(0, 7), f.shape)
    return np.clip(f, 0, 255).astype(np.uint8), c0, n, lab.reshape(-1)
