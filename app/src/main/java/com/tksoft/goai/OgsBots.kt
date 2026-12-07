package com.tksoft.goai

import org.json.JSONArray
import org.json.JSONObject

/**
 * OGS のボット (WebSocket の active-bots で来る1体)。config はボットが受ける条件
 * (盤の大きさ・持ち時間の方式と範囲・レーティング対局にするか)。config が無いボットもいる
 */
data class OgsBot(
    val id: Long,
    val username: String,
    val ranking: Double,
    /** 受け付けていない理由 (受け付けていれば null) */
    val disabled: String?,
    val config: JSONObject?,
) {
    /**
     * size 路・speed・system のレーティングなし・互先の対局を、このボットが受けそうなら、送る持ち時間 (time_control_parameters)。
     * 持ち時間は OGS のサイトの自動マッチングと同じ値を、ボットの受ける範囲に収めたもの。受けなければ null。
     * OGS のサイト (bots.ts の getAcceptableTimeSetting) と同じ確かめ方をする
     */
    fun timeControlFor(size: Int, speed: OgsSpeed, system: OgsTimeSystem): JSONObject? {
        if (disabled != null) return null
        val c = config ?: return OgsBots.standardTimeControl(size, speed, system)
        if (c.optInt("_config_version", 1) == 0) return OgsBots.standardTimeControl(size, speed, system)
        if (!boardSizeAllowed(c.opt("allowed_board_sizes"), size)) return null
        if (!c.optBoolean("allow_unranked", true)) return null
        c.optJSONArray("allowed_time_control_systems")?.let { systems ->
            if ((0 until systems.length()).none { systems.optString(it) == system.api }) return null
        }
        var useSpeed = speed.api
        var settings = c.optJSONObject("allowed_${speed.api}_settings")?.optJSONObject(system.api)
        // 古い (版 1 の) 設定にはラピッドが無く、サーバーがライブとして扱う
        if (settings == null && speed == OgsSpeed.RAPID && c.optInt("_config_version", 1) == 1) {
            settings = c.optJSONObject("allowed_live_settings")?.optJSONObject(system.api)
            useSpeed = "live"
        }
        settings ?: return null
        val tc = OgsBots.standardTimeControl(size, speed, system).put("speed", useSpeed)
        fun clamp(key: String, rangeKey: String) {
            val r = settings.optJSONArray(rangeKey) ?: return
            if (r.length() < 2) return
            tc.put(key, tc.optInt(key).coerceIn(r.optInt(0), r.optInt(1)))
        }
        when (system) {
            OgsTimeSystem.BYOYOMI -> {
                clamp("main_time", "main_time_range")
                clamp("periods", "periods_range")
                clamp("period_time", "period_time_range")
            }
            OgsTimeSystem.FISCHER -> {
                if (c.optInt("_config_version", 1) == 1) clamp("initial_time", "max_time_range")
                else clamp("max_time", "max_time_range")
                clamp("time_increment", "time_increment_range")
                // 最初の持ち時間は上限を超えないように
                tc.put("initial_time", minOf(tc.optInt("initial_time"), tc.optInt("max_time")))
            }
        }
        return tc
    }

    private fun boardSizeAllowed(sizes: Any?, size: Int): Boolean = when (sizes) {
        null, JSONObject.NULL, "all", "square" -> true
        is JSONObject -> {
            val w = sizes.optJSONArray("width_range")
            val h = sizes.optJSONArray("height_range")
            (w == null || size in w.optInt(0)..w.optInt(1)) && (h == null || size in h.optInt(0)..h.optInt(1))
        }
        is JSONArray -> (0 until sizes.length()).map { sizes.optInt(it) }.let { it == listOf(0) || size in it }
        is Number -> sizes.toInt() == 0 || sizes.toInt() == size
        else -> false
    }

    companion object {
        fun parse(obj: JSONObject): OgsBot? {
            val id = obj.optLong("id", 0L).takeIf { it > 0 } ?: return null
            return OgsBot(
                id = id,
                username = obj.optString("username"),
                ranking = obj.optDouble("ranking", Double.NaN),
                disabled = obj.optString("disabled").takeIf { obj.has("disabled") && !obj.isNull("disabled") && it.isNotEmpty() },
                config = obj.optJSONObject("config"),
            )
        }
    }
}

object OgsBots {
    /** active-bots (id → ボット) を、弱い順に並べる */
    fun parseList(obj: JSONObject): List<OgsBot> =
        obj.keys().asSequence().mapNotNull { obj.optJSONObject(it)?.let(OgsBot::parse) }
            .sortedBy { if (it.ranking.isNaN()) Double.MAX_VALUE else it.ranking }
            .toList()

    /** OGS のサイトの自動マッチング (SPEED_OPTIONS) と同じ持ち時間 */
    fun standardTimeControl(size: Int, speed: OgsSpeed, system: OgsTimeSystem): JSONObject {
        val big = when {
            size >= 19 -> 2
            size >= 13 -> 1
            else -> 0
        }
        val tc = JSONObject().put("system", system.api).put("time_control", system.api).put("speed", speed.api)
            .put("pause_on_weekends", false)
        return when (system) {
            OgsTimeSystem.BYOYOMI -> {
                val (main, periodTime) = when (speed) {
                    OgsSpeed.BLITZ -> 30 to 10
                    OgsSpeed.RAPID -> listOf(120, 180, 300)[big] to 30
                    OgsSpeed.LIVE -> listOf(300, 600, 1200)[big] to 30
                }
                tc.put("main_time", main).put("periods", 5).put("period_time", periodTime)
            }
            OgsTimeSystem.FISCHER -> {
                val (initial, increment, max) = when (speed) {
                    OgsSpeed.BLITZ -> Triple(30, 5, 300)
                    OgsSpeed.RAPID -> Triple(listOf(120, 180, 300)[big], 7, listOf(1200, 1800, 3000)[big])
                    OgsSpeed.LIVE -> Triple(listOf(180, 300, 600)[big], 10, listOf(1800, 1800, 3600)[big])
                }
                tc.put("initial_time", initial).put("time_increment", increment).put("max_time", max)
            }
        }
    }

    /** ボットへの挑戦状 (レーティングなし・互先・黒白はおまかせ) */
    fun challenge(size: Int, rules: Rules?, timeControl: JSONObject): JSONObject = JSONObject()
        .put("initialized", false)
        .put("min_ranking", -1000)
        .put("max_ranking", 1000)
        .put("challenger_color", "automatic")
        .put("invite_only", false)
        .put(
            "game",
            JSONObject()
                .put("name", "Friendly Match")
                .put("rules", (rules ?: Rules.JAPANESE).gtp)
                .put("ranked", false)
                .put("width", size)
                .put("height", size)
                .put("handicap", 0)
                .put("komi_auto", "automatic")
                .put("disable_analysis", false)
                .put("initial_state", JSONObject.NULL)
                .put("private", false)
                .put("time_control", timeControl.optString("system"))
                .put("time_control_parameters", timeControl)
                .put("pause_on_weekends", false),
        )
}
