"""交点の画像を 空き・黒・白 に分ける小さな CNN を学習し、アプリ用の重み (assets/stone_cnn.weights) を書き出す。

  python dataset.py && python train.py            # 集めた画面 + 合成画像
確認用の動画 (動画の id で分ける。全体の 1/5) は学習に使わず、正解率を出すのに使う。
data/review/check_*.jpg に、仮の正解と違う読みをした盤 (紫の丸) を出すので、目で見て data/fixes.txt に直しを書く。
"""
import argparse
import os
import struct
import time
import zlib
from concurrent.futures import ProcessPoolExecutor

import cv2
import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

import synth
from dataset import CELL, HERE, boards, patches, review_tile, rough_labels, write_sheets

REPO = os.path.dirname(os.path.dirname(HERE))
CHANNELS = [12, 24, 32]


class Net(nn.Module):
    def __init__(self):
        super().__init__()
        c = [3] + CHANNELS
        self.convs = nn.ModuleList(nn.Conv2d(a, b, 3, padding=1, bias=False) for a, b in zip(c, c[1:]))
        self.bns = nn.ModuleList(nn.BatchNorm2d(b) for b in c[1:])
        self.fc1 = nn.Linear(CHANNELS[-1] * (CELL >> len(CHANNELS)) ** 2, 48)
        self.fc2 = nn.Linear(48, 3)

    def forward(self, x):
        for conv, bn in zip(self.convs, self.bns):
            x = F.max_pool2d(F.relu(bn(conv(x))), 2)
        return self.fc2(F.dropout(F.relu(self.fc1(x.flatten(1))), 0.2, self.training))


def is_val(name):
    return zlib.crc32(name[:11].encode()) % 5 == 0


def synth_points(seed):
    cv2.setNumThreads(1)
    img, c, n, lab = synth.make(seed)
    rng = np.random.default_rng(seed)
    c = c + rng.uniform(-.1, .1, (4, 2)).astype(np.float32) * (c[1][0] - c[0][0]) / (n - 1)
    return patches(img, c, n), lab


def real_points(job):
    """四隅を少しずらして切り出す (枠が少しずれても読めるように)"""
    cv2.setNumThreads(1)
    img, c, n, seed = job
    rng = np.random.default_rng(seed)
    return patches(img, c + rng.uniform(-.13, .13, (4, 2)).astype(np.float32) * np.hypot(*(c[1] - c[0])) / (n - 1), n)


def export(model, path):
    """BatchNorm を畳み込みにまとめて float32 (little endian) で書く。"GSCN" / 版 / 画像の大きさ / 畳み込みの段数 /
    各段 [出力, 入力, 重み, バイアス] / 全結合 2 層 [出力, 入力, 重み, バイアス]"""
    model = model.cpu().eval()
    with open(path, "wb") as f:
        f.write(b"GSCN" + struct.pack("<iii", 1, CELL, len(CHANNELS)))
        layers = []
        for conv, bn in zip(model.convs, model.bns):
            s = bn.weight / torch.sqrt(bn.running_var + bn.eps)
            layers.append((conv.weight * s[:, None, None, None], bn.bias - bn.running_mean * s))
        layers += [(l.weight, l.bias) for l in (model.fc1, model.fc2)]
        for w, b in layers:
            f.write(struct.pack("<ii", w.shape[0], w.shape[1]))
            f.write(w.detach().numpy().astype("<f4").tobytes() + b.detach().numpy().astype("<f4").tobytes())
    print("exported", path, os.path.getsize(path), "bytes")


