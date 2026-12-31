"""アプリの読み (BOARD_READ=1 で書いた _read.tsv) を、枠を合わせた盤に重ねた一覧にする。
  python read_sheet.py data/frames_test out.jpg [最低の合い具合]
緑 = 黒と読んだ、赤 = 白と読んだ。PyTorch のモデルの読みと違う点があれば数を出す (アプリの計算が合っているかの確認)"""
import sys

import cv2
import numpy as np
import torch

from dataset import HERE, patches, review_tile
from sheet import load
from train import Net, predict

folder, out = sys.argv[1], sys.argv[2]
lo = float(sys.argv[3]) if len(sys.argv) > 3 else 0.62
read = {p[0]: p[1] for p in (l.rstrip("\n").split("\t") for l in open(folder.rstrip("/") + "_read.tsv"))}
m = Net(); m.load_state_dict(torch.load(HERE + "/data/model.pt"))
tiles, diff, tot, low = [], 0, 0, 0
for name, n, s, _, c in load(folder):
    if not n or s < lo:
        low += 1; continue
    img = cv2.imread(f"{folder}/{name}")
    lab = np.array(["ebw".index(k) for k in read[name]])
    diff += int((predict(m, patches(img[:, :, ::-1].copy(), c, n)).argmax(1) != lab).sum()); tot += n * n
    tiles.append(review_tile(img, c, n, lab, f"{name[:-4]} {s:.2f}", size=380))
print(len(tiles), "boards,", low, "below", lo, "| app vs PyTorch differ:", diff, "of", tot)
tiles += [np.zeros_like(tiles[0])] * (-len(tiles) % 6)
cv2.imwrite(out, np.vstack([np.hstack(tiles[i:i + 6]) for i in range(0, len(tiles), 6)]))
