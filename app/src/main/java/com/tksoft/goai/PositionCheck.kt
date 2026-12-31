package com.tksoft.goai

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_KOMI = 50.0

/** 画像からの局面の読み込みの、今の段階 */
sealed class ImportStep {
    /** カメラで盤を写している */
    data object Camera : ImportStep()
    /** 画像を開いて盤を探している */
    data class Loading(val uri: Uri) : ImportStep()
    /** 枠を盤に合わせている */
    class Corners(val bitmap: Bitmap, val found: FoundBoard, val fromCamera: Boolean) : ImportStep()
    /** 読み取った石を確かめて直している */
    class Check(val read: ReadBoard, val source: Corners, val crop: Bitmap?) : ImportStep()
}

/** 画像からの局面の読み込み (カメラ → 枠合わせ → 確かめて直す)。画面全体に出す */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PositionImport(step: ImportStep, komiFor: (Int) -> Double, onStep: (ImportStep?) -> Unit, onError: (Int) -> Unit, onDone: (GoGame, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember { mutableFloatStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    val reader = remember { lazy { StoneReader(context.assets.open("stone_cnn.weights")) } }
    when (step) {
        ImportStep.Camera -> {
            BackHandler { onStep(null) }
            CameraBoardScreen(
                onCaptured = { bmp, found -> onStep(ImportStep.Corners(bmp, found, fromCamera = true)) },
                onCancel = { onStep(null) },
                zoom = zoom, onZoomChanged = { zoom = it },
            )
        }
        is ImportStep.Loading -> {
            BackHandler { onStep(null) }
            LaunchedEffect(step.uri) {
                val r = withContext(Dispatchers.Default) {
                    loadBoardImage(context, step.uri)?.let { bmp ->
                        val t0 = SystemClock.elapsedRealtime()
                        val found = BoardLocator.find(bmp.toPixelImage())
                        Log.d("GoAI", "board ${found?.size} score ${found?.score} in ${SystemClock.elapsedRealtime() - t0} ms")
                        ImportStep.Corners(
                            bmp, found ?: FoundBoard(BoardLocator.fallback(bmp.width, bmp.height), 19, 0f),
                            fromCamera = false,
                        )
                    }
                }
                if (r == null) onError(R.string.import_failed)
                onStep(r)
            }
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        LoadingIndicator(Modifier.size(64.dp))
                        Text(stringResource(R.string.searching_board))
                    }
                }
            }
        }
        is ImportStep.Corners -> {
            val cancel = { onStep(if (step.fromCamera) ImportStep.Camera else null) }
            BackHandler(enabled = !busy) { cancel() }
            BoardImportScreen(step.bitmap, step.found, busy, onCancel = cancel, onRecognize = { found ->
                busy = true
                scope.launch {
                    val source = ImportStep.Corners(step.bitmap, found, step.fromCamera)
                    val next = withContext(Dispatchers.Default) {
                        reader.value.read(step.bitmap.toPixelImage(), found.corners, found.size)
                            ?.let { ImportStep.Check(it, source, ImportImageCrop.crop(step.bitmap, found.corners, found.size)) }
                    }
                    busy = false
                    if (next == null) onError(R.string.import_failed) else onStep(next)
                }
            })
        }
        is ImportStep.Check -> {
            BackHandler { onStep(step.source) }
            PositionCheckScreen(step, komiFor(step.read.board.size), onBack = { onStep(step.source) }, onError = onError, onDone = onDone)
        }
    }
}

