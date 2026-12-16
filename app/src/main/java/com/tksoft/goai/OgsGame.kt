package com.tksoft.goai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import kotlin.math.floor

/** OGS の対局の段階 */
enum class OgsPhase { PLAY, STONE_REMOVAL, FINISHED;
    companion object {
        fun of(s: String?) = when (s) {
            "stone removal" -> STONE_REMOVAL
            "finished" -> FINISHED
            else -> PLAY
        }
    }
}

/** OGS の対局のチャットの1行 (対局者どうしの main・観戦者の spectator など) */
data class OgsChatLine(
    val id: String,
    val playerId: Long,
    val username: String,
    val body: String,
    /** 書いたときの手数 (分からなければ null) */
    val moveNumber: Int?,
    /** 書いた時刻 [秒] (分からなければ 0) */
    val date: Long = 0L,
) {
    companion object {
        /** game/<id>/chat の line を読む。文字でない本文 (解析の図など) は出さないので null */
        fun parse(line: JSONObject): OgsChatLine? {
            val body = line.opt("body") as? String ?: return null
            if (body.isBlank()) return null
            val playerId = line.optLong("player_id", 0L)
            val moveNumber = line.optInt("move_number", -1).takeIf { it >= 0 }
            val id = line.optString("chat_id", "").ifEmpty { "$playerId:${line.optLong("date", 0L)}:$body" }
            return OgsChatLine(id, playerId, line.optString("username", ""), body, moveNumber, line.optLong("date", 0L))
        }
    }
}

/**
 * OGS で対局中 (watching なら観戦中) の1局。サーバーから来た内容 (gamedata・move・clock など) を持つ。
 * 観戦中は、自分の対局でも石を打たない (myColor は null のまま)
 */
class OgsGame(val id: Long, val watching: Boolean = false) {
    /** gamedata を一度でも受け取ったか (受け取るまでは盤を作らない) */
    var loaded by mutableStateOf(false)
    var size = 19
    var komi = 6.5
    var rules = Rules.JAPANESE
    var handicap = 0
    /** 置石を黒が好きな点に置く (最初の handicap 手が黒の置石になる) */
    var freeHandicap = false
    /** 最初から置いてある黒石 (決まった点の置石) */
    var initialBlack: List<Pair<Int, Int>> = emptyList()
    var blackId = 0L
    var whiteId = 0L
    var blackName = ""
    var whiteName = ""
    /** レーティングに数える対局か */
    var ranked = false
    /** 自分の石の色。自分の対局でなければ null */
    var myColor by mutableStateOf<Stone?>(null)
    /** サーバーが受け付けた手 (自由置石の置石も含む) */
    var moves: List<Move> = emptyList()
    /** 送ったが、まだサーバーから返ってこない自分の手 */
    var pending by mutableStateOf<Move?>(null)
    var phase by mutableStateOf(OgsPhase.PLAY)
    /** 手番の対局者の OGS の id */
    var currentPlayerId by mutableLongStateOf(0L)
    /** 整地で死に石とした石 */
    var removed by mutableStateOf<Set<Pair<Int, Int>>>(emptySet())
    /** 整地で自分が「同意」した死に石。死に石が変わらないあいだは整地のカードを隠す (変われば同意し直す) */
    var acceptedRemoved by mutableStateOf<Set<Pair<Int, Int>>?>(null)
    /**
     * 整地に入ってから頼み直した gamedata が来たか。その後に来た時計の整地の期限だけを使う
     * (整地に入る前後に来た時計の期限は、すぐ後に5分に戻ることがあるため)
     */
    var removalDataReceived = false
    /** 整地の残り時間に使える時計が来たか。来るまでは残り時間を出さない */
    var removalClockReady by mutableStateOf(false)
    var clock by mutableStateOf<JSONObject?>(null)
    /** 対局者どうしのチャット (古い順) */
    val chat = mutableStateListOf<OgsChatLine>()
    /** 対局者の OGS までの往復時間 [ms] (game/<id>/latency で届く。対局者の id → 時間) */
    val latencies = mutableStateMapOf<Long, Long>()
    /** 対局者の往復時間が最後に届いた時刻 (端末の時計 [ms])。届かなくなったら応答なしとみなす */
    val latencyAt = mutableMapOf<Long, Long>()
    /** 切断して、自動で投了になるのを待っている対局者 (id → 投了になる時刻)。つなぎ直すと消える */
    val autoResign = mutableStateMapOf<Long, Long>()
    /**
     * 終局後の対局者がこの対局の部屋 (OGS のチャットのチャンネル game-<id>。OGS のサイトは対局の画面を開いているあいだ入っている) にいるか。
     * 対局者の id → いるか。部屋に入って最初の一覧が届くまでは無い
     */
    val inRoom = mutableStateMapOf<Long, Boolean>()
    /** この対局の棋譜の根 (ほかの棋譜の木を使い回さないよう、この対局で作ったものだけを続ける) */
    var root: GoNode? = null

