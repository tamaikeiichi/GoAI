package com.tksoft.goai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 途中の局面 (写真から読み込んだものなど) から始まる棋譜 */
class PositionTest {
    @Test
    fun estimatesCapturesFromStonesAndTurn() {
        // 実際に打ち進めて、どの局面でも石の数と手番から求めた差がアゲハマの差と一致する
        var g = GoGame(5)
        val moves = listOf(0 to 1, 0 to 0, 1 to 0, 4 to 4, 3 to 4, 2 to 2, 4 to 3, 2 to 3, 2 to 1)
        for ((x, y) in moves) {
            g = g.play(Move.Play(x, y))!!
            assertEquals(g.capturedByBlack - g.capturedByWhite, GoGame.estimateCaptures(g.board, g.toPlay))
        }
        assertEquals(2, g.capturedByBlack)
    }

    @Test
    fun capturesOfBothSides() {
        val g = GoGame(9, listOf(4 to 4), listOf(2 to 2), Stone.BLACK, startCaptures = 2, startCapturesEach = 3)
        assertEquals(5, g.capturedByBlack)
        assertEquals(3, g.capturedByWhite)
        assertEquals(5, g.play(Move.Play(0, 0))!!.undo().capturedByBlack)
        assertFalse(g.sameStart(GoGame(9, listOf(4 to 4), listOf(2 to 2), Stone.BLACK, 2)))
    }

    /** 実機で読んだ 9 子局 (黒19・白10)。置石を数に入れないと「黒 +8」になっていた */
    @Test
    fun estimatesHandicapGame() {
        val white = listOf(15 to 1, 13 to 2, 16 to 2, 16 to 3, 16 to 5, 16 to 6, 17 to 7, 17 to 8, 15 to 16, 16 to 16)
        val black = GoGame.handicapPoints(19, 9) + listOf(6 to 2, 15 to 2, 12 to 4, 14 to 5, 15 to 6, 16 to 7, 16 to 8, 17 to 9, 16 to 15, 14 to 16)
        val b = GoGame(19, black, white).board
        assertEquals(9, GoGame.guessHandicap(b))
        assertEquals(Stone.WHITE, GoGame.guessToPlay(b, 9))
        assertEquals(0, GoGame.estimateCaptures(b, Stone.WHITE, 9))
        // どの置石の数でも、打ち進めたどの局面でも合う
        for (h in 2..9) {
            var g = GoGame(19, GoGame.handicapPoints(19, h))
            for (m in listOf(0 to 0, 1 to 0, 5 to 5, 0 to 1, 6 to 6)) {
                g = g.play(Move.Play(m.first, m.second))!!
                assertEquals(g.capturedByBlack - g.capturedByWhite, GoGame.estimateCaptures(g.board, g.toPlay, h))
            }
            val start = GoGame(19, GoGame.handicapPoints(19, h)).play(Move.Play(0, 0))!!
            // 2 子局の白の 1 手目のあとは黒が 1 つ多いだけで、互先と見分けられない
            assertEquals(if (h == 2) 0 else h, GoGame.guessHandicap(start.board))
            assertEquals(start.toPlay, GoGame.guessToPlay(start.board, h))
        }
        // 互先で星に黒があっても、石の数が合っていれば置き碁とはみなさない
        assertEquals(0, GoGame.guessHandicap(GoGame(19, GoGame.handicapPoints(19, 2), listOf(3 to 3, 15 to 15)).board))
    }

    @Test
    fun startsFromSetup() {
        val g = GoGame(9, listOf(4 to 4, 3 to 3), listOf(2 to 2), Stone.BLACK, -3)
        assertTrue(g.isSetup)
        assertEquals(0, g.handicapCount)
        assertEquals(3, g.capturedByWhite)
        val h = g.play(Move.Play(0, 0))!!
        assertEquals(Stone.WHITE, h.toPlay)
        assertTrue(h.undo().sameStart(g))
        assertNull(g.play(Move.Play(2, 2)))
        assertFalse(GoGame(9, GoGame.handicapPoints(9, 3)).isSetup)
        assertEquals(setOf(0 to 0), GoGame(9, listOf(0 to 0), listOf(1 to 0, 0 to 1)).board.stonesWithoutLiberties())
    }

    @Test
    fun sgfRoundTrip() {
        val root = GoNode(GoGame(9, listOf(4 to 4), listOf(2 to 2, 6 to 6), Stone.WHITE))
        root.childFor(Move.Play(1, 1))!!
        val text = Sgf.write(KifuRecord(root, 6.5, Rules.JAPANESE, "", "", null))
        assertTrue(text, "AB[ee]AW[cc][gg]PL[W]" in text && "HA[" !in text)
        assertTrue(SgfParser.parse(text).root.game.sameStart(root.game))
        // 手の無い詰碁。PL が無ければ黒番
        assertEquals(Stone.WHITE, SgfParser.parse("(;SZ[9]AB[aa]AW[bb]PL[W])").root.game.toPlay)
        assertEquals(Stone.BLACK, SgfParser.parse("(;SZ[9]AB[aa]AW[bb])").root.game.toPlay)
    }
}