def predict(model, x):
    model.eval()
    with torch.no_grad():
        return torch.cat([F.softmax(model(torch.from_numpy(x[i:i + 4096].astype(np.float32))), 1) for i in range(0, len(x), 4096)]).numpy()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--epochs", type=int, default=3)
    ap.add_argument("--synth", type=int, default=300)
    ap.add_argument("--copies", type=int, default=2)
    ap.add_argument("--no-real", action="store_true", help="合成だけで学習する (実物の画面の効き目を比べる用)")
    ap.add_argument("--out", default=os.path.join(REPO, "app/src/main/assets/stone_cnn.weights"))
    a = ap.parse_args()
    t0 = time.time()
    torch.manual_seed(0); torch.set_num_threads(8)
    d = np.load(os.path.join(HERE, "data/points.npz"))
    x, y, name = d["x"], d["y"], d["name"]
    val = np.array([is_val(s) for s in name])
    real = list(boards(os.path.join(HERE, "data/frames")))
    with ProcessPoolExecutor(12) as ex:
        syn = list(ex.map(synth_points, range(a.synth), chunksize=8))
        sv = list(ex.map(synth_points, range(10 ** 6, 10 ** 6 + 60), chunksize=4))
        xs, ys = [s[0] for s in syn], [s[1] for s in syn]
        if not a.no_real:
            xs.append(x[~val]); ys.append(y[~val])
            train_boards = [r for r in real if not is_val(r[0])]
            by = {}
            for i, s in enumerate(name): by.setdefault(s, []).append(i)
            for k in range(a.copies):
                for r, p in zip(train_boards, ex.map(real_points, [(r[3], r[2], r[1], k * 10000 + i) for i, r in enumerate(train_boards)], chunksize=4)):
                    xs.append(p); ys.append(y[by[r[0]]])
    xt = np.concatenate(xs); yt = np.concatenate(ys)
    # 空きの点は多いので、4 割だけ使う
    yt[(yt == 0) & (np.random.default_rng(0).random(len(yt)) > 0.4)] = -1
    xt, yt = torch.from_numpy(xt[yt >= 0]), torch.from_numpy(yt[yt >= 0].astype(np.int64))
    xsv, ysv = np.concatenate([s[0] for s in sv]), np.concatenate([s[1] for s in sv])
    print(f"train {len(yt)} points {np.bincount(yt)}, held-out real {int((val & (y >= 0)).sum())} points ({time.time() - t0:.0f}s)", flush=True)
    model = Net()
    opt = torch.optim.AdamW(model.parameters(), lr=2e-3, weight_decay=1e-3)
    steps = a.epochs * (len(yt) // 512 + 1)
    sched = torch.optim.lr_scheduler.OneCycleLR(opt, 6e-3, steps)
    for ep in range(a.epochs):
        model.train(); tot = 0
        perm = torch.randperm(len(yt))
        for i in range(0, len(yt), 512):
            j = perm[i:i + 512]
            xb = xt[j].float()
            m = len(j)
            # 明るさ・色味・ざらつきを変え、上下左右も入れ替える
            xb = xb * (0.75 + 0.5 * torch.rand(m, 1, 1, 1)) + 0.25 * torch.randn(m, 3, 1, 1) + 0.25 * torch.randn(m, 1, 1, 1) + 0.08 * torch.randn_like(xb)
            if torch.rand(1) < .5: xb = xb.flip(3)
            if torch.rand(1) < .5: xb = xb.flip(2)
            if torch.rand(1) < .5: xb = xb.transpose(2, 3)
            loss = F.cross_entropy(model(xb), yt[j], label_smoothing=0.02)
            opt.zero_grad(); loss.backward(); opt.step(); sched.step(); tot += loss.item() * m
        ok = val & (y >= 0)
        r = (predict(model, x[ok]).argmax(1) == y[ok]).mean(); s = (predict(model, xsv).argmax(1) == ysv).mean()
        print(f"epoch {ep + 1} loss {tot / len(yt):.4f}  held-out real {r:.5f}  synthetic {s:.5f}  ({time.time() - t0:.0f}s)", flush=True)
    p = predict(model, x)
    read = p.argmax(1); tiles, bad = [], []
    start = 0
    for nm, n, c, img, _ in real:
        q = slice(start, start + n * n); start += n * n
        lab, _ = rough_labels(img, c, n)
        lab = np.where(y[q] >= 0, y[q], lab)
        diff = read[q] != lab
        if diff.any():
            bad.append((int(diff.sum()), nm))
            tiles.append(review_tile(img[:, :, ::-1].copy(), c, n, read[q], nm + (" VAL" if is_val(nm) else ""), mark=diff))
    print(len(bad), "boards differ from the rule labels:", sorted(bad, reverse=True)[:60])
    folder = os.path.join(HERE, "data/review/check"); write_sheets(tiles, folder)
    torch.save(model.state_dict(), os.path.join(HERE, "data/model.pt"))
    if not a.no_real:
        export(model, a.out)


if __name__ == "__main__":
    main()
