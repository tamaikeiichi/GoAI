package com.tksoft.goai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** プロフィールで選べる盤の大きさ (0 はすべての盤) */
private val PROFILE_SIZES = listOf(0, 9, 13, 19)

private const val DAY = 86_400.0

/**
 * OGS のプロフィール (全画面)。上にレーティングの移り変わりの折れ線 (ピンチで期間を変え、ドラッグで時期を移す)、
 * その下に自分の過去の棋譜を並べる (選ぶと読み込んで開き、過去の棋譜にも加わる)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OgsProfileDialog(vm: GameViewModel, onDismiss: () -> Unit) {
    // グラフに出す盤の大きさ (9・13・19 から1つ以上)。閉じても覚えておく
    var sizes by rememberSaveable { mutableStateOf(vm.ogsProfileSizes) }
    LaunchedEffect(sizes) { vm.ogsProfileSizes = sizes }
    // 盤の大きさごとのレーティングの移り変わり (一度読んだものは選び直しても読み直さない)
    val histories = remember { mutableStateMapOf<Int, List<OgsRatingPoint>>() }
    var historyError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sizes) {
        historyError = null
        for (s in sizes.sorted()) {
            if (s in histories) continue
            try {
                histories[s] = vm.fetchOgsRatingHistory(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                historyError = e.message ?: e.toString()
            }
        }
    }

    // 対局・勝ち・負けのタイルで選んだ絞り込み (null なら絞り込まない) と、グラフに見えている期間の対局
    var resultFilter by remember { mutableStateOf<ResultFilter?>(null) }
    var visibleGames by remember { mutableStateOf(VisibleGames()) }
    // グラフで点をタップして選んだ対局 (選んでいれば、下の棋譜の一覧はその対局だけ)
    var selectedGame by remember { mutableStateOf<Long?>(null) }

    // グラフの点で選んだ対局が、まだ読んだ一覧に無ければ、その1局だけを読む
    var selectedSummary by remember { mutableStateOf<OgsGameSummary?>(null) }
    var selectedLoading by remember { mutableStateOf(false) }
    var selectedError by remember { mutableStateOf<String?>(null) }

    // 過去の棋譜 (新しい順に、終わりまでスクロールしたら続きを読む)
    val games = remember { mutableStateListOf<OgsGameSummary>() }
    var page by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var gamesError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(selectedGame) {
        val id = selectedGame ?: return@LaunchedEffect
        if (games.any { it.id == id } || selectedSummary?.id == id) return@LaunchedEffect
        selectedLoading = true
        selectedError = null
        try {
            selectedSummary = vm.fetchOgsGame(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            selectedError = e.message ?: e.javaClass.simpleName
        } finally {
            selectedLoading = false
        }
    }
    fun loadMore() {
        if (loading || !hasNext) return
        loading = true
        gamesError = null
        scope.launch {
            try {
                val (list, next) = vm.fetchOgsGames(page + 1)
                games.addAll(list.filter { g -> games.none { it.id == g.id } })
                page++
                hasNext = next
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                gamesError = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        MaterialExpressiveTheme(
            colorScheme = MaterialTheme.colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = MaterialTheme.shapes,
            typography = MaterialTheme.typography,
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 4.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // アカウント名と、その右に今の (全体の) レーティングと棋力
                        val user = vm.ogsUser
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MarqueeText(
                                user?.username ?: "",
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                            )
                            val rating = user?.rating?.takeIf { !it.isNaN() }
                            val rank = user?.ranking?.takeIf { !it.isNaN() } ?: rating?.let { OgsRatingPoint.rankingOf(it) }
                            val now = listOfNotNull(rating?.roundToInt()?.toString(), rank?.let { OgsCoord.rankText(it) }).joinToString("  ")
                            if (now.isNotEmpty()) Text(
                                now,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "size") { ProfileSizeSelector(sizes, onSelect = { sizes = it }) }
                        item(key = "chart") {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val colors = MaterialTheme.colorScheme
                                val series = sizes.sorted().mapNotNull { s ->
                                    histories[s]?.takeIf { it.isNotEmpty() }?.let { RatingSeries(s, it, seriesColor(colors, s)) }
                                }
                                when {
                                    series.isNotEmpty() -> RatingChart(
                                        series, resultFilter,
                                        initialSpan = vm.ogsProfileSpan,
                                        onSpanChange = { vm.ogsProfileSpan = it },
                                        onFilter = { resultFilter = it },
                                        onVisible = { visibleGames = it },
                                        onSelectGame = { selectedGame = it },
                                    )
                                    else -> Box(Modifier.fillMaxWidth().height(RATING_CHART_HEIGHT), contentAlignment = Alignment.Center) {
                                        when {
                                            historyError != null -> ProfileNote(stringResource(R.string.ogs_network_error, historyError ?: ""))
                                            sizes.any { it !in histories } -> LoadingIndicator(Modifier.size(56.dp))
                                            else -> ProfileNote(stringResource(R.string.ogs_profile_empty))
                                        }
                                    }
                                }
                            }
                        }
                        // グラフと棋譜の一覧の間を少し空ける
                        item(key = "gamesGap") { Spacer8() }
                        // 選んだ盤の大きさの対局だけ。タイルで選んでいれば、グラフに見えている期間のその対局だけ。
                        // グラフの点を選んでいれば、その対局だけ
                        val game = selectedGame
                        val shown = if (game != null) {
                            listOfNotNull(games.firstOrNull { it.id == game } ?: selectedSummary?.takeIf { it.id == game })
                        } else games.filter { g ->
                            g.size in sizes && when (resultFilter) {
                                null -> true
                                ResultFilter.ALL -> g.id in visibleGames.all
                                ResultFilter.WON -> g.id in visibleGames.won
                                ResultFilter.LOST -> g.id in visibleGames.lost
                            }
                        }
                        // 続きを読むか: 点を選んでいれば、その1局は別に読むので読まない。
                        // タイルで絞り込んでいれば、グラフに見えている期間の一番古い対局まで読めたら読まない
                        // (読む頁は新しい順なので、それより前の頁にはもう出ない)。絞り込んでいなければ、スクロールしだい
                        val needMore = when {
                            game != null -> false
                            resultFilter != null -> visibleGames.fromDate?.let { from ->
                                val oldest = games.lastOrNull()?.endedDate
                                oldest == null || oldest.isEmpty() || oldest >= from
                            } ?: false
                            else -> true
                        }
                        val busy = loading || (game != null && selectedLoading)
                        if (shown.isEmpty() && !busy && (!hasNext || !needMore) && (game == null || selectedError == null)) {
                            item(key = "gamesEmpty") { ProfileNote(stringResource(R.string.ogs_games_empty)) }
                        }
                        items(shown, key = { it.id }) { g ->
                            OgsGameRow(g, enabled = g.loadable && !vm.ogsKifuLoading && vm.ogsGame == null) {
                                vm.openOgsGame(g.id, onDone = onDismiss)
                            }
                        }
                        item(key = "gamesMore") {
                            // 一覧の終わりまでスクロールしたら続きを読む。読めなかったときだけ押して読み直せるようにする
                            LaunchedEffect(page, gamesError, needMore) { if (needMore && hasNext && gamesError == null) loadMore() }
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                when {
                                    busy || vm.ogsKifuLoading -> LoadingIndicator(Modifier.size(48.dp))
                                    game != null && selectedError != null && shown.isEmpty() ->
                                        ProfileNote(stringResource(R.string.ogs_network_error, selectedError ?: ""))
                                    gamesError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        ProfileNote(stringResource(R.string.ogs_network_error, gamesError ?: ""))
                                        TextButton(onClick = { loadMore() }) { Text(stringResource(R.string.ogs_games_more)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

/** グラフに出す盤の大きさ (9路・13路・19路。複数選べるが、最後の1つは外せない)。線と同じ色の点を付ける */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileSizeSelector(selected: Set<Int>, onSelect: (Set<Int>) -> Unit) {
    val options = OgsMatchPrefs.SIZES
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, s ->
            val checked = s in selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { on ->
                    val next = if (on) selected + s else selected - s
                    if (next.isNotEmpty()) onSelect(next)
                },
                modifier = Modifier.weight(1f).semantics { role = Role.Checkbox },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                // 選んでいるときは、線の色の点を添える (選んだボタンの地の色の上でも見えるよう縁を付ける)
                // 選んでいるときは、グラフの点と同じ形・色の印を添える (選んだボタンの地の色の上でも見えるよう縁を付ける)
                if (checked) {
                    Canvas(Modifier.size(14.dp)) {
                        drawMarker(s, center, size.minDimension / 2 - 2.dp.toPx(), seriesColor(colors, s), colors.surface, filled = true, ring = true)
                    }
                    Box(Modifier.size(6.dp))
                }
                MarqueeText(stringResource(R.string.board_size_format, s))
            }
        }
    }
}

