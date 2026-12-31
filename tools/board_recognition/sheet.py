"""BoardImageTools.locateFrames の結果を画像に重ねて、一覧の画像にする (目で確かめる用)。
  python sheet.py data/frames 0 24 out.jpg   # 0 番目から 24 枚 (合い具合の低い順)
"""
import os
import sys

import cv2
import numpy as np


def load(folder):
    rows = []
    for line in open(folder.rstrip("/") + "_corners.tsv"):
        p = line.rstrip("\n").split("\t")
        rows.append((p[0], int(p[1]), float(p[2]), int(p[3]), np.array(list(map(float, p[4:])), np.float32).reshape(-1, 2)))
    return rows


def draw(img, n, c):
    m = cv2.getPerspectiveTransform(np.float32([[0, 0], [1, 0], [1, 1], [0, 1]]), c)
    for i in range(n):
        for a, b in (((i / (n - 1), 0), (i / (n - 1), 1)), ((0, i / (n - 1)), (1, i / (n - 1)))):
            q = cv2.perspectiveTransform(np.float32([[a, b]]), m)[0].astype(int)
            cv2.line(img, tuple(map(int, q[0])), tuple(map(int, q[1])), (255, 0, 255), 2 if i in (0, n - 1) else 1, cv2.LINE_AA)


def main():
    folder, start, num, out = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4]
    rows = sorted(load(folder), key=lambda r: r[2])[start:start + num]
    tiles = []
    for name, n, s, ms, c in rows:
        img = cv2.imread(os.path.join(folder, name))
        if n:
            draw(img, n, c)
        img = cv2.resize(img, (480, 270))
        cv2.putText(img, f"{name[:-4]} {n} {s:.2f}", (4, 16), 0, 0.5, (0, 0, 255), 1, cv2.LINE_AA)
        tiles.append(img)
    while len(tiles) % 4:
        tiles.append(np.zeros((270, 480, 3), np.uint8))
    cv2.imwrite(out, np.vstack([np.hstack(tiles[i:i + 4]) for i in range(0, len(tiles), 4)]))


if __name__ == "__main__":
    main()
