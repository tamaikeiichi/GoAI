package com.tksoft.goai

import kotlin.math.abs
import kotlin.math.roundToInt
import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 対応している盤の大きさ */
val BOARD_SIZES = listOf(5, 7, 9, 13, 19, 21)

enum class Rules(val gtp: String, private val standardKomi: Double, val sgf: String) {
    JAPANESE("japanese", 6.5, "Japanese"),
    CHINESE("chinese", 7.0, "Chinese"),
    /**
     * AGA ルール。地と石を数える (パスのたびに相手へパス石を渡すので、地を数えても同じ結果になる)。
     * 終局は2連続パスで、最後のパスは白 (黒のパスで終わりそうなら、白がもう一度パスする)。
     * 置石の碁は、置石の数 - 1 目を白に足す (KataGo の aga ルールが数える)
     */
    AGA("aga", 7.5, "AGA");

    /** 画面に出すルールの名前 */
    val label: Int get() = when (this) {
        JAPANESE -> R.string.rules_japanese
        CHINESE -> R.string.rules_chinese
        AGA -> R.string.rules_aga
    }

    /** パスで終局したか。AGA ルールは最後のパスが白でなければ終わらない */
    fun isEndedByPasses(game: GoGame): Boolean =
        game.isEndedByPasses && (this != AGA || game.moves.last().color == Stone.WHITE)

    /** color が相手に渡したパス石の数 (AGA ルールだけ。アゲハマに足して見せる) */
    fun passStones(game: GoGame, color: Stone): Int =
        if (this != AGA) 0 else game.moves.count { it.color == color && it.move is Move.Pass }

    /** 置石なしのときのこみ。7路盤は 8目、5路盤は 0目 (ルールによらない) */
    fun defaultKomi(boardSize: Int) = when (boardSize) {
        5 -> 0.0
        7 -> 8.0
        else -> standardKomi
    }
}

/** 解析ボタンの解析は、もう一度押さなくてもこの時間で止める (押し忘れたときの電池の消耗を抑える) */
private const val ANALYSIS_MAX_TIME_MS = 10 * 60 * 1000L
private const val JUDGE_MIN_TIME_MS = 2000L
/** 読み筋カードに出す候補手の数 */
private const val ANALYSIS_MAX_MOVES = 3
/**
 * 思考時間の下限 [ms]。探索数が少なく勝率・目数は粗くなるが、速さを優先して 0.1 秒にする。
 * 端末が遅くて思考時間内に形勢が付かなくても、自動解析は形勢が付くまで探索してから次の手へ進む (FIRST_RESULT_TIMEOUT_MS)
 */
const val MIN_THINK_TIME_MS = 100L
/** 思考時間の上限 [ms] */
const val MAX_THINK_TIME_MS = 5000L
/** 「この局面から全て解析」で、思考時間を過ぎても形勢が付かないときに探索を続ける上限 [ms] */
private const val FIRST_RESULT_TIMEOUT_MS = 10_000L

data class GameSettings(
    val boardSize: Int = 9,
    val humanColor: Stone = Stone.BLACK,
    val rules: Rules = Rules.JAPANESE,
    val komi: Double = 6.5,
    val handicap: Int = 0,
    val placement: Placement = Placement.TAP,
    /**
     * 思考時間 [ms]: AI が1手に使う時間と、「この局面から全て解析」で1手あたりに使う時間。
     * このアプリは解析が主なので AI の強さは選ばせず、常に最善手を打たせて、強さは思考時間だけで変える
     */
    val analysisTimeMs: Long = 1000L,
    val net: NetChoice = NetChoice.STRONG,
)

/** 置石の最大数。1子は置石なしで黒が先に打つ (定先) */
const val MAX_HANDICAP = 9

/** その盤で置ける置石の最大数。5路盤は隅の星と天元が同じ点になるので置石なし */
fun maxHandicap(boardSize: Int) = if (boardSize < 7) 0 else MAX_HANDICAP

/** 石の置き方 */
enum class Placement {
    /** タップした点に打つ */
    TAP,
    /** 1回目のタップで半透明の石を出し、同じ点をもう一度タップすると打つ */
    DOUBLE_TAP,
    /** 指のやや上に出る半透明の石をドラッグして、離した点に打つ */
    DRAG,
    /** タップした点に半透明の石を出し、盤の下の「決定」で打つ (別の点をタップすると石を移す) */
    CONFIRM,
}

sealed class EngineStatus {
    data object Loading : EngineStatus()
    data object Ready : EngineStatus()
    data class Error(val message: String) : EngineStatus()
}

data class GameResult(
    /** "B+3.5" 形式 (GTP / SGF の RE と同じ) */
    val code: String,
    /** 投了以外で、死に石と地を表示するときに使う */
    val deadStones: Set<Pair<Int, Int>> = emptySet(),
    val ownershipBlack: List<Double>? = null,
)

/** はみ出しをまだ測っていないネットワークでの見込み */
private const val DEFAULT_THINKING_OVERHEAD_MS = 400L
private const val MAX_THINKING_OVERHEAD_MS = 10_000L
/** 着手が一周の少し前に終わるよう足す余裕 (1手ごとのばらつきは ±0.05 秒ほど) */
private const val THINKING_MARGIN_MS = 60L
/** OGS で手を送ってから、サーバーから返ってくるのをこれだけ待ち、来なければ接続を確かめる */
private const val OGS_MOVE_ECHO_WAIT_MS = 3_000L

/** 打っている途中の OGS の対局の id (アプリが終わっても、次に起動したときにつなぎ直すため) */
/** ボットに挑戦状を送ってから、受けてもらえなければ取り消すまでの時間 */
private const val BOT_REPLY_TIMEOUT_MS = 30_000L

private const val PREF_OGS_ACTIVE_GAME = "ogs_active_game"
private const val PREF_OGS_WATCH_SIZES = "ogs_watch_sizes"
private const val PREF_OGS_WATCH_SORT = "ogs_watch_sort"
private const val PREF_OGS_PROFILE_SIZES = "ogs_profile_sizes"
private const val PREF_OGS_PROFILE_SPAN = "ogs_profile_span"
/** これだけ OGS から返事が無ければ、自分の通信を応答なし (赤) とする [ms] */
private const val OGS_SILENT_MS = 10_000L
/** 相手の往復時間がこれだけ届かなければ、相手を応答なし (赤) とする [ms] (OGS のサイトは5秒ごとに送る) */
private const val OGS_PEER_SILENT_MS = 20_000L
/** 自分の往復時間を OGS に知らせる間隔 (ogsTick の 250ms ごとの回数。20回で5秒) */
private const val OGS_LATENCY_TICKS = 20

class GameViewModel(application: Application) : AndroidViewModel(application), OgsClient.Listener {
    // 盤の大きさによって使うネットが違うので、ネットを変えるときはエンジンを作り直す
    private var engine = KataGoEngine()
    private var gtp = GtpClient(engine)
    private var loadedModel: KataGoModel? = null
    private val engineMutex = Mutex()
    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var settings by mutableStateOf(loadSettings())
        private set
    var currentNode by mutableStateOf(GoNode(GoGame(settings.boardSize)))
        private set
    var engineStatus by mutableStateOf<EngineStatus>(EngineStatus.Loading)
        private set
    /** AI が手を考えている・整地している */
    var thinking by mutableStateOf(false)
        private set
    /** thinking のうち、AI の手ではなく地を数えている (2連続パスの終局・終局判定) とき */
    var scoring by mutableStateOf(false)
        private set
    /** 考えている途中で「キャンセル」が押された。終わった考えの結果は使わない */
    @Volatile private var cancelRequested = false

    /** 「AI が考えています」のポップアップのキャンセル: 対局を中止し、読み (止められるもの) を止める */
    fun cancelThinking() {
        if (!thinking || cancelRequested) return
        cancelRequested = true
        humanColor = null
        gtp.stopAnalysis()
        // final_score は探索を何度も繰り返し、"stop" を送っても終わるまで読まれないので、別に止める
        if (scoring) engine.setScoreCancelled(true)
    }

    /** AI が手を考え始めた時刻 (SystemClock.uptimeMillis)。思考時間の進み具合を出すため */
    var thinkingStartedAt by mutableStateOf(0L)
        private set

    /**
     * AI が1手に実際にかかる時間の見込み [ms]。考え中のインジケーターはこの時間で一周する。
     * KataGo は思考時間 (maxTime) が来ても、各スレッドが始めてしまった NN の評価を終えるまで止まらず、
     * 思考時間が短くても局面そのものの NN の評価 (1回) は必ず終えるので、かかる時間はおよそ
     * max(思考時間, NN の評価 1回) + 走っている評価の終わり待ち になる
     * (遅い端末の 9路で、思考時間 2.23 秒なら 2.4〜2.5 秒、0.1 秒なら NN の評価 1回だけで 0.52〜0.63 秒)。
     * はみ出しは思考時間によって違うので、ネットワークと思考時間の組ごとに手ごとに測って覚え、
     * 着手が一周のすこし前に来るよう小さな余裕を足す
     */
    val thinkingExpectedMs: Long
        get() = settings.analysisTimeMs + thinkingOverheadMs() + THINKING_MARGIN_MS

    private fun thinkingOverheadKey() = "think_overhead_${loadedModel?.name ?: "none"}_${settings.analysisTimeMs}"

    private fun thinkingOverheadMs(): Long = prefs.getLong(thinkingOverheadKey(), DEFAULT_THINKING_OVERHEAD_MS)

    /** 1手にかかった時間から、思考時間からのはみ出しの見込みを直す (最初の1手はそのまま、その後は前の見込みと半々に混ぜる) */
    private fun learnThinkingOverhead(elapsedMs: Long) {
        val measured = (elapsedMs - settings.analysisTimeMs).coerceIn(0L, MAX_THINKING_OVERHEAD_MS)
        val key = thinkingOverheadKey()
        val next = if (!prefs.contains(key)) measured else (thinkingOverheadMs() + measured) / 2
        prefs.edit().putLong(key, next).apply()
    }

    private fun beginThinking(isScoring: Boolean) {
        cancelRequested = false
        scoring = isScoring
        thinkingStartedAt = android.os.SystemClock.uptimeMillis()
        thinking = true
    }

    private fun endThinking() {
        thinking = false
        scoring = false
    }
    /** 解析 (kata-analyze) 中 */
    var analyzing by mutableStateOf(false)
        private set
    /** 「この局面から全て解析」中 (ShogiGUI の自動解析: 1手ずつ決まった時間だけ解析して次の手へ進む) */
    var autoAnalyzing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    /** 画像からの局面の読み込みの途中。文字の大きさなどを変えて画面が作り直されても続けられるよう、ここに置く */
    var importStep by mutableStateOf<ImportStep?>(null)
    /** ほかのアプリから「共有」された盤の画像。画面が受け取ったら null に戻す */
    var sharedImage by mutableStateOf<android.net.Uri?>(null)

    /** パスが打たれたら盤の上に「黒番パス」などを少しの間出す。同じ色が続けてパスしても出し直せるよう、毎回新しく作る */
    class PassNotice(val color: Stone)
    var passNotice by mutableStateOf<PassNotice?>(null)
        private set

    private fun noticeIfPass(node: GoNode) {
        val m = node.move ?: return
        if (m.move is Move.Pass) passNotice = PassNotice(m.color)
    }
    var engineName by mutableStateOf("")
        private set

    /** 解析結果とその局面。読み筋カードと盤上の候補手に使う */
    var analysis by mutableStateOf<Analysis?>(null)
        private set
    var analysisNode by mutableStateOf<GoNode?>(null)
        private set
    /** 読み筋カードをタップして分岐を作ったときに固定した解析結果と、その分岐の起点 */
    private var pinnedAnalysis by mutableStateOf<Analysis?>(null)
    private var pinnedNode by mutableStateOf<GoNode?>(null)
    var selectedPvRank by mutableStateOf<Int?>(null)
        private set

    val game: GoGame get() = currentNode.game
    val currentPath: List<GoNode> get() = currentNode.linePath()

    /** エンジン側に送ってある局面 */
    private var engineGame: GoGame? = null
    private var analysisJob: Job? = null

    /**
     * 対局中に人が持っている石。null は検討中 (ShogiGUI と同じく、両方の石を自由に置け、AI は打たない)。
     * メニューの「黒番/白番を持って対局」で今の局面から対局を始め、「対局中止」・終局・投了で null に戻る
     */
    var humanColor by mutableStateOf<Stone?>(null)
        private set

    // 表示中の棋譜の対局者名・対局日と、保存先の「過去の棋譜」の id (まだ1手も打っていない棋譜なら null)
    var blackName by mutableStateOf(prefs.getString("black_name", null) ?: str(R.string.default_black_name))
        private set
    var whiteName by mutableStateOf(prefs.getString("white_name", null) ?: str(R.string.default_white_name))
        private set
    private var gameDate: String? = prefs.getString("game_date", null)
    /** 読み込んだ棋譜の持ち時間 (残り時間・消費時間の表示に使う。無ければ null) */
    var timeSettings by mutableStateOf<TimeSettings?>(null)
        private set
    private var historyId: String? = prefs.getString("history_id", null)

    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    init {
        // 前回表示していた棋譜を復元する
        prefs.getString("current_tree", null)?.let { saved ->
            runCatching { KifuJson.fromJson(JSONObject(saved)) }.getOrNull()?.let { r ->
                timeSettings = r.timeSettings
                var n = r.root
                while (true) n = n.children.firstOrNull { !it.isPvBranch } ?: break
                currentNode = n
            }
        }
        viewModelScope.launch { configureEngine() }
        resumeOgsGameOnStart()
    }

    /** model のネットでエンジンを動かす。違うネットで動いていれば起動し直す */
    private suspend fun ensureEngine(model: KataGoModel): Boolean {
        if (loadedModel == model && engineStatus == EngineStatus.Ready) return true
        engineStatus = EngineStatus.Loading
        return try {
            if (loadedModel != null) {
                gtp.stopAnalysis()
                engine.stop()
                engine = KataGoEngine()
                gtp = GtpClient(engine)
                loadedModel = null
            }
            val ctx = getApplication<Application>()
            val (modelFile, config) = withContext(Dispatchers.IO) {
                KataGoFiles.prepareModel(ctx, model) to KataGoFiles.writeConfig(ctx)
            }
            engine.start(ctx.filesDir.absolutePath, modelFile.absolutePath, config.absolutePath)
            val version = gtp.send("version")
            if (!version.ok) throw IllegalStateException(version.text)
            loadedModel = model
            engineGame = null
            engineName = "KataGo ${version.text} (${model.displayName})"
            engineStatus = EngineStatus.Ready
            true
        } catch (e: Exception) {
            Log.e("GoAI", "engine start failed", e)
            engineStatus = EngineStatus.Error(e.message ?: e.toString())
            false
        }
    }

    override fun onCleared() {
        ogs.disconnect()
        gtp.stopAnalysis()
        engine.stop()
    }

    val result: GameResult? get() = currentNode.result

    /** 棋譜の本線の最後に書かれた結果 (読み込んだ棋譜の RE など)。初手から結果を示すのに使う */
    val kifuResult: GameResult?
        get() {
            var n = currentNode.root
            while (true) n = n.children.firstOrNull() ?: break
            return n.result
        }

