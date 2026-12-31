package com.tksoft.goai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/** 合成の盤 (tools/board_recognition/synth.py で作ったもの) を、枠探しから石の読み取りまで通して確かめる */
class BoardReadTest {
    private fun check(name: String) {
        val img = readPixels(File("src/test/resources/board/$name.png"))
        val (size, corners, stones) = File("src/test/resources/board/$name.txt").readLines()
        val c = corners.split(" ").map { it.toFloat() }.chunked(2) { ImagePoint(it[0], it[1]) }
        val found = BoardLocator.find(img)
        assertNotNull(name, found)
        assertEquals(name, size.toInt(), found!!.size)
        val cell = hypot(c[1].x - c[0].x, c[1].y - c[0].y) / (found.size - 1)
        for (i in 0..3) {
            val d = hypot(found.corners[i].x - c[i].x, found.corners[i].y - c[i].y)
            assertTrue("$name corner $i off by $d (cell $cell)", d < cell * 0.25f)
        }
        val r = stoneReader().read(img, found.corners, found.size)!!
        // 解析の候補手の丸など、石と紛らわしい点は間違えてもよいが、そのときは「?」を付けること
        val wrong = stones.indices.map { it % found.size to it / found.size }
            .filter { (x, y) -> "ebw"[r.board[x, y].ordinal] != stones[y * found.size + x] }
        assertTrue("$name confidently wrong at ${wrong - r.unsure}", r.unsure.containsAll(wrong))
        assertTrue("$name wrong at $wrong", wrong.size <= 2)
    }

    @Test fun reads9() = check("b9")
    @Test fun reads13() = check("b13")
    @Test fun reads19() = check("b19")
    @Test fun readsDiagram() = check("diagram")

    @Test
    fun findsNothingInPlainImage() {
        assertEquals(null, BoardLocator.find(PixelImage(320, 240, IntArray(320 * 240) { 0xff808080.toInt() })))
    }
}