    /** 自由置石で、まだ置石を置いている途中か */
    val placingHandicap: Boolean get() = freeHandicap && handicap > 1 && moves.size + (if (pending != null) 1 else 0) < handicap

    fun idOf(color: Stone) = if (color == Stone.BLACK) blackId else whiteId

    /**
     * color の残り時間 [秒] と秒読みの残り回数 (秒読みでなければ null)。now はサーバーの今の時刻 [ms]。
     * 手番の側は、最後の手からの経過時間を引く
     */
    fun timeLeft(color: Stone, now: Long): Pair<Double, Int?>? {
        val c = clock ?: return null
        val t = c.opt(if (color == Stone.BLACK) "black_time" else "white_time") ?: return null
        val paused = c.optJSONObject("pause")?.optBoolean("paused", false) == true
        val running = phase == OgsPhase.PLAY && !paused && !c.optBoolean("start_mode", false) &&
            c.optLong("current_player", -1) == idOf(color)
        val lastMove = c.optLong("last_move", 0L)
        val elapsed = if (running && lastMove > 0) ((now - lastMove).coerceAtLeast(0L)) / 1000.0 else 0.0
        return when (t) {
            is Number -> (t.toDouble() - elapsed).coerceAtLeast(0.0) to null
            is JSONObject -> {
                val thinking = t.optDouble("thinking_time", 0.0)
                if (!t.has("periods")) return (thinking - elapsed).coerceAtLeast(0.0) to null
                val periods = t.optInt("periods", 0)
                val periodTime = t.optDouble("period_time", 0.0)
                val periodLeft = t.optDouble("period_time_left", periodTime)
                val remain = thinking - elapsed
                if (remain >= 0 && thinking > 0) return remain to periods
                // 持ち時間を使い切っていれば秒読み。途中の秒読みの残り (period_time_left) から数える
                val over = if (thinking > 0) -remain else elapsed
                if (periodTime <= 0) return 0.0 to 0
                val first = periodLeft.coerceIn(0.0, periodTime)
                if (over < first) return (first - over) to periods
                val used = 1 + floor((over - first) / periodTime).toInt()
                val left = periods - used
                if (left <= 0) 0.0 to 0 else (periodTime - (over - first) % periodTime) to left
            }
            else -> null
        }
    }

    /**
     * 整地の残り時間 [秒]。この時間が過ぎると、今の死に石の判定で終局する。
     * clock の stone_removal_expiration から出す。expiration は対局者の持ち時間の期限で整地の期限とは違う
     * (持ち時間の残りが出てしまう) ので使わない。整地中でないか、期限が来ていなければ null
     */
    fun stoneRemovalLeft(now: Long): Double? {
        if (phase != OgsPhase.STONE_REMOVAL || !removalClockReady) return null
        val exp = clock?.optLong("stone_removal_expiration", 0L)?.takeIf { it > 0 } ?: return null
        return ((exp - now).coerceAtLeast(0L)) / 1000.0
    }
}

/**
 * 観戦の一覧に出す、対局中の碁の今の局面。game/connect で受け取った gamedata と、その後の手から作る
 */