    /** メニューの「終局判定」の結果。判定した局面にいる間だけ盤上に地と死に石を出す (棋譜には残さない) */
    private var judgement by mutableStateOf<GameResult?>(null)
    private var judgementNode by mutableStateOf<GoNode?>(null)

    /** 終局判定の結果のポップアップ。閉じても、その局面にいる間は盤上の地と死に石は残す */
    var judgementPopup by mutableStateOf<GameResult?>(null)
        private set

    fun dismissJudgementPopup() {
        judgementPopup = null
        ogsRatingChange = null
    }

    /** 盤に出す結果: 終局判定をした局面ではその結果、そうでなければ終局した局面の結果 */
    val shownResult: GameResult?
        get() {
            // OGS の整地中は、死に石として選ばれている石を示す
            ogsGame?.takeIf { it.phase == OgsPhase.STONE_REMOVAL }?.let { return GameResult("", it.removed) }
            return judgement?.takeIf { judgementNode === currentNode } ?: result
        }

    val isPlayingGame: Boolean get() = humanColor != null

    // 検討中は終局した局面からも続きを打てる。OGS の対局中は、自分の手番で最新の局面を見ているときだけ
    val canPlay: Boolean
        get() = ogsGame?.let { ogsCanPlay(it) }
            ?: (engineStatus == EngineStatus.Ready && !thinking &&
                (humanColor == null || (result == null && game.toPlay == humanColor)))

    /** 盤に出す半透明の石の色 (打てるときだけ)。OGS の自由置石では、手番に関係なく黒 */
    val ghostColor: Stone?
        get() = if (!canPlay) null else ogsGame?.myColor ?: game.toPlay

    /**
     * 盤の左下のルールの選択から、ルールを変える。こみが今のルールの既定値のままなら、新しいルールの既定値にする。
     * OGS の対局中は対局のルールのまま変えない
     */
    fun changeRules(r: Rules) {
        if (ogsGame != null || r == settings.rules) return
        val s = settings
        val komi = if (s.handicap == 0 && s.komi == s.rules.defaultKomi(game.size)) r.defaultKomi(game.size) else s.komi
        applySettings(s.copy(rules = r, komi = komi))
    }

    /** 盤の下に出す対局者 (人と AI の対局・OGS の対局では自分) */
    val bottomColor: Stone get() = humanColor ?: ogsGame?.myColor ?: Stone.BLACK

    /**
     * 表示中の棋譜の盤の大きさと設定のネットワーク (自動解析中は速いネットワーク) でエンジンを用意し、
     * ルール・コミ・思考時間を送る
     */
    private suspend fun configureEngine(
        model: KataGoModel = KataGoModel.forBoardSize(game.size, settings.net),
    ) = engineMutex.withLock {
        val s = settings
        val size = game.size
        if (!ensureEngine(model)) return@withLock
        engineGame = null
        gtp.send("boardsize $size")
        gtp.send("kata-set-rules ${s.rules.gtp}")
        // 写真から読み込んだ局面では、それまでのアゲハマの差をコミに足して伝える (エンジンは置いた石より前のことを知らない)。
        // 中国ルール・AGA ルールは盤上の石と地だけで数えるので要らない
        val captures = if (s.rules == Rules.JAPANESE) game.startCaptures else 0
        gtp.send("komi ${s.komi - captures}")
        // AI の手は思考時間だけで止める (探索数では止めない)。いつも最善手を選ぶ
        gtp.send("kata-set-param maxVisits 1000000")
        gtp.send("kata-set-param maxTime ${s.analysisTimeMs / 1000.0}")
        gtp.send("kata-set-param chosenMoveTemperature 0")
        gtp.send("kata-set-param chosenMoveTemperatureEarly 0")
        gtp.send("clear_cache")
    }

    /** 設定 (盤の大きさ・思考時間・ルール・コミ・置石・ネット) を保存してエンジンに送る。盤の大きさを変えたらリセットする。
     *  ネットを変えたら、configureEngine (ensureEngine) がエンジンを起動し直す */
    fun applySettings(newSettings: GameSettings) {
        // OGS の対局中は、盤の大きさ・ルール・コミ・置石は対局のものから変えない (石の置き方などだけ変える)
        if (ogsGame != null) {
            settings = newSettings.copy(
                humanColor = settings.humanColor, boardSize = settings.boardSize, rules = settings.rules,
                komi = settings.komi, handicap = settings.handicap,
            )
            saveSettings(settings)
            return
        }
        val sizeChanged = newSettings.boardSize != game.size
        settings = newSettings.copy(humanColor = settings.humanColor)
        saveSettings(settings)
        if (sizeChanged) {
            reset()
            return
        }
        if (engineStatus != EngineStatus.Ready) return
        viewModelScope.launch {
            stopAnalysisAndWait()
            configureEngine()
        }
    }

    /** 新しい棋譜にする (ShogiGUI のリセット)。置石は設定のもの */
    fun reset() {
        if (thinking || blockedByOgs()) return
        saveKifu()
        stopAnalysis()
        humanColor = null
        clearAnalysis()
        engineGame = null
        currentNode = GoNode(GoGame(settings.boardSize, GoGame.handicapPoints(settings.boardSize, settings.handicap)))
        blackName = str(R.string.default_black_name)
        whiteName = str(R.string.default_white_name)
        // 次に打った手からは新しい棋譜として履歴に保存する
        historyId = null
        gameDate = null
        timeSettings = null
        prefs.edit().remove("current_tree").remove("history_id").remove("game_date")
            .remove("black_name").remove("white_name").apply()
        viewModelScope.launch {
            analysisJob?.join()
            configureEngine()
        }
    }

    /**
     * 「1手削除」「分岐を削除」で消したもの。「元に戻す」で新しいものから順に戻す。
     * removed は (親, 子の並びの中の位置, 消した子) で、同じ親の中では位置の小さい順に並べる
     */
    private class Deletion(val root: GoNode, val removed: List<Triple<GoNode, Int, GoNode>>, val before: GoNode)
    private val deletions = mutableStateListOf<Deletion>()

    /** 今の局面が本譜か変化図の最後の手で、「1手削除」できるか */
    val canDeleteLastMove: Boolean
        get() = ogsGame == null && currentNode.parent != null && currentNode.continuationChild() == null

    /** 今の局面が本譜から外れた分岐 (変化図・読み筋) の上にあり、「分岐を削除」できるか */
    val canDeleteBranches: Boolean
        get() {
            if (ogsGame != null) return false
            var n = currentNode.root
            for (next in currentNode.pathFromRoot().drop(1)) {
                if (n.children.firstOrNull { !it.isPvBranch } !== next) return true
                n = next
            }
            return false
        }

    /** 「元に戻す」で戻せる削除があるか (別の棋譜を開いたら、前の棋譜の削除は戻せない) */
    val canUndoDelete: Boolean get() = deletions.lastOrNull()?.root === currentNode.root

    /** 本譜か変化図の最後の手にいるとき、その手を削除して1手前に戻る */
    fun deleteLastMove() {
        if (thinking || blockedByOgs() || !canDeleteLastMove) return
        stopAnalysis()
        unpin()
        val node = currentNode
        val parent = node.parent ?: return
        val index = parent.children.indexOf(node)
        parent.children.removeAt(index)
        deletions.add(Deletion(node.root, listOf(Triple(parent, index, node)), node))
        currentNode = parent
        saveKifu()
    }

    /** 「1手削除」「分岐を削除」で消したものを、新しいものから1つずつ元に戻す */
    fun undoDelete() {
        if (thinking || blockedByOgs()) return
        val d = deletions.lastOrNull() ?: return
        if (d.root !== currentNode.root) {
            deletions.clear()
            return
        }
        deletions.removeAt(deletions.lastIndex)
        stopAnalysis()
        unpin()
        for ((parent, index, child) in d.removed) parent.children.add(index.coerceAtMost(parent.children.size), child)
        currentNode = d.before
        saveKifu()
    }

    /** 本譜 (最初の非 PV 子の列) だけを残し、それ以外の子 (分岐・読み筋) を削除する */
    fun deleteBranches() {
        if (thinking || blockedByOgs()) return
        stopAnalysis()
        unpin()
        val before = currentNode
        val removed = mutableListOf<Triple<GoNode, Int, GoNode>>()
        var n: GoNode? = currentNode.root
        while (n != null) {
            val main = n.children.firstOrNull { !it.isPvBranch }
            n.children.forEachIndexed { i, c -> if (c !== main) removed.add(Triple(n, i, c)) }
            n.children.retainAll { it === main }
            n = main
        }
        if (removed.isNotEmpty()) deletions.add(Deletion(before.root, removed, before))
        // 削除した分岐の上にいたら、本譜へ戻る
        if (currentNode !in currentNode.root.linePath()) {
            var m = currentNode.root
            for (next in currentNode.pathFromRoot().drop(1)) {
                if (m.children.firstOrNull() !== next) break
                m = next
            }
            currentNode = m
        }
        saveKifu()
    }

    /** 今の局面から、color を持って AI と対局する (ShogiGUI の「先手番を持って対局」) */
    fun playAs(color: Stone) {
        if (thinking || engineStatus != EngineStatus.Ready || blockedByOgs()) return
        stopAnalysis()
        unpin()
        humanColor = color
        settings = settings.copy(humanColor = color).also { saveSettings(it) }
        val ai = str(R.string.ai_name)
        if (color == Stone.BLACK) { blackName = str(R.string.you); whiteName = ai }
        else { blackName = ai; whiteName = str(R.string.you) }
        if (gameDate == null) gameDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        viewModelScope.launch {
            analysisJob?.join()
            maybeEngineMove()
        }
    }

    fun stopGame() {
        // AI が考えている途中なら読みも止める (止めないと、思考時間が終わるまで解析などのボタンが押せない)
        if (thinking && !scoring) cancelThinking()
        humanColor = null
    }

    /** 対局中で AI の手番なら AI に打たせる (局面を移動したときも、ShogiGUI と同じく AI が続きを打つ) */
    private suspend fun maybeEngineMove() {
        val hc = humanColor ?: return
        if (engineStatus != EngineStatus.Ready || thinking || result != null || game.toPlay == hc) return
        stopAnalysisAndWait()
        engineMove()
    }

    /** 樹形図・矢印ボタンで局面を移動する */
    fun goTo(node: GoNode) {
        if (thinking || node === currentNode) return
        if (autoAnalyzing) stopAutoAnalysis()
        // 読み筋の分岐の外へ出たら、固定していた読み筋を外す
        val pinned = pinnedNode
        if (pinned != null && node !== pinned && pinned !in node.pathFromRoot()) unpin()
        currentNode = node
        // 読み筋の分岐の中を動いている間は、起点の局面の解析を続ける (カードが最新の結果に変わり続ける)
        if (analyzing && pinnedNode == null) restartAnalysis()
        viewModelScope.launch { maybeEngineMove() }
    }

    /** 本譜 (最初の非 PV 子を辿る列) 上の、分岐の起点へ戻る。分岐の手順や形勢は消さずに残す */
    fun goToMainLine() {
        var mainNode = currentNode.root
        for (next in currentNode.pathFromRoot().drop(1)) {
            if (mainNode.children.firstOrNull { !it.isPvBranch } !== next) break
            mainNode = next
        }
        unpin()
        goTo(mainNode)
    }

    val isOnMainLine: Boolean
        get() = currentNode.pathFromRoot().zipWithNext().all { (p, c) -> p.children.firstOrNull { !it.isPvBranch } === c }

    fun onBoardTap(x: Int, y: Int) {
        val g = ogsGame
        if (g != null && g.phase == OgsPhase.STONE_REMOVAL) ogsToggleRemoved(g, x, y)
        else playMove(Move.Play(x, y))
    }

    fun pass() = playMove(Move.Pass)

    private fun playMove(move: Move) {
        ogsGame?.let { ogsPlay(it, move); return }
        if (!canPlay) return
        if (autoAnalyzing) stopAutoAnalysis()
        val next = currentNode.childFor(move)
        if (next == null) {
            message = getApplication<Application>().getString(R.string.illegal_move)
            return
        }
        unpin()
        currentNode = next
        noticeIfPass(next)
        saveKifu()
        viewModelScope.launch {
            when {
                settings.rules.isEndedByPasses(game) -> {
                    stopAnalysisAndWait()
                    finishByScoring()
                }
                isPlayingGame -> maybeEngineMove()
                analyzing -> restartAnalysis()
            }
        }
    }

    fun resign() {
        ogsGame?.let { ogsResign(it); return }
        val hc = humanColor ?: return
        if (!canPlay) return
        currentNode.result = GameResult("${hc.opponent.gtp}+R")
        humanColor = null
        saveKifu()
    }

    /** 解析ボタン・メニューの「解析」: 解析中は停止、それ以外は解析を始める。対局中も対局を続けたまま解析できる */
    fun onAnalyzeButton() {
        if (blockedByOgs()) return
        when {
            autoAnalyzing -> stopAutoAnalysis()
            analyzing -> stopAnalysis()
            engineStatus == EngineStatus.Ready && !thinking -> {
                unpin()
                startAnalysis()
            }
        }
    }

    /** 「この局面から全て解析」ボタン: 解析中なら止める。対局中 (メニューから) なら対局を中止してから解析する */
    fun onAutoAnalyzeButton() {
        if (blockedByOgs()) return
        when {
            autoAnalyzing -> stopAutoAnalysis()
            thinking -> return
            else -> {
                stopGame()
                startAutoAnalysis()
            }
        }
    }

