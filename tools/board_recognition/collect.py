"""YouTube の囲碁の動画から、盤の写った画面を集める (学習と確認用。data/ は git に入れない)。

  python collect.py --per-query 4 --frames 4      # data/frames/<動画の id>_<秒>.jpg

動画は保存せず、いくつかの時刻の1コマだけを読む。すでに集めた動画は飛ばすので、何度でも続きから実行できる。
同じ動画のコマは似ているので、学習と確認に分けるときは動画ごとに分ける (ファイル名の先頭が動画の id)。
"""
import argparse
import os
import time
from concurrent.futures import ThreadPoolExecutor, as_completed

# OpenCV に同梱の OpenSSL は証明書の場所を知らないので、システムのものを使わせる (cv2 を読む前に決める)
os.environ.setdefault("SSL_CERT_FILE", "/etc/ssl/certs/ca-certificates.crt")

import cv2
import yt_dlp

HERE = os.path.dirname(os.path.abspath(__file__))
# 盤の見た目 (実物・大盤・対局サイト・図面・9路や13路) がかたよらないようにする
QUERIES = [
    "囲碁 対局 中継", "NHK杯 囲碁", "囲碁 大盤解説", "囲碁 プロ棋士 解説 棋譜", "囲碁 9路盤 対局", "囲碁 13路盤 対局",
    "囲碁クエスト 9路盤", "野狐囲碁 実況", "囲碁 詰碁 解説", "囲碁 入門 講座", "囲碁 盤面 上から 対局 実写",
    "바둑 중계 해설", "바둑 대국 실전", "围棋 直播 解说", "围棋 对局 讲解", "OGS go game commentary",
    "go game baduk lecture", "KGS go game review", "9x9 go game", "go board game real board playing", "European go congress game",
]


def quiet(**kw):
    return {"quiet": True, "no_warnings": True, "noprogress": True, "socket_timeout": 15, **kw}


def search(q, n):
    with yt_dlp.YoutubeDL(quiet(extract_flat=True)) as y:
        r = y.extract_info(f"ytsearch{n}:{q}", download=False)
    return [(e["id"], q) for e in r.get("entries") or [] if e.get("id")]


def grab(vid, frames, out, height):
    with yt_dlp.YoutubeDL(quiet(format=f"bestvideo[height<={height}][vcodec^=avc1][protocol=https]/best[height<={height}]")) as y:
        info = y.extract_info(f"https://www.youtube.com/watch?v={vid}", download=False)
    dur = info.get("duration") or 0
    if dur < 20:
        return 0
    cap = cv2.VideoCapture(info["url"], cv2.CAP_FFMPEG, [cv2.CAP_PROP_OPEN_TIMEOUT_MSEC, 15000, cv2.CAP_PROP_READ_TIMEOUT_MSEC, 15000])
    n = 0
    for k in range(frames):
        t = int(dur * (0.2 + 0.7 * k / max(1, frames - 1)))
        cap.set(cv2.CAP_PROP_POS_MSEC, t * 1000)
        ok, img = cap.read()
        if ok and cv2.imwrite(os.path.join(out, f"{vid}_{t:05d}.jpg"), img, [cv2.IMWRITE_JPEG_QUALITY, 92]):
            n += 1
    cap.release()
    return n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--per-query", type=int, default=4)
    ap.add_argument("--frames", type=int, default=4)
    ap.add_argument("--height", type=int, default=720)
    ap.add_argument("--workers", type=int, default=6)
    ap.add_argument("--queries", type=int, default=len(QUERIES))
    ap.add_argument("--query", action="append", help="検索語を自分で指定する (何度でも書ける)")
    ap.add_argument("--exclude", help="このフォルダにある動画は集めない (確認用の画面を学習用と分けるため)")
    ap.add_argument("--out", default=os.path.join(HERE, "data/frames"))
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    have = {f.rsplit("_", 1)[0] for f in os.listdir(a.out)}
    if a.exclude:
        have |= {f.rsplit("_", 1)[0] for f in os.listdir(a.exclude)}
    queries = a.query or QUERIES[:a.queries]
    t0 = time.time()
    with ThreadPoolExecutor(a.workers) as ex:
        found = {}
        for f in as_completed([ex.submit(search, q, a.per_query) for q in queries]):
            try:
                for vid, q in f.result():
                    found.setdefault(vid, q)
            except Exception as e:
                print("search failed:", str(e)[:150])
        todo = [v for v in found if v not in have]
        print(f"{len(found)} videos, {len(todo)} new ({time.time() - t0:.0f}s)", flush=True)
        jobs = {ex.submit(grab, v, a.frames, a.out, a.height): v for v in todo}
        total = 0
        for f in as_completed(jobs):
            try:
                total += f.result()
            except Exception as e:
                print(jobs[f], str(e)[:150], flush=True)
    print(f"{total} frames ({time.time() - t0:.0f}s)")


if __name__ == "__main__":
    main()
