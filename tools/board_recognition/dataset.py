"""集めた画面 (collect.py) と見つけた枠 (BoardImageTools.locateFrames) から、交点ごとの画像と仮の正解を作る。

  python dataset.py               # data/points.npz と、確かめる用の盤の一覧 data/review/*.jpg を作る

仮の正解は色と明るさの決まりで付ける。直すところは data/fixes.txt に「<画像名> <列> <段> <e|b|w|x>」(0 から数える、x は使わない)、
盤ごと使わないときは「<画像名> skip」と書く。
"""
import os
import sys

import cv2
import numpy as np

from sheet import load

HERE = os.path.dirname(os.path.abspath(__file__))
CELL = 24     # 交点 1 つの画像の大きさ。アプリの StoneReader.kt と同じ
SPAN = 0.7    # 交点の上下左右何目までを写すか
MIN_SCORE = 0.85


def homography(c, n):
    g = n - 1
    return cv2.getPerspectiveTransform(np.float32([[0, 0], [g, 0], [g, g], [0, g]]), np.float32(c))


def sample(img, m, pts):
    """盤の座標 pts (..., 2) の色 (双線形)。img は float32"""
    q = cv2.perspectiveTransform(pts.reshape(-1, 1, 2).astype(np.float32), m).reshape(-1, 2)
    out = []
    for i in range(0, len(q), 30000):
        r = q[i:i + 30000]
        out.append(cv2.remap(img, r[:, 0:1], r[:, 1:2], cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)[:, 0])
    return np.concatenate(out).reshape(*pts.shape[:-1], 3)


def grid(n):
    return np.stack(np.meshgrid(np.arange(n), np.arange(n)), -1).reshape(-1, 2).astype(np.float32)


def board_colour(img, m, n):
    """盤の地の色: 目の真ん中 (石がかからない) の色の中央値"""
    return np.median(sample(img, m, grid(n - 1) + 0.5), axis=0)


def patches(img, c, n):
    """(n*n, 3, CELL, CELL)。盤の地の色を引いて 64 で割った RGB"""
    img = img.astype(np.float32)
    m = homography(c, n)
    t = ((np.arange(2 * CELL) + 0.5) / (2 * CELL) * 2 - 1) * SPAN
    off = np.stack(np.meshgrid(t, t), -1)
    p = sample(img, m, grid(n)[:, None, None] + off[None])
    p = p.reshape(n * n, CELL, 2, CELL, 2, 3).mean((2, 4))
    return ((p - board_colour(img, m, n)) / 64).transpose(0, 3, 1, 2).astype(np.float16)


def rough_labels(img, c, n):
    """0 = 空き、1 = 黒、2 = 白。決まりで付ける仮の正解"""
    img = img.astype(np.float32)
    m = homography(c, n)
    centers = sample(img, m, grid(n - 1) + 0.5).reshape(n - 1, n - 1, 3)
    pad = np.pad(centers, ((1, 1), (1, 1), (0, 0)), mode="edge")
    bg = np.median(np.stack([pad[:-1, :-1], pad[1:, :-1], pad[:-1, 1:], pad[1:, 1:]]), 0).reshape(-1, 3)
    bg = (bg + np.median(centers.reshape(-1, 3), 0)) / 2
    d = np.linspace(-0.34, 0.34, 13)
    dx, dy = np.meshgrid(d, d)
    keep = (dx ** 2 + dy ** 2 < 0.34 ** 2) & (abs(dx) > 0.07) & (abs(dy) > 0.07)
    s = sample(img, m, grid(n)[:, None] + np.stack([dx[keep], dy[keep]], -1)[None])
    lum = s @ np.float32([.299, .587, .114]); sat = s.max(-1) - s.min(-1)
    bl = (bg @ np.float32([.299, .587, .114]))[:, None]; bs = (bg.max(-1) - bg.min(-1))[:, None]
    black = (lum < bl * 0.55).mean(1)
    white = ((lum - bl) / 40 + (bs - sat) / 45 > 1).mean(1)
    return np.where(black > 0.6, 1, np.where(white > 0.6, 2, 0)), np.minimum(abs(black - 0.6), abs(white - 0.6)) < 0.25


def read_fixes():
    """モデルの確かな読み (disagree.py --adopt) と、手で書いた直し。後のものが優先"""
    skip, fix = set(), {}
    for path in ("data/adopted.txt", "data/fixes.txt"):
        path = os.path.join(HERE, path)
        if not os.path.exists(path):
            continue
        for line in open(path):
            p = line.split("#")[0].split()
            if len(p) == 2:
                skip.add(p[0])
            elif len(p) == 4:
                fix[(p[0], int(p[1]), int(p[2]))] = {"e": 0, "b": 1, "w": 2, "x": -1}[p[3]]
    return skip, fix


def review_tile(img, c, n, lab, name, size=460, mark=None):
    """正面に直した盤に、読みを小さな印で重ねる (黒と読んだ所は緑、白と読んだ所は赤)"""
    cell = size / (n + 1)
    pts = np.float32([[cell, cell], [size - cell, cell], [size - cell, size - cell], [cell, size - cell]])
    t = cv2.warpPerspective(img, cv2.getPerspectiveTransform(np.float32(c), pts), (size, size))
    for i, l in enumerate(lab):
        p = (int(cell * (1 + i % n)), int(cell * (1 + i // n)))
        if l:
            cv2.circle(t, p, 4, (0, 200, 0) if l == 1 else (0, 0, 255), -1, cv2.LINE_AA)
        if mark is not None and mark[i]:
            cv2.circle(t, p, int(cell * 0.45), (255, 0, 255), 2, cv2.LINE_AA)
    cv2.putText(t, name, (2, 11), 0, 0.42, (255, 0, 0), 1, cv2.LINE_AA)
    return t


def write_sheets(tiles, folder, cols=4, rows=3):
    os.makedirs(folder, exist_ok=True)
    for f in os.listdir(folder):
        if f.startswith("sheet_"):
            os.remove(os.path.join(folder, f))
    for k in range(0, len(tiles), cols * rows):
        t = tiles[k:k + cols * rows]
        t += [np.zeros_like(t[0])] * (-len(t) % cols)
        cv2.imwrite(os.path.join(folder, f"sheet_{k // (cols * rows):02d}.jpg"), np.vstack([np.hstack(t[i:i + cols]) for i in range(0, len(t), cols)]))


def boards(folder, min_score=MIN_SCORE):
    skip, fix = read_fixes()
    for name, n, s, _, c in load(folder):
        if n and s >= min_score and name[:-4] not in skip:
            img = cv2.imread(os.path.join(folder, name))[:, :, ::-1].copy()
            yield name[:-4], n, c, img, fix


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "data/frames")
    xs, ys, names, tiles = [], [], [], []
    for name, n, c, img, fix in boards(folder):
        lab, doubt = rough_labels(img, c, n)
        for i in range(n * n):
            f = fix.get((name, i % n, i // n))
            if f is not None:
                lab[i], doubt[i] = f, False
        xs.append(patches(img, c, n)); ys.append(np.where(doubt, -1, lab)); names += [name] * (n * n)
        tiles.append(review_tile(img[:, :, ::-1].copy(), c, n, np.maximum(lab, 0), name, mark=doubt))
    x, y = np.concatenate(xs), np.concatenate(ys)
    np.savez(os.path.join(HERE, "data/points.npz"), x=x, y=y, name=np.array(names))
    print(len(tiles), "boards", x.shape, "doubt/empty/black/white", np.bincount(y + 1))
    write_sheets(tiles, os.path.join(HERE, "data/review"))


if __name__ == "__main__":
    main()
