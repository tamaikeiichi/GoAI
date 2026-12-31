package com.tksoft.goai

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max

/** 画像から読み取った盤。unsure は確かでない点 */
class ReadBoard(val board: Board, val unsure: Set<Pair<Int, Int>>)

/**
 * 交点の画像を 空き・黒・白 に見分ける小さな CNN。学習は tools/board_recognition/train.py で行い、
 * 重み (assets/stone_cnn.weights) を読んで、端末の中だけで計算する (ライブラリもサーバーも使わない)
 */
class StoneReader(input: InputStream) {
    private class Layer(val out: Int, val inN: Int, val w: FloatArray, val b: FloatArray)

    private val cell: Int
    private val convs: List<Layer>
    private val dense: List<Layer>

    init {
        val buf = ByteBuffer.wrap(input.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        require(String(ByteArray(4).also { buf.get(it) }) == "GSCN" && buf.int == 1) { "not a stone CNN weights file" }
        cell = buf.int
        val n = buf.int
        fun floats(k: Int) = FloatArray(k) { buf.float }
        fun layer(kernel: Int): Layer { val o = buf.int; val i = buf.int; return Layer(o, i, floats(o * i * kernel), floats(o)) }
        convs = List(n) { layer(9) }
        dense = List(2) { layer(1) }
    }

    /** corners は四隅の交点 (左上・右上・右下・左下) */
    fun read(image: PixelImage, corners: List<ImagePoint>, size: Int): ReadBoard? {
        val p = probabilities(image, corners, size) ?: return null
        var board = Board(size)
        val unsure = mutableSetOf<Pair<Int, Int>>()
        for (y in 0 until size) for (x in 0 until size) {
            val q = p[y * size + x]
            val k = if (q[1] > q[0] && q[1] >= q[2]) 1 else if (q[2] > q[0]) 2 else 0
            if (k > 0) board = board.withStone(x, y, if (k == 1) Stone.BLACK else Stone.WHITE)
            if (q[k] < SURE) unsure.add(x to y)
        }
        return ReadBoard(board, unsure)
    }

    /** 交点ごとの [空き, 黒, 白] の確率 (上の段から、左から) */
    fun probabilities(image: PixelImage, corners: List<ImagePoint>, size: Int): List<FloatArray>? {
        val hm = Homography.of(corners) ?: return null
        val g = size - 1.0
        val rgb = FloatArray(3)
        // 盤の地の色: 目の真ん中 (石がかからない) の色の中央値
        val n = (size - 1) * (size - 1)
        val mid = Array(3) { FloatArray(n) }
        for (i in 0 until n) {
            val u = (i % (size - 1) + 0.5) / g; val v = (i / (size - 1) + 0.5) / g
            pixel(image, hm.x(u, v), hm.y(u, v), rgb)
            for (c in 0..2) mid[c][i] = rgb[c]
        }
        val base = FloatArray(3) { c -> mid[c].sort(); (mid[c][(n - 1) / 2] + mid[c][n / 2]) / 2 }
        val side = 2 * cell
        return List(size * size) { i ->
            val x = FloatArray(3 * cell * cell)
            for (sy in 0 until side) for (sx in 0 until side) {
                val u = (i % size + ((sx + 0.5) / side * 2 - 1) * SPAN) / g
                val v = (i / size + ((sy + 0.5) / side * 2 - 1) * SPAN) / g
                pixel(image, hm.x(u, v), hm.y(u, v), rgb)
                val k = (sy / 2) * cell + sx / 2
                for (c in 0..2) x[c * cell * cell + k] += (rgb[c] - base[c]) / 256f  // 4 点の平均を 64 で割る
            }
            classify(x)
        }
    }

    /** 双線形で 1 点の色を読む。画像の外は端の色 */
    private fun pixel(m: PixelImage, x: Double, y: Double, out: FloatArray) {
        val cx = if (x.isNaN()) 0.0 else x.coerceIn(0.0, m.width - 1.0); val cy = if (y.isNaN()) 0.0 else y.coerceIn(0.0, m.height - 1.0)
        val x0 = cx.toInt(); val y0 = cy.toInt()
        val x1 = minOf(x0 + 1, m.width - 1); val y1 = minOf(y0 + 1, m.height - 1)
        val fx = (cx - x0).toFloat(); val fy = (cy - y0).toFloat()
        val a = m.pixels[y0 * m.width + x0]; val b = m.pixels[y0 * m.width + x1]
        val c = m.pixels[y1 * m.width + x0]; val d = m.pixels[y1 * m.width + x1]
        for (k in 0..2) {
            val s = 16 - 8 * k
            val top = (a shr s and 0xff) * (1 - fx) + (b shr s and 0xff) * fx
            val bottom = (c shr s and 0xff) * (1 - fx) + (d shr s and 0xff) * fx
            out[k] = top * (1 - fy) + bottom * fy
        }
    }

    private fun classify(input: FloatArray): FloatArray {
        var x = input
        var side = cell
        for (c in convs) { x = pool(conv(x, c, side), c.out, side); side /= 2 }
        val h = fully(x, dense[0]); for (i in h.indices) if (h[i] < 0) h[i] = 0f
        val z = fully(h, dense[1])
        val m = z.max(); var sum = 0f
        for (i in z.indices) { z[i] = exp(z[i] - m); sum += z[i] }
        for (i in z.indices) z[i] /= sum
        return z
    }

    /** 3x3 の畳み込み (まわりは 0) */
    private fun conv(x: FloatArray, l: Layer, side: Int): FloatArray {
        val plane = side * side
        val out = FloatArray(l.out * plane)
        for (o in 0 until l.out) {
            val ob = o * plane
            out.fill(l.b[o], ob, ob + plane)
            for (i in 0 until l.inN) for (ky in -1..1) for (kx in -1..1) {
                val w = l.w[(o * l.inN + i) * 9 + (ky + 1) * 3 + kx + 1]
                val from = max(0, -kx); val to = minOf(side, side - kx)
                for (y in max(0, -ky) until minOf(side, side - ky)) {
                    val r = ob + y * side; val s = i * plane + (y + ky) * side + kx
                    for (t in from until to) out[r + t] += w * x[s + t]
                }
            }
        }
        return out
    }

    /** ReLU と 2x2 の最大値 */
    private fun pool(x: FloatArray, ch: Int, side: Int): FloatArray {
        val half = side / 2
        return FloatArray(ch * half * half) { i ->
            val b = (i / (half * half)) * side * side + 2 * (i / half % half) * side + 2 * (i % half)
            max(0f, maxOf(x[b], x[b + 1], x[b + side], x[b + side + 1]))
        }
    }

    private fun fully(x: FloatArray, l: Layer) = FloatArray(l.out) { o ->
        var s = l.b[o]
        for (i in 0 until l.inN) s += l.w[o * l.inN + i] * x[i]
        s
    }

    companion object {
        /** 交点の上下左右何目までを見るか (学習と同じ) */
        private const val SPAN = 0.7
        /** これより確からしくなければ「?」を付ける */
        private const val SURE = 0.8f
    }
}
