package com.tksoft.goai

import java.util.stream.Collectors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 画像の点 (Android の PointF と違い、PC でのテストでも使える) */
data class ImagePoint(val x: Float, val y: Float)

/** ARGB の画素の並び。Android の Bitmap に頼らないので、PC でのテストや確認にも使える */
class PixelImage(val width: Int, val height: Int, val pixels: IntArray) {
    /** 面積平均で縮める (細い線が消えにくい)。長い辺が maxSide 以下ならそのまま */
    fun shrink(maxSide: Int): PixelImage {
        val s = maxSide.toFloat() / max(width, height)
        if (s >= 1f) return this
        val w = max(8, (width * s).toInt()); val h = max(8, (height * s).toInt())
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y.toLong() * height / h).toInt(); val y1 = max(y0 + 1, ((y + 1).toLong() * height / h).toInt())
            for (x in 0 until w) {
                val x0 = (x.toLong() * width / w).toInt(); val x1 = max(x0 + 1, ((x + 1).toLong() * width / w).toInt())
                var r = 0; var g = 0; var b = 0
                for (yy in y0 until y1) for (xx in x0 until x1) {
                    val p = pixels[yy * width + xx]
                    r += p shr 16 and 0xff; g += p shr 8 and 0xff; b += p and 0xff
                }
                val n = (y1 - y0) * (x1 - x0)
                out[y * w + x] = (0xff shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
            }
        }
        return PixelImage(w, h, out)
    }
}

/** 単位正方形 (0,0)(1,0)(1,1)(0,1) を四隅 (左上・右上・右下・左下) へ写す射影変換 */
class Homography private constructor(private val m: DoubleArray) {
    fun x(u: Double, v: Double) = (m[0] * u + m[1] * v + m[2]) / (m[6] * u + m[7] * v + 1)
    fun y(u: Double, v: Double) = (m[3] * u + m[4] * v + m[5]) / (m[6] * u + m[7] * v + 1)

    companion object {
        fun of(c: List<ImagePoint>): Homography? {
            val us = doubleArrayOf(0.0, 1.0, 1.0, 0.0); val vs = doubleArrayOf(0.0, 0.0, 1.0, 1.0)
            val a = Array(8) { DoubleArray(9) }
            for (i in 0 until 4) {
                val u = us[i]; val v = vs[i]; val x = c[i].x.toDouble(); val y = c[i].y.toDouble()
                a[2 * i] = doubleArrayOf(u, v, 1.0, 0.0, 0.0, 0.0, -u * x, -v * x, x)
                a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, u, v, 1.0, -u * y, -v * y, y)
            }
            for (col in 0 until 8) {
                val piv = (col until 8).maxBy { abs(a[it][col]) }
                if (abs(a[piv][col]) < 1e-12) return null
                val t = a[col]; a[col] = a[piv]; a[piv] = t
                for (r in 0 until 8) if (r != col) {
                    val f = a[r][col] / a[col][col]
                    for (k in col..8) a[r][k] -= f * a[col][k]
                }
            }
            return Homography(DoubleArray(8) { a[it][8] / a[it][it] })
        }
    }
}

/** 見つけた盤。corners は四隅の交点 (左上・右上・右下・左下)、size は路数、score は格子の合い具合 (0..1) */
class FoundBoard(val corners: List<ImagePoint>, val size: Int, val score: Float)

/**
 * 写真やスクショから碁盤の四隅の交点と路数を見つける (ShogiGUI の TiltedBoardLocator を囲碁向けにしたもの)。
 * 1. 罫線らしい画素を、横向きの線用と縦向きの線用に分けて拾う
 * 2. ハフ変換で、横に近い直線と縦に近い直線の候補を出す (傾きは ±30° まで)
 * 3. 横・縦それぞれで、遠近で間隔が少しずつ変わる 19・13・9 本の並びの候補を出す
 * 4. 横と縦の候補を組み合わせ、格子の線がよく乗るものを選ぶ。石で隠れた所は線が見えなくてもよいことにする。
 *    19路盤の一部を 9路盤と読まないよう、外枠の外まで線が続いていれば減点する
 * 5. 良いものは四隅を少しずつ動かして合わせ直し、一番よく乗るものにする
 */