/**
 * 盤の大きさごとの点の形 (9路 〇・13路 △・19路 □) を center に半径 r ほどの大きさで描く。
 * filled なら塗りつぶし、そうでなければ白抜き (中は back の色)。ring なら back の色の縁で囲む (線や地から浮かせる)
 */
private fun DrawScope.drawMarker(size: Int, center: Offset, r: Float, color: Color, back: Color, filled: Boolean, ring: Boolean = false) {
    fun shape(radius: Float): Path = Path().apply {
        when (size) {
            13 -> {
                // 正三角形 (重心を center に)
                val h = radius * 1.5f
                moveTo(center.x, center.y - radius * 1.15f)
                lineTo(center.x + h * 0.88f, center.y + radius * 0.75f)
                lineTo(center.x - h * 0.88f, center.y + radius * 0.75f)
                close()
            }
            19 -> {
                val a = radius * 0.9f
                addRect(androidx.compose.ui.geometry.Rect(center.x - a, center.y - a, center.x + a, center.y + a))
            }
            else -> addOval(androidx.compose.ui.geometry.Rect(center, radius))
        }
    }
    val stroke = 1.6.dp.toPx()
    if (ring) drawPath(shape(r + 2.5.dp.toPx()), back)
    if (filled) drawPath(shape(r), color)
    else {
        drawPath(shape(r), back)
        drawPath(shape(r - stroke / 2), color, style = Stroke(stroke, join = StrokeJoin.Round))
    }
}