/**
 * 読み取った石を確かめて直す画面。交点をタップするたびに 空き → 黒 → 白 と変わる。
 * 手番と、それまでのアゲハマの差 (石の数と手番からの推定)、こみ (盤からは分からない) も決める
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PositionCheckScreen(
    step: ImportStep.Check, initialKomi: Double, onBack: () -> Unit, onError: (Int) -> Unit, onDone: (GoGame, Double) -> Unit,
) {
    var board by remember(step) { mutableStateOf(step.read.board) }
    var unsure by remember(step) { mutableStateOf(step.read.unsure) }
    // 置石の数。アゲハマの差の推定に使う (星がすべて黒で、その分だけ黒が多ければ置き碁とみなす)
    var handicap by remember(step) { mutableIntStateOf(GoGame.guessHandicap(board)) }
    var toPlay by remember(step) {
        mutableStateOf(GoGame.guessToPlay(board, handicap))
    }
    // 手で直したアゲハマの差。null なら推定のまま (石や手番を直すと推定も変わる)
    var manual by remember(step) { mutableStateOf<Int?>(null) }
    // 黒白が同じだけ取っている分。盤からは分からないので 0 (= 差に合う一番小さいアゲハマ) から始める
    var each by remember(step) { mutableIntStateOf(0) }
    // 手で直したこみ。null なら標準のまま (置き碁では 0.5)
    var manualKomi by remember(step) { mutableStateOf<Double?>(null) }
    val komi = manualKomi ?: if (handicap > 0) 0.5 else initialKomi
    var showImage by remember(step) { mutableStateOf(true) }
    // 盤の場所。元の画像の小窓を、はじめは盤の上に置くため
    var layer by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var boardRect by remember { mutableStateOf<Rect?>(null) }
    val captures = manual ?: GoGame.estimateCaptures(board, toPlay, handicap)
    val byBlack = each + captures.coerceAtLeast(0); val byWhite = each + (-captures).coerceAtLeast(0)
    fun setCaptures(black: Int, white: Int) { each = minOf(black, white); manual = black - white }
    val game = remember(board, toPlay, captures, each) {
        GoGame(board.size, board.points(Stone.BLACK), board.points(Stone.WHITE), toPlay, captures, each)
    }
    val mark = MaterialTheme.colorScheme.tertiary; val onMark = MaterialTheme.colorScheme.onTertiary
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().onGloballyPositioned { layer = it }) {
            val boardView: @Composable (Modifier) -> Unit = { m ->
                GoBoardView(
                    game = game,
                    onTap = { x, y ->
                        board = when (board[x, y]) {
                            Stone.EMPTY -> board.withStone(x, y, Stone.BLACK)
                            Stone.BLACK -> board.withStone(x, y, Stone.WHITE)
                            Stone.WHITE -> board.withoutStones(listOf(x to y))
                        }
                        unsure = unsure - (x to y)
                    },
                    modifier = m,
                    // 読みに自信のない点には「?」を付ける
                    candidates = unsure.map { (x, y) -> BoardCandidate(Move.Play(x, y), mark, onMark, "?") },
                    candidateAlpha = 0.7f,
                )
            }
            val controls: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.position_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in listOf(Stone.BLACK, Stone.WHITE)) {
                            ToggleButton(checked = toPlay == c, onCheckedChange = { toPlay = c }) {
                                StoneIcon(c, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (c == Stone.BLACK) R.string.position_black_to_play else R.string.position_white_to_play), maxLines = 1)
                            }
                        }
                        if (step.crop != null) ToggleButton(checked = showImage, onCheckedChange = { showImage = it }) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.position_show_image), maxLines = 1)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val name = stringResource(R.string.handicap)
                        Text(
                            "$name: " + if (handicap == 0) stringResource(R.string.handicap_none) else "$handicap",
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                        )
                        // 1 子はないので、なし の次は 2
                        FilledTonalIconButton(onClick = { handicap = if (handicap <= 2) 0 else handicap - 1 }, enabled = handicap > 0) { Icon(Icons.Filled.Remove, "$name −") }
                        FilledTonalIconButton(onClick = { handicap = if (handicap == 0) 2 else handicap + 1 }, enabled = handicap < 9) { Icon(Icons.Filled.Add, "$name +") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    captures > 0 -> stringResource(R.string.position_captures_black, captures)
                                    captures < 0 -> stringResource(R.string.position_captures_white, -captures)
                                    else -> stringResource(R.string.position_captures_even)
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                stringResource(if (manual == null) R.string.position_captures_estimated else R.string.position_captures_note),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // 白のアゲハマを増やす / 黒のアゲハマを増やす
                        FilledTonalIconButton(onClick = { manual = captures - 1 }) { Icon(Icons.Filled.Remove, stringResource(R.string.position_captures_more_white)) }
                        FilledTonalIconButton(onClick = { manual = captures + 1 }) { Icon(Icons.Filled.Add, stringResource(R.string.position_captures_more_black)) }
                    }
                    // 黒と白それぞれのアゲハマ。直すと上の差も変わる
                    for (c in listOf(Stone.BLACK, Stone.WHITE)) {
                        val n = if (c == Stone.BLACK) byBlack else byWhite
                        val name = stringResource(if (c == Stone.BLACK) R.string.position_captures_more_black else R.string.position_captures_more_white)
                        fun set(v: Int) = if (c == Stone.BLACK) setCaptures(v, byWhite) else setCaptures(byBlack, v)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StoneIcon(c, Modifier.size(20.dp))
                            Text(
                                stringResource(if (c == Stone.BLACK) R.string.position_captures_by_black else R.string.position_captures_by_white, n),
                                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(onClick = { set(n - 1) }, enabled = n > 0) { Icon(Icons.Filled.Remove, "$name −1") }
                            FilledTonalIconButton(onClick = { set(n + 1) }) { Icon(Icons.Filled.Add, "$name +1") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.position_komi, komi.toString()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        FilledTonalIconButton(onClick = { manualKomi = komi - 0.5 }, enabled = komi > -MAX_KOMI) { Icon(Icons.Filled.Remove, stringResource(R.string.position_komi_less)) }
                        FilledTonalIconButton(onClick = { manualKomi = komi + 0.5 }, enabled = komi < MAX_KOMI) { Icon(Icons.Filled.Add, stringResource(R.string.position_komi_more)) }
                    }
                }
            }
            // 操作欄をスクロールしていても見えるよう、下に固定する
            val actions: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).height(56.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.position_back), maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val dead = board.stonesWithoutLiberties()
                                if (dead.isEmpty()) onDone(game, komi)
                                else { unsure = unsure + dead; onError(R.string.position_no_liberties) }
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.position_done), maxLines = 1)
                        }
                    }
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
                val aspect = 1f / BOARD_CELL_ASPECT
                if (panelAtSide(maxWidth, maxHeight, aspect, sideWidth = 336.dp, bottomHeight = minOf(430.dp, maxHeight * 0.5f))) {
                    val boardWidth = minOf(maxWidth - 336.dp, maxHeight * aspect)
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        boardView(Modifier.width(boardWidth).onGloballyPositioned { c -> layer?.let { boardRect = it.localBoundingBoxOf(c, clipBounds = false) } })
                        Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ScrollColumnWithMore(Modifier.weight(1f, fill = false)) { controls() }
                            actions()
                        }
                    }
                } else {
                    // 盤は動かさず、入りきらない操作欄だけをスクロールさせる。低い画面でも盤は高さの半分くらいまで使う
                    val boardWidth = minOf(maxWidth, maxOf(maxHeight - 430.dp, maxHeight * 0.5f) * aspect)
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        boardView(Modifier.width(boardWidth).onGloballyPositioned { c -> layer?.let { boardRect = it.localBoundingBoxOf(c, clipBounds = false) } })
                        Column(Modifier.weight(1f).widthIn(max = 600.dp).padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ScrollColumnWithMore(Modifier.weight(1f, fill = false)) { controls() }
                            actions()
                        }
                    }
                }
            }
            val rect = boardRect
            if (showImage && step.crop != null && rect != null) ImportImageOverlay(step.crop, rect, onClose = { showImage = false }, modifier = Modifier.fillMaxSize())
        }
    }
}