object BoardLocator {
    val SIZES = listOf(19, 13, 9)
    private const val TILT = 30f
    private const val ANGLE_STEP = 0.5f
    private const val RIDGE = 9f
    private const val REFINE_N = 10
    private const val RETRY_SCORE = 0.75f
    private const val SURE_SCORE = 0.9f
    private val OUTSIDE = doubleArrayOf(0.3, 0.45)
    private val ACROSS = doubleArrayOf(0.0, -0.07, 0.07, -0.14, 0.14)
    /** これより合わない格子は盤とみなさない */
    const val MIN_SCORE = 0.62f

    /** 直線 x cosθ + y sinθ = ρ (θ は度) */
    private class Line(val theta: Float, val rho: Float, val votes: Float) {
        val c = cos(Math.toRadians(theta.toDouble())).toFloat()
        val s = sin(Math.toRadians(theta.toDouble())).toFloat()
        /** もう一方の向きの位置 along での位置 */
        fun at(along: Float) = if (abs(s) > abs(c)) (rho - along * c) / s else (rho - along * s) / c
    }

    /** 縮めた画像と、その中の線らしい所 */
    private class Maps(val w: Int, val h: Int, val lum: FloatArray, val chroma: FloatArray, val hMap: FloatArray, val vMap: FloatArray) {
        val short = min(w, h).toFloat()
    }

    /** sides の大きさに縮めてそれぞれ探し、よく合うほうにする (小さな盤の細い線は大きく、写真の太い線は小さいほうが見つかる) */
    fun find(image: PixelImage, sides: List<Int> = listOf(1280, 640, 400), minScore: Float = MIN_SCORE): FoundBoard? = search(image, sides, minScore, false)

    /** カメラの映像用。候補を絞って 1 枚を速く探す (見つからなくても次の映像がある) */
    fun findQuick(image: PixelImage, side: Int, minScore: Float): FoundBoard? = search(image, listOf(side), minScore, true)

    private fun search(image: PixelImage, sides: List<Int>, minScore: Float, quick: Boolean): FoundBoard? {
        var best: FoundBoard? = null
        var lastW = 0
        for (side in sides) {
            // 一番小さい画像は、線がとても太いときのための予備
            if (side < 480 && (best?.score ?: 0f) > 0.8f) break
            val small = image.shrink(side)
            if (small.width == lastW) continue
            lastW = small.width
            val m = maps(small) ?: continue
            var r = findIn(m, false, quick)
            // 布目や畳などの細かい模様に負けたときは、短い線を除いて探し直す (石の密集した盤では要る線まで消えるので、先にはしない)
            if (!quick && (r == null || r.score < RETRY_SCORE)) findIn(m, true, false)?.let { if (it.score > (r?.score ?: 0f) + 0.03f) r = it }
            val found = r ?: continue
            if (found.score < minScore || found.score <= (best?.let { it.score + 0.03f } ?: 0f)) continue  // 小さい画像は枠が粗いので、はっきり良いときだけ
            val k = image.width.toFloat() / small.width
            best = FoundBoard(found.corners.map { ImagePoint(it.x * k, it.y * k) }, found.size, found.score)
            if (found.score > SURE_SCORE) break
        }
        return best
    }

    private fun maps(img: PixelImage): Maps? {
        if (img.width < 40 || img.height < 40) return null
        val w = img.width; val h = img.height
        val lum = FloatArray(w * h); val chroma = FloatArray(w * h)
        for (i in lum.indices) {
            val p = img.pixels[i]
            val r = p shr 16 and 0xff; val g = p shr 8 and 0xff; val b = p and 0xff
            lum[i] = (r * 299 + g * 587 + b * 114) / 1000f
            chroma[i] = (max(r, max(g, b)) - min(r, min(g, b))).toFloat()
        }
        val hMap = FloatArray(w * h); val vMap = FloatArray(w * h)
        for (y in 3 until h - 3) for (x in 3 until w - 3) {
            val i = y * w + x
            val c = lum[i]
            // 両側より暗い (暗い盤では明るい) 所。線の太さが 1〜3 画素でも拾えるよう、離れた所とも比べる
            fun ridge(d: Int): Float {
                val a2 = lum[i - 2 * d]; val b2 = lum[i + 2 * d]; val a3 = lum[i - 3 * d]; val b3 = lum[i + 3 * d]
                return max(max(min(a2, b2), min(a3, b3)) - c, c - min(max(a2, b2), max(a3, b3)))
            }
            hMap[i] = ridge(w); vMap[i] = ridge(1)
        }
        return Maps(w, h, lum, chroma, hMap, vMap)
    }

