package com.tksoft.goai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlin.math.exp
import kotlin.math.ln
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import android.webkit.CookieManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/*
 * online-go.com (OGS) で対局するための通信。
 *
 * OGS の Web クライアント (online-go.com, AGPL-3.0) のコードは使っていない。通信の形式は、OGS が公開している
 * goban ライブラリ (Apache-2.0) の型定義 (engine/protocol/ClientToServer.ts・ServerToClient.ts) と
 * 実際の応答を見て、このアプリで書き直したもの。
 *
 * - ログイン: OGS のログイン画面を WebView で開き、利用者が OGS に直接ログインする (パスワードはこのアプリを通らない)。
 *   ログインすると WebView にセッションの Cookie が残るので、それを付けて /api/v1/ui/config を読み、
 *   利用者の情報と WebSocket の認証に使う JWT (user_jwt) を得る
 * - 対局: wss://online-go.com/ の WebSocket。メッセージは JSON 配列 [コマンド, データ] (応答が要るときは [コマンド, データ, 番号])
 */

private const val OGS_HOST = "https://online-go.com"
private const val OGS_SOCKET_URL = "wss://online-go.com/"
const val OGS_SIGN_IN_URL = "$OGS_HOST/sign-in"

/** ログイン中の OGS の利用者 */
/** ranking は OGS の段級位 (30 = 初段)、rating は Glicko-2 のレーティング (分からなければ NaN) */
/** OGS の棋譜の一覧の1件 (終わった対局) */
data class OgsGameSummary(
    val id: Long,
    val size: Int,
    val blackName: String,
    val whiteName: String,
    /** 終わった日 ("2026-07-29")。無ければ "" */
    val endedDate: String,
    /** SGF の RE と同じ書き方の結果 ("B+R", "W+3.5" など)。無効になった対局や分からなければ "" */
    val result: String,
) {
    /** この盤の大きさを読み込めるか (正方形で、このアプリが扱える路数) */
    val loadable: Boolean get() = size in BOARD_SIZES

    companion object {
        fun from(o: JSONObject): OgsGameSummary? {
            val id = o.optLong("id", -1).takeIf { it > 0 } ?: return null
            val width = o.optInt("width", 0)
            val players = o.optJSONObject("players")
            val blackLost = o.optBoolean("black_lost", false)
            val whiteLost = o.optBoolean("white_lost", false)
            val winner = when {
                o.optBoolean("annulled", false) -> null
                blackLost && !whiteLost -> "W"
                whiteLost && !blackLost -> "B"
                else -> null
            }
            val outcome = o.optString("outcome")
            val detail = when {
                outcome.equals("Resignation", true) -> "R"
                outcome.equals("Timeout", true) -> "T"
                // 回線を切ったまま戻らない・対局を放棄した側の負けは、時間切れと分けて接続切れ (D) にする
                outcome.contains("Disconnect", true) || outcome.contains("Abandon", true) -> "D"
                // "3.5 points"
                outcome.endsWith("points", true) -> outcome.substringBefore(' ').toDoubleOrNull()?.let { fmtPoints(it) }
                // 運営の判断などの珍しい終わり方は、反則とは限らないので勝ちだけ書く (SGF の "B+")
                else -> ""
            }
            return OgsGameSummary(
                id = id,
                size = if (width == o.optInt("height", width)) width else 0,
                blackName = players?.optJSONObject("black")?.optString("username").orEmpty(),
                whiteName = players?.optJSONObject("white")?.optString("username").orEmpty(),
                endedDate = o.optString("ended").takeIf { it.length >= 10 && it != "null" }?.substring(0, 10).orEmpty(),
                result = if (winner != null && detail != null) "$winner+$detail" else "",
            )
        }

        private fun fmtPoints(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else v.toString()
    }
}

/** 観戦できる対局の一覧 (gamelist/query の live) の1件 */
data class OgsLiveGame(
    val id: Long,
    val size: Int,
    val blackName: String,
    val whiteName: String,
    val moveNumber: Int,
    val ranked: Boolean,
    val handicap: Int,
    /** 対局者の OGS のレーティング (ratings.overall.rating。分からなければ NaN) */
    val blackRating: Double = Double.NaN,
    val whiteRating: Double = Double.NaN,
) {
    val loadable: Boolean get() = size in BOARD_SIZES

    /** レーティングの高いほうの対局者のレーティング (どちらも分からなければ null) */
    val higherRating: Double? get() = listOf(blackRating, whiteRating).filterNot { it.isNaN() }.maxOrNull()
    /** レーティングの低いほうの対局者のレーティング (どちらも分からなければ null) */
    val lowerRating: Double? get() = listOf(blackRating, whiteRating).filterNot { it.isNaN() }.minOrNull()

    companion object {
        fun from(o: JSONObject): OgsLiveGame? {
            val id = o.optLong("id", -1).takeIf { it > 0 } ?: return null
            // 連碁 (チームで打つ碁) と非公開の対局は観戦の一覧に出さない
            if (o.optBoolean("rengo", false) || o.optBoolean("private", false)) return null
            val width = o.optInt("width", 0)
            fun name(key: String): String {
                val p = o.optJSONObject(key) ?: return ""
                val rank = OgsCoord.rankText(p.optDouble("rank", Double.NaN))
                val n = p.optString("username")
                return if (rank != null) "$n [$rank]" else n
            }
            fun rating(key: String): Double =
                o.optJSONObject(key)?.optJSONObject("ratings")?.optJSONObject("overall")?.optDouble("rating", Double.NaN)
                    ?: Double.NaN
            return OgsLiveGame(
                id = id,
                size = if (width == o.optInt("height", width)) width else 0,
                blackName = name("black"),
                whiteName = name("white"),
                moveNumber = o.optInt("move_number", 0),
                ranked = o.optBoolean("ranked", false),
                handicap = o.optInt("handicap", 0),
                blackRating = rating("black"),
                whiteRating = rating("white"),
            )
        }
    }
}

data class OgsUser(val id: Long, val username: String, val ranking: Double, val rating: Double = Double.NaN)

/** レーティングの付いた対局1局の後のレーティング (OGS の v5-rating-history の1行) */
data class OgsRatingPoint(
    /** 対局が終わった時刻 [秒] */
    val ended: Long,
    val gameId: Long,
    /** この対局の後のレーティングと、その幅 (deviation) */
    val rating: Double,
    val deviation: Double,
    /** 勝ったか */
    val won: Boolean,
    val opponentRating: Double,
) {
    companion object {
        /** OGS の棋力 (30 が初段)。OGS のサイトと同じ式 */
        fun rankingOf(rating: Double): Double = ln(rating / 525.0) * 23.15

        /** 棋力 → レーティング (rankingOf の逆) */
        fun ratingOf(ranking: Double): Double = 525.0 * exp(ranking / 23.15)

        /**
         * v5-rating-history のタブ区切りの表を読む (1行目は見出し、新しい順)。無効にされた対局は除き、古い順にして返す
         */
        fun parseHistory(tsv: String): List<OgsRatingPoint> {
            val lines = tsv.lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return emptyList()
            val head = lines.first().split('\t')
            fun col(name: String) = head.indexOf(name)
            val ended = col("ended"); val game = col("game_id"); val rating = col("rating"); val dev = col("deviation")
            val outcome = col("outcome"); val opp = col("opponent_rating"); val annulled = col("annulled")
            if (ended < 0 || rating < 0) return emptyList()
            return lines.drop(1).mapNotNull { line ->
                val f = line.split('\t')
                if (annulled >= 0 && f.getOrNull(annulled) == "1") return@mapNotNull null
                OgsRatingPoint(
                    ended = f.getOrNull(ended)?.toLongOrNull() ?: return@mapNotNull null,
                    gameId = f.getOrNull(game)?.toLongOrNull() ?: 0L,
                    rating = f.getOrNull(rating)?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null,
                    deviation = f.getOrNull(dev)?.toDoubleOrNull() ?: 0.0,
                    won = f.getOrNull(outcome) == "1",
                    opponentRating = f.getOrNull(opp)?.toDoubleOrNull() ?: Double.NaN,
                )
            }.sortedBy { it.ended }
        }
    }
}

/** 自動マッチングの速さ (OGS の speed)。通信対局 (correspondence) はこのアプリでは扱わない */
enum class OgsSpeed(val api: String) { BLITZ("blitz"), RAPID("rapid"), LIVE("live") }

/** 持ち時間の方式 */
enum class OgsTimeSystem(val api: String) { BYOYOMI("byoyomi"), FISCHER("fischer") }

/** 置き碁: STANDARD は相手と棋力が違えば置き碁にする (どちらでもよい)、ENABLED は置き碁だけ、DISABLED は互先だけ */
enum class OgsHandicap { STANDARD, ENABLED, DISABLED }

/** 自動マッチングの対局条件 */
data class OgsMatchPrefs(
    val sizes: Set<Int> = setOf(9),
    val speeds: Set<OgsSpeed> = setOf(OgsSpeed.RAPID),
    val system: OgsTimeSystem = OgsTimeSystem.BYOYOMI,
    /** null はルールにこだわらない (相手が決めたルールで打つ) */
    val rules: Rules? = Rules.JAPANESE,
    val handicap: OgsHandicap = OgsHandicap.STANDARD,
    /** 相手の棋力の幅 (自分より何段級下・上まで) */
    val lowerRankDiff: Int = 3,
    val upperRankDiff: Int = 3,
) {
    /** automatch/find_match に送るデータ */
    fun toFindMatch(uuid: String): JSONObject {
        val options = JSONArray()
        for (size in sizes.sorted()) for (speed in speeds.sortedBy { it.ordinal }) {
            options.put(JSONObject().put("size", "${size}x$size").put("speed", speed.api).put("system", system.api))
        }
        return JSONObject()
            .put("uuid", uuid)
            .put("size_speed_options", options)
            .put("lower_rank_diff", lowerRankDiff)
            .put("upper_rank_diff", upperRankDiff)
            .put(
                "rules",
                if (rules == null) JSONObject().put("condition", "no-preference").put("value", Rules.JAPANESE.gtp)
                else JSONObject().put("condition", "required").put("value", rules.gtp),
            )
            .put(
                "handicap",
                JSONObject()
                    .put("condition", if (handicap == OgsHandicap.STANDARD) "preferred" else "required")
                    .put("value", if (handicap == OgsHandicap.DISABLED) "disabled" else "enabled"),
            )
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putString("sizes", sizes.joinToString(","))
            .putString("speeds", speeds.joinToString(",") { it.name })
            .putString("system", system.name)
            .putString("rules", rules?.name ?: RULES_ANY)
            .putString("handicap", handicap.name)
            .putInt("lowerRankDiff", lowerRankDiff)
            .putInt("upperRankDiff", upperRankDiff)
            .apply()
    }

    companion object {
        val SIZES = listOf(9, 13, 19)
        const val MAX_RANK_DIFF = 9
        private const val RULES_ANY = "ANY"

        fun load(prefs: SharedPreferences): OgsMatchPrefs {
            val d = OgsMatchPrefs()
            val sizes = prefs.getString("sizes", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
                ?.filter { it in SIZES }?.toSet()?.takeIf { it.isNotEmpty() } ?: d.sizes
            val speeds = prefs.getString("speeds", null)?.split(",")
                ?.mapNotNull { runCatching { OgsSpeed.valueOf(it) }.getOrNull() }?.toSet()?.takeIf { it.isNotEmpty() } ?: d.speeds
            return OgsMatchPrefs(
                sizes = sizes,
                speeds = speeds,
                system = prefs.getString("system", null)?.let { runCatching { OgsTimeSystem.valueOf(it) }.getOrNull() } ?: d.system,
                rules = when (val r = prefs.getString("rules", null)) {
                    RULES_ANY -> null
                    null -> d.rules
                    else -> runCatching { Rules.valueOf(r) }.getOrNull() ?: d.rules
                },
                handicap = prefs.getString("handicap", null)?.let { runCatching { OgsHandicap.valueOf(it) }.getOrNull() } ?: d.handicap,
                lowerRankDiff = prefs.getInt("lowerRankDiff", d.lowerRankDiff).coerceIn(0, MAX_RANK_DIFF),
                upperRankDiff = prefs.getInt("upperRankDiff", d.upperRankDiff).coerceIn(0, MAX_RANK_DIFF),
            )
        }
    }
}

/** OGS の座標 (SGF と同じく左上が "aa"、1文字目が列)。パスは ".." */
object OgsCoord {
    fun encode(move: Move): String = when (move) {
        is Move.Pass -> ".."
        is Move.Play -> encode(move.x, move.y)
    }

    fun encode(x: Int, y: Int): String = "${'a' + x}${'a' + y}"

    /** "ddpp.." のような並び。パスや範囲外の点は飛ばす */
    fun decodePoints(s: String, size: Int): List<Pair<Int, Int>> =
        s.chunked(2).filter { it.length == 2 }.map { (it[0] - 'a') to (it[1] - 'a') }
            .filter { (x, y) -> x in 0 until size && y in 0 until size }

    /** 盤上の点を、OGS と同じ順 (上の行から、行の中は左から) に並べた文字列 */
    fun encodePoints(points: Collection<Pair<Int, Int>>): String =
        points.sortedWith(compareBy({ it.second }, { it.first })).joinToString("") { (x, y) -> encode(x, y) }

    /** game/<id>/move・gamedata の手 ([x, y, 時間, ...])。x が負ならパス */
    fun decodeMove(arr: JSONArray): Move {
        val x = arr.optInt(0, -1)
        val y = arr.optInt(1, -1)
        return if (x < 0 || y < 0) Move.Pass else Move.Play(x, y)
    }

    /**
     * OGS の国のコード ("jp" など) を国旗の絵文字にする。国を登録していない ("un") ときや、
     * OGS 独自のコード (2文字の英字でないもの) は null
     */
    fun flag(country: String?): String? {
        val c = country?.trim()?.lowercase() ?: return null
        if (c.length != 2 || !c.all { it in 'a'..'z' } || c == "un") return null
        return c.map { String(Character.toChars(0x1F1E6 + (it - 'a'))) }.joinToString("")
    }

    /** 名前の欄 ("tamaikeiichi [6k]") から OGS のユーザー名だけを取り出す */
    fun usernameOf(name: String): String = name.substringBefore(" [")

    /** OGS の棋力 (30 が初段) を "5k" "2d" のように書く */
    fun rankText(ranking: Double): String? {
        if (ranking.isNaN() || ranking < 0) return null
        val r = ranking.toInt()
        return if (r >= 30) "${r - 29}d" else "${30 - r}k"
    }
}

/**
 * OGS との通信。WebSocket の受信はメインスレッドで listener に渡す。
 * 切れたら少しずつ間を空けてつなぎ直す (OGS は頻繁な再接続を控えるよう求めている)
 */
class OgsClient(
    private val context: Context,
    private val scope: CoroutineScope,
    /** authenticate で OGS に知らせるこのアプリの版 */
    private val clientVersion: String,
    private val listener: Listener,
) {
    interface Listener {
        /** サーバーからのイベント (メインスレッド) */
        fun onOgsEvent(command: String, data: Any?)

        /** 接続 (認証を送った後) と切断 (メインスレッド) */
        fun onOgsConnection(connected: Boolean)
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // WebSocket は無通信の時間があるので読み取りのタイムアウトは付けない (生存確認は net/ping で行う)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /**
     * REST の呼び出し (ログインの確認・プロフィールなど) 用。WebSocket 用の http は読み取りのタイムアウトが無いので、
     * 回線が切り替わったときなどに返事が来ないまま止まってしまう (「OGSで対局」が確認中のまま反応しなくなる)
     */
    private val restHttp = http.newBuilder()
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var jwt: String = ""

    /** WebSocket の認証に使う JWT を持っているか (ログインしていなければ匿名のもの) */
    val hasJwt: Boolean get() = jwt.isNotEmpty()
    private var socket: WebSocket? = null
    private var connected = false
    private var wantConnected = false
    private var reconnectJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectDelayMs = INITIAL_RECONNECT_DELAY_MS
    /** つながる前に送ろうとしたメッセージ。つながって認証を送った後に送る */
    private val queue = mutableListOf<String>()
    private var latency = 0L
    /** 最後に測った OGS までの往復時間 [ms] (net/ping と net/pong で測る。まだ測っていなければ 0) */
    var latencyMs by mutableLongStateOf(0L)
        private set
    private var drift = 0L
    /** 最後に net/pong を受け取った時刻 (つながった時刻から数え始める) */
    private var lastPongAt = 0L
    /** checkNow で送った確認の時刻 (その後に pong が来れば 0 に戻す) */
    private var probeSentAt = 0L
    /** 回線の切り替わりを見るため、今使っている回線 */
    private var currentNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    /** 返事を待っている問い合わせ (番号 → 返事) */
    private var nextRequestId = 1
    private val requests = mutableMapOf<Int, CompletableDeferred<Any?>>()

    /**
     * WebView に残っている OGS のセッションで利用者の情報と JWT を読む。ログインしていなければ null。
     * 通信できなければ IOException
     */
    suspend fun fetchUser(): OgsUser? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        val request = Request.Builder().url("$OGS_HOST/api/v1/ui/config")
            .apply { if (!cookies.isNullOrEmpty()) header("Cookie", cookies) }
            .build()
        restHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val config = JSONObject(response.body?.string() ?: throw IOException("empty response"))
            val user = config.optJSONObject("user")
            // ログインしていなくても匿名の JWT が来る。観戦はそれで認証する (認証しないと対局の内容が来ない)
            jwt = config.optString("user_jwt", "")
            if (user == null || user.optBoolean("anonymous", true) || user.optLong("id", -1) <= 0) return@use null
            if (jwt.isEmpty()) return@use null
            val id = user.getLong("id")
            // レーティングは ui/config に無ければ、公開のプロフィールから取る
            val rating = ratingOf(user) ?: runCatching { fetchJson("$OGS_HOST/api/v1/players/$id", cookies) }.getOrNull()?.let { ratingOf(it) }
            OgsUser(id, user.optString("username"), user.optDouble("ranking", Double.NaN), rating ?: Double.NaN)
        }
    }

    /** 公開のプロフィールから登録している国 ("jp" など) を取る */
    suspend fun fetchCountry(id: Long): String? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        fetchJson("$OGS_HOST/api/v1/players/$id", cookies).optString("country").ifEmpty { null }
    }

    /** 公開のプロフィールから今のレーティングを取る (対局の後の変動を見るため) */
    suspend fun fetchRating(id: Long): Double? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        ratingOf(fetchJson("$OGS_HOST/api/v1/players/$id", cookies))
    }

    /**
     * playerId の終わった対局を新しい順に page_size 件ずつ読む (page は 1 から)。
     * 返すのは (その頁の対局, 次の頁があるか)。通信できなければ IOException
     */
    suspend fun fetchFinishedGames(playerId: Long, page: Int): Pair<List<OgsGameSummary>, Boolean> = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        val o = fetchJson(
            "$OGS_HOST/api/v1/players/$playerId/games/?ordering=-ended&ended__isnull=false&page_size=$GAMES_PAGE_SIZE&page=$page",
            cookies,
        )
        val results = o.optJSONArray("results") ?: JSONArray()
        val games = (0 until results.length()).mapNotNull { i -> OgsGameSummary.from(results.getJSONObject(i)) }
        games to (!o.isNull("next") && o.optString("next").isNotEmpty())
    }

    /** 1つの対局の一覧の1行ぶん (棋譜の一覧と同じ形)。通信できなければ IOException */
    suspend fun fetchGameSummary(gameId: Long): OgsGameSummary? = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        OgsGameSummary.from(fetchJson("$OGS_HOST/api/v1/games/$gameId", cookies))
    }

    /**
     * playerId のレーティングの移り変わり (古い順)。size が 0 ならすべての盤、9・13・19 ならその盤の対局だけ。
     * 通信できなければ IOException
     */
    suspend fun fetchRatingHistory(playerId: Long, size: Int): List<OgsRatingPoint> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$OGS_HOST/termination-api/player/$playerId/v5-rating-history?speed=overall&size=$size")
            .build()
        restHttp.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            OgsRatingPoint.parseHistory(r.body?.string() ?: throw IOException("empty response"))
        }
    }

    /** 対局の棋譜 (SGF) を読む。通信できなければ IOException */
    suspend fun fetchSgf(gameId: Long): String = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        val request = Request.Builder().url("$OGS_HOST/api/v1/games/$gameId/sgf")
            .apply { if (!cookies.isNullOrEmpty()) header("Cookie", cookies) }
            .build()
        restHttp.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            SgfParser.decode(r.body?.bytes() ?: throw IOException("empty response"))
        }
    }

    private fun ratingOf(o: JSONObject): Double? =
        o.optJSONObject("ratings")?.optJSONObject("overall")?.optDouble("rating", Double.NaN)?.takeIf { !it.isNaN() }

    private fun fetchJson(url: String, cookies: String?): JSONObject {
        val request = Request.Builder().url(url)
            .apply { if (!cookies.isNullOrEmpty()) header("Cookie", cookies) }
            .build()
        return restHttp.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            JSONObject(r.body?.string() ?: throw IOException("empty response"))
        }
    }

    /** 対局の情報 (black・white は対局者の id、ended は終わった時刻で、続いていれば null) */
    suspend fun fetchGame(id: Long): JSONObject = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        fetchJson("$OGS_HOST/api/v1/games/$id", cookies)
    }

    /** 対局のレビューの一覧 (レビューの id と作った人の id。古い順とは限らない) */
    suspend fun fetchGameReviews(gameId: Long): List<Pair<Long, Long>> = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        val results = fetchJson("$OGS_HOST/api/v1/games/$gameId/reviews?page_size=100", cookies).optJSONArray("results")
        (0 until (results?.length() ?: 0)).mapNotNull { i ->
            val o = results?.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optLong("id", 0L).takeIf { it > 0 } ?: return@mapNotNull null
            id to (o.optJSONObject("owner")?.optLong("id", 0L) ?: 0L)
        }
    }

    /**
     * ログイン中のセッションで、REST に書き込む (POST・DELETE) リクエストを作る。
     * OGS (Django) は書き込みに CSRF トークン (クッキーの csrftoken と同じ値のヘッダー) と Referer を求める
     */
    private fun writeRequest(url: String): Request.Builder {
        val cookies = runCatching { CookieManager.getInstance().getCookie(OGS_HOST) }.getOrNull()
        val csrf = cookies?.split(";")?.map { it.trim() }?.firstOrNull { it.startsWith("csrftoken=") }?.substringAfter("=")
        return Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("Referer", "$OGS_HOST/")
            .apply { if (!cookies.isNullOrEmpty()) header("Cookie", cookies) }
            .apply { if (csrf != null) header("X-CSRFToken", csrf) }
    }

    /** player に対局を申し込む (ボットへの挑戦状)。返事は challenge (挑戦状の id) と game (対局の id) */
    suspend fun challengePlayer(playerId: Long, challenge: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val request = writeRequest("$OGS_HOST/api/v1/players/$playerId/challenge")
            .post(challenge.toString().toRequestBody("application/json".toMediaType()))
            .build()
        restHttp.newCall(request).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} ${body.take(200)}")
            JSONObject(body)
        }
    }

    /** 終わった対局 gameId のレビューを作る (OGS のサイトの「レビュー」と同じ)。返すのはレビューの id */
    suspend fun createReview(gameId: Long): Long = withContext(Dispatchers.IO) {
        val request = writeRequest("$OGS_HOST/api/v1/games/$gameId/reviews")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        restHttp.newCall(request).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} ${body.take(200)}")
            JSONObject(body).optLong("id", 0L).takeIf { it > 0 } ?: throw IOException("no review id")
        }
    }

    /** 送った挑戦状を取り消す */
    suspend fun deleteChallenge(challengeId: Long) = withContext(Dispatchers.IO) {
        val request = writeRequest("$OGS_HOST/api/v1/me/challenges/$challengeId").delete().build()
        restHttp.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        }
    }

    /** 自分の棋力の幅 (ranks) の人が、過去30分に自動マッチングで打った対局数 (盤の大きさ → 速さ → 方式) */
    suspend fun fetchAutomatchStats(ranks: List<Int>): JSONObject = withContext(Dispatchers.IO) {
        fetchJson("$OGS_HOST/termination-api/automatch-stats?ranks=${ranks.joinToString(",")}", null)
    }

    /**
     * 観戦できる対局 (対局中のもの) を、強い対局者の順に from 番目から limit 件読む。
     * sizes の路数 (9・13・19 のどれか) の対局だけを読む。
     * WebSocket につないでから呼ぶ。返事が来なければ IOException
     */
    suspend fun fetchLiveGames(from: Int, sizes: Set<Int>, limit: Int = LIVE_PAGE_SIZE): Pair<List<OgsLiveGame>, Boolean> {
        // OGS の一覧は路数を「出さない」条件で絞る
        val where = JSONObject().put("hide_other", true)
        for (n in listOf(9, 13, 19)) if (n !in sizes) where.put("hide_${n}x$n", true)
        val r = request(
            "gamelist/query",
            JSONObject().put("list", "live").put("sort_by", "rank").put("from", from).put("limit", limit).put("where", where),
        ) as? JSONObject ?: throw IOException("empty response")
        val results = r.optJSONArray("results") ?: JSONArray()
        val games = (0 until results.length()).mapNotNull { i -> results.optJSONObject(i)?.let { OgsLiveGame.from(it) } }
        return games to (from + results.length() < r.optInt("size", 0))
    }

    /** size 路の観戦できる対局の数 */
    suspend fun countLiveGames(size: Int): Int {
        val where = JSONObject().put("hide_other", true)
        for (n in listOf(9, 13, 19)) if (n != size) where.put("hide_${n}x$n", true)
        val r = request(
            "gamelist/query",
            JSONObject().put("list", "live").put("sort_by", "rank").put("from", 0).put("limit", 1).put("where", where),
        ) as? JSONObject ?: throw IOException("empty response")
        return r.optInt("size", 0)
    }

    /** 返事の要るメッセージ ([コマンド, データ, 番号]) を送り、返事 ([番号, 結果, エラー]) を待つ (メインスレッドから) */
    private suspend fun request(command: String, data: JSONObject): Any? {
        val id = nextRequestId++
        val reply = CompletableDeferred<Any?>()
        requests[id] = reply
        try {
            val text = JSONArray().put(command).put(data).put(id).toString()
            val ws = socket
            if (!(connected && ws != null && ws.send(text))) {
                queue.add(text)
                if (wantConnected && socket == null) open()
            }
            return withTimeout(REQUEST_TIMEOUT_MS) { reply.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw IOException("timeout")
        } finally {
            requests.remove(id)
        }
    }

    /** WebSocket につなぐ (つながっていればそのまま) */
    fun connect() {
        wantConnected = true
        watchNetwork()
        if (socket == null) open()
    }

    /**
     * 自分の手を送ったのにサーバーから返ってこないときなどに、すぐ生存確認を送る。
     * PROBE_TIMEOUT_MS のうちに返事が無ければ、切れたとみなしてつなぎ直す
     */
    fun checkNow() {
        val ws = socket ?: return
        if (!connected || probeSentAt != 0L) return
        probeSentAt = System.currentTimeMillis()
        sendPing(ws)
    }

    /** WebSocket を切る。送っていないメッセージは捨てる */
    fun disconnect() {
        wantConnected = false
        unwatchNetwork()
        reconnectJob?.cancel()
        pingJob?.cancel()
        queue.clear()
        socket?.close(1000, null)
        socket = null
        if (connected) {
            connected = false
            listener.onOgsConnection(false)
        }
    }

    /** ログアウト: WebView の OGS のセッション (Cookie) を消して、接続を切る */
    fun signOut() {
        disconnect()
        jwt = ""
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun send(command: String, data: JSONObject? = null) {
        val text = JSONArray().put(command).apply { if (data != null) put(data) }.toString()
        val ws = socket
        if (connected && ws != null && ws.send(text)) return
        queue.add(text)
        if (wantConnected && socket == null) open()
    }

    private fun open() {
        reconnectJob?.cancel()
        val request = Request.Builder().url(OGS_SOCKET_URL).build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch(Dispatchers.Main) {
                    if (socket !== webSocket) return@launch
                    connected = true
                    reconnectDelayMs = INITIAL_RECONNECT_DELAY_MS
                    lastPongAt = System.currentTimeMillis()
                    probeSentAt = 0L
                    if (jwt.isNotEmpty()) webSocket.send(
                        JSONArray().put("authenticate").put(
                            JSONObject().put("jwt", jwt).put("client", "goai").put("client_version", clientVersion)
                        ).toString()
                    )
                    val pending = queue.toList()
                    queue.clear()
                    pending.forEach { webSocket.send(it) }
                    startPing(webSocket)
                    listener.onOgsConnection(true)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val arr = runCatching { JSONArray(text) }.getOrNull() ?: return
                val first = arr.opt(0)
                val data = arr.opt(1)
                // 番号で始まるのは、request で送った問い合わせへの返事
                if (first is Number) {
                    val error = arr.opt(2)
                    scope.launch(Dispatchers.Main) {
                        val reply = requests[first.toInt()] ?: return@launch
                        if (error != null && error != JSONObject.NULL) reply.completeExceptionally(IOException(error.toString()))
                        else reply.complete(data)
                    }
                    return
                }
                val command = first as? String ?: return
                scope.launch(Dispatchers.Main) {
                    if (socket !== webSocket) return@launch
                    when (command) {
                        "net/pong" -> (data as? JSONObject)?.let { onPong(it) }
                        "user/jwt" -> (data as? String)?.let { jwt = it }
                        else -> listener.onOgsEvent(command, data)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onLost(webSocket)

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("GoAI", "OGS socket failure", t)
                onLost(webSocket)
            }
        })
    }

    /** 返事の無い接続を捨てて、すぐにつなぎ直す */
    private fun dropAndReconnect(webSocket: WebSocket) {
        if (socket !== webSocket) return
        Log.w("GoAI", "OGS socket is not responding; reconnecting")
        reconnectDelayMs = 0L
        webSocket.cancel() // onFailure から onLost に来て、つなぎ直す
        onLost(webSocket)
    }

    private fun onLost(webSocket: WebSocket) {
        scope.launch(Dispatchers.Main) {
            if (socket !== webSocket) return@launch
            socket = null
            pingJob?.cancel()
            if (connected) {
                connected = false
                listener.onOgsConnection(false)
            }
            if (!wantConnected) return@launch
            val wait = reconnectDelayMs
            reconnectDelayMs = (reconnectDelayMs * 2).coerceIn(INITIAL_RECONNECT_DELAY_MS, MAX_RECONNECT_DELAY_MS)
            reconnectJob = scope.launch {
                delay(wait)
                if (wantConnected && socket == null) open()
            }
        }
    }

    /**
     * 接続の生存確認と、サーバーとの時計のずれ (持ち時間の表示に使う) の測定。
     * PING_INTERVAL_MS ごとに net/ping を送り、PONG_TIMEOUT_MS のあいだ返事が無ければ
     * (回線の切り替わりなどで、切れたことが端末に分からないまま止まっている) 接続を捨ててつなぎ直す
     */
    private fun startPing(webSocket: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.Main) {
            var nextPingAt = 0L
            while (isActive && socket === webSocket) {
                val now = System.currentTimeMillis()
                val probeExpired = probeSentAt != 0L && now - probeSentAt > PROBE_TIMEOUT_MS
                if (now - lastPongAt > PONG_TIMEOUT_MS || probeExpired) {
                    dropAndReconnect(webSocket)
                    return@launch
                }
                if (now >= nextPingAt) {
                    sendPing(webSocket)
                    nextPingAt = now + PING_INTERVAL_MS
                }
                delay(WATCHDOG_TICK_MS)
            }
        }
    }

    private fun sendPing(webSocket: WebSocket) {
        webSocket.send(
            JSONArray().put("net/ping").put(
                JSONObject().put("client", System.currentTimeMillis()).put("drift", drift).put("latency", latency)
            ).toString()
        )
    }

    /**
     * 回線が切り替わった (Wi-Fi からモバイル回線へなど) り戻ったりしたら、待たずにすぐつなぎ直す。
     * 切り替わる前の接続は、端末からは切れたと分からないまま使えなくなっていることが多い
     */
    private fun watchNetwork() {
        if (networkCallback != null) return
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch(Dispatchers.Main) {
                    val previous = currentNetwork
                    currentNetwork = network
                    if (!wantConnected || previous == network) return@launch
                    reconnectDelayMs = INITIAL_RECONNECT_DELAY_MS
                    val ws = socket
                    when {
                        ws == null -> { reconnectJob?.cancel(); open() }
                        // 前の回線で張った接続は使えないことが多いので、張り直す
                        previous != null -> dropAndReconnect(ws)
                    }
                }
            }

            override fun onLost(network: Network) {
                scope.launch(Dispatchers.Main) { if (currentNetwork == network) currentNetwork = null }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
            .onSuccess { networkCallback = callback }
            .onFailure { Log.w("GoAI", "cannot watch network", it) }
    }

    private fun unwatchNetwork() {
        val callback = networkCallback ?: return
        networkCallback = null
        currentNetwork = null
        runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
    }

    private fun onPong(data: JSONObject) {
        val now = System.currentTimeMillis()
        lastPongAt = now
        probeSentAt = 0L
        val client = data.optLong("client", now)
        val server = data.optLong("server", now)
        latency = now - client
        latencyMs = latency
        drift = now - latency / 2 - server
    }

    /** 最後に OGS から net/pong の返事が来てから (つながってからまだ来ていなければ、つながってから) の時間 [ms] */
    fun silentMs(): Long = if (lastPongAt == 0L) 0L else System.currentTimeMillis() - lastPongAt

    /** サーバーの今の時刻 [ms] (端末の時計をずれの分だけ直したもの) */
    fun serverNow(): Long = System.currentTimeMillis() - drift

    companion object {
        private const val PING_INTERVAL_MS = 5_000L
        /** これだけ pong が来なければ、切れたとみなす (ping 3回ぶん) */
        private const val PONG_TIMEOUT_MS = 15_000L
        /** checkNow の確認に、これだけ返事が無ければ切れたとみなす */
        private const val PROBE_TIMEOUT_MS = 5_000L
        private const val WATCHDOG_TICK_MS = 1_000L
        private const val INITIAL_RECONNECT_DELAY_MS = 3_000L
        private const val MAX_RECONNECT_DELAY_MS = 60_000L
        private const val GAMES_PAGE_SIZE = 30
        private const val LIVE_PAGE_SIZE = 30
        private const val REQUEST_TIMEOUT_MS = 15_000L

        fun newUuid(): String = UUID.randomUUID().toString()
    }
}