    /**
     * 今の局面から本譜の最後まで、1手ずつ settings.analysisTimeMs だけ解析して形勢を付け、次の手へ進む
     * (ShogiGUI の「現局面から最後まで解析」)
     */
    private fun startAutoAnalysis() {
        if (engineStatus != EngineStatus.Ready || thinking || isPlayingGame) return
        stopAnalysis()
        unpin()
        autoAnalyzing = true
        val prev = analysisJob
        analysisJob = viewModelScope.launch {
            prev?.join()
            var node = currentNode
            // 強いネットワークは遅いので、自動解析の間は盤の大きさ・設定によらず速いネットワーク (読み込みは 0.5 秒ほど) に
            // 切り替え、終わったら (中断したときも) 設定のネットワークに戻す (19路の b18 は読み込みに 2〜3 秒かかる)。
            // 思考時間 0.1 秒で 1手あたり、19路は約0.9秒 → 約0.13秒、9路 (9路専用のネット) も約0.6秒 → 約0.13秒になる
            val autoModel = KataGoModel.NET_FAST
            val switched = autoModel != KataGoModel.forBoardSize(node.game.size, settings.net)
            if (switched) configureEngine(autoModel)
            // 思考時間が来て探索を終えるとき、KataGo は各スレッドが始めてしまった NN の評価が終わるまで待つ。
            // 遅い端末では 4 スレッドだと 1.5 秒ほど余計にかかったので、自動解析の間は 1 スレッドで読む
            if (engineStatus == EngineStatus.Ready) gtp.send("kata-set-param numSearchThreads 1")
            try {
                if (engineStatus != EngineStatus.Ready) return@launch
                while (autoAnalyzing) {
                    currentNode = node
                    syncEngine(node.game)
                    val start = SystemClock.elapsedRealtime()
                    analysisNode = node
                    analysis = null
                    analyzing = true
                    // 探索は KataGo が思考時間 (maxTime) で自分で終える。kata-analyze を "stop" で止めると、
                    // 始めてしまった NN の評価が終わるまで待つことになり、遅い端末では思考時間より何秒も長くかかっていた。
                    // 形勢は局面そのもの (ルート) の評価 (rootInfo) で付け、minmoves 1 で読み筋カードにも NN の第一候補を出す。
                    // KataGo は時間切れでも少なくとも2回は探索してから止まるので、遅い端末で b18 のネットだと思考時間より長くかかる
                    // (速く解析したいときは、設定の「ネットワーク」で「速い」を選ぶ)。
                    // それでも形勢が付かなかったときは、付くまで探索を続ける (前の探索の木はそのまま使われる)
                    var evaluated = false
                    while (autoAnalyzing && !evaluated && SystemClock.elapsedRealtime() - start < FIRST_RESULT_TIMEOUT_MS) {
                        // interval の単位はセンチ秒。探索中も 0.05 秒ごとに読み筋カードを更新する。終わるときにも必ず1回報告される
                        gtp.analyze(
                            "kata-search_analyze_cancellable ${node.game.toPlay.gtp} interval 5 " +
                                "maxmoves $ANALYSIS_MAX_MOVES minmoves 1 rootInfo true"
                        ) { line ->
                            val a = AnalysisParser.parse(line, node.game.size) ?: return@analyze
                            analysis = a
                            node.analysis = a
                            val root = a.root
                            val best = a.best
                            when {
                                root != null -> node.setEvaluation(root.winrateBlack, root.scoreLeadBlack)
                                best != null -> node.setEvaluation(best)
                                else -> return@analyze
                            }
                            evaluated = true
                        }
                    }
                    node = node.continuationChild() ?: break
                }
            } finally {
                autoAnalyzing = false
                analyzing = false
                saveKifu()
                // 戻すときはエンジンを起動し直すので、スレッド数も設定ファイルのもの (端末のコア数) に戻る
                if (switched) configureEngine()
                else gtp.send("kata-set-param numSearchThreads ${KataGoFiles.searchThreads}")
            }
        }
    }

    // ホームに戻るなどで画面が見えなくなったときに止めた解析。画面に戻ったら再開する
    private var pausedAnalysis = false
    private var pausedAutoAnalysis = false

    /**
     * 画面が見えなくなったとき (onStop): 解析・自動解析を止める。見えないところで CPU を使い続けて、
     * 他のアプリを遅くしたり電池を減らしたりしないようにする。AI の1手や終局判定は短いので、そのまま終わらせる
     */
    fun onAppBackground() {
        when {
            autoAnalyzing -> { pausedAutoAnalysis = true; stopAutoAnalysis() }
            analyzing -> { pausedAnalysis = true; stopAnalysis() }
        }
    }

    /** 画面に戻ったとき (onStart): onAppBackground で止めた解析を、今の局面から再開する */
    fun onAppForeground() {
        val auto = pausedAutoAnalysis
        val single = pausedAnalysis
        pausedAutoAnalysis = false
        pausedAnalysis = false
        if (!auto && !single || ogsGame != null) return
        viewModelScope.launch {
            // 止めた探索が終わる (自動解析ならネットワークを戻し終える) のを待ってから始める
            analysisJob?.join()
            if (engineStatus != EngineStatus.Ready || thinking || analyzing || autoAnalyzing) return@launch
            if (auto) startAutoAnalysis()
            // 読み筋を盤上に出している間は、どの局面を解析していたかが変わってしまうので再開しない
            else if (pinnedNode == null) startAnalysis()
        }
    }

    fun stopAutoAnalysis() {
        autoAnalyzing = false
        gtp.stopAnalysis()
    }

    /** クリップボードなどの SGF を読み込んで新しい棋譜にする */
    fun loadSgf(text: String) {
        if (thinking || blockedByOgs()) return
        val loaded = try {
            SgfParser.parse(text)
        } catch (e: Exception) {
            message = str(R.string.sgf_load_failed, e.message ?: "")
            return
        }
        stopAnalysis()
        humanColor = null
        clearAnalysis()
        engineGame = null
        settings = settings.copy(
            boardSize = loaded.root.game.size,
            komi = loaded.komi ?: settings.komi,
            rules = loaded.rules ?: settings.rules,
            handicap = loaded.root.game.handicapCount,
        ).also { saveSettings(it) }
        // 読み込んだ直後は、初手から並べて見られるよう棋譜のスタート (初手の前) を示す
        currentNode = loaded.root
        blackName = loaded.blackName ?: str(R.string.default_black_name)
        whiteName = loaded.whiteName ?: str(R.string.default_white_name)
        gameDate = loaded.date
        timeSettings = loaded.timeSettings
        historyId = null
        saveKifu()
        viewModelScope.launch {
            analysisJob?.join()
            configureEngine()
        }
    }

    /** 読み取った局面のこみの初めの値。今の設定には前の碁のこみが残っているので使わず、その路数の標準にする */
    fun komiForPosition(size: Int): Double = settings.rules.defaultKomi(size)

    /** 写真やスクショから読み取った局面を、新しい棋譜の始まりにする。手を打つ前でも「過去の棋譜」に残す */
    fun loadPosition(start: GoGame, komi: Double) {
        if (thinking || blockedByOgs()) return
        saveKifu()
        stopAnalysis()
        humanColor = null
        clearAnalysis()
        engineGame = null
        settings = settings.copy(boardSize = start.size, komi = komi, handicap = start.handicapCount).also { saveSettings(it) }
        currentNode = GoNode(start)
        blackName = str(R.string.default_black_name)
        whiteName = str(R.string.default_white_name)
        gameDate = null
        timeSettings = null
        historyId = KifuHistoryManager.newId().also { prefs.edit().putString("history_id", it).apply() }
        saveKifu()
        viewModelScope.launch {
            analysisJob?.join()
            configureEngine()
        }
    }

    /** 解析ボタンの解析: もう一度解析ボタンを押すまで続ける (最長 ANALYSIS_MAX_TIME_MS) */
    private fun startAnalysis() {
        analyzing = true
        val node = currentNode
        val prev = analysisJob
        analysisJob = viewModelScope.launch {
            prev?.join()
            syncEngine(node.game)
            if (!analyzing || currentNode !== node) return@launch
            analysisNode = node
            analysis = null
            val timer = launch {
                delay(ANALYSIS_MAX_TIME_MS)
                if (analyzing && analysisNode === node) stopAnalysis()
            }
            gtp.analyze("kata-analyze ${node.game.toPlay.gtp} interval 50 maxmoves $ANALYSIS_MAX_MOVES") { line ->
                val a = AnalysisParser.parse(line, node.game.size) ?: return@analyze
                analysis = a
                node.analysis = a
                a.best?.let { node.setEvaluation(it) }
            }
            timer.cancel()
        }
    }

    private fun restartAnalysis() {
        gtp.stopAnalysis()
        startAnalysis()
    }

    fun stopAnalysis() {
        // 解析で付いた形勢 (形勢グラフ) は、解析を止めたときにまとめて保存する
        if (analyzing) saveKifu()
        analyzing = false
        gtp.stopAnalysis()
    }

    private suspend fun stopAnalysisAndWait() {
        stopAnalysis()
        analysisJob?.join()
    }

    private fun clearAnalysis() {
        analysis = null
        analysisNode = null
        unpin()
    }

    private fun unpin() {
        pinnedAnalysis = null
        pinnedNode = null
        selectedPvRank = null
    }

    /** 読み筋カードに出す解析結果と、その局面 */
    val shownAnalysis: Pair<GoNode, Analysis>?
        get() {
            // OGS の対局中は AI の読みを一切出さない
            if (ogsGame != null) return null
            val a = analysis
            val n = analysisNode
            val pn = pinnedNode
            if (pn != null) {
                // 読み筋を盤上に出している間も、起点の局面の解析が続いていれば最新の結果をカードに出す
                if (a != null && n === pn) return pn to a
                return pinnedAnalysis?.let { pn to it }
            }
            if (a != null && n === currentNode) return n to a
            // 解析中でなければ、以前にこの局面を解析した結果を出す
            return currentNode.analysis?.let { currentNode to it }
        }

    /**
     * 読み筋カードのタップ: その時点の読み筋を色付きの分岐として樹形図に加え、読み筋の最後の局面へ移動する。
     * 盤上には分岐の起点からの手順を番号で表示する (pvStartMove)。
     * 読み筋を見るときは解析を止める (全局面の解析も止める)。カードはタップした時点の結果のまま残る
     */
    fun playPv(rank: Int) {
        if (thinking || blockedByOgs()) return
        if (autoAnalyzing) stopAutoAnalysis()
        val (branchPoint, a) = shownAnalysis ?: return
        val cand = a.candidates.sortedBy { it.order }.getOrNull(rank - 1) ?: return
        pinnedAnalysis = a
        pinnedNode = branchPoint
        selectedPvRank = rank
        var p = branchPoint
        val nodes = mutableListOf<GoNode>()
        for (m in cand.pv) {
            p = p.childFor(m, isPv = true, pvColor = rank) ?: break
            nodes.add(p)
        }
        currentNode = nodes.lastOrNull() ?: branchPoint
        // stopAnalysis は解析中なら棋譜を保存する。分岐も一緒に残すよう、分岐を作ってから止める
        if (analyzing) stopAnalysis() else saveKifu()
    }

    /** 読み筋カードのタップ: 選んでいるカードをもう一度タップしたら本譜に戻り、ほかのカードならその読み筋を見る */
    fun onPvCardTap(rank: Int) {
        if (selectedPvRank == rank) goToMainLine() else playPv(rank)
    }

    /** カードも盤も無い所のタップ: 読み筋を見ていれば本譜に戻る */
    fun leavePv() {
        if (selectedPvRank != null && !thinking) goToMainLine()
    }

    /** 読み筋の分岐上にいるとき、盤上で手順の番号を付け始める手 (分岐の起点の手数) */
    val pvStartMove: Int?
        get() = pinnedNode?.takeIf { currentNode.isPvBranch }?.moveCount

    private suspend fun engineMove() {
        val node = currentNode
        if (node.result != null) return
        beginThinking(isScoring = false)
        try {
            syncEngine(node.game)
            if (cancelRequested) return
            val color = node.game.toPlay
            var played: String? = null
            var last: Analysis? = null
            // キャンセルで止められるよう、途中で "stop" を読む _cancellable で送る (kata-genmove_analyze は探索が終わるまで読まない)。
            // このコマンドはエンジンの盤に手を打たないので、打った手は次の syncEngine で送る
            val resp = gtp.analyze("kata-search_analyze_cancellable ${color.gtp} interval 50") { line ->
                if (line.startsWith("play ")) played = line.removePrefix("play ").trim()
                else AnalysisParser.parse(line, node.game.size)?.let { last = it }
            }
            if (resp.ok && !cancelRequested) learnThinkingOverhead(SystemClock.uptimeMillis() - thinkingStartedAt)
            // 考えている間にキャンセル・「対局中止」されたら、その手は打たない
            if (cancelRequested || humanColor == null) return
            val best = last?.best
            best?.let { node.setEvaluation(it) }
            val moveText = played
            if (!resp.ok || moveText == null) {
                message = resp.text.ifEmpty { "engine error" }
                return
            }
            if (moveText.equals("resign", ignoreCase = true)) {
                node.result = GameResult("${color.opponent.gtp}+R")
                humanColor = null
                saveKifu()
                return
            }
            val move = GtpCoord.fromGtp(moveText, node.game.size)
            val next = move?.let { node.childFor(it) }
            if (next == null) {
                message = "engine played an unexpected move: $moveText"
                return
            }
            // AI の手の後の局面の形勢も、AI の読み (最善手の値) で埋めておく
            best?.let { next.setEvaluation(it) }
            currentNode = next
            noticeIfPass(next)
            saveKifu()
            if (settings.rules.isEndedByPasses(next.game)) finishByScoring()
        } finally {
            endThinking()
        }
    }

    /** 2連続パスで終局: KataGo に死活を判定させて結果を出す */
    private suspend fun finishByScoring() {
        val node = currentNode
        beginThinking(isScoring = true)
        try {
            // キャンセルしたら結果は付けない (続きを打てる)
            scorePosition(node)?.let { node.result = it }
            humanColor = null
            saveKifu()
        } finally {
            endThinking()
        }
    }

    /** メニューの「終局判定」: 今の局面で打ち終えたとして KataGo に死活を判定させ、結果をポップアップで出す */
    fun judge() {
        if (engineStatus != EngineStatus.Ready || thinking || blockedByOgs()) return
        if (autoAnalyzing) stopAutoAnalysis()
        val node = currentNode
        viewModelScope.launch {
            stopAnalysisAndWait()
            beginThinking(isScoring = true)
            try {
                // 自動解析の思考時間が短いと地の見積もりが粗いので、判定のときは少し長く読ませる
                val seconds = maxOf(settings.analysisTimeMs, JUDGE_MIN_TIME_MS) / 1000.0
                gtp.send("kata-set-param maxTime $seconds")
                val r = scorePosition(node)
                gtp.send("kata-set-param maxTime ${settings.analysisTimeMs / 1000.0}")
                if (r != null) {
                    judgementNode = node
                    judgement = r
                    ogsRatingChange = null
                    judgementPopup = r
                }
            } finally {
                endThinking()
            }
        }
    }

    /**
     * node の局面を KataGo に数えさせる。死に石は地の見積もり (ownership) から「相手の地の中にある石」として求める。
     * 途中でキャンセルされたら null
     */
    private suspend fun scorePosition(node: GoNode): GameResult? {
        syncEngine(node.game)
        if (cancelRequested) return null
        engine.setScoreCancelled(false)
        val score = gtp.send("final_score")
        if (cancelRequested) return null
        // 死に石は final_status_list dead でも取れるが、そちらも内部で探索するので
        // 地の表示用の ownership から「相手の地の中にある石」として求める
        var ownership: List<Double>? = null
        gtp.analyze("kata-search_analyze_cancellable ${node.game.toPlay.gtp} interval 1000 ownership true") { line ->
            AnalysisParser.parse(line, node.game.size)?.ownershipBlack?.let { ownership = it }
        }
        val board = node.game.board
        val size = node.game.size
        val deadStones = ownership?.let { o ->
            (0 until size).flatMap { y -> (0 until size).map { x -> x to y } }.filter { (x, y) ->
                val v = o[y * size + x]
                when (board[x, y]) {
                    Stone.BLACK -> v < -0.5
                    Stone.WHITE -> v > 0.5
                    Stone.EMPTY -> false
                }
            }.toSet()
        } ?: emptySet()
        if (cancelRequested) return null
        return GameResult(score.text.trim().ifEmpty { "?" }, deadStones, ownership)
    }