    private fun findIn(m: Maps, skipTexture: Boolean, quick: Boolean): FoundBoard? {
        val keep = if (quick) 14 else 28
        val (hl, vl) = listOf(true, false).onAllCores { horizontal ->
            val from = if (horizontal) 90f - TILT else -TILT
            peaks(if (horizontal) hough(m, from, m.hMap, m.vMap, skipTexture) else hough(m, from, m.vMap, m.hMap, skipTexture), from, m.w + m.h, m.short * 0.10f, if (quick) 48 else 70)
        }
        var best: FoundBoard? = null
        val parts = ArrayList<FoundBoard>()
        fun take(cands: List<Pair<Float, List<ImagePoint>>>, size: Int, limit: Int) {
            val tried = ArrayList<Pair<Float, List<ImagePoint>>>()
            for ((s, c) in cands) {
                if (tried.size >= limit || s < 0.25f) break
                if (tried.any { (_, t) -> (0..3).all { hypot(t[it].x - c[it].x, t[it].y - c[it].y) < m.short * 0.012f } }) continue
                tried.add(s to c)
            }
            for (r in tried.onAllCores { (s, c) -> refine(c, size, m, s) }) {
                if (size < 19) parts.add(FoundBoard(r.first, size, r.second))
                // 少し合うだけの小さい路数では置き換えない (盤の一部を読んでいることが多い)
                val old = best
                val margin = if (old == null || old.size == size) 0f else if (old.size > size) 0.08f else -0.08f
                if (old == null || r.second > old.score + margin) best = FoundBoard(r.first, size, r.second)
            }
        }
        for (size in SIZES) {
            // 小さい路数は 0.08 以上よく合わないと選ばないので、もう勝てなければ調べない
            if ((best?.score ?: 0f) + 0.08f >= 1f) break
            var (hs, vs) = listOf(true, false).onAllCores { if (it) series(hl, m.w / 2f, m, true, size, quick) else series(vl, m.h / 2f, m, false, size, quick) }
            if (hs.isEmpty() || vs.isEmpty()) continue
            // 盤が画像の真ん中になければ、盤の真ん中を通る所で線の並びを見直す
            val cx = (vs[0].first.at(m.h / 2f) + vs[0].second.at(m.h / 2f)) / 2
            val cy = (hs[0].first.at(m.w / 2f) + hs[0].second.at(m.w / 2f)) / 2
            val (hs2, vs2) = listOf(true, false).onAllCores { if (it) series(hl, cx, m, true, size, quick) else series(vl, cy, m, false, size, quick) }
            hs = (hs.take(if (quick) 4 else 8) + hs2).take(keep)
            vs = (vs.take(if (quick) 4 else 8) + vs2).take(keep)
            val shapes = ArrayList<List<ImagePoint>>()
            for ((top, bottom) in hs) for ((left, right) in vs) {
                val c = listOf(cross(top, left) ?: continue, cross(top, right) ?: continue, cross(bottom, right) ?: continue, cross(bottom, left) ?: continue)
                if (plausible(c, size)) shapes.add(c)
            }
            take(shapes.onAllCores { support(it, size, m) to it }.sortedByDescending { it.first }, size, if (quick) 4 else REFINE_N)
        }
        // 石が多くて端の線が見えない盤では、一部の格子だけが見つかる。それを大きい路数に広げて合うか試す
        if ((best?.size ?: 0) < 19) for (part in parts.sortedByDescending { it.score }.take(5)) {
            val hm = Homography.of(part.corners)
            for (size in SIZES) if (hm != null && size > part.size) {
                val g = part.size - 1.0
                val shapes = ArrayList<List<ImagePoint>>()
                for (i in 0..size - part.size) for (j in 0..size - part.size) {
                    val l = -i / g; val t = -j / g; val r = (size - 1 - i) / g; val b = (size - 1 - j) / g
                    val c = listOf(l to t, r to t, r to b, l to b).map { (u, v) -> ImagePoint(hm.x(u, v).toFloat(), hm.y(u, v).toFloat()) }
                    if (c.any { it.x < 0 || it.y < 0 || it.x >= m.w || it.y >= m.h } || !plausible(c, size)) continue
                    shapes.add(c)
                }
                take(shapes.onAllCores { support(it, size, m) to it }.sortedByDescending { it.first }, size, 2)
            }
        }
        return best
    }

