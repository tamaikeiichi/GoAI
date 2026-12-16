package com.tksoft.goai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.tksoft.goai.ui.theme.GoAITheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ShogiGUI (ShogiUIComponents.kt) の読み筋カード・対局者表示・樹形図を囲碁向けにしたもの

// 読み筋のランクに応じたカラーパレット
@Composable
fun getPvColor(rank: Int): Color {
    return when (rank) {
        1 -> MaterialTheme.colorScheme.primaryContainer
        2 -> MaterialTheme.colorScheme.secondaryContainer
        3 -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
}

/** [getPvColor] の上に書く文字の色 */
@Composable
fun getPvContentColor(rank: Int): Color {
    return when (rank) {
        1 -> MaterialTheme.colorScheme.onPrimaryContainer
        2 -> MaterialTheme.colorScheme.onSecondaryContainer
        3 -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * 読み筋カード。座標を並べた手順は分かりにくいので、初手と、読んだ先の形勢だけを書く。
 * タップすると読み筋が盤上に番号付きで並ぶ
 * @param actualStone 初手が実手順の次の一手と同じなら、その石の色。盤上と同じく番号付きの石で示す
 */
@Composable
fun PvInfoCard(
    rank: Int, mover: Stone, actualStone: Stone?, firstMove: String, evaluation: String,
    /** ほかのカードが選ばれている (このカードは選ばれていない)。そのときはやや透かして、選んだカードを目立たせる */
    dimmed: Boolean,
    compact: Boolean = false, onTap: () -> Unit,
) {
    val alpha by animateFloatAsState(if (dimmed) 0.45f else 1f, label = "pvCardAlpha")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { this.alpha = alpha }
            .clickable { onTap() },
        colors = CardDefaults.cardColors(
            containerColor = getPvColor(rank)
        )
    ) {
        val move: @Composable () -> Unit = {
            CandidateIcon("$rank", getPvColor(rank), getPvContentColor(rank), mover, actualStone, Modifier.size(24.dp))
            Text(
                text = firstMove,
                // 座標は太字にしない (選んだカードは、ほかのカードを透かして示す)
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.widthIn(min = 56.dp)
            )
        }
        val eval: @Composable () -> Unit = {
            Text(
                text = evaluation,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (compact) {
            // 横長の画面の右の列は狭いので、初手の下に形勢を書く
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    move()
                }
                eval()
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                move()
                eval()
            }
        }
    }
}

/** 画面が変わった回数。変わるたびに、入りきらない文字をまた流す ([MarqueeText]) */
object ScreenChanges {
    var count by mutableIntStateOf(0)
        private set

    fun changed() { count++ }
}

/** 入りきらない文字を流す回数 */
private const val MARQUEE_ITERATIONS = 2

/**
 * 1行の文字。入りきらなければ横に流す (2回流したら止め、画面が変わればまた2回流す)。
 * marquee が false なら流さない (幅を測るときなど)
 */
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    marquee: Boolean = true,
) {
    key(ScreenChanges.count) {
        Text(
            text,
            modifier = if (marquee) modifier.basicMarquee(iterations = MARQUEE_ITERATIONS) else modifier,
            style = style,
            color = color,
            maxLines = 1,
        )
    }
}

/** 対局者の表示 (ShogiGUI の PlayerInfoContent)。持ち駒の代わりにアゲハマを出す */
@Composable
fun PlayerStatusSection(
    name: String, stone: Stone, captures: Int, isActive: Boolean, gameResult: String = "",
    komi: Double = 0.0,
    /** 名前の左に出す国旗の絵文字 (OGS の対局者) */
    flag: String? = null,
    timeLeft: String? = null,
    onNameClick: () -> Unit = {},
    alignStart: Boolean = false,
    /**
     * AI と対局中なら、名前の右に「考え中」を出す場所をとっておく (null なら出さない)。
     * 出したり消したりで名前がずれないよう、考えていないときも同じ幅をあけておく
     */
    thinking: Boolean? = null,
    /** 手番でない側は、名前を薄く (グレーアウト) する */
    dimmed: Boolean = false,
    /** 考え始めた時刻 (SystemClock.uptimeMillis) と思考時間。インジケーターで思考時間の進み具合を示す */
    thinkingStartedAt: Long = 0L,
    thinkingTimeMs: Long = 0L,
    /** OGS の対局者の往復時間 [ms]。石を緑 (短い) から黄色 (長い) の輪で囲む (null なら囲まない) */
    latencyMs: Long? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        // 縦長の画面では上側の対局者も右寄せにする（左上にメニューボタンを置くため）。
        // 横長の画面ではメニューボタンが別の列にあるので、どちらも左寄せにする
        horizontalAlignment = if (alignStart) Alignment.Start else Alignment.End
    ) {
        // 名前をタップすると編集できる (ShogiGUI と同じ)
        Row(
            modifier = Modifier.clickable { onNameClick() }.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LatencyStoneIcon(stone, latencyMs)
            if (flag != null) Text(flag, style = MaterialTheme.typography.bodyMedium)
            // 長い名前は流す (考え中の表示は押し出さない)
            MarqueeText(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                // 手番は太さではなく、手番でない側を薄くして示す (太さを変えると名前の幅が変わってずれるため)
                color = if (dimmed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else Color.Unspecified,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (thinking != null) {
                Box(Modifier.size(THINKING_INDICATOR_SIZE), contentAlignment = Alignment.Center) {
                    if (thinking) ThinkingProgress(thinkingStartedAt, thinkingTimeMs)
                }
            }
        }
        Text(
            text = capturesText(stone, captures, komi),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        // 読み込んだ棋譜に時間が書かれていれば、この局面での残り時間
        if (timeLeft != null) {
            Text(
                text = timeLeft,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        if (gameResult.isNotEmpty()) {
            Text(
                text = gameResult,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

private val THINKING_INDICATOR_SIZE = 22.dp

/**
 * AI の思考時間の進み具合 (M3 Expressive の波打つ円形インジケーター)。
 * 思考時間いっぱいまで円が満ちていき、それを過ぎても考えている (遅い端末で KataGo が最低限の探索を終えるまで) あいだは
 * 進み具合の分からない回り続ける表示にする
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThinkingProgress(startedAt: Long, timeMs: Long) {
    var now by remember(startedAt) { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) withFrameMillis { now = android.os.SystemClock.uptimeMillis() }
    }
    val progress = if (timeMs > 0) ((now - startedAt).toFloat() / timeMs).coerceIn(0f, 1f) else 1f
    val density = LocalDensity.current
    val stroke = with(density) { Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round) }
    val modifier = Modifier.size(THINKING_INDICATOR_SIZE)
    // 小さな円でも波が見えるよう、波長を短くする
    val wavelength = 7.dp
    if (progress < 1f) {
        CircularWavyProgressIndicator(
            progress = { progress },
            modifier = modifier,
            stroke = stroke,
            trackStroke = stroke,
            wavelength = wavelength,
        )
    } else {
        CircularWavyProgressIndicator(
            modifier = modifier,
            stroke = stroke,
            trackStroke = stroke,
            wavelength = wavelength,
        )
    }
}

// 棋譜ツリーのレイアウト結果。nodes[i] を (col[i]=手数, row[i]=行) に置き、parentIdx[i] と線で結ぶ
private class GoTreeLayout(
    val nodes: List<GoNode>,
    val col: IntArray,
    val row: IntArray,
    val parentIdx: IntArray,
    val indexOf: Map<GoNode, Int>,
    val maxCol: Int,
    val rowCount: Int
)

// 本譜（continuationChild を辿る列）を 0 行目に左から右へ一直線に並べ、
// 分岐はそれぞれ新しい行を割り当てて下へ並べる（樹形図）
private fun layoutKifuTree(root: GoNode): GoTreeLayout {
    val nodes = ArrayList<GoNode>()
    val cols = ArrayList<Int>(); val rows = ArrayList<Int>(); val parents = ArrayList<Int>()
    val indexOf = HashMap<GoNode, Int>()
    var nextRow = 0
    fun layRow(start: GoNode) {
        val row = nextRow++
        val pending = ArrayList<GoNode>()
        var n: GoNode? = start
        while (n != null) {
            indexOf[n] = nodes.size
            nodes.add(n); cols.add(n.moveCount - root.moveCount); rows.add(row)
            parents.add(n.parent?.let { indexOf[it] } ?: -1)
            // 同じ行に続ける子以外（手作業の手・別候補の読み筋）は新しい行へ
            val next = n.continuationChild()
            n.children.forEach { if (it !== next) pending.add(it) }
            n = next
        }
        // 分岐点が右（後）にある枝ほど親の行の近くに置く。枝とその子孫の行は連続させる。
        // こうすると、親から遠い行へ下りる斜め線が通る列には、間の行の線がまだ始まっていないので交差しない
        pending.asReversed().forEach { layRow(it) }
    }
    layRow(root)
    return GoTreeLayout(
        nodes, cols.toIntArray(), rows.toIntArray(), parents.toIntArray(), indexOf,
        cols.maxOrNull() ?: 0, nextRow
    )
}

// 2本指以上のピンチだけを検出する（指の並びの向きによらず、指の間隔の変化を倍率とする）。
// Initial パスで子より先に受け取り、2本指の間はイベントを消費して子のドラッグ・タップを止める。
// 1本指の操作には触れないので、子のタップやスクロールはそのまま動く
private suspend fun PointerInputScope.detectPinchGestures(onZoom: (zoom: Float) -> Unit) {
    // 指の間隔（重心からの平均距離）がこれ未満のときは倍率を変えない（誤差で暴れないように）
    val minSpan = 12.dp.toPx()
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pts = event.changes.filter { it.pressed && it.previousPressed }
            if (pts.size >= 2) {
                val n = pts.size.toFloat()
                val cur = Offset(pts.sumOf { it.position.x.toDouble() }.toFloat() / n, pts.sumOf { it.position.y.toDouble() }.toFloat() / n)
                val prev = Offset(pts.sumOf { it.previousPosition.x.toDouble() }.toFloat() / n, pts.sumOf { it.previousPosition.y.toDouble() }.toFloat() / n)
                val span = pts.map { (it.position - cur).getDistance() }.average().toFloat()
                val pSpan = pts.map { (it.previousPosition - prev).getDistance() }.average().toFloat()
                if (span > minSpan && pSpan > minSpan) onZoom(span / pSpan)
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
fun KifuTreeSection(
    currentNode: GoNode,
    currentPath: List<GoNode>,
    moveTime: String? = null,
    /** false なら左右の矢印をグレーにして押せなくする (OGS の対局中) */
    navEnabled: Boolean = true,
    onNodeChange: (GoNode) -> Unit
) {
    val currentIndex = currentPath.indexOf(currentNode).coerceAtLeast(0)
    val maxIndex = (currentPath.size - 1).coerceAtLeast(0)
    // 樹形図の縦方向の拡大縮小（KifuTreeView が登録する）
    val zoomHandler = remember { mutableStateOf<((Float) -> Unit)?>(null) }

    Column(
        // ピンチは樹形図だけでなくセクション全体（手数表示・矢印ボタン含む）で受ける。
        // 樹形図は高さが小さく、斜めや縦のピンチだと2本目の指が樹形図の外に出てしまうため
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            .pointerInput(Unit) { detectPinchGestures { zoom -> zoomHandler.value?.invoke(zoom) } },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            // 読み込んだ棋譜に時間が書かれていれば、この手の消費時間も出す
            text = stringResource(R.string.move_counter, currentNode.moveCount, maxIndex) +
                (moveTime?.let { stringResource(R.string.move_time, it) } ?: ""),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NavArrow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.nav_previous), 36.dp, navEnabled, currentIndex > 0) {
                if (currentIndex > 0) onNodeChange(currentPath[currentIndex - 1])
            }

            KifuTreeView(
                currentNode = currentNode,
                currentPath = currentPath,
                // 矢印をグレーにしているときは、樹形図をタップしても手順を動かさない (スクロール・拡大縮小はできる)
                onNodeChange = { if (navEnabled) onNodeChange(it) },
                zoomHandler = zoomHandler,
                modifier = Modifier.weight(1f)
            )

            NavArrow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.nav_next), 36.dp, navEnabled, currentIndex < maxIndex) {
                if (currentIndex < maxIndex) onNodeChange(currentPath[currentIndex + 1])
            }
        }
    }
}

// 手順をドットと線の樹形図で表示し、現在の手順のドットに形勢棒グラフを重ねる。
// ピンチ（zoomHandler 経由）で縦方向を縮小・ドラッグで上下スクロール・タップでその手へ移動。
@Composable
private fun KifuTreeView(
    currentNode: GoNode,
    currentPath: List<GoNode>,
    onNodeChange: (GoNode) -> Unit,
    zoomHandler: MutableState<((Float) -> Unit)?>,
    modifier: Modifier = Modifier
) {
    var root = currentNode
    while (root.parent != null) root = root.parent!!
    // children (SnapshotStateList) をコンポジション中に読むので、ツリーが変われば再レイアウトされる
    val layout = layoutKifuTree(root)
    val pathSet = remember(currentPath) { currentPath.toHashSet() }

    val density = LocalDensity.current
    // 行間は棒グラフ（上下）がちょうど収まる高さ
    val baseRowPx = with(density) { 48.dp.toPx() }
    val padX = with(density) { 12.dp.toPx() }
    val minPadYPx = with(density) { 12.dp.toPx() }
    val minScaleY = 0.25f
    val maxScaleY = 1f // 縦はデフォルトより拡大しない（縮小して全体を見る用途のみ）

    val visibleRows = layout.rowCount.coerceIn(1, 2)
    val viewHeight = 48.dp * visibleRows

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var initialized by remember(root) { mutableStateOf(false) }
    var offsetY by remember(root) { mutableFloatStateOf(0f) }
    var scaleY by remember(root) { mutableFloatStateOf(1f) } // 縦方向の倍率（行間）
    fun rowPx() = baseRowPx * scaleY
    // 棒グラフの半分の高さ (±2000 で振り切れ)。隣の行の棒と重ならないよう行間の半分弱にする
    fun barHalfPx() = rowPx() * 0.46f
    // 上下の余白は棒グラフが切れない高さ（ただし表示高さの半分まで）
    fun padY() = barHalfPx().coerceAtLeast(minPadYPx).coerceAtMost(viewSize.height / 2f)

    val currentLayout by rememberUpdatedState(layout)
    val currentOnNodeChange by rememberUpdatedState(onNodeChange)
    // 横方向は拡大縮小せず、手数に合わせて常に幅いっぱいに並べる
    val offsetX = padX
    fun colPx() = (viewSize.width - 2 * padX) / currentLayout.maxCol.coerceAtLeast(1)

    fun clampOffsets() {
        val l = currentLayout
        val h = viewSize.height.toFloat()
        val contentH = (l.rowCount - 1) * rowPx()
        val padY = padY()
        offsetY = if (contentH <= h - 2 * padY) padY else offsetY.coerceIn(h - padY - contentH, padY)
    }

    // 初期表示: 本譜の行を上端に
    LaunchedEffect(root, viewSize) {
        if (viewSize.width == 0 || initialized) return@LaunchedEffect
        offsetY = padY()
        initialized = true
        clampOffsets()
    }

    // 現在の手の行が表示範囲外に出たらそこへスクロール。高さ変化 (分岐の追加) でも再クランプする
    LaunchedEffect(currentNode, initialized, viewSize, layout.rowCount) {
        if (!initialized || viewSize.width == 0) return@LaunchedEffect
        val l = currentLayout
        val idx = l.indexOf[currentNode] ?: return@LaunchedEffect
        val h = viewSize.height.toFloat()
        val y = offsetY + l.row[idx] * rowPx()
        if (y < padY() || y > h - padY()) offsetY = h / 2f - l.row[idx] * rowPx()
        clampOffsets()
    }

    // ピンチの向きによらず縦方向（行間）だけ拡大縮小。現在の手の行が動かないようにオフセットを補正
    val currentNodeState by rememberUpdatedState(currentNode)
    SideEffect {
        zoomHandler.value = handler@{ zoom ->
            if (!initialized) return@handler
            val oldY = scaleY
            val newY = (oldY * zoom).coerceIn(minScaleY, maxScaleY)
            val row = currentLayout.indexOf[currentNodeState]?.let { currentLayout.row[it] } ?: 0
            val anchorY = offsetY + row * rowPx()
            offsetY = anchorY - (anchorY - offsetY) * (newY / oldY)
            scaleY = newY
            clampOffsets()
        }
    }

    // M3 Slider のデフォルト配色 (SliderDefaults.colors)
    val activeTrackColor = MaterialTheme.colorScheme.primary
    val thumbColor = sliderThumbColor
    val containerBrush = Brush.verticalGradient(listOf(graphBackgroundTopColor, graphBackgroundBottomColor))
    // 現在の手順上で、現在の手までの手 (= Slider のアクティブ側)
    val pathIndex = remember(currentPath) { HashMap<GoNode, Int>().also { m -> currentPath.forEachIndexed { i, n -> m[n] = i } } }
    val currentPathIdx = pathIndex[currentNode] ?: -1

    // グラデーションの背景 + 小さめの角丸
    Canvas(
        modifier = modifier
            .height(viewHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(containerBrush)
            .onSizeChanged { viewSize = it }
            .pointerInput(root) {
                // 1本指のドラッグで上下スクロール（2本指はセクション側のピンチが消費するので来ない）
                detectDragGestures { change, drag ->
                    if (!initialized) return@detectDragGestures
                    offsetY += drag.y
                    clampOffsets()
                    change.consume()
                }
            }
            .pointerInput(root) {
                detectTapGestures { pos ->
                    if (!initialized) return@detectTapGestures
                    val l = currentLayout
                    val colPx = colPx()
                    val rowPx = rowPx()
                    val threshold = 28.dp.toPx()
                    var best = -1; var bestD = threshold * threshold
                    for (i in l.nodes.indices) {
                        val dx = offsetX + l.col[i] * colPx - pos.x
                        val dy = offsetY + l.row[i] * rowPx - pos.y
                        val d = dx * dx + dy * dy
                        if (d < bestD) { bestD = d; best = i }
                    }
                    if (best >= 0) currentOnNodeChange(l.nodes[best])
                }
            }
    ) {
        if (!initialized) return@Canvas
        val colPx = colPx()
        val rowPx = rowPx()
        // Slider の寸法 (SliderTokens) を基に、各手のドットは径 6dp。つまみ 4x24dp・つまみとドットの隙間 6dp。
        // 縦に縮小したときは行間に収まるよう縮める
        val trackH = minOf(6.dp.toPx(), rowPx * 0.25f)
        val thumbW = 4.dp.toPx()
        val thumbH = minOf(20.dp.toPx(), rowPx * 0.5f)
        val thumbGap = 6.dp.toPx()
        val left = -trackH * 2; val right = size.width + trackH * 2
        fun pos(i: Int) = Offset(offsetX + layout.col[i] * colPx, offsetY + layout.row[i] * rowPx)
        fun isActive(node: GoNode) = (pathIndex[node] ?: Int.MAX_VALUE) <= currentPathIdx
        val cursorIdx = layout.indexOf[currentNode]
        val cut = thumbW / 2 + thumbGap // つまみの左右はトラックを切り欠く

        // 形勢棒グラフ（解析済みの全ての手）: 各手の位置を中心に上下へ伸ばす。
        // 囲碁は黒の勝率で描く (上が黒有利・下が白有利、50% が中心、0% / 100% で振り切れ)。
        // 囲碁の勝率は将棋の評価値ほど振れず 50% 近くにとどまることが多いので、50% からの差の平方根を棒の長さにして、
        // 小さな差も見えるようにする (60% で半分弱、75% で 7 割)
        val barWidth = colPx.coerceAtLeast(2f)
        for (i in layout.nodes.indices) {
            val winrate = layout.nodes[i].winrateBlack ?: continue
            val c = pos(i)
            if (c.x < left || c.x > right) continue
            val diff = ((winrate - 0.5) * 2).toFloat().coerceIn(-1f, 1f)
            val normalized = kotlin.math.sign(diff) * kotlin.math.sqrt(kotlin.math.abs(diff))
            val barColor = if (normalized >= 0) blackBarColor else whiteBarColor
            drawLine(barColor, c, Offset(c.x, c.y - normalized * barHalfPx()), strokeWidth = barWidth)
        }

        // 目数の折れ線グラフ (棒グラフに重ねる): 黒のリードを上、白のリードを下にとる。
        // 対数で縮め、盤の大きさごとの目数 (9路 10目・13路 20目・19路 30目) で振り切れ。分岐も含め、親の手と線で結ぶ
        fun leadY(i: Int): Float? = layout.nodes[i].let { n ->
            n.scoreLeadBlack?.let { pos(i).y - scoreLeadToGraph(it, n.game.size) * barHalfPx() }
        }
        val leadStroke = 1.5.dp.toPx()
        for (i in layout.nodes.indices) {
            val y = leadY(i) ?: continue
            val c = pos(i)
            val p = layout.parentIdx[i]
            val py = if (p >= 0) leadY(p) else null
            if (p >= 0 && py != null) {
                val pc = pos(p)
                if (maxOf(c.x, pc.x) < left || minOf(c.x, pc.x) > right) continue
                drawLine(scoreLineColor, Offset(pc.x, py), Offset(c.x, y), strokeWidth = leadStroke)
            } else if (c.x in left..right) {
                // 前後の手がまだ解析されていないときも見えるよう点を打つ
                drawCircle(scoreLineColor, radius = leadStroke, center = Offset(c.x, y))
            }
        }

        // トラック: 横線は引かず、各手の位置のドットだけにする。分岐して別の行へ下りるところだけ、
        // どこから分かれたか分かるよう細い斜めの線で結ぶ (棒グラフや目数の線より後、つまみの下)
        for (pass in 0..1) {
            val wantActive = pass == 1
            for (i in layout.nodes.indices) {
                val p = layout.parentIdx[i]
                if (p < 0 || layout.row[p] == layout.row[i]) continue
                val node = layout.nodes[i]
                if (isActive(node) != wantActive) continue
                var a = pos(p); var b = pos(i)
                if (b.x < left || a.x > right) continue
                val len = (b - a).getDistance()
                if (len <= 0f) continue
                val dir = (b - a) / len
                var l = len
                if (p == cursorIdx) { a += dir * cut; l -= cut }
                if (i == cursorIdx) { b -= dir * cut; l -= cut }
                if (l <= 0f) continue
                // 斜めの線はごく細く、現在の手の左右によらず常にアクティブ側の濃い色
                drawLine(activeTrackColor, a, b, strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        // ドットは現在の手の左右によらず同じ色で、塗りを細い線で縁取る。棒グラフや目数の線が透けるよう半透明にする
        val dotOutline = 1.dp.toPx()
        for (i in layout.nodes.indices) {
            if (i == cursorIdx) continue
            val c = pos(i)
            if (c.x < left || c.x > right) continue
            // つまみに重なるドットは描かない
            val nearThumb = cursorIdx?.let { (pos(it) - c).getDistance() < cut + trackH / 2 } ?: false
            if (nearThumb) continue
            drawCircle(sliderDotColor, radius = trackH / 2, center = c, alpha = TRACK_DOT_ALPHA)
            drawCircle(sliderDotOutlineColor, radius = trackH / 2 - dotOutline / 2, center = c, alpha = TRACK_DOT_ALPHA, style = Stroke(width = dotOutline))
        }

        // 現在の手: Slider のつまみ（縦長の角丸バー）
        cursorIdx?.let { i ->
            val c = pos(i)
            drawRoundRect(
                thumbColor,
                topLeft = Offset(c.x - thumbW / 2, c.y - thumbH / 2),
                size = androidx.compose.ui.geometry.Size(thumbW, thumbH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(thumbW / 2)
            )
            // 外周は細い線で囲む (線の太さの半分だけ内側に描き、つまみの大きさは変えない)
            val outline = 1.dp.toPx()
            drawRoundRect(
                sliderThumbOutlineColor,
                topLeft = Offset(c.x - thumbW / 2 + outline / 2, c.y - thumbH / 2 + outline / 2),
                size = androidx.compose.ui.geometry.Size(thumbW - outline, thumbH - outline),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius((thumbW - outline) / 2),
                style = Stroke(width = outline)
            )
        }
    }
}

// 形勢グラフのスライダーのドットの不透明度
private const val TRACK_DOT_ALPHA = 0.6f

@Composable
fun Modifier.repeatingClickable(enabled: Boolean = true, initialDelay: Long = 500L, delay: Long = 100L, onClick: () -> Unit): Modifier {
    val currentOnClick by rememberUpdatedState(onClick); val scope = rememberCoroutineScope()
    return if (!enabled) this else this.pointerInput(enabled) {
        // 押している間に端へ着くと enabled=false でこの pointerInput が外れ、tryAwaitRelease() がキャンセル例外で抜ける。
        // そのときも連打を止めるよう finally で止める（止めないと押し終えた後も連打が続き、逆方向へ戻れなくなる）
        // 1回の押下は、連打が始まる前に離したときだけ1回とする。onTap を使うと長押しで連打した後の
        // 指離しでも呼ばれて1回余分に進む（onTap は onPress の後始末より先に動くので、連打も1回多く出る）
        detectTapGestures(onPress = {
            var repeated = false
            val job = scope.launch { delay(initialDelay); while (true) { repeated = true; currentOnClick(); delay(delay) } }
            val released = try { tryAwaitRelease() } finally { job.cancel() }
            if (released && !repeated) currentOnClick()
        })
    }
}

// Android Studio のプレビュー用: 9路で 40 手の本譜と、20 手目からの分岐を持つ形勢グラフ
@Preview(showBackground = true, widthDp = 400)
@Composable
private fun KifuTreeSectionPreview() {
    val (path, current) = remember {
        fun next(node: GoNode, seed: Int, branch: Boolean = false): GoNode {
            // 盤上を散らばって打つ (打てない点は飛ばす)
            val g = (0 until 81).firstNotNullOfOrNull { j ->
                val k = (seed * 37 + j) % 81
                node.game.play(Move.Play(k % 9, k / 9))
            } ?: node.game.play(Move.Pass)!!
            return GoNode(g, node, isPvBranch = branch).also { node.children.add(it) }
        }
        val root = GoNode(GoGame(9))
        val path = mutableListOf(root)
        for (i in 1..40) {
            val n = next(path.last(), i * 3)
            // 序盤は互角、中盤で白に振れ、終盤は黒が逆転する形勢
            val lead = 12 * kotlin.math.sin(i / 6.0) + i * 0.25
            n.scoreLeadBlack = lead
            n.winrateBlack = 0.5 + 0.5 * kotlin.math.tanh(lead / 8)
            path.add(n)
        }
        var b = path[20]
        for (i in 1..8) {
            b = next(b, 100 + i * 11, branch = true)
            b.scoreLeadBlack = -4.0 - i
            b.winrateBlack = 0.5 + 0.5 * kotlin.math.tanh(b.scoreLeadBlack!! / 8)
        }
        path to path[24]
    }
    var node by remember { mutableStateOf(current) }
    GoAITheme {
        KifuTreeSection(currentNode = node, currentPath = path, onNodeChange = { node = it })
    }
}

/**
 * アゲハマの表示。コミをもらう側 (ふつうは白) には「アゲハマ 2 + コミ 6.5」のようにコミを足して書く。
 * 負のコミは黒がもらうので黒の側に書く
 */
@Composable
fun capturesText(stone: Stone, captures: Int, komi: Double): String {
    val gets = if (stone == Stone.WHITE) komi else -komi
    // コミ 0 のときも、コミが無いと分かるよう白の側に「コミ 0」と出す
    if (gets < 0.0 || (gets == 0.0 && stone == Stone.BLACK)) return stringResource(R.string.captures_one, captures)
    val k = if (gets % 1.0 == 0.0) gets.toLong().toString() else gets.toString()
    return stringResource(R.string.captures_komi, captures, k)
}

/**
 * 前の手・次の手の丸い矢印ボタン (長押しで連続)。shown が false ならグレーにして押せなくする。
 * 端まで来て進めないとき (canMove が false) は、見た目はそのままで押しても何もしない
 */
@Composable
fun NavArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: androidx.compose.ui.unit.Dp,
    shown: Boolean, canMove: Boolean, onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(50))
            .background(if (shown) c.secondaryContainer else c.onSurface.copy(alpha = 0.12f))
            .repeatingClickable(enabled = shown && canMove, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = description,
            tint = if (shown) c.onSecondaryContainer else c.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 対局者の石と、OGS の対局中はその左に通信の速さ (往復時間) を示すアンテナ。
 * 往復時間が短いほど棒が多い (4本〜1本)。切断・応答なしは、棒を薄くして赤い斜線を引く (圏外)。
 * 往復時間が分からなければ (OGS の対局でない・まだ届いていない) アンテナを出さない
 */
@Composable
fun LatencyStoneIcon(stone: Stone, latencyMs: Long?, size: Dp = 18.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (latencyMs != null) LatencyAntenna(latencyMs, Modifier.size(size))
        StoneIcon(stone, Modifier.size(size))
    }
}

/** 切断しているか応答が無いことを示す、往復時間の代わりの値 (アンテナを圏外の印にする) */
const val LATENCY_LOST = -1L

/** 往復時間を示すアンテナ (4本の棒)。latencyMs が負 (LATENCY_LOST) なら圏外の印 */
@Composable
fun LatencyAntenna(latencyMs: Long, modifier: Modifier = Modifier) {
    val bars = latencyBars(latencyMs)
    val on = MaterialTheme.colorScheme.onSurfaceVariant
    val off = on.copy(alpha = 0.22f)
    val lost = latencyMs < 0
    val red = MaterialTheme.colorScheme.error
    val label = if (lost) "offline" else "${latencyMs}ms"
    Canvas(modifier.semantics { contentDescription = label }) {
        val n = 4
        val gap = this.size.width * 0.08f
        val barW = (this.size.width - gap * (n - 1)) / n
        val r = CornerRadius(barW * 0.3f)
        for (i in 0 until n) {
            // 右ほど背の高い棒
            val h = this.size.height * (i + 1) / n
            drawRoundRect(
                color = if (!lost && i < bars) on else off,
                topLeft = Offset(i * (barW + gap), this.size.height - h),
                size = Size(barW, h),
                cornerRadius = r,
            )
        }
        if (lost) {
            // 圏外: 左上から右下への赤い斜線
            val w = this.size.width * 0.14f
            drawLine(red, Offset(w, w), Offset(this.size.width - w, this.size.height - w), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

/**
 * 往復時間を棒の数 (1〜4) にする。切断・応答なし (負) は 0。
 * OGS のサーバーは米国にあり、日本から一番よい回線でも 180ms ほどかかるので、それが4本になるようにする
 */
fun latencyBars(ms: Long): Int = when {
    ms < 0 -> 0
    ms <= 250 -> 4
    ms <= 500 -> 3
    ms <= 1000 -> 2
    else -> 1
}