    /** エンジンの局面を target に合わせる。送ってある局面の続きなら残りの手だけ送る */
    private suspend fun syncEngine(target: GoGame) {
        val sent = engineGame
        val moves = target.moves
        val prefixOk = sent != null && sent.sameStart(target) &&
            sent.moves.size <= moves.size && moves.subList(0, sent.moves.size) == sent.moves
        val toSend = if (prefixOk) {
            moves.drop(sent!!.moves.size)
        } else {
            gtp.send("clear_board")
            if (target.isSetup) {
                fun stones(color: Stone, points: List<Pair<Int, Int>>) =
                    points.map { "${color.gtp} ${GtpCoord.toGtp(Move.Play(it.first, it.second), target.size)}" }
                val r = gtp.send("set_position " +
                    (stones(Stone.BLACK, target.handicapStones) + stones(Stone.WHITE, target.whiteStones)).joinToString(" "))
                if (!r.ok) Log.w("GoAI", "engine rejected position: ${r.text}")
            } else if (target.handicapStones.isNotEmpty()) {
                gtp.send("set_free_handicap " + target.handicapStones.joinToString(" ") {
                    GtpCoord.toGtp(Move.Play(it.first, it.second), target.size)
                })
            }
            moves
        }
        for (m in toSend) {
            val r = gtp.send("play ${m.color.gtp} ${GtpCoord.toGtp(m.move, target.size)}")
            if (!r.ok) Log.w("GoAI", "engine rejected move: ${r.text}")
        }
        engineGame = target
    }

    /** 対局者名を変える (名前をタップしたときのダイアログから)。空なら「黒」「白」に戻す */
    fun renamePlayer(color: Stone, name: String) {
        val n = name.trim()
        if (color == Stone.BLACK) blackName = n.ifEmpty { str(R.string.default_black_name) }
        else whiteName = n.ifEmpty { str(R.string.default_white_name) }
        saveKifu()
    }

    private fun record() = KifuRecord(currentNode.root, settings.komi, settings.rules, blackName, whiteName, gameDate, timeSettings)

    fun toSgf(): String = Sgf.write(record())

    /**
     * 棋譜を保存する。着手・終局・解析の停止などのたびと、画面が裏に回るときに呼ぶ。
     * 表示中の棋譜 (次回起動時に復元) と「過去の棋譜」の両方に同じ内容を保存する
     */
    fun saveKifu() {
        val root = currentNode.root
        val json = KifuJson.toJson(record()).toString()
        prefs.edit().putString("current_tree", json).putString("black_name", blackName)
            .putString("white_name", whiteName).putString("game_date", gameDate).apply()
        if (historyId != null || root.children.isNotEmpty()) {
            val id = historyId ?: KifuHistoryManager.newId().also {
                historyId = it
                prefs.edit().putString("history_id", it).apply()
            }
            KifuHistoryManager.saveOrUpdateAsync(
                getApplication(), id, json, blackName, whiteName,
                KifuHistoryManager.mainLineResult(root), gameDate, KifuHistoryManager.countMainLineMoves(root),
                root.game.size,
            )
        }
    }

    /** 「過去の棋譜」を開く。この棋譜を直したら、同じ履歴を上書きする */
    fun openHistory(id: String, r: KifuRecord) {
        if (thinking || blockedByOgs()) return
        saveKifu()
        stopAnalysis()
        humanColor = null
        clearAnalysis()
        engineGame = null
        settings = settings.copy(
            boardSize = r.root.game.size, komi = r.komi, rules = r.rules, handicap = r.root.game.handicapCount,
        )
            .also { saveSettings(it) }
        // 開いた直後は、初手から並べて見られるよう棋譜のスタート (初手の前) を示す
        currentNode = r.root
        blackName = r.blackName.ifEmpty { str(R.string.default_black_name) }
        whiteName = r.whiteName.ifEmpty { str(R.string.default_white_name) }
        gameDate = r.gameDate
        timeSettings = r.timeSettings
        historyId = id
        prefs.edit().putString("history_id", id).apply()
        saveKifu()
        viewModelScope.launch {
            analysisJob?.join()
            configureEngine()
        }
    }

    private fun loadSettings(): GameSettings {
        val d = GameSettings()
        val boardSize = prefs.getInt("boardSize", d.boardSize).takeIf { it in BOARD_SIZES } ?: d.boardSize
        return GameSettings(
            boardSize = boardSize,
            humanColor = if (prefs.getString("humanColor", "B") == "W") Stone.WHITE else Stone.BLACK,
            rules = runCatching { Rules.valueOf(prefs.getString("rules", d.rules.name)!!) }.getOrDefault(d.rules),
            komi = prefs.getFloat("komi", d.komi.toFloat()).toDouble(),
            handicap = prefs.getInt("handicap", d.handicap).coerceIn(0, maxHandicap(boardSize)),
            // 以前の版の「ドラッグで打つ」の設定 (dragToPlace) も引き継ぐ
            placement = prefs.getString("placement", null)
                ?.let { runCatching { Placement.valueOf(it) }.getOrNull() }
                ?: if (prefs.getBoolean("dragToPlace", false)) Placement.DRAG else d.placement,
            // 下限を上げる前の版で保存した短い思考時間 (0.05 秒など) は下限に合わせる
            analysisTimeMs = prefs.getLong("analysisTimeMs", d.analysisTimeMs).coerceIn(MIN_THINK_TIME_MS, MAX_THINK_TIME_MS),
            net = prefs.getString("net", null)?.let { runCatching { NetChoice.valueOf(it) }.getOrNull() } ?: d.net,
        )
    }

    private fun saveSettings(s: GameSettings) {
        prefs.edit()
            .putInt("boardSize", s.boardSize)
            .putString("humanColor", s.humanColor.gtp)
            .putString("rules", s.rules.name)
            .putFloat("komi", s.komi.toFloat())
            .putInt("handicap", s.handicap)
            .putString("placement", s.placement.name)
            .putLong("analysisTimeMs", s.analysisTimeMs)
            .putString("net", s.net.name)
            .apply()
    }

    // ===== OGS (online-go.com) での対局 =====
    // OGS の規約では、対局中の碁ソフト・AI による解析は禁止されている。対局中は解析・読み筋・終局判定・AI との対局を止める

    private val ogsPrefs = application.getSharedPreferences("ogs", Context.MODE_PRIVATE)
    private val ogs = OgsClient(
        application,
        viewModelScope,
        runCatching { application.packageManager.getPackageInfo(application.packageName, 0).versionName }.getOrNull() ?: "",
        this,
    )

    /** 自動マッチングの対局条件 (メニューとマッチング待ちのポップアップから変える) */
    var ogsMatchPrefs by mutableStateOf(OgsMatchPrefs.load(ogsPrefs))
        private set
    /** ログイン中の OGS の利用者 (確かめるまでは null) */
    var ogsUser by mutableStateOf<OgsUser?>(null)
        private set
    /** OGS のログイン画面 (WebView) を出す */
    var ogsShowLogin by mutableStateOf(false)
        private set
    /** ログインしているか確かめている */
    var ogsChecking by mutableStateOf(false)
        private set
    /** 自動マッチングで相手を探している (マッチング待ちのポップアップを出す) */
    var ogsSearching by mutableStateOf(false)
        private set
    private var ogsSearchUuid: String? = null
    /** OGS で対局中の1局 */
    /** OGS につながっているか。対局中に切れたら盤の上に「再接続中」を出す */
    var ogsConnected by mutableStateOf(false)
        private set
    var ogsGame by mutableStateOf<OgsGame?>(null)
        private set
    /** 持ち時間の表示を進めるための時計 (サーバーの時刻。対局中だけ進める) */
    private var ogsTick by mutableStateOf(0L)
    private var ogsTickJob: Job? = null

    /** OGS の対局中なら、AI を使う操作を断る */
    private fun blockedByOgs(): Boolean {
        if (ogsGame == null) return false
        message = str(R.string.ogs_no_ai_during_game)
        return true
    }

    /** メニューの「OGSで対局」: ログインしていなければログイン画面を出し、していれば自動マッチングを始める */
    fun onOgsPlay() {
        when {
            ogsGame != null -> { message = str(R.string.ogs_in_game); return }
            ogsSearching || ogsChecking || thinking -> return
        }
        viewModelScope.launch {
            ogsChecking = true
            val user = try {
                ogs.fetchUser()
            } catch (e: Exception) {
                Log.w("GoAI", "OGS config failed", e)
                message = str(R.string.ogs_network_error, e.message ?: e.toString())
                return@launch
            } finally {
                ogsChecking = false
            }
            ogsUser = user
            if (user == null) {
                ogsLoginForBots = false
                ogsLoginForProfile = false
                ogsShowLogin = true
                return@launch
            }
            // アプリが終わって切れた対局が続いていれば、相手を探さずにその対局につなぎ直す。
            // 続いているか確かめられなければ、新しい対局を始めてしまわないよう探さない
            when (val r = checkSavedOgsGame(user)) {
                is SavedGameCheck.Active -> if (ogsGame == null) startOgsGame(r.id, resume = true)
                SavedGameCheck.Unknown -> message = str(R.string.ogs_resume_check_failed)
                SavedGameCheck.None -> startOgsSearch()
            }
        }
    }

    private sealed interface SavedGameCheck {
        data class Active(val id: Long) : SavedGameCheck
        /** 覚えている対局は無いか、もう終わっている */
        data object None : SavedGameCheck
        /** 通信できず、続いているか分からない */
        data object Unknown : SavedGameCheck
    }

    /** 覚えている (アプリが終わって切れたかもしれない) 対局が、まだ続いているかを OGS に確かめる */
    private suspend fun checkSavedOgsGame(user: OgsUser): SavedGameCheck {
        val id = prefs.getLong(PREF_OGS_ACTIVE_GAME, 0L).takeIf { it > 0 } ?: return SavedGameCheck.None
        val game = try {
            ogs.fetchGame(id)
        } catch (e: Exception) {
            Log.w("GoAI", "OGS game check failed", e)
            return SavedGameCheck.Unknown
        }
        val players = listOf(game.optLong("black", 0L), game.optLong("white", 0L))
        val ended = !game.isNull("ended") && game.optString("ended").isNotEmpty()
        if (ended || user.id !in players) {
            prefs.edit().remove(PREF_OGS_ACTIVE_GAME).apply()
            return SavedGameCheck.None
        }
        return SavedGameCheck.Active(id)
    }

    /** アプリを起動したとき、OGS の対局の途中でアプリが終わっていたら、その対局につなぎ直す */
    private fun resumeOgsGameOnStart() {
        if (prefs.getLong(PREF_OGS_ACTIVE_GAME, 0L) <= 0) return
        viewModelScope.launch {
            val user = runCatching { ogs.fetchUser() }.getOrNull() ?: return@launch
            ogsUser = user
            val r = checkSavedOgsGame(user)
            if (r is SavedGameCheck.Active && ogsGame == null && !ogsSearching) startOgsGame(r.id, resume = true)
        }
    }

    /** ログイン画面 (WebView) でページを開くたびに呼ぶ。ログインできていたら画面を閉じてマッチングを始める */
    fun onOgsLoginPage() {
        if (!ogsShowLogin) return
        viewModelScope.launch {
            val user = runCatching { ogs.fetchUser() }.getOrNull() ?: return@launch
            if (!ogsShowLogin) return@launch
            ogsUser = user
            ogsShowLogin = false
            when {
                ogsLoginForReview != null -> {
                    val gameId = ogsLoginForReview!!
                    ogsLoginForReview = null
                    startOgsReview(gameId)
                }
                ogsLoginForBots -> {
                    ogsLoginForBots = false
                    ogsShowBots = true
                }
                ogsLoginForProfile -> {
                    ogsLoginForProfile = false
                    ogsShowProfile = true
                }
                else -> startOgsSearch()
            }
        }
    }

    fun dismissOgsLogin() {
        ogsShowLogin = false
        ogsLoginForBots = false
        ogsLoginForProfile = false
        ogsLoginForReview = null
    }

    /** OGS からログアウトする (WebView のセッションを消す) */
    fun ogsSignOut() {
        if (ogsGame != null) { message = str(R.string.ogs_in_game); return }
        if (ogsSearching) cancelOgsSearch()
        ogs.signOut()
        ogsUser = null
    }

    /** OGS の自分の棋譜の一覧の1頁 (page は 1 から)。通信できなければ IOException */
    suspend fun fetchOgsGames(page: Int): Pair<List<OgsGameSummary>, Boolean> {
        val user = ogsUser ?: ogs.fetchUser()?.also { ogsUser = it } ?: return emptyList<OgsGameSummary>() to false
        return ogs.fetchFinishedGames(user.id, page)
    }

    /** OGS の対局1つを、棋譜の一覧の1行の形で読む。通信できなければ IOException */
    suspend fun fetchOgsGame(gameId: Long): OgsGameSummary? = ogs.fetchGameSummary(gameId)

    /** OGS の棋譜を読み込んで開く読み込み中 */
    var ogsKifuLoading by mutableStateOf(false)
        private set

    /**
     * OGS の棋譜を開く。読み込んだ棋譜は過去の棋譜に加わる。
     * 前に読み込んで過去の棋譜に残っていれば (ゴミ箱に入れていなければ)、同じ棋譜を増やさずにそれを開く
     */
    fun openOgsGame(gameId: Long, onDone: () -> Unit) {
        if (thinking || blockedByOgs() || ogsKifuLoading) return
        val ctx = getApplication<Application>()
        val key = "ogs_kifu_$gameId"
        viewModelScope.launch {
            ogsKifuLoading = true
            try {
                val savedId = prefs.getString(key, null)
                val saved = savedId?.let { id ->
                    withContext(Dispatchers.IO) {
                        val alive = KifuHistoryManager.loadIndex(ctx).any { it.id == id && it.deletedAt == null }
                        if (!alive) null else {
                            KifuHistoryManager.bumpToTop(ctx, id)
                            KifuHistoryManager.loadKifu(ctx, id)
                        }
                    }
                }
                if (savedId != null && saved != null) {
                    openHistory(savedId, saved)
                } else {
                    val text = ogs.fetchSgf(gameId)
                    loadSgf(text)
                    historyId?.let { prefs.edit().putString(key, it).apply() }
                }
                onDone()
            } catch (e: Exception) {
                Log.w("GoAI", "OGS sgf failed", e)
                message = str(R.string.ogs_network_error, e.message ?: e.toString())
            } finally {
                ogsKifuLoading = false
            }
        }
    }

    /** ログインしているかを確かめる (対局条件の画面に名前を出すため)。通信できなければそのまま */
    fun refreshOgsUser() {
        viewModelScope.launch { runCatching { ogs.fetchUser() }.onSuccess { ogsUser = it } }
    }

    private fun startOgsSearch() {
        if (ogsGame != null || ogsSearching) return
        // AI との対局や解析は止めてから探す
        humanColor = null
        if (autoAnalyzing) stopAutoAnalysis()
        stopAnalysis()
        ogs.connect()
        val uuid = OgsClient.newUuid()
        ogsSearchUuid = uuid
        ogsSearching = true
        ogsSearchStartedAt = System.currentTimeMillis()
        sendFindMatch(uuid)
    }

    /** サーバーが今の自動マッチングを受け付けた (automatch/entry が来た) */
    var ogsSearchConfirmed by mutableStateOf(false)
        private set
    /** find_match を送った時刻 (返事が来ないまま時間がたったら通信の不調として知らせる) */
    var ogsSearchSentAt by mutableStateOf(0L)
        private set
    /** 探し始めた時刻 (経過時間を出す) */
    var ogsSearchStartedAt by mutableStateOf(0L)
        private set

    private fun sendFindMatch(uuid: String) {
        ogsSearchConfirmed = false
        ogsSearchSentAt = System.currentTimeMillis()
        ogs.send("automatch/find_match", ogsMatchPrefs.toFindMatch(uuid))
        // 受け付けた自動マッチングを automatch/entry で送り返してもらう
        ogs.send("automatch/list", JSONObject())
    }