    /** 重い計算を全部のコアに分ける。結果の順番は元のまま */
    private fun <T, R> List<T>.onAllCores(f: (T) -> R): List<R> = parallelStream().map { f(it) }.collect(Collectors.toList())

    /** 盤らしい形か (つぶれすぎ・小さすぎ・ねじれを除く) */
    private fun plausible(c: List<ImagePoint>, size: Int): Boolean {
        val d = FloatArray(4) { hypot(c[(it + 1) % 4].x - c[it].x, c[(it + 1) % 4].y - c[it].y) }
        if (d.min() < (size - 1) * 5f) return false
        val ww = (d[0] + d[2]) / 2; val hh = (d[1] + d[3]) / 2
        if (ww / hh !in 0.55f..2.4f) return false
        for (i in 0..3) {
            val a = c[i]; val b = c[(i + 1) % 4]; val e = c[(i + 2) % 4]
            if ((b.x - a.x) * (e.y - b.y) - (b.y - a.y) * (e.x - b.x) <= 0) return false
        }
        return true
    }

    private fun hough(m: Maps, from: Float, map: FloatArray, other: FloatArray, skipTexture: Boolean): Array<FloatArray> {
        val n = (2 * TILT / ANGLE_STEP).roundToInt() + 1
        val off = m.w + m.h
        val cs = FloatArray(n) { cos(Math.toRadians((from + it * ANGLE_STEP).toDouble())).toFloat() }
        val sn = FloatArray(n) { sin(Math.toRadians((from + it * ANGLE_STEP).toDouble())).toFloat() }
        val idx = IntArray(m.w * m.h); var k = 0
        // 線は少なくとも数画素まっすぐ続く。布目・木目・畳などの細かい模様は続かないので除く
        val along = if (from == -TILT) m.w else 1; val across = if (from == -TILT) 1 else m.w
        for (y in 6 until m.h - 6) for (x in 6 until m.w - 6) {
            val i = y * m.w + x
            if (map[i] <= RIDGE || map[i] <= other[i]) continue
            if (!skipTexture) { idx[k++] = i; continue }
            var run = 0
            for (d in 2..5) {
                val e = if (d <= 3) 1 else 2
                for (sg in intArrayOf(-1, 1)) for (q in -e..e) if (map[i + sg * d * along + q * across] > RIDGE) { run++; break }
            }
            if (run >= 6) idx[k++] = i
        }
        return (0 until n).toList().onAllCores { j ->
            val row = FloatArray(2 * off + 2)
            val c = cs[j]; val s = sn[j]
            for (t in 0 until k) { val i = idx[t]; row[((i % m.w) * c + (i / m.w) * s + off + 0.5f).toInt()] += 1f }
            row
        }.toTypedArray()
    }