data class OgsPreview(
    val board: Board,
    /** 次に打つ側 */
    val toPlay: Stone,
    /** 受け取った手の数 (自由置石の置石も含む) */
    val moveCount: Int,
    /** 自由置石で、黒が続けて置く手の数 */
    private val freeHandicap: Int,
    val last: Pair<Int, Int>?,
) {
    /** 手を1つ足した局面 */
    fun plus(move: Move): OgsPreview {
        val color = if (moveCount < freeHandicap) Stone.BLACK else toPlay
        val next = when {
            moveCount + 1 < freeHandicap -> Stone.BLACK
            else -> color.opponent
        }
        if (move !is Move.Play || !board.isOnBoard(move.x, move.y)) {
            return copy(toPlay = next, moveCount = moveCount + 1)
        }
        val b = board.play(move.x, move.y, color)?.board ?: board.withStone(move.x, move.y, color)
        return copy(board = b, toPlay = next, moveCount = moveCount + 1, last = move.x to move.y)
    }

    companion object {
        /** gamedata から作る。このアプリで扱えない盤なら null */
        fun from(obj: JSONObject): OgsPreview? {
            val size = obj.optInt("width", 0)
            if (size != obj.optInt("height", size) || size !in BOARD_SIZES) return null
            val initial = obj.optJSONObject("initial_state")
            val handicap = obj.optInt("handicap", 0)
            val freePlacement = obj.optBoolean("free_handicap_placement", false)
            val free = if (freePlacement && handicap > 1) handicap else 0
            var board = Board(size)
            for ((key, color) in listOf("black" to Stone.BLACK, "white" to Stone.WHITE)) {
                OgsCoord.decodePoints(initial?.optString(key, "") ?: "", size).forEach { (x, y) -> board = board.withStone(x, y, color) }
            }
            // 決まった点の置石なら白から打つ (initial_player が無ければ置石の有無で決める)
            val first = when (obj.optString("initial_player")) {
                "white" -> Stone.WHITE
                "black" -> Stone.BLACK
                else -> if (handicap > 1 && free == 0) Stone.WHITE else Stone.BLACK
            }
            var p = OgsPreview(board, first, 0, free, null)
            val moves = obj.optJSONArray("moves")
            for (i in 0 until (moves?.length() ?: 0)) moves?.optJSONArray(i)?.let { p = p.plus(OgsCoord.decodeMove(it)) }
            return p
        }
    }
}

/**
 * OGS のレビュー (終局した対局を、対局者や観戦者と同じ盤で検討する)。
 * 操作する人 (controller) が動かした局面が review/<id>/r で全員に届き、ほかの人の盤もそこへ動く
 */
class OgsReview(val id: Long, val gameId: Long) {
    /** full_state (これまでの記録) を受け取り終えたか。終えるまでは自分の局面を送らない */
    var loaded by mutableStateOf(false)
    var ownerId by mutableLongStateOf(0L)
    var controllerId by mutableLongStateOf(0L)
    /** 操作している人の名前 (分からなければ空) */
    var controllerName by mutableStateOf("")
    /** 本譜 (対局で打たれた手) の局面。index が OGS の手数 - offset */
    var trunk: List<GoNode> = emptyList()
    /** 自由置石の置石の数。OGS は置石も手として数えるが、この棋譜では置石にしているのでその分ずらす */
    var offset = 0
    /** 最後に送った (または受け取った) 局面 (f と m)。同じ局面を何度も送らない */
    var lastPath: Pair<Int, String>? = null
    /** id → 名前 (チャットに名前が付いていないとき用) */
    val names = mutableMapOf<Long, String>()
    /** 対局者 (黒と白) の id。自分が対局者なら、もう一方が操作権を渡す相手 */
    var playerIds by mutableStateOf<Set<Long>>(emptySet())
    /** レビューのチャット (古い順) */
    val chat = mutableStateListOf<OgsChatLine>()
}

/** レビューの手順の文字列 (2文字で1手、".." はパス、"!" で始まるのは石を置いただけの編集) */
object OgsReviewPath {
    /** 読める手だけ返す。編集 (置き石の追加など、この棋譜では表せないもの) が来たらそこで止める */
    fun decode(s: String, size: Int): List<Move> {
        val out = mutableListOf<Move>()
        var i = 0
        while (i + 1 < s.length) {
            if (s[i] == '!') break
            val a = s[i]
            val b = s[i + 1]
            val x = a - 'a'
            val y = b - 'a'
            out += if (x in 0 until size && y in 0 until size) Move.Play(x, y) else Move.Pass
            i += 2
        }
        return out
    }

    fun encode(moves: List<Move>): String = moves.joinToString("") { OgsCoord.encode(it) }

    /** OGS の owner・controller (数か {id, username}) の id と名前 */
    fun player(v: Any?): Pair<Long, String>? = when (v) {
        is Number -> v.toLong().takeIf { it > 0 }?.let { it to "" }
        is JSONObject -> v.optLong("id", 0L).takeIf { it > 0 }?.let { it to v.optString("username", "") }
        else -> null
    }
}