/** 盤の大きさごとの線の色 (テーマの色。ダークモードでも見える) */
private fun seriesColor(colors: androidx.compose.material3.ColorScheme, size: Int): Color = when (size) {
    9 -> colors.primary
    13 -> colors.tertiary
    else -> colors.secondary
}

/** 対局・勝ち・負けのタイルで選ぶ、下の棋譜の一覧の絞り込み */
private enum class ResultFilter { ALL, WON, LOST }

/** グラフに見えている期間の、レーティングの付いた対局の id (すべて・勝ち・負け) */
private data class VisibleGames(
    val all: Set<Long> = emptySet(),
    val won: Set<Long> = emptySet(),
    val lost: Set<Long> = emptySet(),
    /** 見えている対局のうち、いちばん古い対局の終わった日 (UTC の "2026-07-29")。見えている対局が無ければ null */
    val fromDate: String? = null,
)

/** 1つの盤の大きさのレーティングの移り変わり (古い順) と線の色 */
private class RatingSeries(val size: Int, val points: List<OgsRatingPoint>, val color: Color)

/** 過去の棋譜の一覧の1局 (対局者・日付・盤の大きさ・結果) */
@Composable
private fun OgsGameRow(g: OgsGameSummary, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        // このアプリで扱えない大きさの盤は開けない
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .alpha(if (g.loadable) 1f else 0.38f)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (stone in listOf(Stone.BLACK, Stone.WHITE)) {
                    Row(Modifier.weight(0.5f), verticalAlignment = Alignment.CenterVertically) {
                        StoneIcon(stone, Modifier.size(14.dp))
                        Text(
                            " " + (if (stone == Stone.BLACK) g.blackName else g.whiteName),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Text(g.endedDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (g.size > 0) {
                    Text(
                        stringResource(R.string.ogs_games_size, g.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (g.result.isNotEmpty()) {
                    Text(resultText(g.result), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private val RATING_CHART_HEIGHT = 260.dp

/**
 * レーティングの移り変わりの折れ線 (盤の大きさごとに色違いの線)。レーティングの幅 (deviation) を薄い帯で、
 * 線が1本なら線の下をぼかしで塗る。横線は棋力 (5k・1d など) の境目。
 * ピンチで期間を変え、横にドラッグで時期を移し、タップでその対局を選ぶ
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RatingChart(
    series: List<RatingSeries>,
    filter: ResultFilter?,
    /** 出す期間の長さ [秒]。最新の対局からこの長さを出す */
    initialSpan: Double,
    /** ピンチで期間の長さを変えたとき (覚えておくため) */
    onSpanChange: (Double) -> Unit,
    onFilter: (ResultFilter?) -> Unit,
    onVisible: (VisibleGames) -> Unit,
    /** 点をタップして対局を選んだとき (取り消したら null) */
    onSelectGame: (Long?) -> Unit,
) {
    val key = series.map { it.size to it.points.size }
    val first = series.minOf { it.points.first().ended }.toDouble()
    val last = series.maxOf { it.points.last().ended }.toDouble()
    // 動かせる範囲は、最初と最後の対局の外に、出している期間の長さに合わせた少しの余白 (点が端で切れないよう) を付けたもの
    fun pad(span: Double) = span * EDGE_PAD
    val maxSpan = max((last - first) / (1 - 2 * EDGE_PAD), DAY)
    val minSpan = min(3 * DAY, maxSpan)
    fun lo(span: Double) = first - pad(span)
    // 未来は出さない (右端は今まで)
    val now = System.currentTimeMillis() / 1000.0
    fun hi(span: Double) = min(last + pad(span), max(now, last))
    // 最新の対局から、覚えておいた長さ (はじめは1年) を出す
    var viewSpan by remember(key) { mutableDoubleStateOf(initialSpan.coerceIn(minSpan, maxSpan)) }
    var viewEnd by remember(key) { mutableDoubleStateOf(hi(viewSpan)) }
    // ピンチで変えた長さを覚えておく (指を動かしているあいだは書かず、止まってから書く)
    var pinched by remember(key) { mutableStateOf(false) }
    LaunchedEffect(viewSpan) {
        if (!pinched) return@LaunchedEffect
        delay(500)
        onSpanChange(viewSpan)
    }
    // 選んだ対局 (線の番号と対局の番号)
    var selected by remember(key) { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(selected) { onSelectGame(selected?.let { (k, i) -> series.getOrNull(k)?.points?.getOrNull(i)?.gameId }) }
    val viewStart = viewEnd - viewSpan

    // 線ごとの、見えている対局と、線をつなぐため両側の1局も含めた範囲
    class Visible(val visible: IntRange, val draw: IntRange)
    val vis = series.map { sr ->
        val pts = sr.points
        val firstVisible = pts.indexOfFirst { it.ended >= viewStart }.let { if (it < 0) pts.size else it }
        val lastVisible = pts.indexOfLast { it.ended <= viewEnd }
        val visible = if (firstVisible <= lastVisible) firstVisible..lastVisible else IntRange.EMPTY
        val drawFrom = (min(firstVisible, pts.lastIndex) - 1).coerceAtLeast(0)
        val drawTo = (max(lastVisible, 0) + 1).coerceAtMost(pts.lastIndex)
        Visible(visible, drawFrom..drawTo)
    }

    // 見えている対局 (下の棋譜の一覧をタイルで絞り込むため)
    val visibleGames = VisibleGames(
        all = series.indices.flatMap { k -> vis[k].visible.map { series[k].points[it].gameId } }.toSet(),
        won = series.indices.flatMap { k -> vis[k].visible.filter { series[k].points[it].won }.map { series[k].points[it].gameId } }.toSet(),
        lost = series.indices.flatMap { k -> vis[k].visible.filter { !series[k].points[it].won }.map { series[k].points[it].gameId } }.toSet(),
        fromDate = series.indices.mapNotNull { k -> vis[k].visible.firstOrNull()?.let { series[k].points[it].ended } }.minOrNull()
            ?.let { utcDate(it) },
    )
    LaunchedEffect(visibleGames) { onVisible(visibleGames) }

    // 縦の範囲は見えている対局に合わせ、弾むように動かす
    val fit = series.indices.flatMap { k ->
        val r = if (vis[k].visible.isEmpty()) vis[k].draw else vis[k].visible
        r.map { series[k].points[it].rating }
    }
    val rMin = fit.minOrNull() ?: 1000.0
    val rMax = fit.maxOrNull() ?: 1000.0
    val pad = max((rMax - rMin) * 0.18, 25.0)
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val yMin by animateFloatAsState((rMin - pad).toFloat(), spec, label = "yMin")
    val yMax by animateFloatAsState((rMax + pad).toFloat(), spec, label = "yMax")

    // 見出しに出す対局: 選んだもの (見えていれば)、無ければ見えている中でいちばん新しいもの
    // 点を出しているか (点の間が十分空いているとき)。点を出している線の点だけタップで選べる
    // タップを受ける処理は一度しか作らないので、今の見えている対局をそこから読めるようにしておく
    val visNow by rememberUpdatedState(vis)
    fun dotsShown(k: Int, width: Float, gap: Float): Boolean {
        val v = visNow[k].visible
        return !v.isEmpty() && width / (v.last - v.first + 1) > gap
    }
    // 見出しに出す時点: 点を選んでいればその対局、選んでいなければ見えている期間の終わり
    val headlineAt = selected?.takeIf { (k, i) -> k < series.size && i in vis[k].visible }
        ?.let { (k, i) -> series[k].points[i].ended.toDouble() } ?: viewEnd
    val colors = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val locale = Locale.getDefault()

    Column(Modifier.padding(vertical = 16.dp)) {
        RatingHeadline(series, headlineAt)
        Spacer8()
        // 見えている期間 (グラフの上)
        val fmt = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMd"), locale)
        Text(
            "${fmt.format(Date((viewStart * 1000).toLong()))} – ${fmt.format(Date((viewEnd * 1000).toLong()))}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(RATING_CHART_HEIGHT)
                .pointerInput(key) {
                    val left = CHART_SIDE.toPx()
                    val width = (size.width - 2 * left).coerceAtLeast(1f)
                    // cx を中心に zoom 倍し、dx だけ動かす
                    fun transform(cx: Float, dx: Float, zoom: Float) {
                        val span = viewSpan
                        val start = viewEnd - span
                        val f = ((cx - left) / width).toDouble()
                        val at = start + f * span
                        val newSpan = (span / zoom).coerceIn(minSpan, maxSpan)
                        if (zoom != 1f) pinched = true
                        val newStart = (at - f * newSpan - dx / width * newSpan).let { st ->
                            // 端の余白より外へは動かさない (期間が全体より長ければ左端に合わせる)
                            val upper = hi(newSpan) - newSpan
                            if (upper < lo(newSpan)) lo(newSpan) else st.coerceIn(lo(newSpan), upper)
                        }
                        viewSpan = newSpan
                        viewEnd = newStart + newSpan
                    }
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var moved = false
                        var panning = false
                        var multi = false
                        var total = Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                // 2本指: ピンチで期間を変え、同時に動かす
                                multi = true
                                moved = true
                                transform(event.calculateCentroid(useCurrent = true).x, event.calculatePan().x, event.calculateZoom())
                                event.changes.forEach { it.consume() }
                            } else if (!multi) {
                                // 1本指: 横に動かしたら時期を移す。縦なら一覧のスクロールに任せる
                                val c = pressed.first()
                                val d = c.positionChange()
                                total += d
                                if (!panning && abs(total.x) > slop && abs(total.x) > abs(total.y)) panning = true
                                if (!panning && abs(total.y) > slop) moved = true
                                if (panning) {
                                    moved = true
                                    transform(c.position.x, d.x, 1f)
                                    c.consume()
                                }
                            }
                        }
                        if (!moved) {
                            // タップ: 点の上ならその対局を選び、点の無い所なら選んだのを取り消す
                            val start = viewEnd - viewSpan
                            val top = 8.dp.toPx()
                            val bottom = size.height - 24.dp.toPx()
                            val y0 = yMin.toDouble()
                            val yr = (yMax - yMin).toDouble().coerceAtLeast(1.0)
                            fun px(t: Double) = left + (t - start) / viewSpan * width
                            fun py(r: Double) = bottom - (r - y0) / yr * (bottom - top)
                            val hit = DOT_HIT.toPx()
                            selected = series.indices.filter { dotsShown(it, width, DOT_GAP.toPx()) }
                                .flatMap { k -> visNow[k].visible.map { k to it } }
                                .map { (k, i) ->
                                    val p = series[k].points[i]
                                    (k to i) to hypot(px(p.ended.toDouble()) - down.position.x, py(p.rating) - down.position.y)
                                }
                                .filter { it.second <= hit }
                                .minByOrNull { it.second }?.first
                        }
                    }
                }
        ) {
            val left = CHART_SIDE.toPx()
            val right = size.width - left
            val top = 8.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val w = right - left
            val y0 = yMin.toDouble()
            val yr = (yMax - yMin).toDouble().coerceAtLeast(1.0)
            fun x(t: Double) = (left + (t - viewStart) / viewSpan * w).toFloat()
            fun y(r: Double) = (bottom - (r - y0) / yr * (bottom - top)).toFloat()

            // 横線: 棋力の境目 (多すぎれば間引く)
            val rankLo = ceil(OgsRatingPoint.rankingOf(y0)).toInt()
            val rankHi = floor(OgsRatingPoint.rankingOf(y0 + yr)).toInt()
            val step = ((rankHi - rankLo + 1) / 5 + 1).coerceAtLeast(1)
            var rank = rankLo
            while (rank <= rankHi) {
                val ry = y(OgsRatingPoint.ratingOf(rank.toDouble()))
                drawLine(
                    colors.outlineVariant, Offset(left, ry), Offset(right, ry), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                OgsCoord.rankText(rank.toDouble())?.let { label ->
                    val l = textMeasurer.measure(label, labelStyle)
                    drawText(l, topLeft = Offset(left + 4.dp.toPx(), ry - l.size.height - 1.dp.toPx()))
                }
                rank += step
            }

            // 下の日付の目盛り
            for (t in dateTicks(viewStart, viewEnd)) {
                val tx = x(t.first)
                if (tx < left || tx > right) continue
                drawLine(colors.outlineVariant.copy(alpha = 0.5f), Offset(tx, top), Offset(tx, bottom), 1.dp.toPx())
                val l = textMeasurer.measure(SimpleDateFormat(t.second, locale).format(Date((t.first * 1000).toLong())), labelStyle)
                val lx = (tx - l.size.width / 2f).coerceIn(0f, size.width - l.size.width)
                drawText(l, topLeft = Offset(lx, bottom + 6.dp.toPx()))
            }

            clipRect(left, top - 8.dp.toPx(), right, bottom) {
                val single = series.size == 1
                series.forEachIndexed { k, sr ->
                    val pts = sr.points
                    val range = vis[k].draw
                    val color = sr.color
                    // レーティングの幅の帯
                    val band = Path()
                    range.forEachIndexed { i, n ->
                        val p = pts[n]
                        if (i == 0) band.moveTo(x(p.ended.toDouble()), y(p.rating + p.deviation))
                        else band.lineTo(x(p.ended.toDouble()), y(p.rating + p.deviation))
                    }
                    range.reversed().forEach { n -> val p = pts[n]; band.lineTo(x(p.ended.toDouble()), y(p.rating - p.deviation)) }
                    band.close()
                    drawPath(band, color.copy(alpha = if (single) 0.08f else 0.06f))

                    // 折れ線 (1本だけなら、その下をぼかしで塗る)
                    val line = Path()
                    range.forEachIndexed { i, n ->
                        val p = pts[n]
                        if (i == 0) line.moveTo(x(p.ended.toDouble()), y(p.rating)) else line.lineTo(x(p.ended.toDouble()), y(p.rating))
                    }
                    if (single) {
                        val area = Path().apply {
                            addPath(line)
                            lineTo(x(pts[range.last].ended.toDouble()), bottom)
                            lineTo(x(pts[range.first].ended.toDouble()), bottom)
                            close()
                        }
                        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent), startY = top, endY = bottom))
                    }
                    drawPath(line, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            // 点は枠からはみ出してもよい (端の対局の点が切れないよう)。見えている対局だけ描く
            series.forEachIndexed { k, sr ->
                val pts = sr.points
                val range = vis[k].visible
                val color = sr.color
                // 1局ずつの点 (間が空いているときだけ)。形は盤の大きさ (9路 〇・13路 △・19路 □)、
                // 勝ちは白抜き、負けは塗りつぶし
                if (dotsShown(k, w, DOT_GAP.toPx())) {
                    for (m in range) {
                        val p = pts[m]
                        drawMarker(sr.size, Offset(x(p.ended.toDouble()), y(p.rating)), 4.dp.toPx(), color, colors.surfaceContainer, filled = !p.won)
                    }
                }
            }
            // タップで選んだ対局 (見えていれば) を大きな印で
            selected?.let { (k, i) ->
                if (i !in vis.getOrNull(k)?.visible ?: IntRange.EMPTY) return@let
                val sr = series[k]
                val p = sr.points[i]
                val c = Offset(x(p.ended.toDouble()), y(p.rating))
                drawMarker(sr.size, c, 7.dp.toPx(), sr.color, colors.surfaceContainer, filled = !p.won, ring = true)
            }
        }
        Spacer8()
        RatingStats(series, vis.map { it.visible }, filter, onFilter)
    }
}

/** 秒 (UNIX 時刻) → UTC の日付 ("2026-07-29")。OGS の対局の終わった日と同じ書き方 */
private fun utcDate(sec: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date(sec * 1000))

/** 点を出す、点どうしの間の広さ */
private val DOT_GAP = 7.dp

/** 点をタップしたとみなす、点からの距離 */
private val DOT_HIT = 18.dp

/** 出している期間の両端に付ける余白 (期間の長さに対する割合) */
private const val EDGE_PAD = 0.03

/** 折れ線の左右の余白 */
private val CHART_SIDE = 16.dp

@Composable
private fun Spacer8() = Box(Modifier.height(8.dp))

/**
 * 盤の大きさごとの、at [秒] の時点 (その時までの最後の対局の後) の 盤の大きさ・レーティング (大きく、線の色で)・幅・棋力。
 * 盤の大きさごとに1行ずつ。at までに対局の無い盤の大きさは出さない
 */
@Composable
private fun RatingHeadline(series: List<RatingSeries>, at: Double) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        for (sr in series) {
            val p = sr.points.lastOrNull { it.ended <= at } ?: continue
            // 盤の大きさ・レーティング (大きく)・幅・棋力の順に並べる (縦は真ん中にそろえる)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                // 盤の大きさは、いちばん幅の広い「19路」の幅に合わせて、レーティングの左をそろえる
                Box {
                    Text(stringResource(R.string.board_size_format, 19), style = MaterialTheme.typography.titleSmall, color = Color.Transparent)
                    Text(
                        stringResource(R.string.board_size_format, sr.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    p.rating.roundToInt().toString(),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sr.color,
                )
                Text(
                    "±${p.deviation.roundToInt()}  ${OgsCoord.rankText(OgsRatingPoint.rankingOf(p.rating))}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** 見えている期間の 対局数・勝ち・負け (選んだ盤の大きさを合わせて)。押すと下の棋譜の一覧をその対局だけにする */
@Composable
private fun RatingStats(series: List<RatingSeries>, visible: List<IntRange>, filter: ResultFilter?, onFilter: (ResultFilter?) -> Unit) {
    // 押すと下の棋譜の一覧をその対局だけにする (もう一度押すと戻す)
    fun toggle(f: ResultFilter) = { onFilter(if (filter == f) null else f) }
    val games = visible.sumOf { if (it.isEmpty()) 0 else it.last - it.first + 1 }
    val wins = series.indices.sumOf { k -> visible[k].count { series[k].points[it].won } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(stringResource(R.string.ogs_profile_games), games.toString(), Modifier.weight(1f),
            selected = filter == ResultFilter.ALL, onClick = toggle(ResultFilter.ALL))
        StatTile(stringResource(R.string.ogs_profile_wins), wins.toString(), Modifier.weight(1f),
            selected = filter == ResultFilter.WON, onClick = toggle(ResultFilter.WON))
        StatTile(stringResource(R.string.ogs_profile_losses), (games - wins).toString(), Modifier.weight(1f),
            selected = filter == ResultFilter.LOST, onClick = toggle(ResultFilter.LOST))
    }
}

/** 数字と説明の小さなタイル。押せて、選んでいるあいだは色を変えて角を丸くする */
@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val radius by animateDpAsState(if (selected) 28.dp else 16.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "tileRadius")
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(radius),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHighest,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MarqueeText(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            )
            MarqueeText(label, style = MaterialTheme.typography.labelMedium, color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}

/**
 * start〜end [秒] の日付の目盛り (時刻 [秒] と書き方)。目盛りが5つ前後になるよう、日・月・年の間隔を選ぶ
 */
private fun dateTicks(start: Double, end: Double): List<Pair<Double, String>> {
    val span = end - start
    // (Calendar の単位, 間隔, およその秒数, 書き方の骨組み)
    val steps = listOf(
        Triple(Calendar.DAY_OF_MONTH, 1, "Md"), Triple(Calendar.DAY_OF_MONTH, 2, "Md"), Triple(Calendar.DAY_OF_MONTH, 7, "Md"),
        Triple(Calendar.DAY_OF_MONTH, 14, "Md"), Triple(Calendar.MONTH, 1, "yM"), Triple(Calendar.MONTH, 2, "yM"),
        Triple(Calendar.MONTH, 3, "yM"), Triple(Calendar.MONTH, 6, "yM"), Triple(Calendar.YEAR, 1, "y"),
        Triple(Calendar.YEAR, 2, "y"), Triple(Calendar.YEAR, 5, "y"),
    )
    fun seconds(unit: Int, n: Int) = n * when (unit) {
        Calendar.DAY_OF_MONTH -> DAY
        Calendar.MONTH -> 30.44 * DAY
        else -> 365.25 * DAY
    }
    val (unit, n, skeleton) = steps.firstOrNull { span / seconds(it.first, it.second) <= 5 } ?: steps.last()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
    val cal = Calendar.getInstance().apply {
        timeInMillis = (start * 1000).toLong()
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (unit != Calendar.DAY_OF_MONTH) set(Calendar.DAY_OF_MONTH, 1)
        if (unit == Calendar.YEAR) set(Calendar.MONTH, 0)
        // 区切りのよい所から始める (3か月ごとなら 1・4・7・10 月、2年ごとなら偶数年)
        when (unit) {
            Calendar.MONTH -> set(Calendar.MONTH, get(Calendar.MONTH) / n * n)
            Calendar.YEAR -> set(Calendar.YEAR, get(Calendar.YEAR) / n * n)
        }
    }
    val ticks = mutableListOf<Pair<Double, String>>()
    while (ticks.size < 20) {
        val t = cal.timeInMillis / 1000.0
        if (t > end) break
        if (t >= start) ticks.add(t to pattern)
        cal.add(unit, n)
    }
    return ticks
}