    /** OGS で今、自動マッチングの相手を待っている人 (uuid → 1件) */
    val ogsAvailable = mutableStateMapOf<String, OgsAvailableEntry>()
    /** 自分の棋力の幅の人の、過去30分の自動マッチングの対局数 (対局条件のボタンの灰色の枠に使う) */
    var ogsRecentStats by mutableStateOf<Map<String, Map<String, Map<String, Int>>>?>(null)
        private set
    private var ogsAvailableWatchers = 0
    private var ogsStatsJob: Job? = null

    /** 対局条件の画面やマッチング待ちの画面を開いているあいだ、待っている人の一覧を受け取る */
    fun watchOgsAvailable() {
        if (ogsAvailableWatchers++ > 0) return
        ogs.connect()
        // つながっていなければ、つながったとき (onOgsConnection) に頼む
        if (ogsConnected) ogs.send("automatch/available/subscribe")
    }

    fun unwatchOgsAvailable() {
        if (ogsAvailableWatchers == 0 || --ogsAvailableWatchers > 0) return
        if (ogsConnected) ogs.send("automatch/available/unsubscribe")
        ogsAvailable.clear()
        disconnectOgsLater()
    }

    /** 自分の棋力の幅が変わったら、過去30分の対局数を取り直す (スライダーを動かしている途中は待つ) */
    fun refreshOgsRecentStats(lowerRankDiff: Int, upperRankDiff: Int) {
        val rank = ogsUser?.ranking?.takeIf { !it.isNaN() } ?: return
        ogsStatsJob?.cancel()
        ogsStatsJob = viewModelScope.launch {
            delay(300)
            val center = kotlin.math.round(rank).toInt()
            val ranks = ((center - lowerRankDiff)..(center + upperRankDiff)).toList()
            runCatching { ogs.fetchAutomatchStats(ranks) }
                .onSuccess { ogsRecentStats = OgsActivityModel.parseRecent(it) }
                .onFailure { Log.w("GoAI", "OGS automatch stats failed", it) }
        }
    }

    /** OGS で今対局を受け付けているボット (弱い順)。WebSocket につないだときに active-bots で来る */
    var ogsBots by mutableStateOf<List<OgsBot>>(emptyList())
        private set
    /** ボットを選ぶ画面を出す */
    var ogsShowBots by mutableStateOf(false)
        private set
    /** ログインしたら、相手探しではなくボットを選ぶ画面を出す */
    private var ogsLoginForBots = false
    /** 挑戦状を送って返事を待っているボットの名前 (待っていなければ null) */
    var ogsBotWaiting by mutableStateOf<String?>(null)
        private set
    /** 送った挑戦状 (挑戦状の id と対局の id) */
    private var ogsBotChallenge: Pair<Long, Long>? = null
    private var ogsBotJob: Job? = null

    /** メニューの「OGS のボットと対局」: ログインしていなければログイン画面、していればボットを選ぶ画面 */
    fun onOgsBots() {
        if (ogsGame != null) { message = str(R.string.ogs_in_game); return }
        if (ogsSearching || ogsBotWaiting != null || ogsChecking) return
        viewModelScope.launch {
            ogsChecking = true
            val user = try {
                ogs.fetchUser()
            } catch (e: Exception) {
                message = str(R.string.ogs_network_error, e.message ?: e.toString())
                return@launch
            } finally {
                ogsChecking = false
            }
            ogsUser = user
            if (user == null) {
                ogsLoginForBots = true
                ogsLoginForProfile = false
                ogsShowLogin = true
            } else ogsShowBots = true
        }
    }

    fun dismissOgsBots() {
        ogsShowBots = false
    }

    /** OGS のプロフィール (レーティングの移り変わり) を出す */
    var ogsShowProfile by mutableStateOf(false)
        private set
    /** ログインしたら、相手探しではなくプロフィールを出す */
    private var ogsLoginForProfile = false

    /** メニューの「OGS のプロフィール」: ログインしていなければログイン画面、していればプロフィール */
    fun onOgsProfile() {
        if (ogsChecking) return
        viewModelScope.launch {
            ogsChecking = true
            val user = try {
                ogs.fetchUser()
            } catch (e: Exception) {
                message = str(R.string.ogs_network_error, e.message ?: e.toString())
                return@launch
            } finally {
                ogsChecking = false
            }
            ogsUser = user
            if (user == null) {
                ogsLoginForBots = false
                ogsLoginForProfile = true
                ogsShowLogin = true
            } else ogsShowProfile = true
        }
    }

    fun dismissOgsProfile() {
        ogsShowProfile = false
    }

    /** プロフィールのグラフに出す盤の大きさ (9・13・19 から1つ以上。閉じても、アプリを起動し直しても覚えておく) */
    var ogsProfileSizes: Set<Int>
        get() = prefs.getString(PREF_OGS_PROFILE_SIZES, null)
            ?.split(',')?.mapNotNull { it.toIntOrNull() }?.filter { it in OgsMatchPrefs.SIZES }?.toSet()
            ?.takeIf { it.isNotEmpty() } ?: OgsMatchPrefs.SIZES.toSet()
        set(value) = prefs.edit().putString(PREF_OGS_PROFILE_SIZES, value.sorted().joinToString(",")).apply()

    /**
     * プロフィールのグラフに出す期間の長さ [秒] (ピンチで変えた長さを覚えておき、次に開いたときは最新の対局からこの長さを出す)。
     * はじめは1年
     */
    var ogsProfileSpan: Double
        get() = prefs.getFloat(PREF_OGS_PROFILE_SPAN, 0f).toDouble().takeIf { it > 0 } ?: (365.0 * 86_400)
        set(value) = prefs.edit().putFloat(PREF_OGS_PROFILE_SPAN, value.toFloat()).apply()

    /** ログイン中の利用者のレーティングの移り変わり (古い順)。size が 0 ならすべての盤。通信できなければ IOException */
    suspend fun fetchOgsRatingHistory(size: Int): List<OgsRatingPoint> {
        val user = ogsUser ?: return emptyList()
        return ogs.fetchRatingHistory(user.id, size)
    }

    /**
     * bot に size 路・speed の対局 (レーティングなし・互先) を申し込む。ボットが受けると対局の gamedata が来るので、
     * そこで対局を始める (onOgsEvent)。待っているあいだは OGS のサイトと同じく毎秒 challenge/keepalive を送る
     */
    fun challengeOgsBot(bot: OgsBot, size: Int, speed: OgsSpeed) {
        val tc = bot.timeControlFor(size, speed, ogsMatchPrefs.system) ?: return
        if (ogsGame != null || ogsBotWaiting != null) return
        ogsShowBots = false
        ogsBotWaiting = bot.username
        ogsBotJob = viewModelScope.launch {
            val res = try {
                ogs.challengePlayer(bot.id, OgsBots.challenge(size, ogsMatchPrefs.rules, tc))
            } catch (e: Exception) {
                Log.w("GoAI", "OGS bot challenge failed", e)
                message = str(R.string.ogs_bot_challenge_failed, e.message ?: e.toString())
                ogsBotWaiting = null
                disconnectOgsLater()
                return@launch
            }
            Log.d("GoAI", "OGS bot challenge: $res")
            val challengeId = res.optLong("challenge", 0L)
            val gameId = when (val g = res.opt("game")) {
                is JSONObject -> g.optLong("id", 0L)
                is Number -> g.toLong()
                else -> 0L
            }
            if (gameId <= 0) {
                message = str(R.string.ogs_bot_challenge_failed, res.toString().take(200))
                ogsBotWaiting = null
                disconnectOgsLater()
                return@launch
            }
            ogsBotChallenge = challengeId to gameId
            ogs.connect()
            sendGameConnect(gameId)
            val start = System.currentTimeMillis()
            while (ogsGame?.id != gameId) {
                ogs.send("challenge/keepalive", JSONObject().put("challenge_id", challengeId).put("game_id", gameId))
                if (System.currentTimeMillis() - start > BOT_REPLY_TIMEOUT_MS) {
                    cancelOgsBotChallenge()
                    message = str(R.string.ogs_bot_no_reply, bot.username)
                    return@launch
                }
                delay(1000)
            }
            ogsBotChallenge = null
            ogsBotWaiting = null
        }
    }

    /** ボットの返事を待つのをやめ、挑戦状を取り消す */
    fun cancelOgsBotChallenge() {
        val pending = ogsBotChallenge
        ogsBotChallenge = null
        ogsBotWaiting = null
        ogsBotJob?.cancel()
        if (pending != null) {
            ogs.send("game/disconnect", JSONObject().put("game_id", pending.second))
            viewModelScope.launch {
                runCatching { ogs.deleteChallenge(pending.first) }.onFailure { Log.w("GoAI", "OGS challenge delete failed", it) }
            }
        }
        disconnectOgsLater()
    }

    /** 対局も自動マッチングも待っている人の一覧も使っていなければ、少し待ってから切る (取り消しなどを送り終えるため) */
    /**
     * OGS の接続を使うものが何も無いか (対局・観戦・マッチング・ボットへの挑戦・待っている人の一覧・観戦の一覧・レビュー)。
     * 無ければ接続を切ってよい
     */
    private fun ogsIdle(): Boolean =
        !ogsSearching && ogsGame == null && ogsFinishedGame == null && ogsAvailableWatchers == 0 &&
            ogsBotWaiting == null && !ogsWatchListOpen &&
            !ogsReviewBusy

    private fun disconnectOgsLater() {
        viewModelScope.launch {
            delay(1000)
            if (ogsIdle()) ogs.disconnect()
        }
    }

    /** マッチング待ちのポップアップの「キャンセル」 */
    fun cancelOgsSearch() {
        val uuid = ogsSearchUuid
        ogsSearching = false
        ogsSearchUuid = null
        if (uuid != null) ogs.send("automatch/cancel", JSONObject().put("uuid", uuid))
        // 取り消しを送り終えてから切る
        disconnectOgsLater()
    }

    /** 対局条件を変える。相手を探している途中なら、新しい条件で探し直す */
    fun updateOgsMatchPrefs(p: OgsMatchPrefs) {
        ogsMatchPrefs = p
        p.save(ogsPrefs)
        val old = ogsSearchUuid ?: return
        if (!ogsSearching) return
        ogs.send("automatch/cancel", JSONObject().put("uuid", old))
        val uuid = OgsClient.newUuid()
        ogsSearchUuid = uuid
        sendFindMatch(uuid)
    }

    /** 対局につなぐ。chat なら対局のチャットも受け取る (観戦の一覧の小さな盤では受け取らない) */
    private fun sendGameConnect(id: Long, chat: Boolean = true) =
        ogs.send("game/connect", JSONObject().put("game_id", id).put("chat", chat))

    override fun onOgsConnection(connected: Boolean) {
        ogsConnected = connected
        if (!connected) {
            ogsSearchConfirmed = false
            return
        }
        // 待っている人の一覧はつなぎ直すと送り直されるので、いったん空にして頼み直す
        if (ogsAvailableWatchers > 0) {
            ogsAvailable.clear()
            ogs.send("automatch/available/subscribe")
        }
        // つなぎ直したら、対局と、探している途中のマッチングを送り直す
        ogsReview?.let { sendReviewConnect(it.id) }
        val g = ogsGame
        // 観戦の一覧に出している対局も受け取り直す
        ogsPreviewIds.filter { it != g?.id }.forEach { sendGameConnect(it, chat = false) }
        if (g != null) sendGameConnect(g.id)
        else if (ogsSearching) ogsSearchUuid?.let { sendFindMatch(it) }
        // 終わった対局のチャットと、対局者がオンラインかも受け取り直す
        ogsFinishedGame?.let { sendGameConnect(it.id); joinOgsGameRoom(it) }
    }

    override fun onOgsEvent(command: String, data: Any?) {
        if (onOgsPreviewEvent(command, data)) return
        when (command) {
            "automatch/start" -> {
                val obj = data as? JSONObject ?: return
                if (obj.optString("uuid") != ogsSearchUuid) return
                ogsSearching = false
                ogsSearchUuid = null
                startOgsGame(obj.getLong("game_id"))
            }
            "active-bots" -> (data as? JSONObject)?.let { ogsBots = OgsBots.parseList(it) }
            // 終局後の対局の部屋に入った人・出た人。入った直後には、そのとき部屋にいる人の一覧が届く
            "chat-join" -> (data as? JSONObject)?.let { o ->
                val g = ogsFinishedGame ?: return
                if (o.optString("channel") != ogsGameRoom(g)) return
                val users = o.optJSONArray("users") ?: return
                val ids = (0 until users.length()).mapNotNull { users.optJSONObject(it)?.optLong("id", 0L)?.takeIf { id -> id > 0 } }
                val first = g.inRoom.isEmpty()
                for (id in listOf(g.blackId, g.whiteId)) {
                    if (id in ids) g.inRoom[id] = true
                    // 最初の一覧に入っていない対局者は、もう部屋にいない
                    else if (first) g.inRoom[id] = false
                }
            }
            "chat-part" -> (data as? JSONObject)?.let { o ->
                val g = ogsFinishedGame ?: return
                if (o.optString("channel") != ogsGameRoom(g)) return
                val id = o.optJSONObject("user")?.optLong("id", 0L) ?: return
                if (id == g.blackId || id == g.whiteId) g.inRoom[id] = false
            }
            "automatch/entry" -> {
                if ((data as? JSONObject)?.optString("uuid") == ogsSearchUuid && ogsSearching) ogsSearchConfirmed = true
            }
            "automatch/available/add" -> (data as? JSONObject)?.let { OgsAvailableEntry.parse(it) }?.let { ogsAvailable[it.uuid] = it }
            "automatch/available/remove" -> (data as? String)?.let { ogsAvailable.remove(it) }
            "automatch/cancel" -> {
                val uuid = (data as? JSONObject)?.opt("uuid") as? String
                if (ogsSearching && (uuid == null || uuid == ogsSearchUuid)) {
                    ogsSearching = false
                    ogsSearchUuid = null
                    message = str(R.string.ogs_search_canceled)
                }
            }
            else -> {
                if (onOgsReviewEvent(command, data)) return
                // ボットが挑戦状を受けると、その対局の gamedata が来る。そこで対局を始める
                val pending = ogsBotChallenge
                if (ogsGame == null && pending != null && command == "game/${pending.second}/gamedata") {
                    val obj = data as? JSONObject ?: return
                    startOgsGame(pending.second)
                    ogsGame?.let { onOgsGameData(it, obj) }
                    return
                }
                // 終わった対局は、チャットだけを受け取る
                ogsFinishedGame?.let { fg ->
                    val prefix = "game/${fg.id}/"
                    if (command.startsWith(prefix)) { onOgsChatEvent(fg, command.removePrefix(prefix), data); return }
                }
                val g = ogsGame ?: return
                val prefix = "game/${g.id}/"
                if (!command.startsWith(prefix)) return
                val event = command.removePrefix(prefix)
                if (onOgsChatEvent(g, event, data)) return
                when (event) {
                    "gamedata" -> (data as? JSONObject)?.let { onOgsGameData(g, it) }
                    "move" -> (data as? JSONObject)?.let { onOgsMove(g, it) }
                    "clock" -> (data as? JSONObject)?.let { onOgsClock(g, it) }
                    // 対局者の通信の速さ (相手の名前の横の石の輪の色にする)
                    "latency" -> (data as? JSONObject)?.let { o ->
                        val id = o.optLong("player_id", 0L)
                        val ms = o.optLong("latency", -1L)
                        if (id > 0 && ms >= 0) {
                            g.latencies[id] = ms
                            g.latencyAt[id] = System.currentTimeMillis()
                        }
                    }
                    // 対局者が切断した (しばらくつなぎ直さなければ自動で投了になる) / つなぎ直した
                    "auto_resign" -> (data as? JSONObject)?.let { o ->
                        val id = o.optLong("player_id", 0L)
                        if (id > 0) g.autoResign[id] = o.optLong("expiration", 0L)
                    }
                    "clear_auto_resign" -> (data as? JSONObject)?.let { o -> g.autoResign.remove(o.optLong("player_id", 0L)) }
                    "phase" -> {
                        val phase = OgsPhase.of(data as? String)
                        if (phase != OgsPhase.STONE_REMOVAL) {
                            g.removed = emptySet()
                            g.acceptedRemoved = null
                        }
                        // 整地の残り時間は、頼み直した時計が来てから出す
                        if (phase != g.phase) {
                            g.removalDataReceived = false
                            g.removalClockReady = false
                        }
                        g.phase = phase
                        // 整地に入ったら整地の期限の入った時計を、終局したら結果の入った gamedata をもらい直す
                        if (phase == OgsPhase.STONE_REMOVAL || phase == OgsPhase.FINISHED) sendGameConnect(g.id)
                    }
                    "removed_stones" -> (data as? JSONObject)?.let { onOgsRemovedStones(g, it) }
                    "removed_stones_accepted" -> (data as? JSONObject)?.let { obj ->
                        if (OgsPhase.of(obj.optString("phase")) == OgsPhase.FINISHED) sendGameConnect(g.id)
                    }
                    "reset" -> sendGameConnect(g.id)
                    "error" -> {
                        message = str(R.string.ogs_error, data?.toString() ?: "")
                        // 送った手が断られたかもしれないので、サーバーの局面に戻す
                        if (g.pending != null) {
                            g.pending = null
                            syncOgsTree(g)
                        }
                    }
                }
            }
        }
    }

