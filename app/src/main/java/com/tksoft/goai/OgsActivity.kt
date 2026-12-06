package com.tksoft.goai

import org.json.JSONObject

/**
 * OGS で今、自動マッチングの相手を待っている人 (automatch/available/add で来る1件)。
 * options は (盤の大きさ, 速さ, 持ち時間の方式) の組 (例: 9, "rapid", "byoyomi")
 */
data class OgsAvailableEntry(
    val uuid: String,
    val playerId: Long,
    val boundedRank: Double,
    val lowerRankDiff: Int,
    val upperRankDiff: Int,
    val options: List<Triple<Int, String, String>>,
) {
    companion object {
        fun parse(obj: JSONObject): OgsAvailableEntry? {
            val uuid = obj.optString("uuid").ifEmpty { return null }
            val player = obj.optJSONObject("player") ?: return null
            val prefs = obj.optJSONObject("preferences") ?: return null
            val opts = prefs.optJSONArray("size_speed_options") ?: return null
            val options = (0 until opts.length()).mapNotNull { i ->
                val o = opts.optJSONObject(i) ?: return@mapNotNull null
                val size = o.optString("size").substringBefore('x').toIntOrNull() ?: return@mapNotNull null
                Triple(size, o.optString("speed"), o.optString("system"))
            }
            return OgsAvailableEntry(
                uuid = uuid,
                playerId = player.optLong("id", 0L),
                boundedRank = player.optDouble("bounded_rank", Double.NaN),
                lowerRankDiff = prefs.optInt("lower_rank_diff", 0),
                upperRankDiff = prefs.optInt("upper_rank_diff", 0),
                options = options,
            )
        }
    }
}

/** 対局条件のボタンに出す、その条件の今の様子 (OGS のサイトの緑の点・灰色の点と同じ) */
enum class OgsActivity {
    /** 自分の棋力の幅で、この条件で今待っている人がいる (緑) */
    WAITING,
    /** 自分の棋力の幅で、過去30分によく選ばれた条件 (灰色) */
    POPULAR,
    NONE,
}

/**
 * 待っている人と最近の対局数から、対局条件のボタンの様子を決める。OGS のサイトの QuickMatch と同じ決め方をする。
 * recent は termination-api/automatch-stats の結果 (盤の大きさ "9x9" → 速さ → 方式 → 過去30分の対局数)。
 * myRank が null (ログインしていない) なら、待っている人を棋力で絞らない
 */
class OgsActivityModel(
    entries: Collection<OgsAvailableEntry>,
    private val recent: Map<String, Map<String, Map<String, Int>>>?,
    myId: Long?,
    myRank: Double?,
    lowerRankDiff: Int,
    upperRankDiff: Int,
) {
    /** 自分と組める (棋力の幅がお互いに合う) 待っている人。通信対局の人は除く */
    private val eligible: List<OgsAvailableEntry> = entries.filter { e ->
        val rankOk = myRank == null || (
            e.playerId != myId &&
                e.boundedRank >= myRank - lowerRankDiff && e.boundedRank <= myRank + upperRankDiff &&
                myRank >= e.boundedRank - e.lowerRankDiff && myRank <= e.boundedRank + e.upperRankDiff
            )
        rankOk && e.options.firstOrNull()?.second != "correspondence"
    }

    private fun waiting(size: Int, speed: String, system: String) =
        eligible.any { e -> e.options.any { it.first == size && it.second == speed && it.third == system } }

    private fun recentCount(size: Int, speed: String, system: String) = recent?.get("${size}x$size")?.get(speed)?.get(system) ?: 0

    /** その盤の大きさの、通信対局を除いた最近の対局数 */
    private fun recentTotal(size: Int) = SPEEDS.sumOf { sp -> SYSTEMS.sumOf { sy -> recentCount(size, sp, sy) } }

    /** 盤の大きさのボタン */
    fun size(size: Int): OgsActivity {
        if (eligible.any { e -> e.options.any { it.first == size } }) return OgsActivity.WAITING
        val total = OgsMatchPrefs.SIZES.sumOf { recentTotal(it) }
        if (total <= 0) return OgsActivity.NONE
        return if (recentTotal(size).toDouble() / total > 0.33) OgsActivity.POPULAR else OgsActivity.NONE
    }

    /** 速さと方式の組。選んでいる盤の大きさのどれかで待っている人がいれば緑、よく選ばれていれば灰色 */
    fun speedSystem(sizes: Set<Int>, speed: OgsSpeed, system: OgsTimeSystem): OgsActivity {
        if (sizes.any { waiting(it, speed.api, system.api) }) return OgsActivity.WAITING
        val popular = sizes.any { n ->
            val total = recentTotal(n)
            total > 0 && recentCount(n, speed.api, system.api).toDouble() / total > 0.2
        }
        return if (popular) OgsActivity.POPULAR else OgsActivity.NONE
    }

    /** 速さのボタン (今の持ち時間の方式で) */
    fun speed(sizes: Set<Int>, speed: OgsSpeed, system: OgsTimeSystem) = speedSystem(sizes, speed, system)

    /** 持ち時間の方式のボタン (選んでいる速さのどれかで) */
    fun system(sizes: Set<Int>, speeds: Set<OgsSpeed>, system: OgsTimeSystem): OgsActivity {
        val all = speeds.map { speedSystem(sizes, it, system) }
        return when {
            OgsActivity.WAITING in all -> OgsActivity.WAITING
            OgsActivity.POPULAR in all -> OgsActivity.POPULAR
            else -> OgsActivity.NONE
        }
    }

    /**
     * 自分の棋力の幅で待っている人の数を、(盤の大きさ, 速さ, 方式) ごとに多い順に。
     * 同じ条件で待っている人はすぐ組まれるので、探しているあいだは「条件を変えれば打てるか」の目安になる
     */
    fun waitingByCondition(): List<Pair<Triple<Int, OgsSpeed, OgsTimeSystem>, Int>> {
        val counts = mutableMapOf<Triple<Int, OgsSpeed, OgsTimeSystem>, Int>()
        for (e in eligible) {
            // 1人が複数の条件を選んでいれば、それぞれに数える (同じ条件は1回だけ)
            e.options.mapNotNull { (size, speed, system) ->
                val sp = OgsSpeed.entries.firstOrNull { it.api == speed } ?: return@mapNotNull null
                val sy = OgsTimeSystem.entries.firstOrNull { it.api == system } ?: return@mapNotNull null
                Triple(size, sp, sy)
            }.toSet().forEach { counts[it] = (counts[it] ?: 0) + 1 }
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    companion object {
        private val SPEEDS = listOf("blitz", "rapid", "live")
        private val SYSTEMS = listOf("fischer", "byoyomi")

        /** automatch-stats の結果を読む */
        fun parseRecent(obj: JSONObject): Map<String, Map<String, Map<String, Int>>> =
            obj.keys().asSequence().associateWith { size ->
                val bySpeed = obj.optJSONObject(size) ?: JSONObject()
                bySpeed.keys().asSequence().associateWith { speed ->
                    val bySystem = bySpeed.optJSONObject(speed) ?: JSONObject()
                    bySystem.keys().asSequence().associateWith { bySystem.optInt(it, 0) }
                }
            }
    }
}