    /** 票の多い直線を、近いもの (角度 ±3°・ρ ±3) を除きながら選ぶ */
    private fun peaks(acc: Array<FloatArray>, from: Float, off: Int, minVotes: Float, maxN: Int = 70): List<Line> {
        val a = Array(acc.size) { j ->
            val row = acc[j]
            FloatArray(row.size) { i -> row[i] + 0.5f * (if (i > 0) row[i - 1] else 0f) + 0.5f * (if (i < row.size - 1) row[i + 1] else 0f) }
        }
        // 角度ごとの一番大きい票を覚えておき、消した行だけ数え直す
        val top = IntArray(a.size)
        fun scan(j: Int) { val r = a[j]; var b = 0; for (i in r.indices) if (r[i] > r[b]) b = i; top[j] = b }
        for (j in a.indices) scan(j)
        val da = (3f / ANGLE_STEP).roundToInt()
        val out = ArrayList<Line>()
        while (out.size < maxN) {
            var bj = 0
            for (j in a.indices) if (a[j][top[j]] > a[bj][top[bj]]) bj = j
            val bi = top[bj]; val v = a[bj][bi]
            if (v < minVotes) break
            out.add(Line(from + bj * ANGLE_STEP, (bi - off).toFloat(), v))
            for (j in max(0, bj - da)..min(a.size - 1, bj + da)) {
                for (i in max(0, bi - 3)..min(a[j].size - 1, bi + 3)) a[j][i] = 0f
                if (abs(top[j] - bi) <= 3) scan(j)
            }
        }
        return out
    }

    /**
     * n 本の線の並びの候補 (両端の線の組) を良い順に。along はもう一方の向きの位置。
     * 遠近のある等間隔の並びは t / (t + r (1 - t)) と書ける (t は 0..1、r = 1 なら等間隔)
     */
    private fun series(lines: List<Line>, along: Float, m: Maps, horizontal: Boolean, n: Int, quick: Boolean): List<Pair<Line, Line>> {
        if (lines.size < 6) return emptyList()
        val sorted = lines.sortedBy { it.at(along) }
        val ps = FloatArray(sorted.size) { sorted[it].at(along) }
        val top = lines.take(n).map { it.votes }.average().toFloat()
        class Cand(val score: Float, val a: Int, val b: Int, val ka: Int, val kb: Int, val r: Float, val p0: Float, val p1: Float)
        fun f(k: Int, r: Float): Float { val t = k / (n - 1f); return t / (t + r * (1 - t)) }
        fun nearest(p: Float): Int {
            val i = ps.binarySearch(p).let { if (it < 0) -it - 1 else it }
            return if (i == 0) 0 else if (i == ps.size || p - ps[i - 1] < ps[i] - p) i - 1 else i
        }
        val ratios = FloatArray(17) { 0.72f + it * 0.035f }.let { a -> FloatArray(17) { i -> if (i <= 8) a[i] else 1f / a[16 - i] } }
        val fs = Array(ratios.size) { i -> FloatArray(n) { k -> f(k, ratios[i]) } }
        val anchors = listOf(0 to n - 1, 1 to n - 1, 0 to n - 2, 1 to n - 2)
        val cands = ArrayList<Cand>()
        for (a in ps.indices) for (b in a + 1 until ps.size) {
            val span = ps[b] - ps[a]
            if (span < m.short * 0.2f || span < (n - 1) * 5f) continue
            for ((ka, kb) in anchors) for (ri in ratios.indices step (if (quick) 2 else 1)) {
                val g = fs[ri]
                val scale = span / (g[kb] - g[ka]); val base = ps[a] - g[ka] * scale
                var s = 0f; var miss = 0
                for (k in 0 until n) {
                    val p = base + g[k] * scale
                    val gap = (if (k < n - 1) g[k + 1] - g[k] else g[k] - g[k - 1]) * scale
                    val i = nearest(p)
                    val d = abs(ps[i] - p) / gap
                    if (d < 0.2f) s += (1f - 2 * d) * (0.5f + 0.5f * min(1f, sorted[i].votes / top)) else if (++miss > n * 0.4f) break
                }
                if (miss > n * 0.4f) continue
                cands.add(Cand(s, a, b, ka, kb, ratios[ri], base, base + scale))
            }
        }
        cands.sortByDescending { it.score }
        val out = ArrayList<Pair<Line, Line>>(); val seen = ArrayList<Cand>()
        for (c in cands) {
            val eps = max(2f, (c.p1 - c.p0) / (n - 1) * 0.25f)
            if (seen.any { abs(c.p0 - it.p0) < eps && abs(c.p1 - it.p1) < eps }) continue
            seen.add(c)
            val la = sorted[c.a]; val lb = sorted[c.b]
            // 端の線が見つかっていなければ、2 か所で位置を延ばして線を作る
            fun end(k: Int): Line {
                if (k == c.ka) return la
                if (k == c.kb) return lb
                val size = if (horizontal) m.w else m.h
                val t = (f(k, c.r) - f(c.ka, c.r)) / (f(c.kb, c.r) - f(c.ka, c.r))
                val q = listOf(size * 0.25f, size * 0.75f).map { s -> val v = la.at(s) + t * (lb.at(s) - la.at(s)); if (horizontal) s to v else v to s }
                val nx = -(q[1].second - q[0].second); val ny = q[1].first - q[0].first; val len = hypot(nx, ny)
                return Line(Math.toDegrees(atan2(ny, nx).toDouble()).toFloat(), (nx * q[0].first + ny * q[0].second) / len, 0f)
            }
            out.add(end(0) to end(n - 1))
            if (out.size >= 20) break
        }
        return out
    }