    /** 対局のチャットの知らせ (game/<id>/ の後ろが event)。チャットのものでなければ false */
    private fun onOgsChatEvent(g: OgsGame, event: String, data: Any?): Boolean {
        when (event) {
            "chat" -> (data as? JSONObject)?.let { onOgsChat(g, it) }
            // サーバーがチャットを送り直す (この後に全部の行が来る) か、消したとき
            "reset-chats" -> g.chat.clear()
            "chat/remove" -> (data as? JSONObject)?.optJSONArray("chat_ids")?.let { ids ->
                val removed = (0 until ids.length()).map { ids.optString(it) }.toSet()
                g.chat.removeAll { it.id in removed }
            }
            else -> return false
        }
        return true
    }

    private fun onOgsChat(g: OgsGame, obj: JSONObject) {
        // 対局者どうしの main を出す。観戦者のチャット (spectator) は、観戦中か終局後だけ出す
        // (対局中の対局者には見せない。OGS のサイトと同じ)。対局中は相手に見せない malkovich も、終局後は出す
        val channel = obj.optString("channel", "main")
        val finished = g.phase == OgsPhase.FINISHED
        val show = when (channel) {
            "main" -> true
            "spectator" -> g.watching || finished
            "malkovich" -> finished
            else -> false
        }
        if (!show) return
        val line = OgsChatLine.parse(obj.optJSONObject("line") ?: obj) ?: return
        // つなぎ直したときに同じ行がもう一度来ても重ねない
        if (g.chat.any { it.id == line.id }) return
        // 終局後に送り直された行 (それまで見えなかった観戦者の行など) も、書いた順に並べる
        val at = if (line.date > 0) g.chat.indexOfFirst { it.date > line.date }.takeIf { it >= 0 } ?: g.chat.size else g.chat.size
        g.chat.add(at, line)
    }

    /**
     * 終わった後もチャットをつないでおく OGS の対局。OGS のサイトと同じく、終局後も対局者と観戦者が書ける。
     * 盤はふだんの検討に戻っているので自由に石を置ける。ほかの棋譜に替えるか、チャット欄を閉じると切る
     */
    var ogsFinishedGame by mutableStateOf<OgsGame?>(null)
        private set

    // ほかの棋譜に替えたら、終わった対局のチャットを切る
    // (ogsFinishedGame を作った後でないと読めないので、ここに置く)
    init {
        viewModelScope.launch {
            snapshotFlow { currentNode.root }.collect { root ->
                ogsFinishedGame?.let { if (it.root !== root) closeOgsFinishedChat() }
            }
        }
    }

    /** チャット欄に出す対局 (対局中・観戦中の対局か、終わった対局の棋譜を出しているあいだはその対局) */
    val ogsChatGame: OgsGame?
        get() = ogsGame ?: ogsFinishedGame?.takeIf { it.root != null && it.root === currentNode.root }

    private fun ogsGameRoom(g: OgsGame) = "game-${g.id}"

    /**
     * 終局後、対局の部屋 (チャットのチャンネル game-<id>) に入り、対局者が部屋にいるか (chat-join / chat-part) を知らせてもらう。
     * 部屋にいるあいだはアンテナを立てたままにし、出ていったら圏外の印にする。つなぎ直したら入り直す (一覧も届き直す)
     */
    private fun joinOgsGameRoom(g: OgsGame) {
        g.inRoom.clear()
        ogs.send("chat/join", JSONObject().put("channel", ogsGameRoom(g)))
    }

    /** 終わった対局のチャットを閉じて、OGS から切る */
    fun closeOgsFinishedChat() {
        val g = ogsFinishedGame ?: return
        ogsFinishedGame = null
        ogs.send("chat/part", JSONObject().put("channel", ogsGameRoom(g)))
        ogs.send("game/disconnect", JSONObject().put("game_id", g.id))
        disconnectOgsLater()
    }

    /** 対局のチャットに書けるか (対局中は対局者か、ログインして観戦している人。終局後はログインしている人) */
    val ogsCanChat: Boolean get() {
        val g = ogsChatGame ?: return false
        return if (g.watching || g.phase == OgsPhase.FINISHED) ogsUser != null else g.myColor != null
    }

    /**
     * 対局のチャットに書く。観戦中は観戦者のチャット (spectator) に、終局後は誰でも main に書く (OGS のサイトと同じ)。
     * サーバーから game/<id>/chat で返ってきたものを出すので、ここでは足さない
     */
    fun sendOgsChat(text: String): Boolean {
        val g = ogsChatGame ?: return false
        val body = text.trim()
        if (body.isEmpty() || !ogsCanChat) return false
        if (!ogsConnected) { message = str(R.string.ogs_reconnecting); return false }
        val type = if (g.watching && g.phase != OgsPhase.FINISHED) "spectator" else "main"
        ogs.send(
            "game/chat",
            JSONObject().put("game_id", g.id).put("type", type).put("move_number", g.moves.size).put("body", body)
        )
        return true
    }

    /** 観戦の一覧で出す盤の大きさ (一覧を閉じても、アプリを起動し直しても覚えておく) */
    var ogsWatchSizes: Set<Int>
        get() = prefs.getString(PREF_OGS_WATCH_SIZES, null)
            ?.split(',')?.mapNotNull { it.toIntOrNull() }?.filter { it in OgsMatchPrefs.SIZES }?.toSet()
            ?.takeIf { it.isNotEmpty() } ?: OgsMatchPrefs.SIZES.toSet()
        set(value) = prefs.edit().putString(PREF_OGS_WATCH_SIZES, value.sorted().joinToString(",")).apply()

    /** 観戦の一覧の並べ替え (名前で覚えておく。空なら並べ替えない) */
    var ogsWatchSort: String
        get() = prefs.getString(PREF_OGS_WATCH_SORT, "") ?: ""
        set(value) = prefs.edit().putString(PREF_OGS_WATCH_SORT, value).apply()

    /** 観戦中か (OGS の対局を見ているだけで、打たない) */
    val ogsWatching: Boolean get() = ogsGame?.watching == true

    /** 最後に観戦した対局の棋譜の根 (観戦が終わった後も、戻るで観戦の一覧に戻れるようにするため) */
    private var watchedRoot by mutableStateOf<GoNode?>(null)

    /**
     * 戻る (左端からのスワイプ) で観戦の一覧に戻れるか。観戦中か、観戦していた対局の棋譜を盤に出しているあいだ
     * (対局が終わったり観戦をやめたりした後も)。ほかの棋譜に替えたら戻らない
     */
    val canReturnToWatchList: Boolean
        get() = ogsWatching || watchedRoot?.let { it === currentNode.root } == true

    /**
     * 観戦の一覧は WebSocket で問い合わせるので、一覧を出しているあいだはつないでおく。
     * つなぐ前に JWT をもらう (ログインしていなければ匿名のもの。認証しないと観戦する対局の内容が来ない)
     */
    private suspend fun connectOgsForWatching() {
        ogsWatchListOpen = true
        if (!ogs.hasJwt) ogs.fetchUser()?.let { ogsUser = it }
        ogs.connect()
    }

    /** 観戦の一覧を出している (観戦をやめても、一覧のために接続を切らない) */
    private var ogsWatchListOpen = false

    /** 観戦の一覧を閉じた。対局も観戦もしていなければ切る */
    fun closeOgsWatchList() {
        ogsWatchListOpen = false
        // 一覧の対局の局面はもう受け取らない (観戦を始めた対局は観戦の処理が受け取る)
        ogsPreviewIds.filter { it != ogsGame?.id }.forEach { ogs.send("game/disconnect", JSONObject().put("game_id", it)) }
        ogsPreviewIds.clear()
        ogsPreviews.clear()
        if (ogsIdle()) ogs.disconnect()
    }

    /** 観戦できる対局の一覧 (from 番目から)。通信できなければ IOException */
    /** 盤の大きさごとの観戦できる対局の数。通信できなければ IOException */
    suspend fun fetchOgsLiveCounts(): Map<Int, Int> {
        connectOgsForWatching()
        return OgsMatchPrefs.SIZES.associateWith { ogs.countLiveGames(it) }
    }

    suspend fun fetchOgsLiveGames(from: Int, sizes: Set<Int>): Pair<List<OgsLiveGame>, Boolean> {
        connectOgsForWatching()
        return ogs.fetchLiveGames(from, sizes)
    }

    /** 観戦の一覧に出している対局の今の局面 (対局の id → 局面)。gamedata が来るまでは入っていない */
    val ogsPreviews = mutableStateMapOf<Long, OgsPreview>()
    /** 局面を受け取っている (game/connect した) 一覧の対局 */
    private val ogsPreviewIds = mutableSetOf<Long>()

    /** 一覧に出た対局の局面を受け取り始める (画面に出ているあいだだけ) */
    fun startOgsPreview(id: Long) {
        if (!ogsPreviewIds.add(id)) return
        sendGameConnect(id, chat = false)
    }

    /** 一覧から見えなくなった対局の局面を受け取るのをやめる (観戦を始めた対局はそのまま) */
    fun stopOgsPreview(id: Long) {
        if (!ogsPreviewIds.remove(id)) return
        ogsPreviews.remove(id)
        if (ogsGame?.id != id) ogs.send("game/disconnect", JSONObject().put("game_id", id))
    }

    /** 一覧の対局の gamedata・手。一覧の対局でなければ false */
    private fun onOgsPreviewEvent(command: String, data: Any?): Boolean {
        if (!command.startsWith("game/")) return false
        val id = command.removePrefix("game/").substringBefore('/').toLongOrNull() ?: return false
        if (id !in ogsPreviewIds) return false
        when (command.substringAfterLast('/')) {
            "gamedata" -> (data as? JSONObject)?.let { OgsPreview.from(it) }?.let { ogsPreviews[id] = it }
            "move" -> {
                val obj = data as? JSONObject ?: return true
                val p = ogsPreviews[id] ?: return true
                val number = obj.optInt("move_number", p.moveCount + 1)
                if (number <= p.moveCount) return true
                obj.optJSONArray("move")?.let { ogsPreviews[id] = p.plus(OgsCoord.decodeMove(it)) }
            }
        }
        // 観戦を始めた対局なら、観戦の処理にも渡す
        return ogsGame?.id != id
    }

    /** 観戦を始める。AI との対局や解析は止める (OGS の規約で、対局中の碁を AI で解析してはいけない) */
    fun watchOgsGame(id: Long) {
        when {
            ogsGame != null -> { message = str(R.string.ogs_in_game); return }
            ogsSearching -> return
        }
        // 一覧で局面を受け取っていた対局は、つないだままもう一度 game/connect しても gamedata が来ないので、
        // いったん切ってからつなぎ直す
        if (ogsPreviewIds.remove(id)) ogs.send("game/disconnect", JSONObject().put("game_id", id))
        ogsPreviews.remove(id)
        ogs.connect()
        startOgsGame(id, watching = true)
    }

    /** 観戦をやめて、普段の検討に戻す (それまでの手は過去の棋譜に残る) */
    fun stopWatchingOgs() {
        val g = ogsGame?.takeIf { it.watching } ?: return
        ogs.send("game/disconnect", JSONObject().put("game_id", g.id))
        watchedRoot = currentNode.root
        ogsGame = null
        ogsTickJob?.cancel()
        saveKifu()
        viewModelScope.launch {
            delay(1000)
            if (ogsIdle()) ogs.disconnect()
            configureEngine()
        }
    }

    // ---- OGS のレビュー ----

    /** 参加している OGS のレビュー (参加していなければ null) */
    var ogsReview by mutableStateOf<OgsReview?>(null)
        private set
    /** レビューを始めている途中 (対局の情報を受け取り、レビューを作って、つなぐまで) */
    var ogsReviewStarting by mutableStateOf(false)
        private set
    /** 「レビューを終了しますか？」を出しているか (盤の上の × と、下のボタンのどちらからでも出す) */
    var ogsConfirmEndReview by mutableStateOf(false)
    /** ログインしてからレビューを始める対局 */
    private var ogsLoginForReview: Long? = null
    private var ogsReviewSyncJob: Job? = null
    /** レビューのために OGS につないでいるか (つないでいるあいだは切らない) */
    private val ogsReviewBusy: Boolean get() = ogsReview != null || ogsReviewStarting

    /** 今の棋譜が OGS の対局のものなら、その対局の id (レビューを始められる) */
    fun ogsReviewableGameId(): Long? {
        val id = historyId ?: return null
        return prefs.all.entries.firstOrNull { (k, v) -> k.startsWith("ogs_kifu_") && v == id }
            ?.key?.removePrefix("ogs_kifu_")?.toLongOrNull()
    }

    /** 今の棋譜の OGS の対局をレビューする。どちらかの対局者のレビューがあればそれに加わり、無ければ作る */
    fun onOgsReview() {
        val gameId = ogsReviewableGameId() ?: return
        if (ogsGame != null) { message = str(R.string.ogs_in_game); return }
        if (ogsReview != null || ogsReviewStarting || thinking) return
        startOgsReview(gameId)
    }

