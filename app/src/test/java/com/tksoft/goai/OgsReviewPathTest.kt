package com.tksoft.goai

import org.junit.Assert.assertEquals
import org.junit.Test

class OgsReviewPathTest {
    @Test
    fun decodesMovesAndPasses() {
        assertEquals(listOf(Move.Play(3, 3), Move.Pass, Move.Play(15, 15)), OgsReviewPath.decode("dd..pp", 19))
    }

    @Test
    fun stopsAtEditedStones() {
        assertEquals(listOf(Move.Play(0, 0)), OgsReviewPath.decode("aa!1bbcc", 19))
    }

    @Test
    fun outOfBoardIsPass() {
        assertEquals(listOf(Move.Pass), OgsReviewPath.decode("ss", 9))
    }

    @Test
    fun roundTrip() {
        val moves = listOf(Move.Play(2, 6), Move.Pass, Move.Play(4, 4))
        assertEquals(moves, OgsReviewPath.decode(OgsReviewPath.encode(moves), 9))
    }

}