    private fun cross(p: Line, q: Line): ImagePoint? {
        val det = p.c * q.s - p.s * q.c
        if (abs(det) < 1e-4f) return null
        return ImagePoint((p.rho * q.s - p.s * q.rho) / det, (p.c * q.rho - p.rho * q.c) / det)
    }

    /**
     * 格子がどれだけ本当の線に乗るか。交点と交点の間ごとに見て、乗っていれば 1、石で隠れていれば 0.75。
     * 外枠の外まで線が続いている分は引く
     */
    private fun support(c: List<ImagePoint>, n: Int, m: Maps): Float {
        val hm = Homography.of(c) ?: return 0f
        val g = (n - 1).toDouble()
        val w = m.w; val h = m.h
        fun idx(u: Double, v: Double): Int {
            val x = hm.x(u / g, v / g); val y = hm.y(u / g, v / g)
            if (!(x >= 2 && y >= 2 && x < w - 2 && y < h - 2)) return -1
            return (y + 0.5).toInt() * w + (x + 0.5).toInt()
        }
        fun onLine(u: Double, v: Double, vertical: Boolean): Boolean {
            val i = idx(u, v); if (i < 0) return false
            val map = if (vertical) m.vMap else m.hMap; val d = if (vertical) 1 else w
            return map[i] > RIDGE || map[i - d] > RIDGE || map[i + d] > RIDGE
        }
        // 盤の地の色: 目の真ん中 (石がかからない) の明るさと鮮やかさ。石の所はこれと違う色になる
        val cells = (n - 1) * (n - 1)
        val bl = FloatArray(cells); val bc = FloatArray(cells)
        for (y in 0 until n - 1) for (x in 0 until n - 1) {
            val i = idx(x + 0.5, y + 0.5)
            bl[y * (n - 1) + x] = if (i < 0) -1f else m.lum[i]; bc[y * (n - 1) + x] = if (i < 0) -1f else m.chroma[i]
        }
        val stone = BooleanArray(n * n)
        var stones = 0
        for (y in 0 until n) for (x in 0 until n) {
            var k = 0; var cnt = 0
            for (sy in intArrayOf(-1, 1)) for (sx in intArrayOf(-1, 1)) {
                val cx = x + (sx - 1) / 2; val cy = y + (sy - 1) / 2
                if (cx < 0 || cy < 0 || cx >= n - 1 || cy >= n - 1) continue
                val bi = cy * (n - 1) + cx
                if (bl[bi] < 0) continue
                val i = idx(x + sx * 0.22, y + sy * 0.22); if (i < 0) continue
                cnt++
                if (abs(m.lum[i] - bl[bi]) > 22 || abs(m.chroma[i] - bc[bi]) > 28) k++
            }
            if (cnt > 0 && k >= max(1, cnt - cnt / 4)) { stone[y * n + x] = true; stones++ }
        }
        var sum = 0f; var total = 0; var visible = 0; var hits = 0
        // 段・筋ごとの割合の一番悪いものも見る (一段ずれた枠は、端の線がまるごと外れる)
        var worst = 1f
        for (dir in 0..1) for (k in 0 until n) {
            var s = 0f
            for (t in 0 until n - 1) {
                val a = if (dir == 0) stone[k * n + t] else stone[t * n + k]
                val b = if (dir == 0) stone[k * n + t + 1] else stone[(t + 1) * n + k]
                var seg = 0f; var parts = 0
                fun probe(f: Double) {
                    parts++
                    if (if (dir == 0) onLine(t + f, k.toDouble(), false) else onLine(k.toDouble(), t + f, true)) seg += 1f
                }
                if (!a) { probe(0.2); probe(0.4) }
                if (!b) { probe(0.6); probe(0.8) }
                if (parts == 0) s += 0.75f else { s += seg / parts; visible++; hits += if (seg / parts > 0.7f) 1 else 0 }
                total++
            }
            sum += s
            worst = min(worst, s / (n - 1))
        }
        // 石ばかりに見える枠 (模様や文字の上) は、線が見えていないので信用しない
        if (visible < total * 0.12f) return 0f
        var out = 0; var outN = 0
        for (k in 1 until n - 1) for (side in 0..3) {
            val e = if (side % 2 == 0) 0.0 else g
            val o = if (side % 2 == 0) -1 else 1
            val p = if (side < 2) (if (side == 0) k else (n - 1) * n + k) else (if (side == 2) k * n else k * n + n - 1)
            // 1 目外に石があって、その先がまた盤の地の色なら、盤はもっと広い
            val q = (n - 2) * (n - 1)
            val near = if (side < 2) (if (side == 0) k else q + k) else (if (side == 2) k * (n - 1) else k * (n - 1) + n - 2)
            fun at(a: Double, b: Double) = if (side < 2) idx(a, b) else idx(b, a)
            fun differs(i: Int) = i >= 0 && (abs(m.lum[i] - bl[near]) > 35 || abs(m.chroma[i] - bc[near]) > 45)
            val stoneAt = at(k.toDouble(), e + o); val beyond = at(k + 0.5, e + o * 1.5); val between = at(k + 0.5, e + o * 0.5)
            if (bl[near] >= 0 && stoneAt >= 0 && beyond >= 0 && between >= 0 && differs(stoneAt) && !differs(beyond) && !differs(between) &&
                differs(at(k - 0.25, e + o * 1.25)) && differs(at(k + 0.25, e + o * 0.75))
            ) { outN++; out++; continue }
            if (stone[p]) continue
            outN++
            // 枠が少し傾いていても見逃さないよう、線の横にも幅を持たせて見る
            val hit = OUTSIDE.all { d -> ACROSS.any { q -> if (side < 2) onLine(k + q, e + o * d, true) else onLine(e + o * d, k + q, false) } }
            if (hit) out++
        }
        val penalty = if (outN == 0) 0f else out.toFloat() / outN
        return 0.75f * sum / total + 0.25f * worst - 0.5f * penalty
    }