    private fun startOgsReview(gameId: Long) {
        viewModelScope.launch {
            ogsReviewStarting = true
            try {
                val user = ogs.fetchUser()
                ogsUser = user
                if (user == null) {
                    ogsLoginForReview = gameId
                    ogsShowLogin = true
                    return@launch
                }
                message = str(R.string.ogs_review_starting)
                ogs.connect()
                // 対局者とレビューの一覧は REST で読む。終局後のチャットでつないだままの対局に game/connect し直しても
                // gamedata は送り直されず、待ちきれずに失敗していた (切ると終局後のチャットも切れてしまう)
                val game = ogs.fetchGame(gameId)
                val players = listOf("black", "white").map { game.optLong(it, 0L) }.filter { it > 0 }.toSet() + user.id
                // 対局者のレビューのうち一番新しいもの (相手が始めていればそこで一緒に検討する)
                val existing = ogs.fetchGameReviews(gameId).filter { (_, owner) -> owner in players }.maxOfOrNull { it.first }
                val reviewId = existing ?: ogs.createReview(gameId)
                beginOgsReview(OgsReview(reviewId, gameId))
            } catch (e: Exception) {
                Log.w("GoAI", "OGS review failed", e)
                message = str(R.string.ogs_review_failed, e.message ?: e.toString())
                if (ogsReview == null) disconnectOgsLater()
            } finally {
                ogsReviewStarting = false
            }
        }
    }

    private fun beginOgsReview(r: OgsReview) {
        if (autoAnalyzing) stopAutoAnalysis()
        ogsReview = r
        sendReviewConnect(r.id)
        // 操作している人なら、動かした局面を送る。棋譜を開き直すなどして別の棋譜になったらレビューを終える
        ogsReviewSyncJob?.cancel()
        ogsReviewSyncJob = viewModelScope.launch {
            androidx.compose.runtime.snapshotFlow { currentNode }.collect { node ->
                val rv = ogsReview ?: return@collect
                if (!rv.loaded) return@collect
                if (rv.trunk.firstOrNull()?.let { it !== node.root } == true) {
                    endOgsReview()
                    return@collect
                }
                if (rv.controllerId != ogsUser?.id) return@collect
                val path = reviewPathOf(rv, node)
                if (path == rv.lastPath) return@collect
                rv.lastPath = path
                ogs.send("review/append", JSONObject().put("review_id", rv.id).put("f", path.first).put("m", path.second))
            }
        }
    }

    private fun sendReviewConnect(id: Long) = ogs.send("review/connect", JSONObject().put("review_id", id))

    /** レビューから抜ける。盤 (棋譜) はそのまま残す */
    fun endOgsReview() {
        val r = ogsReview ?: return
        ogsReviewSyncJob?.cancel()
        ogsReviewSyncJob = null
        ogs.send("review/disconnect", JSONObject().put("review_id", r.id))
        ogsReview = null
        message = str(R.string.ogs_review_ended)
        disconnectOgsLater()
    }

    /** node の局面を OGS の手順 (本譜の分かれ目の手数 f と、そこからの手 m) で表す */
    private fun reviewPathOf(r: OgsReview, node: GoNode): Pair<Int, String> {
        val moves = mutableListOf<Move>()
        var n = node
        while (true) {
            val i = r.trunk.indexOfFirst { it === n }
            if (i >= 0) return (i + r.offset) to OgsReviewPath.encode(moves.asReversed())
            val m = n.move?.move ?: return r.offset to OgsReviewPath.encode(moves.asReversed())
            moves += m
            n = n.parent ?: return r.offset to OgsReviewPath.encode(moves.asReversed())
        }
    }

    /** OGS の手順 (f, m) の局面へ動く。無い手は棋譜に足す */
    private fun followReviewPath(r: OgsReview, f: Int, m: String) {
        if (r.trunk.isEmpty()) return
        var n = r.trunk[(f - r.offset).coerceIn(0, r.trunk.size - 1)]
        for (mv in OgsReviewPath.decode(m, n.game.size)) n = n.childFor(mv) ?: break
        r.lastPath = f to m
        if (n !== currentNode) {
            if (thinking) return
            goTo(n)
        }
    }

    /** レビューの gamedata (対局の手と対局者) から本譜を作る。今の棋譜が同じ対局ならそれを使う */
    private fun loadReviewGameData(r: OgsReview, obj: JSONObject) {
        val width = obj.optInt("width", 19)
        if (width != obj.optInt("height", width) || width !in BOARD_SIZES) {
            message = str(R.string.ogs_unsupported_board)
            return
        }
        val g = OgsGame(r.gameId).apply {
            size = width
            handicap = obj.optInt("handicap", 0)
            freeHandicap = obj.optBoolean("free_handicap_placement", false)
            initialBlack = obj.optJSONObject("initial_state")?.optString("black", "")
                ?.let { OgsCoord.decodePoints(it, width) } ?: emptyList()
            val arr = obj.optJSONArray("moves")
            moves = (0 until (arr?.length() ?: 0)).mapNotNull { i -> arr?.optJSONArray(i)?.let { OgsCoord.decodeMove(it) } }
        }
        val ids = mutableSetOf<Long>()
        listOf("black", "white").forEach { k ->
            obj.optJSONObject("players")?.optJSONObject(k)?.let { p ->
                r.names[p.optLong("id")] = p.optString("username")
                p.optLong("id", 0L).takeIf { it > 0 }?.let { ids += it }
            }
        }
        r.playerIds = ids
        val before = currentNode.root
        val (root, line) = buildOgsLine(g, g.moves, before, trimTail = false)
        r.trunk = line
        r.offset = ogsPlacedHandicap(g, g.moves.size)
        if (root !== before) {
            // 違う棋譜を開いていたので、この対局の棋譜を新しく作る
            saveKifu()
            stopAnalysis()
            clearAnalysis()
            historyId = null
            prefs.edit().remove("history_id").apply()
            settings = settings.copy(boardSize = width, handicap = root.game.handicapCount).also { saveSettings(it) }
            currentNode = line.last()
            saveKifu()
            historyId?.let { prefs.edit().putString("ogs_kifu_${r.gameId}", it).apply() }
        }
    }

