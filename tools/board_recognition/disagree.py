"""  python disagree.py          # 見るだけ
  python disagree.py --adopt  # 目で見て納得したら、確かな読み (0.9 以上) を data/adopted.txt に書いて正解にする (fixes.txt の直しが優先)

学習したモデルが仮の正解と違う読みをした点を、1 点ずつ拡大して並べる。data/review/points.jpg
ラベル: 画像名 列 段 仮の正解>モデルの読み (0 空き 1 黒 2 白)"""
import sys

import cv2
import numpy as np
import torch

from dataset import HERE, boards, homography, patches, rough_labels
from train import Net, predict

m = Net(); m.load_state_dict(torch.load(HERE + "/data/model.pt"))
tiles = []; total = 0; adopt = []
for name, n, c, img, fix in boards(HERE + "/data/frames"):
    lab, doubt = rough_labels(img, c, n)
    for i in range(n * n):
        f = fix.get((name, i % n, i // n))
        if f is not None: lab[i], doubt[i] = f, False
    p = predict(m, patches(img, c, n)); r = p.argmax(1); total += n * n
    adopt += [f"{name} {i % n} {i // n} {'ebw'[r[i]]}\n" for i in np.where((doubt | (r != lab)) & (lab >= 0) & (p.max(1) > 0.9))[0]]
    h = homography(c, n)
    for i in np.where((r != lab) & (lab >= 0))[0]:
        x, y = i % n, i // n
        q = np.float32([[x - 1.5, y - 1.5], [x + 1.5, y - 1.5], [x + 1.5, y + 1.5], [x - 1.5, y + 1.5]])
        q = cv2.perspectiveTransform(q[None], h)[0]
        t = cv2.warpPerspective(img[:, :, ::-1], cv2.getPerspectiveTransform(q, np.float32([[0, 0], [150, 0], [150, 150], [0, 150]])), (150, 150))
        t = cv2.copyMakeBorder(t, 0, 30, 0, 4, cv2.BORDER_CONSTANT)
        cv2.putText(t, name, (1, 161), 0, .33, (255, 255, 255), 1, cv2.LINE_AA)
        cv2.putText(t, f"{x} {y} {lab[i]}>{r[i]} {p[i].max():.2f}", (1, 175), 0, .4, (0, 255, 255), 1, cv2.LINE_AA)
        tiles.append(t)
print(len(tiles), "of", total)
tiles += [np.zeros_like(tiles[0])] * (-len(tiles) % 12)
cv2.imwrite(HERE + "/data/review/points.jpg", np.vstack([np.hstack(tiles[i:i + 12]) for i in range(0, len(tiles), 12)]))
if "--adopt" in sys.argv:
    open(HERE + "/data/adopted.txt", "a").writelines(adopt)
    print("adopted", len(adopt))