    /** 四隅を少しずつ動かして、格子がより線に乗る位置を探す */
    private fun refine(c0: List<ImagePoint>, n: Int, m: Maps, s0: Float): Pair<List<ImagePoint>, Float> {
        val c = c0.toMutableList()
        var cur = s0
        var step = max(1f, hypot(c[1].x - c[0].x, c[1].y - c[0].y) / (n - 1) * 0.16f)
        repeat(6) {
            var moved = false
            for (i in 0 until 4) for (d in 0 until 4) {
                val old = c[i]
                c[i] = ImagePoint(old.x + (if (d == 0) step else if (d == 1) -step else 0f), old.y + (if (d == 2) step else if (d == 3) -step else 0f))
                val v = support(c, n, m)
                if (v > cur + 1e-4f) { cur = v; moved = true } else c[i] = old
            }
            if (!moved) step /= 2
        }
        return c to cur
    }

    /** 見つからなかったときに出す枠 (画像の真ん中の正方形) */
    fun fallback(w: Int, h: Int): List<ImagePoint> {
        val r = min(w, h) * 0.4f
        return listOf(ImagePoint(w / 2f - r, h / 2f - r), ImagePoint(w / 2f + r, h / 2f - r), ImagePoint(w / 2f + r, h / 2f + r), ImagePoint(w / 2f - r, h / 2f + r))
    }
}