    /** レビューのイベントなら扱って true */
    private fun onOgsReviewEvent(command: String, data: Any?): Boolean {
        val r = ogsReview ?: return false
        val prefix = "review/${r.id}/"
        if (!command.startsWith(prefix)) return false
        when (command.removePrefix(prefix)) {
            "full_state" -> {
                val arr = data as? org.json.JSONArray ?: return true
                // つなぎ直したときも全部送り直されるので、最初から読み直す
                r.loaded = false
                r.chat.clear()
                var path: Pair<Int, String>? = null
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    applyReviewMessage(r, o)
                    if (o.has("f") && o.opt("m") is String) path = o.optInt("f", 0) to o.optString("m")
                }
                r.loaded = true
                (path ?: r.lastPath ?: (r.trunk.size - 1 + r.offset to "")).let { (f, m) -> followReviewPath(r, f, m) }
            }
            "r" -> (data as? JSONObject)?.let { o ->
                applyReviewMessage(r, o)
                // 操作している人の局面に動く (自分が操作しているときは、自分の局面が正しいので動かない)
                if (r.loaded && r.controllerId != ogsUser?.id && o.has("f") && o.opt("m") is String) {
                    followReviewPath(r, o.optInt("f", 0), o.optString("m"))
                }
            }
            "error" -> message = str(R.string.ogs_error, data?.toString() ?: "")
        }
        return true
    }

    /** レビューの記録の1件 (局面以外: 対局の情報・持ち主・操作する人・チャット) */
    private fun applyReviewMessage(r: OgsReview, o: JSONObject) {
        o.optJSONObject("gamedata")?.let { loadReviewGameData(r, it) }
        OgsReviewPath.player(o.opt("owner"))?.let { (id, name) ->
            r.ownerId = id
            if (name.isNotEmpty()) r.names[id] = name
        }
        OgsReviewPath.player(o.opt("controller"))?.let { (id, name) ->
            r.controllerId = id
            if (name.isNotEmpty()) r.names[id] = name
            // 自分が操作するようになったら、今の局面から送り直す
            if (id == ogsUser?.id) r.lastPath = null
        }
        r.controllerName = r.names[r.controllerId].orEmpty()
        o.optJSONObject("chat")?.let { c ->
            val line = OgsChatLine.parse(c) ?: return@let
            val named = if (line.username.isEmpty()) line.copy(username = r.names[line.playerId].orEmpty()) else line
            if (r.chat.none { it.id == named.id }) r.chat.add(named)
        }
        (o.opt("remove-chat") as? String)?.let { id -> r.chat.removeAll { it.id == id } }
    }

    /** レビューで操作権を渡せる相手 (自分が対局者なら、もう一方の対局者)。自分が対局者でなければ null */
    val ogsReviewOpponentId: Long?
        get() {
            val r = ogsReview ?: return null
            val me = ogsUser?.id ?: return null
            if (me !in r.playerIds) return null
            return (r.playerIds - me).singleOrNull()
        }

    /**
     * レビューの操作権を player に渡す (OGS のサイトの「Give Control」と同じ)。
     * OGS では、レビューを作った人 (owner) と今操作している人だけが渡せる。今の局面も一緒に送り、渡した相手はそこから続ける。
     * 作った人は、自分に渡せば (相手が操作していても) 操作権を取り戻せる
     */
    fun giveOgsReviewControl(player: Long) {
        val r = ogsReview ?: return
        val me = ogsUser?.id ?: return
        if (!r.loaded || (r.controllerId != me && r.ownerId != me) || r.controllerId == player) return
        if (!ogsConnected) { message = str(R.string.ogs_reconnecting); return }
        val (f, m) = reviewPathOf(r, currentNode)
        if (player == me) r.lastPath = null
        ogs.send("review/append", JSONObject().put("review_id", r.id).put("f", f).put("m", m).put("controller", player))
    }

    /** レビューのチャットに書く。サーバーから返ってきたものを出すので、ここでは足さない */
    fun sendOgsReviewChat(text: String): Boolean {
        val r = ogsReview ?: return false
        val body = text.trim()
        if (body.isEmpty()) return false
        if (!ogsConnected) { message = str(R.string.ogs_reconnecting); return false }
        val (f, m) = reviewPathOf(r, currentNode)
        ogs.send("review/chat", JSONObject().put("review_id", r.id).put("from", f).put("moves", m).put("body", body))
        return true
    }

    /**
     * OGS の対局を始める。resume なら、アプリが終わって切れた対局につなぎ直す
     * (前回の続きの棋譜をそのまま使い、過去の棋譜にも同じ1局として保存し続ける)。
     * watching なら観戦 (打たない。起動し直したときのつなぎ直しもしない)
     */
    private fun startOgsGame(id: Long, resume: Boolean = false, watching: Boolean = false) {
        closeOgsFinishedChat()
        if (ogsReview != null) endOgsReview()
        if (autoAnalyzing) stopAutoAnalysis()
        stopAnalysis()
        if (thinking) cancelThinking()
        humanColor = null
        if (!resume) saveKifu()
        clearAnalysis()
        judgement = null
        judgementNode = null
        ogsGame = OgsGame(id, watching)
        ogsRatingBefore = ogsUser?.rating ?: Double.NaN
        // アプリが終わっても、次に起動したときにこの対局につなぎ直せるよう覚えておく (終局したら消す)。
        // 観戦はつなぎ直さない
        if (!watching) prefs.edit().putLong(PREF_OGS_ACTIVE_GAME, id).apply()
        if (!resume) {
            // 新しい棋譜として過去の棋譜に保存する
            historyId = null
            gameDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            timeSettings = null
            prefs.edit().remove("history_id").apply()
        }
        ogs.connect()
        sendGameConnect(id)
        ogsTickJob?.cancel()
        ogsTickJob = viewModelScope.launch {
            var ticks = 0
            while (true) {
                ogsTick = ogs.serverNow()
                // OGS のサイトと同じく、打っている対局者は5秒ごとに自分の往復時間を知らせる
                // (時計を合わせるのに使われ、相手にもこちらの通信の速さが届く)
                if (ticks++ % OGS_LATENCY_TICKS == 0) ogsGame?.let { g ->
                    val ms = ogs.latencyMs
                    if (g.myColor != null && g.phase != OgsPhase.FINISHED && ms > 0 && ogsConnected) {
                        ogs.send("game/latency", JSONObject().put("game_id", g.id).put("latency", ms))
                    }
                }
                delay(250)
            }
        }
    }

    private fun onOgsGameData(g: OgsGame, obj: JSONObject) {
        val width = obj.optInt("width", 19)
        if (width != obj.optInt("height", width) || width !in BOARD_SIZES) {
            message = str(R.string.ogs_unsupported_board)
            return
        }
        g.size = width
        g.komi = obj.optDouble("komi", g.komi)
        g.rules = when (obj.optString("rules")) {
            "japanese", "korean" -> Rules.JAPANESE
            "aga" -> Rules.AGA
            "" -> g.rules
            else -> Rules.CHINESE // 中国・ニュージーランド・応昌期ルールはどれも地と石を数える
        }
        g.handicap = obj.optInt("handicap", 0)
        g.ranked = obj.optBoolean("ranked", false)
        g.freeHandicap = obj.optBoolean("free_handicap_placement", false)
        g.initialBlack = obj.optJSONObject("initial_state")?.optString("black", "")
            ?.let { OgsCoord.decodePoints(it, width) } ?: emptyList()
        val players = obj.optJSONObject("players")
        fun player(key: String): Pair<Long, String> {
            val p = players?.optJSONObject(key) ?: return obj.optLong("${key}_player_id", 0L) to ""
            val rank = OgsCoord.rankText(p.optDouble("rank", p.optDouble("ranking", Double.NaN)))
            val name = p.optString("username", "")
            return p.optLong("id", 0L) to if (rank != null) "$name [$rank]" else name
        }
        val (bId, bName) = player("black")
        val (wId, wName) = player("white")
        g.blackId = bId
        g.whiteId = wId
        g.myColor = when (ogsUser?.id.takeIf { !g.watching }) {
            null -> null
            bId -> Stone.BLACK
            wId -> Stone.WHITE
            else -> null
        }
        val moves = obj.optJSONArray("moves")
        val before = g.moves.size
        g.moves = (0 until (moves?.length() ?: 0)).mapNotNull { i -> moves?.optJSONArray(i)?.let { OgsCoord.decodeMove(it) } }
        // つなぎ直して受け取り直したら、送った手がサーバーに届いていなかった (切れた接続で消えた)
        if (g.pending != null && g.loaded && g.moves.size <= before) message = str(R.string.ogs_move_not_delivered)
        g.pending = null
        g.phase = OgsPhase.of(obj.optString("phase"))
        // 整地中の gamedata の後に来る時計は、整地の期限が新しい
        g.removalDataReceived = g.phase == OgsPhase.STONE_REMOVAL
        obj.optJSONObject("clock")?.let { onOgsClock(g, it) }
        g.removed = OgsCoord.decodePoints(obj.optString("removed", ""), width).toSet()
        blackName = bName.ifEmpty { str(R.string.default_black_name) }
        whiteName = wName.ifEmpty { str(R.string.default_white_name) }
        fetchOgsFlags(listOf(bId to bName, wId to wName))
        settings = settings.copy(
            boardSize = width, komi = g.komi, rules = g.rules,
            handicap = g.initialBlack.size.coerceAtMost(maxHandicap(width)),
        ).also { saveSettings(it) }
        g.loaded = true
        syncOgsTree(g)
        if (g.phase == OgsPhase.FINISHED) finishOgsGame(g, obj)
    }

    private fun onOgsMove(g: OgsGame, obj: JSONObject) {
        if (!g.loaded) return
        val arr = obj.optJSONArray("move") ?: return
        val number = obj.optInt("move_number", g.moves.size + 1)
        // つなぎ直したときなどに、もう受け取った手がまた来ることがある
        if (number <= g.moves.size) return
        g.moves = g.moves + OgsCoord.decodeMove(arr)
        g.pending = null
        syncOgsTree(g)
        noticeIfPass(currentNode)
    }

    private fun onOgsClock(g: OgsGame, obj: JSONObject) {
        g.clock = obj
        if (g.removalDataReceived && obj.optLong("stone_removal_expiration", 0L) > 0) g.removalClockReady = true
        if (g.phase == OgsPhase.STONE_REMOVAL) Log.d("GoAI", "OGS stone removal clock: $obj (server now ${ogs.serverNow()})")
        g.currentPlayerId = obj.optLong("current_player", g.currentPlayerId)
    }

    private fun onOgsRemovedStones(g: OgsGame, obj: JSONObject) {
        val size = g.size
        g.removed = when {
            obj.optBoolean("auto_scored", false) && obj.has("all_removed") ->
                OgsCoord.decodePoints(obj.optString("all_removed", ""), size).toSet()
            obj.has("stones") -> {
                val stones = OgsCoord.decodePoints(obj.optString("stones", ""), size).toSet()
                if (obj.optBoolean("removed", false)) g.removed + stones else g.removed - stones
            }
            else -> return
        }
    }

    /**
     * サーバーの手 (と送った自分の手) に合わせて棋譜を作る。今の本譜の続きなら残りの手だけ足し、
     * 違っていれば作り直す。手が来たら最新の局面を見せる
     */
    private fun syncOgsTree(g: OgsGame) {
        if (!g.loaded) return
        val (root, line) = buildOgsLine(g, g.moves + listOfNotNull(g.pending), g.root, trimTail = true)
        g.root = root
        currentNode = line.last()
        saveKifu()
    }

    /**
     * OGS の手 (all。自由置石では最初の handicap 手が置石) の本譜を作る。existing の本譜がその手順の通りなら、
     * それに足りない手だけ足して使い、違っていれば新しい根から作る。返すのは (根, 根から最後の手までの本譜)。
     * trimTail なら、最後の手より先の本譜の続き (断られた自分の手など、サーバーに無い手) を消す
     */
    private fun buildOgsLine(g: OgsGame, all: List<Move>, existing: GoNode?, trimTail: Boolean): Pair<GoNode, List<GoNode>> {
        // 自由置石では、最初の handicap 手 (黒が続けて置く) を置石にする
        val placed = ogsPlacedHandicap(g, all.size)
        val stones = g.initialBlack + all.take(placed).mapNotNull { (it as? Move.Play)?.let { p -> p.x to p.y } }
        val rest = all.drop(placed)
        fun build(root: GoNode): List<GoNode>? {
            val line = mutableListOf(root)
            var n = root
            for (m in rest) {
                val main = n.children.firstOrNull { !it.isPvBranch }
                n = when {
                    main == null -> n.childFor(m) ?: run {
                        Log.w("GoAI", "OGS move not legal here: $m")
                        return line
                    }
                    main.move?.move == m -> main
                    else -> return null // 前に作った手順と違う
                }
                line += n
            }
            if (trimTail) n.children.removeAll { !it.isPvBranch }
            return line
        }
        val reuse = existing?.takeIf { it.game.size == g.size && it.game.handicapStones == stones && !it.game.isSetup }
        reuse?.let { r -> build(r)?.let { return r to it } }
        val r = GoNode(GoGame(g.size, stones))
        return r to build(r)!!
    }

    /** 自由置石で、OGS の手のうち初めの何手が置石か */
    private fun ogsPlacedHandicap(g: OgsGame, moves: Int) =
        if (g.freeHandicap && g.handicap > 1) moves.coerceAtMost(g.handicap) else 0

    private fun ogsCanPlay(g: OgsGame): Boolean {
        val me = g.myColor ?: return false
        if (!g.loaded || g.phase != OgsPhase.PLAY || g.pending != null) return false
        // 最新の局面を見ているときだけ
        if (currentNode.children.any { !it.isPvBranch }) return false
        return if (g.currentPlayerId != 0L) g.currentPlayerId == g.idOf(me)
        else if (g.placingHandicap) me == Stone.BLACK else game.toPlay == me
    }

    private fun ogsPlay(g: OgsGame, move: Move) {
        if (!ogsCanPlay(g)) return
        val legal = if (g.placingHandicap) {
            move is Move.Play && game.board[move.x, move.y] == Stone.EMPTY
        } else game.isLegal(move)
        if (!legal) {
            message = str(R.string.illegal_move)
            return
        }
        g.pending = move
        ogs.send("game/move", JSONObject().put("game_id", g.id).put("move", OgsCoord.encode(move)))
        syncOgsTree(g)
        // しばらくしても返ってこなければ、接続が生きているかすぐ確かめる (切れていればつなぎ直す)
        viewModelScope.launch {
            delay(OGS_MOVE_ECHO_WAIT_MS)
            if (g.pending === move && ogsGame === g) ogs.checkNow()
        }
    }

    private fun ogsResign(g: OgsGame) {
        if (g.phase == OgsPhase.FINISHED || g.myColor == null) return
        ogs.send("game/resign", JSONObject().put("game_id", g.id))
    }

    /** 整地中に石をタップ: その石の連を死に石にする / 戻す */
    private fun ogsToggleRemoved(g: OgsGame, x: Int, y: Int) {
        if (g.myColor == null) return
        val board = game.board
        val color = board[x, y]
        if (color == Stone.EMPTY) return
        val group = mutableSetOf(x to y)
        val stack = ArrayDeque(listOf(x to y))
        while (stack.isNotEmpty()) {
            val (cx, cy) = stack.removeLast()
            for ((nx, ny) in listOf(cx - 1 to cy, cx + 1 to cy, cx to cy - 1, cx to cy + 1)) {
                if (board.isOnBoard(nx, ny) && board[nx, ny] == color && group.add(nx to ny)) stack.addLast(nx to ny)
            }
        }
        val remove = (x to y) !in g.removed
        g.removed = if (remove) g.removed + group else g.removed - group
        ogs.send(
            "game/removed_stones/set",
            JSONObject().put("game_id", g.id).put("removed", remove).put("stones", OgsCoord.encodePoints(group)),
        )
    }

    /** 整地の「同意」 */
    fun ogsAcceptRemoved() {
        val g = ogsGame ?: return
        if (g.phase != OgsPhase.STONE_REMOVAL) return
        ogs.send(
            "game/removed_stones/accept",
            JSONObject().put("game_id", g.id).put("stones", OgsCoord.encodePoints(g.removed)).put("strict_seki_mode", false),
        )        // 同意したらカードを消す (相手が死に石を変えたら、また出す)
        g.acceptedRemoved = g.removed
    }

    /** 整地の「対局再開」(死に石の判定に同意せず、対局に戻す) */
    fun ogsRejectRemoved() {
        val g = ogsGame ?: return
        if (g.phase != OgsPhase.STONE_REMOVAL) return
        ogs.send("game/removed_stones/reject", JSONObject().put("game_id", g.id))
    }

    /** 終局: 結果を棋譜に書き、OGS の対局を終えて普段の検討に戻す (ここからは解析もできる) */
    private fun finishOgsGame(g: OgsGame, obj: JSONObject) {
        val winner = when (obj.optLong("winner", 0L)) {
            0L -> null
            g.blackId -> Stone.BLACK
            g.whiteId -> Stone.WHITE
            else -> null
        }
        val o = obj.optString("outcome", "").lowercase()
        // 持碁は勝者がなく、outcome が "Tie" や "0 points" になる。それ以外で勝者がなければ取り消された対局
        val tie = listOf("tie", "jigo", "draw").any { it in o } || Regex("^0(\\.0+)? point").containsMatchIn(o)
        val code = when {
            winner == null -> if (tie) "0" else null
            "resign" in o -> "${winner.gtp}+R"
            // 回線を切ったまま戻らない・対局を放棄した側の負けは、時間切れと分けて接続切れ勝ち (D) にする
            "disconnect" in o || "abandon" in o -> "${winner.gtp}+D"
            "time" in o -> "${winner.gtp}+T"
            "point" in o -> Regex("[0-9]+(\\.[0-9]+)?").find(o)?.value?.let { "${winner.gtp}+$it" } ?: "${winner.gtp}+"
            // 運営の判断などの珍しい終わり方は、反則とは限らないので勝ちだけ書く (SGF の "B+")
            else -> "${winner.gtp}+"
        }
        // 結果は最後の局面に付けて、そこを見せる
        currentNode = currentNode.root.linePath().last()
        if (code != null) {
            currentNode.result = GameResult(code, g.removed)
            // 「黒 3.5 目勝ち」などをポップアップで知らせる
            judgementPopup = currentNode.result
            if (g.ranked && g.myColor != null) showOgsRatingChange()
        } else message = str(R.string.ogs_game_canceled)
        // 終局後もチャットはつないでおく (取り消された対局は切る)
        g.phase = OgsPhase.FINISHED
        if (code != null) {
            ogsFinishedGame = g
            joinOgsGameRoom(g)
        }
        else ogs.send("game/disconnect", JSONObject().put("game_id", g.id))
        if (g.watching) watchedRoot = currentNode.root
        ogsGame = null
        prefs.edit().remove(PREF_OGS_ACTIVE_GAME).apply()
        ogsTickJob?.cancel()
        saveKifu()
        // 終わった対局の棋譜から OGS のレビューを始められるよう、棋譜と対局を結び付けておく
        historyId?.let { prefs.edit().putString("ogs_kifu_${g.id}", it).apply() }
        viewModelScope.launch {
            delay(1000)
            if (ogsIdle()) ogs.disconnect()
            configureEngine()
        }
    }

    /**
     * OGS のユーザー名 → 国旗の絵文字。対局のあと棋譜を開き直しても名前の左に国旗を出せるよう、端末に覚えておく
     * (名前を手で書き換えたときなど、OGS のユーザー名と違えば出さない)
     */
    var ogsFlags by mutableStateOf(loadOgsFlags())
        private set

    private fun loadOgsFlags(): Map<String, String> = runCatching {
        val o = JSONObject(ogsPrefs.getString("flags", null) ?: return@runCatching emptyMap())
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    /** 名前の欄に対応する国旗 (無ければ null) */
    fun flagOf(name: String): String? = ogsFlags[OgsCoord.usernameOf(name)]

    /** 対局者の国を OGS から取り、まだ知らない人の分だけ覚える */
    private fun fetchOgsFlags(players: List<Pair<Long, String>>) {
        val todo = players.filter { (id, name) -> id > 0 && name.isNotEmpty() && OgsCoord.usernameOf(name) !in ogsFlags }
        if (todo.isEmpty()) return
        viewModelScope.launch {
            for ((id, name) in todo) {
                val flag = OgsCoord.flag(runCatching { ogs.fetchCountry(id) }.getOrNull()) ?: continue
                ogsFlags = ogsFlags + (OgsCoord.usernameOf(name) to flag)
            }
            // 増えすぎないよう、最近の 200 人だけ残す
            val keep = ogsFlags.entries.toList().takeLast(200)
            ogsFlags = keep.associate { it.key to it.value }
            ogsPrefs.edit().putString("flags", JSONObject(ogsFlags as Map<*, *>).toString()).apply()
        }
    }

    /** 対局を始める前の自分のレーティング */
    private var ogsRatingBefore = Double.NaN

    /** 終局のポップアップに出す自分のレーティングの変動 (前, 後)。後はサーバーが計算し終えるまで null */
    var ogsRatingChange by mutableStateOf<Pair<Int, Int?>?>(null)
        private set

    /** 終局の後、レーティングが変わるまで少し待ちながら取り直す */
    private fun showOgsRatingChange() {
        val before = ogsRatingBefore
        val id = ogsUser?.id ?: return
        if (before.isNaN()) return
        val change = before.roundToInt() to null
        ogsRatingChange = change
        viewModelScope.launch {
            var after: Double? = null
            for (i in 0 until 10) {
                delay(2000)
                after = runCatching { ogs.fetchRating(id) }.getOrNull() ?: after
                if (after != null && abs(after - before) > 0.01) break
            }
            if (ogsRatingChange !== change) return@launch // ポップアップを閉じた
            ogsRatingChange = after?.let { before.roundToInt() to it.roundToInt() }
            ogsUser = ogsUser?.let { u -> after?.let { u.copy(rating = it) } ?: u }
        }
    }

    /** OGS の対局中の color の残り時間 [秒] と秒読みの残り回数。OGS の対局中でなければ null */
    /**
     * OGS の対局中・観戦中の color の対局者の往復時間 [ms]。自分はこのアプリで測った時間、
     * ほかの人は OGS から届いた時間。切断しているか応答が無ければ LATENCY_LOST、分からなければ null
     */
    fun ogsLatency(color: Stone): Long? {
        val g = ogsGame ?: ogsChatGame ?: return null
        if (g.phase == OgsPhase.FINISHED) return ogsFinishedLatency(g, color)
        // 時計と同じく 250ms ごとに読み直す (応答が無くなったのに気づくため)
        @Suppress("UNUSED_VARIABLE") val tick = ogsTick
        val id = g.idOf(color)
        if (g.myColor == color) {
            // 自分: OGS につながっていないか、しばらく返事が無い
            if (!ogsConnected || ogs.silentMs() > OGS_SILENT_MS) return LATENCY_LOST
        } else {
            // 相手: OGS から切断の知らせが来たか、届いていた往復時間が届かなくなった
            // (往復時間を送らない相手 (ボットなど) は、もともと届かないので応答なしにはしない)
            if (id in g.autoResign) return LATENCY_LOST
            val at = g.latencyAt[id]
            if (at != null && System.currentTimeMillis() - at > OGS_PEER_SILENT_MS) return LATENCY_LOST
        }
        if (g.myColor == color) return ogs.latencyMs.takeIf { it > 0 }
        return g.latencies[g.idOf(color)]
    }

    /**
     * 終局後 (チャットをつないでいるあいだ) のアンテナ。往復時間はもう届かないので、対局中に最後に届いた時間を出したままにし、
     * 対局者が対局の部屋から出ていったら圏外の印にする。自分は対局中と同じくこのアプリで測った時間
     */
    private fun ogsFinishedLatency(g: OgsGame, color: Stone): Long? {
        val id = g.idOf(color)
        if (g.myColor == color || id == ogsUser?.id) {
            if (!ogsConnected) return LATENCY_LOST
            return ogs.latencyMs.takeIf { it > 0 }
        }
        if (g.inRoom[id] == false) return LATENCY_LOST
        return g.latencies[id]
    }

    fun ogsTimeLeft(color: Stone): Pair<Double, Int?>? {
        val g = ogsGame ?: return null
        return g.timeLeft(color, ogsTick.takeIf { it > 0 } ?: ogs.serverNow())
    }

    /** OGS の整地の残り時間 [秒]。整地中でなければ null */
    fun ogsStoneRemovalLeft(): Double? {
        val g = ogsGame ?: return null
        return g.stoneRemovalLeft(ogsTick.takeIf { it > 0 } ?: ogs.serverNow())
    }
}
