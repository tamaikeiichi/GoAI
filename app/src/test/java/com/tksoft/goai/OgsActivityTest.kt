package com.tksoft.goai

import org.junit.Assert.assertEquals
import org.junit.Test

class OgsActivityTest {
    private fun entry(uuid: String, id: Long, rank: Double, vararg opts: Triple<Int, String, String>) =
        OgsAvailableEntry(uuid, id, rank, 3, 3, opts.toList())

    private val recent = mapOf(
        "9x9" to mapOf("rapid" to mapOf("byoyomi" to 8, "fischer" to 2), "blitz" to mapOf("fischer" to 0)),
        "19x19" to mapOf("rapid" to mapOf("fischer" to 10)),
    )

    @Test
    fun waitingWithinRankRangeIsGreen() {
        val m = OgsActivityModel(listOf(entry("a", 2, 25.0, Triple(13, "blitz", "fischer"))), recent, 1, 24.0, 3, 3)
        assertEquals(OgsActivity.WAITING, m.size(13))
        assertEquals(OgsActivity.WAITING, m.speed(setOf(13), OgsSpeed.BLITZ, OgsTimeSystem.FISCHER))
        assertEquals(OgsActivity.WAITING, m.system(setOf(13), setOf(OgsSpeed.BLITZ, OgsSpeed.RAPID), OgsTimeSystem.FISCHER))
        assertEquals(listOf(Triple(13, OgsSpeed.BLITZ, OgsTimeSystem.FISCHER) to 1), m.waitingByCondition())
    }

    @Test
    fun outOfRangeOrSelfIsIgnored() {
        val m = OgsActivityModel(
            listOf(entry("a", 2, 30.0, Triple(13, "blitz", "fischer")), entry("b", 1, 24.0, Triple(13, "blitz", "fischer"))),
            null, 1, 24.0, 3, 3,
        )
        assertEquals(OgsActivity.NONE, m.size(13))
    }

    @Test
    fun popularFromRecentStats() {
        val m = OgsActivityModel(emptyList(), recent, 1, 24.0, 3, 3)
        // 9路は 10/20 > 0.33、19路も 10/20
        assertEquals(OgsActivity.POPULAR, m.size(9))
        assertEquals(OgsActivity.NONE, m.size(13))
        // 9路のラピッド秒読みは 8/10 > 0.2、ブリッツのフィッシャーは 0
        assertEquals(OgsActivity.POPULAR, m.speed(setOf(9), OgsSpeed.RAPID, OgsTimeSystem.BYOYOMI))
        assertEquals(OgsActivity.NONE, m.speed(setOf(9), OgsSpeed.BLITZ, OgsTimeSystem.FISCHER))
    }
}
