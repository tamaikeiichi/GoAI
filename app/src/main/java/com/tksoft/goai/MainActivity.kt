package com.tksoft.goai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tksoft.goai.ui.theme.GoAITheme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        vm.onAppForeground()
    }

    override fun onStop() {
        // ホームに戻ったときなどは解析を止める (画面に戻ったら onStart で再開する)
        vm.onAppBackground()
        vm.saveKifu()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // エッジ ツー エッジ表示。androidx の enableEdgeToEdge() は旧バージョン向けに非推奨 API
        // (Window.setStatusBarColor 等) を呼び Play Console で警告されるため、バーの色・カットアウトは
        // テーマ (res/values*/themes.xml) で指定し、ここではレイアウトとアイコンの明暗だけを設定する
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val isNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }
        // 「共有」や SGF ファイルを開く操作で起動されたとき (画面の回転などで作り直したときは読み直さない)
        if (savedInstanceState == null) receiveKifu(intent)
        setContent {
            GoAITheme {
                var showAbout by rememberSaveable { mutableStateOf(false) }
                if (showAbout) {
                    BackHandler { showAbout = false }
                    AboutScreen(onBack = { showAbout = false })
                } else {
                    GameScreen(onAbout = { showAbout = true })
                }
            }
        }
    }

    // launchMode が singleTask なので、起動中に「共有」されたときはここに来る
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveKifu(intent)
    }

    /** 他のアプリの「共有」(SGF のテキストかファイル) や、SGF ファイルを開く操作で受け取った棋譜を読み込む */
    private fun receiveKifu(intent: Intent) {
        // 最近使ったアプリから開き直したときや、アプリを更新したあとに Android が作り直したときは、
        // 前の「共有」のインテントがもう一度来るので読まない (中身が空のこともある)
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> return
        }
        // 盤の写真やスクショなら、局面を読み取る画面へ
        if (uri != null && (intent.type ?: contentResolver.getType(uri))?.startsWith("image/") == true) {
            setIntent(Intent(Intent.ACTION_MAIN).setClass(this, MainActivity::class.java))
            vm.sharedImage = uri
            return
        }
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (uri == null && sharedText.isNullOrBlank()) return
        // 一度読んだら、アクティビティを作り直しても同じ棋譜をもう一度読まないよう、ふつうの起動のインテントにしておく
        setIntent(Intent(Intent.ACTION_MAIN).setClass(this, MainActivity::class.java))
        lifecycleScope.launch {
            val text = uri?.let { u ->
                withContext(Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(u)?.use { SgfParser.decode(it.readBytes()) } }.getOrNull()
                }
            } ?: sharedText
            // ブラウザでページやダウンロードのリンクを「共有」すると URL だけが来るので、その URL から取ってくる
            val sgf = if (text != null && SgfParser.looksLikeSgf(text)) text
                else SgfDownloader.findUrl(text)?.let { url -> withContext(Dispatchers.IO) { SgfDownloader.download(url) } }
            if (sgf == null) {
                vm.message = getString(R.string.shared_not_sgf)
                return@launch
            }
            vm.loadSgf(sgf)
        }
    }
}

@Composable
fun GameScreen(onAbout: () -> Unit, vm: GameViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var showOgsWatch by rememberSaveable { mutableStateOf(false) }
    // メニューを開いたら OGS にログインしているかを確かめる (「OGS の棋譜」を出すため)
    LaunchedEffect(showMenu) { if (showMenu) vm.refreshOgsUser() }
    var editingName by rememberSaveable { mutableStateOf<Stone?>(null) }
    var showOgsSettings by rememberSaveable { mutableStateOf(false) }
    var confirmOgsResign by rememberSaveable { mutableStateOf(false) }
    // 横長レイアウトで盤を最大化しているか (bottomBar と読み筋カードを隠し、盤の上に1行だけ置く)
    var maximized by rememberSaveable { mutableStateOf(false) }
    // OGS の対局中にチャット欄をタップすると、下部バーを隠してチャット欄を大きくする (もう一度タップで戻す)
    var chatExpanded by rememberSaveable { mutableStateOf(false) }
    // 画面 (ダイアログ・最大化など) が変わったら、入りきらない文字をまた流す
    LaunchedEffect(showSettings, showHistory, showMenu, vm.ogsShowProfile, showOgsWatch, editingName, showOgsSettings, maximized, chatExpanded) {
        ScreenChanges.changed()
    }
    // ほかのアプリから戻ったときも
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ScreenChanges.changed() }
    // 対局中・観戦中は、チャット欄を残りの高さいっぱいに出す (AI が使えないので読み筋カードは出ない)。
    // 終わった対局のチャットとレビューのチャットは、下に読み筋カードを続けて一緒にスクロールする
    val liveChat = vm.ogsGame != null
    val afterChat = !liveChat && (vm.ogsChatGame != null || vm.ogsReview != null)
    LaunchedEffect(liveChat) { if (!liveChat) chatExpanded = false }
    // 下部バーの高さ (隠しても盤の大きさを変えないため、出ていたときの高さを覚えておく)
    var bottomBarHeight by remember { mutableStateOf(0.dp) }
    val barDensity = LocalDensity.current
    val toggleChat = { chatExpanded = !chatExpanded }
    // レイアウトは3種類 (ShogiGUI と同じ):
    //  portrait  … 縦長。上から盤・対局者・読み筋カード、形勢グラフとボタンは下部バー (スマホ、タブレットの縦向き)
    //  square    … ほぼ正方形。盤の右の列に対局者と読み筋カード、形勢グラフとボタンは下部バー (Fold を開いたとき)
    //  landscape … 横長。左に盤を画面の高さいっぱいに置き、右の列に対局者・読み筋カード・形勢グラフ・ボタン (タブレットの横向き)
    // 幅 840dp 以上で横に並べる列を使い、そのうち幅が高さの 1.4 倍以上なら landscape にする
    // (正方形に近い画面で landscape にすると右の列が狭くなりすぎる)
    val layout = LocalConfiguration.current.let { conf ->
        when {
            conf.screenWidthDp < 840 -> ScreenLayout.PORTRAIT
            conf.screenWidthDp >= conf.screenHeightDp * 1.4f -> ScreenLayout.LANDSCAPE
            else -> ScreenLayout.SQUARE
        }
    }
    val isWide = layout != ScreenLayout.PORTRAIT
    // 最大化できるのは正方形の画面だけ。横長の画面はもともと盤が画面の高さいっぱいなので、最大化しても盤は大きくならない
    val canMaximize = layout == ScreenLayout.SQUARE
    val showMaximized = maximized && canMaximize
    // landscape では形勢グラフとボタンを下部バーではなく右の列の下に置き、盤を画面の高さいっぱいに大きくする
    val sidePanel = layout == ScreenLayout.LANDSCAPE && !showMaximized
    // 下部バーを使うレイアウトで、チャット欄を大きくしているあいだは下部バーを隠す
    val hideBottomBar = chatExpanded && liveChat && !sidePanel && !showMaximized
    // 観戦中に左端からスワイプ (戻る) したら、観戦をやめて観戦の一覧に戻る。
    // 最大化やメニューの戻るは後に置いてあるので、そちらが先に効く
    // 観戦していた対局が終わったり観戦をやめたりした後も、その棋譜を出しているあいだは一覧に戻れる
    BackHandler(enabled = vm.canReturnToWatchList) {
        vm.stopWatchingOgs()
        showOgsWatch = true
    }
    BackHandler(enabled = showMaximized) { maximized = false }
    val coroutineScope = rememberCoroutineScope()
    var kifuIoMessage by remember { mutableStateOf<String?>(null) }
    val exportKifuLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val count = withContext(Dispatchers.IO) { KifuHistoryManager.exportAllToUri(context, uri) }
                kifuIoMessage = context.getString(R.string.kifu_export_success, count)
            }
        }
    }
    // 取り込み中なら、これまでに読んだ棋譜の数 (数千局の圧縮ファイルやフォルダでは時間がかかるので進み具合を出す)
    var importProgress by remember { mutableStateOf<Int?>(null) }
    fun runImport(block: ((Int) -> Unit) -> KifuHistoryManager.KifuImportResult) {
        importProgress = 0
        coroutineScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { block { n -> importProgress = n } }
            } finally {
                importProgress = null
            }
            kifuIoMessage = buildString {
                append(context.getString(R.string.kifu_import_success, result.imported))
                if (result.skipped > 0) append(context.getString(R.string.kifu_import_skipped_suffix, result.skipped))
                if (result.overflow > 0) append(context.getString(R.string.kifu_import_overflow_suffix, result.overflow))
            }
        }
    }
    val importKifuLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) runImport { onProgress -> KifuHistoryManager.importFromUris(context, uris, onProgress) }
    }
    // Android の選択画面はファイル用とフォルダ用が別なので、インポートは1つの項目にして、どちらを選ぶかだけ聞く
    var showImportChooser by rememberSaveable { mutableStateOf(false) }
    val importKifuFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) runImport { onProgress -> KifuHistoryManager.importFromTree(context, uri, onProgress) }
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    // 写真・スクショ・カメラからの局面の読み込み
    val pickImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importStep = ImportStep.Loading(uri)
    }
    LaunchedEffect(vm.sharedImage) {
        vm.sharedImage?.let {
            vm.sharedImage = null
            showMenu = false
            if (vm.ogsGame != null) vm.message = context.getString(R.string.ogs_no_ai_during_game)
            else vm.importStep = ImportStep.Loading(it)
        }
    }

    // 形勢グラフとボタンの行。下部バーか、横長の画面では右の列の下に置く
    val controls: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            // OGS の対局中は、どのレイアウトでも形勢グラフと矢印を出さない (手順を動かせず、AI の形勢も出さないので)。
            // 縦長の画面では、空いた所にチャット欄を盤の下に広げる
            if (vm.ogsGame == null) KifuTreeSection(
                vm.currentNode, vm.currentPath,
                moveTime = KifuTime.consumed(vm.currentNode, vm.timeSettings)?.let { KifuTime.format(it) },
                // OGS の対局中は手順を動かさない (最新の局面でないと打てないので)
                navEnabled = vm.ogsGame == null,
            ) { vm.goTo(it) }
            if (vm.ogsGame == null) Spacer(modifier = Modifier.height(8.dp))
            BottomButtons(vm, onResign = { confirmOgsResign = true })
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!showMaximized && !sidePanel && !hideBottomBar) Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                        .onSizeChanged { bottomBarHeight = with(barDensity) { it.height.toDp() } }
                ) {
                    Box(modifier = Modifier.navigationBarsPadding()) { controls() }
                }
            }
        ) { innerPadding ->
            if (showMaximized) {
                // 最大化: 1行目にメニュー・両対局者 (名前とアゲハマ)・元に戻すボタン、その下に盤を残りの高さいっぱいに置く
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(8.dp)) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1行目の高さは中身 (名前とアゲハマの2行) に合わせる。文字を大きくしていても欠けないように
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            MenuButton { showMenu = true }
                            // 対局者は残りの幅に収め、名前が長ければ省略する。
                            // 収めないと右端のボタンが押しつぶされて小さくなる
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                PlayerChip(vm, Stone.BLACK, Modifier.weight(1f, fill = false)) { editingName = it }
                                PlayerChip(vm, Stone.WHITE, Modifier.weight(1f, fill = false)) { editingName = it }
                            }
                            // bottomBar の形勢グラフの左右にある矢印と同じ、前の手・次の手 (長押しで連続)
                            val path = vm.currentPath
                            val index = path.indexOf(vm.currentNode).coerceAtLeast(0)
                            // OGS の対局中は手順を動かせないので出さない
                            if (vm.ogsGame == null) {
                                NavArrow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.nav_previous), 40.dp, true, index > 0) {
                                    vm.currentPath.let { p -> p.indexOf(vm.currentNode).takeIf { it > 0 }?.let { vm.goTo(p[it - 1]) } }
                                }
                                NavArrow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.nav_next), 40.dp, true, index < path.size - 1) {
                                    vm.currentPath.let { p -> p.indexOf(vm.currentNode).takeIf { it in 0 until p.size - 1 }?.let { vm.goTo(p[it + 1]) } }
                                }
                            }
                            IconButton(onClick = { maximized = false }) {
                                Icon(Icons.Filled.FullscreenExit, stringResource(R.string.restore_board))
                            }
                        }
                        // 盤は1行目の残りの高さに収める
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            val boardWidth = minOf(maxWidth, maxHeight / BOARD_CELL_ASPECT).coerceAtLeast(0.dp)
                            Board(vm, Modifier.width(boardWidth))
                        }
                    }
                }
            } else if (isWide) {
                // 盤をなるべく大きくするため、左からメニューボタン・盤・(対局者名・読み筋カード・対局者名) の3列にする
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize()
                        // カードも盤も無い所をタップしたら、読み筋を見ていれば本譜に戻る
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.leavePv() }
                        .padding(innerPadding)
                        // 盤をなるべく大きくするが、bottomBar とは少し離す
                        .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
                ) {
                    val gap = 8.dp
                    val menuWidth = 48.dp
                    // 右の列の幅は最低これだけ (形勢グラフとボタンも置くときはそれらが使える幅) 取り、残りを盤にする。
                    // 盤は縦長なので高さからも幅を決める
                    val minSideWidth = if (sidePanel) 400.dp else 180.dp
                    // 下部バーを隠しているあいだも、盤は出ていたときの大きさのままにする
                    val hiddenBar = if (hideBottomBar) (bottomBarHeight - innerPadding.calculateBottomPadding()).coerceAtLeast(0.dp) else 0.dp
                    val boardWidth = minOf(maxWidth - menuWidth - minSideWidth - gap * 2, (maxHeight - hiddenBar) / BOARD_CELL_ASPECT)
                        .coerceAtLeast(0.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        // メニューボタンの列の下 (盤の左下) に、使っているルールを小さく書く
                        Column(Modifier.width(menuWidth).fillMaxHeight()) {
                            MenuButton(Modifier.padding(top = 4.dp)) { showMenu = true }
                            Spacer(Modifier.weight(1f))
                            RulesLabel(vm, Modifier.fillMaxWidth(), narrow = true)
                        }
                        Board(vm, Modifier.width(boardWidth))
                        // チャット欄に書くとき、右の列をキーボードの上に収める
                        Column(modifier = Modifier.weight(1f).fillMaxHeight().imePadding()) {
                            Row(verticalAlignment = Alignment.Top) {
                                Box(modifier = Modifier.weight(1f)) {
                                    PlayerSection(vm, top = true, alignStart = true) { editingName = it }
                                }
                                // 右上の最大化ボタン (正方形の画面のときだけ)
                                if (canMaximize) {
                                    IconButton(onClick = { maximized = true }) {
                                        Icon(Icons.Filled.Fullscreen, stringResource(R.string.maximize_board))
                                    }
                                }
                            }
                            // 正方形に近い画面では、OGS の対局中は両対局者の間 (読み筋カードの所) にチャット欄を置く。
                            // 横長の画面では、OGS の対局中は読み筋カードを出さないので、その高さを下のチャット欄に回す
                            // 終わった対局のチャットも、対局中と同じ所に置く
                            if (sidePanel && liveChat) Spacer(Modifier.height(8.dp))
                            else if (!sidePanel && liveChat) {
                                OgsChat(vm, Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), chatExpanded, toggleChat)
                            } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                // 背の低い画面 (横長) でもチャット欄が見えている所に収まるよう、高さを見える高さまでにする
                                val reviewChatHeight = minOf(OGS_REVIEW_CHAT_HEIGHT_SIDE, maxHeight - 16.dp).coerceAtLeast(OGS_REVIEW_CHAT_MIN_HEIGHT)
                                val cardScroll = rememberScrollState()
                                Column(modifier = Modifier.fillMaxSize().verticalScroll(cardScroll)) {
                                    // 終わった対局のチャット・レビュー中は、チャット欄の下に読み筋カードを続けて一緒にスクロールする
                                    if (afterChat) OgsAfterGameChat(
                                        vm, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(reviewChatHeight)
                                    )
                                    PvCards(vm, compact = true)
                                    PvReplayNote(vm)
                                }
                                // 読み筋カードなどが下に隠れていれば知らせる
                                ScrollMoreButton(cardScroll, Modifier.align(Alignment.BottomCenter))
                            }
                            // 横長の画面では、OGS の対局中は形勢グラフの上、下側の対局者の名前の右にチャット欄を置く
                            if (sidePanel && liveChat) {
                                // 背の低い画面でも、残りの高さいっぱいに伸び縮みする (下のボタンを押し出さない)
                                Row(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(modifier = Modifier.weight(0.42f)) {
                                        PlayerSection(vm, top = false, alignStart = true) { editingName = it }
                                    }
                                    OgsChat(vm, Modifier.weight(0.58f).fillMaxHeight().heightIn(min = OGS_CHAT_MIN_HEIGHT_SIDE))
                                }
                            } else PlayerSection(vm, top = false, alignStart = true) { editingName = it }
                            if (sidePanel) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = MaterialTheme.shapes.extraLarge
                                ) { controls() }
                            }
                        }
                    }
                }
            } else BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                // 盤は幅いっぱいにするが、背の低い画面 (横にしたスマホ・分割画面など) では盤が見切れないよう、
                // 上下の対局者表示と bottomBar を除いた高さに収まる大きさまでにする
                val playersHeight = 150.dp
                // 下部バーを隠しているあいだも、盤は出ていたときの大きさのままにする
                val barPadding = if (hideBottomBar) maxOf(bottomBarHeight, innerPadding.calculateBottomPadding())
                else innerPadding.calculateBottomPadding()
                val boardMaxWidth = ((maxHeight - barPadding - playersHeight) / BOARD_CELL_ASPECT)
                    .coerceAtLeast(200.dp)
                var boardBounds by remember { mutableStateOf(Rect.Zero) }
                var menuBounds by remember { mutableStateOf(Rect.Zero) }
                val density = LocalDensity.current
                var boardAreaHeight by remember { mutableStateOf(0.dp) }
                val screenHeight = maxHeight
                // キーボードが出ても盤の大きさは変えず、下に足した余白の分だけスクロールしてチャットの入力欄を見せる
                val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
                val pageScroll = rememberScrollState()
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(pageScroll)
                        // カードも盤も無い所をタップしたら、読み筋を見ていれば本譜に戻る
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.leavePv() },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 盤を少しでも大きくするため、画面の端との余白は狭くする
                    // 盤と対局者の高さを測って、OGS の対局中はその下の残りをチャット欄にする
                    Column(
                        modifier = Modifier.onSizeChanged { boardAreaHeight = with(density) { it.height.toDp() } },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BoardArea(
                            vm, Modifier.widthIn(max = boardMaxWidth).padding(horizontal = 6.dp, vertical = 8.dp),
                            onBoardBounds = { boardBounds = it }, onEditName = { editingName = it },
                        )
                    }
                    if (liveChat) {
                        // OGS の対局中は、読み筋カードの代わりに盤の下の残りの高さいっぱいにチャット欄を置く
                        // 大きくしたときは、隠した下部バーの所まで伸ばす
                        val target = (screenHeight - innerPadding.calculateBottomPadding() - boardAreaHeight - 16.dp)
                            .coerceAtLeast(OGS_CHAT_MIN_HEIGHT_PORTRAIT)
                        val chatHeight by animateDpAsState(target, MotionScheme.expressive().defaultSpatialSpec(), label = "chatHeight")
                        OgsChat(
                            vm, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).height(chatHeight),
                            chatExpanded, toggleChat,
                        )
                    } else Column(modifier = Modifier.padding(8.dp)) {
                        // 終わった対局のチャット・レビュー中は、チャット欄の下に読み筋カードを続ける (画面ごとスクロールする)
                        if (afterChat) {
                            OgsAfterGameChat(vm, Modifier.fillMaxWidth().height(OGS_REVIEW_CHAT_HEIGHT))
                            Spacer(Modifier.height(8.dp))
                        }
                        PvCards(vm)
                    }
                    // bottomBar (とキーボード) に隠れる分をスクロールで見られるようにする
                    Spacer(modifier = Modifier.height(maxOf(innerPadding.calculateBottomPadding(), imeBottom)))
                }
                // 読み筋カードなどが下部バーの下に隠れていれば知らせる (対局中のチャット欄は残りの高さに合わせてあるので出さない)
                if (!liveChat) ScrollMoreButton(
                    pageScroll, Modifier.align(Alignment.BottomCenter).padding(bottom = innerPadding.calculateBottomPadding() + 4.dp),
                )
                // スクロールしても動かないよう、スクロールする列の外に重ねる。盤より上に描くので、重なった所のタップはこちらが受ける
                FloatingMenuButton(
                    overBoard = boardBounds.overlaps(menuBounds),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 4.dp)
                        .onGloballyPositioned { menuBounds = it.boundsInWindow() },
                ) { showMenu = true }
            }
        }

        editingName?.let { PlayerNameDialog(vm, it) { editingName = null } }

        ThinkingOverlay(vm)

        // OGS の対局中に接続が切れたら、つなぎ直しているあいだ画面の上に出す
        val og = vm.ogsGame
        if (og != null && og.phase != OgsPhase.FINISHED && !vm.ogsConnected) {
            OgsReconnectingBanner(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp))
        }


        // Gemini アプリのように、左から画面全体にせり出すメニュー。右上の × か左へのスワイプで閉じる
        AnimatedVisibility(
            visible = showMenu,
            enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { -it },
            exit = slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { -it },
            modifier = Modifier.fillMaxSize()
        ) {
            BackHandler { showMenu = false }
            FullScreenMenu(onClose = { showMenu = false }) {
                val ready = vm.engineStatus == EngineStatus.Ready && !vm.thinking
                // OGS の対局中は、対局に使わない項目 (解析・棋譜の操作・書き出しなど) を薄くして押せなくする
                val free = vm.ogsGame == null
                MenuItem(Icons.Outlined.RestartAlt, text = { Text(stringResource(R.string.menu_reset)) }, enabled = free) {
                    showMenu = false
                    vm.reset()
                }
                // OGS (online-go.com) で人と対局する。ログインしていなければログイン画面、していればすぐ相手を探す
                MenuItem(Icons.Outlined.Public, text = { Text(stringResource(R.string.ogs_play)) }, enabled = free) {
                    showMenu = false
                    vm.onOgsPlay()
                }
                // OGS のボットと対局する (レーティングなし。すぐ始められるので練習や動作の確認に)
                MenuItem(Icons.Outlined.SmartToy, text = { Text(stringResource(R.string.ogs_bots)) }, enabled = free) {
                    showMenu = false
                    vm.onOgsBots()
                }
                // 終わった OGS の対局の棋譜を開いていれば、OGS のレビューで相手と一緒に検討する
                MenuItem(
                    Icons.Outlined.RateReview, text = { Text(stringResource(R.string.ogs_review)) },
                    enabled = free && vm.ogsReview == null && !vm.ogsReviewStarting && vm.ogsReviewableGameId() != null,
                ) {
                    showMenu = false
                    vm.onOgsReview()
                }
                MenuItem(Icons.Outlined.Tune, text = { Text(stringResource(R.string.ogs_match_settings)) }, enabled = free) {
                    showMenu = false
                    showOgsSettings = true
                }
                // OGS で打たれている対局を観戦する (ログインしていなくても見られる)。観戦中は「観戦をやめる」にする
                if (vm.ogsWatching) {
                    MenuItem(Icons.Outlined.VisibilityOff, text = { Text(stringResource(R.string.ogs_stop_watching)) }) {
                        showMenu = false
                        vm.stopWatchingOgs()
                    }
                } else {
                    MenuItem(Icons.Outlined.Visibility, text = { Text(stringResource(R.string.ogs_watch)) }, enabled = free) {
                        showMenu = false
                        showOgsWatch = true
                    }
                }
                // OGS の自分のレーティングの移り変わりと過去の棋譜 (ログインしていなければログイン画面)
                MenuItem(Icons.Outlined.AccountCircle, text = { Text(stringResource(R.string.ogs_profile)) }) {
                    showMenu = false
                    vm.onOgsProfile()
                }
                MenuItem(Icons.Outlined.Settings, text = { Text(stringResource(R.string.menu_settings)) }) {
                    showMenu = false
                    showSettings = true
                }
                // 盤を撮るか、写真やスクショから局面を読み取る
                MenuItem(Icons.Outlined.PhotoCamera, text = { Text(stringResource(R.string.menu_import_camera)) }, enabled = free && !vm.thinking) {
                    showMenu = false
                    vm.importStep = ImportStep.Camera
                }
                MenuItem(Icons.Outlined.Image, text = { Text(stringResource(R.string.menu_import_image)) }, enabled = free && !vm.thinking) {
                    showMenu = false
                    pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                // 解析・全て解析・本譜は bottomBar にもあるが、対局中は bottomBar から消えるので、メニューからいつでも使えるようにする
                MenuItem(
                    { Icon(painterResource(if (vm.analyzing && !vm.autoAnalyzing) R.drawable.stop_circle_24px else R.drawable.network_intelligence_24px), null) },
                    text = { Text(stringResource(if (vm.analyzing && !vm.autoAnalyzing) R.string.menu_stop_analysis else R.string.action_analyze)) },
                    enabled = free,
                ) {
                    showMenu = false
                    vm.onAnalyzeButton()
                }
                MenuItem(
                    { Icon(if (vm.autoAnalyzing) painterResource(R.drawable.stop_circle_24px) else rememberVectorPainter(Icons.Outlined.FastForward), null) },
                    text = { Text(stringResource(if (vm.autoAnalyzing) R.string.menu_stop_analyze_all else R.string.action_analyze_all)) },
                    enabled = free,
                ) {
                    showMenu = false
                    vm.onAutoAnalyzeButton()
                }
                MenuItem({ Icon(painterResource(R.drawable.undo_24px), null) }, text = { Text(stringResource(R.string.menu_main_line)) }, enabled = free) {
                    showMenu = false
                    vm.goToMainLine()
                }
                // 囲碁ではパスが着手の1つなので、盤上に置く手と同じく打てるときだけ
                MenuItem(Icons.Outlined.SkipNext, text = { Text(stringResource(R.string.pass)) }, enabled = vm.canPlay) {
                    showMenu = false
                    vm.pass()
                }
                MenuItem(
                    Icons.AutoMirrored.Outlined.Backspace,
                    text = { Text(stringResource(R.string.menu_delete_last_move)) },
                    enabled = free && vm.canDeleteLastMove,
                ) {
                    showMenu = false
                    vm.deleteLastMove()
                }
                MenuItem(
                    Icons.Outlined.ContentCut,
                    text = { Text(stringResource(R.string.menu_delete_branches)) },
                    enabled = free && vm.canDeleteBranches,
                ) {
                    showMenu = false
                    vm.deleteBranches()
                }
                MenuItem(
                    Icons.Outlined.RestoreFromTrash,
                    text = { Text(stringResource(R.string.menu_undo_delete)) },
                    enabled = free && vm.canUndoDelete,
                ) {
                    showMenu = false
                    vm.undoDelete()
                }
                MenuItem(Icons.Outlined.ContentCopy, text = { Text(stringResource(R.string.menu_copy_sgf)) }, enabled = free) {
                    showMenu = false
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SGF", vm.toSgf()))
                    vm.message = context.getString(R.string.copied)
                }
                MenuItem(Icons.Outlined.Share, text = { Text(stringResource(R.string.menu_share_sgf)) }, enabled = free) {
                    showMenu = false
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/x-go-sgf"
                        putExtra(Intent.EXTRA_TEXT, vm.toSgf())
                        putExtra(Intent.EXTRA_SUBJECT, "GoAI.sgf")
                    }
                    context.startActivity(Intent.createChooser(send, null))
                }
                MenuItem({ MarkIcon(Stone.BLACK) }, text = { Text(stringResource(R.string.menu_play_black)) }, enabled = free) {
                    showMenu = false
                    if (ready) vm.playAs(Stone.BLACK)
                }
                MenuItem({ MarkIcon(Stone.WHITE) }, text = { Text(stringResource(R.string.menu_play_white)) }, enabled = free) {
                    showMenu = false
                    if (ready) vm.playAs(Stone.WHITE)
                }
                MenuItem(Icons.Outlined.Calculate, text = { Text(stringResource(R.string.menu_judge)) }, enabled = free) {
                    showMenu = false
                    vm.judge()
                }
                if (vm.isPlayingGame || vm.ogsGame?.watching == false) {
                    MenuItem(Icons.Outlined.Flag, text = { Text(stringResource(R.string.resign)) }) {
                        showMenu = false
                        // OGS の対局は取り消せないので確かめてから投了する
                        if (vm.ogsGame != null) confirmOgsResign = true else vm.resign()
                    }
                }
                MenuItem(Icons.Outlined.History, text = { Text(stringResource(R.string.menu_history)) }, enabled = free) {
                    showMenu = false
                    showHistory = true
                }
                MenuItem(Icons.Outlined.Upload, text = { Text(stringResource(R.string.menu_export_all_history)) }, enabled = free) {
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.JAPAN).format(Date())
                    exportKifuLauncher.launch("go_kifu_$ts.zip")
                    showMenu = false
                }
                MenuItem(Icons.Outlined.Download, text = { Text(stringResource(R.string.menu_import_history)) }, enabled = free) {
                    showImportChooser = true
                    showMenu = false
                }
                // 盤の最大化 / 解除 (幅のある画面のとき。横長の画面では最大化しても盤が大きくならないので薄くして押せなくする)
                if (isWide) {
                    MenuItem(
                        if (showMaximized) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        text = { Text(stringResource(if (showMaximized) R.string.menu_restore_board else R.string.maximize_board)) },
                        enabled = canMaximize,
                    ) {
                        showMenu = false
                        maximized = !showMaximized
                    }
                }
                MenuItem(Icons.Outlined.Info, text = { Text(stringResource(R.string.about)) }) {
                    showMenu = false
                    onAbout()
                }
            }
        }

        vm.importStep?.let { step ->
            PositionImport(
                step,
                komiFor = vm::komiForPosition,
                onStep = { vm.importStep = it },
                onError = { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() },
                onDone = { start, komi ->
                    vm.importStep = null
                    vm.loadPosition(start, komi)
                },
            )
        }
    }

    if (showSettings) {
        SettingsDialog(
            initial = vm.settings,
            onDismiss = { showSettings = false },
            onSave = {
                showSettings = false
                vm.applySettings(it)
            },
        )
    }

    if (vm.ogsShowLogin) {
        OgsLoginDialog(onPage = vm::onOgsLoginPage, onDismiss = vm::dismissOgsLogin)
    }

    if (vm.ogsSearching) {
        // 開いているあいだ、棋力の幅で待っている人の条件を出すため一覧を受け取る
        DisposableEffect(Unit) {
            vm.watchOgsAvailable()
            onDispose { vm.unwatchOgsAvailable() }
        }
        val waiting = OgsActivityModel(
            vm.ogsAvailable.values, null, vm.ogsUser?.id, vm.ogsUser?.ranking?.takeIf { !it.isNaN() },
            vm.ogsMatchPrefs.lowerRankDiff, vm.ogsMatchPrefs.upperRankDiff,
        ).waitingByCondition()
        OgsSearchDialog(
            prefs = vm.ogsMatchPrefs,
            connected = vm.ogsConnected,
            confirmed = vm.ogsSearchConfirmed,
            sentAt = vm.ogsSearchSentAt,
            startedAt = vm.ogsSearchStartedAt,
            waiting = waiting,
            onChangeSettings = { showOgsSettings = true },
            onCancel = vm::cancelOgsSearch,
        )
    }

    if (vm.ogsShowBots) {
        // 開いているあいだ WebSocket につないでおく (ボットの一覧はつないだときに来る)
        DisposableEffect(Unit) {
            vm.watchOgsAvailable()
            onDispose { vm.unwatchOgsAvailable() }
        }
        OgsBotsDialog(
            bots = vm.ogsBots,
            prefs = vm.ogsMatchPrefs,
            onChallenge = vm::challengeOgsBot,
            onDismiss = vm::dismissOgsBots,
        )
    }
    vm.ogsBotWaiting?.let { OgsBotWaitingDialog(it, onCancel = vm::cancelOgsBotChallenge) }

    // マッチング待ちのポップアップの上にも出せるよう、その後に置く
    if (showOgsSettings) {
        LaunchedEffect(Unit) { vm.refreshOgsUser() }
        // 開いているあいだ、条件のボタンの枠 (待っている人がいれば緑) のため待っている人の一覧を受け取る
        DisposableEffect(Unit) {
            vm.watchOgsAvailable()
            onDispose { vm.unwatchOgsAvailable() }
        }
        OgsMatchSettingsDialog(
            initial = vm.ogsMatchPrefs,
            user = vm.ogsUser,
            available = vm.ogsAvailable.values,
            recent = vm.ogsRecentStats,
            onRankRangeChange = vm::refreshOgsRecentStats,
            onDismiss = { showOgsSettings = false },
            onSave = {
                showOgsSettings = false
                vm.updateOgsMatchPrefs(it)
            },
            onSignOut = {
                showOgsSettings = false
                vm.ogsSignOut()
            },
        )
    }

    if (confirmOgsResign) {
        AlertDialog(
            onDismissRequest = { confirmOgsResign = false },
            icon = { Icon(Icons.Outlined.Flag, null) },
            text = { Text(stringResource(R.string.ogs_resign_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmOgsResign = false; vm.resign() }) { Text(stringResource(R.string.resign)) }
            },
            dismissButton = { TextButton(onClick = { confirmOgsResign = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }

    if (showHistory) {
        HistoryDialog(
            onDismiss = { showHistory = false },
            onOpen = { id, record ->
                showHistory = false
                vm.openHistory(id, record)
            },
        )
    }

    // OGS のプロフィール (レーティングの移り変わりと過去の棋譜)
    if (vm.ogsShowProfile) OgsProfileDialog(vm, onDismiss = vm::dismissOgsProfile)

    if (showOgsWatch) {
        OgsWatchDialog(vm, onDismiss = { showOgsWatch = false })
    }

    vm.judgementPopup?.let { r ->
        AlertDialog(
            onDismissRequest = vm::dismissJudgementPopup,
            text = {
                Column {
                    Text(resultText(r.code), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    // OGS の対局の後は、自分のレーティングの変動 (「1511 → 1523」。計算を待つ間は「1511 → …」)
                    vm.ogsRatingChange?.let { (before, after) ->
                        Text(
                            "$before → ${after ?: "…"}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = vm::dismissJudgementPopup) { Text("OK") } },
        )
    }

    if (showImportChooser) {
        AlertDialog(
            onDismissRequest = { showImportChooser = false },
            icon = { Icon(Icons.Outlined.Download, null) },
            title = { Text(stringResource(R.string.import_chooser_title)) },
            text = { Text(stringResource(R.string.import_chooser_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showImportChooser = false
                    // 形式は中身で見分けるので、どのファイルも選べるようにする
                    importKifuLauncher.launch(arrayOf("*/*"))
                }) {
                    Icon(Icons.Outlined.Description, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_choose_files))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportChooser = false
                    importKifuFolderLauncher.launch(null)
                }) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.import_choose_folder))
                }
            },
        )
    }

    importProgress?.let { n ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.menu_history)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.kifu_import_progress, n))
                }
            },
            confirmButton = {},
        )
    }

    kifuIoMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { kifuIoMessage = null },
            title = { Text(stringResource(R.string.menu_history)) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { kifuIoMessage = null }) { Text("OK") } },
        )
    }
}

/** 過去の棋譜 (ShogiGUI と同じ。検索・開く・ゴミ箱へ入れる/戻す) */
@Composable
private fun HistoryDialog(onDismiss: () -> Unit, onOpen: (String, KifuRecord) -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val historyEntries = remember { mutableStateListOf<KifuHistoryEntry>() }
    var searchQuery by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { KifuHistoryManager.loadIndex(context) }
        historyEntries.clear()
        historyEntries.addAll(loaded)
    }
    val filteredEntries by remember {
        derivedStateOf {
            // 日本語キーボードで入れた全角の英数字 (ｂ１０) でも半角の名前・日付に当たるよう、NFKC でそろえて比べる
            fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC)
            val q = norm(searchQuery.trim())
            if (q.isBlank()) historyEntries.toList()
            else historyEntries.filter { e ->
                norm(e.blackName).contains(q, ignoreCase = true) ||
                    norm(e.whiteName).contains(q, ignoreCase = true) ||
                    e.displayDate.contains(q)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 検索したときは、見つかった棋譜をまとめてゴミ箱に入れる / 戻すボタンを右に出す
                // (1件ずつと同じくゴミ箱に入れるだけで、24時間以内なら戻せる)
                val searching = searchQuery.isNotBlank()
                val activeMatches = if (searching) filteredEntries.filter { it.deletedAt == null } else emptyList()
                val deletedMatches = if (searching) filteredEntries.filter { it.deletedAt != null } else emptyList()
                fun setAllDeleted(targets: List<KifuHistoryEntry>, deleted: Boolean) {
                    val ids = targets.mapTo(HashSet()) { it.id }
                    val now = System.currentTimeMillis()
                    for (i in historyEntries.indices) {
                        val e = historyEntries[i]
                        if (e.id in ids) historyEntries[i] = e.copy(deletedAt = if (deleted) now else null)
                    }
                    android.widget.Toast.makeText(
                        context,
                        context.getString(
                            if (deleted) R.string.history_bulk_deleted_toast else R.string.history_bulk_restored_toast,
                            ids.size,
                        ),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    coroutineScope.launch(Dispatchers.IO) { KifuHistoryManager.setDeleted(context, ids, deleted) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.history_search_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large
                    )
                    if (activeMatches.isNotEmpty()) {
                        IconButton(onClick = { setAllDeleted(activeMatches, true) }) {
                            Icon(painterResource(R.drawable.delete_24px), stringResource(R.string.history_delete_all_matches))
                        }
                    }
                    if (deletedMatches.isNotEmpty()) {
                        IconButton(onClick = { setAllDeleted(deletedMatches, false) }) {
                            Icon(painterResource(R.drawable.undo_24px), stringResource(R.string.history_restore_all_matches))
                        }
                    }
                }
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (historyEntries.isEmpty()) stringResource(R.string.history_empty_no_games)
                            else stringResource(R.string.history_empty_no_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        // 背の低い画面 (横にしたスマホなど) では、検索欄などを残して残りの高さに収める
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            val isDeleted = entry.deletedAt != null
                            Surface(
                                // ゴミ箱に入れた棋譜は開けない（戻してから開く）
                                enabled = !isDeleted,
                                onClick = {
                                    coroutineScope.launch {
                                        val record = withContext(Dispatchers.IO) {
                                            KifuHistoryManager.bumpToTop(context, entry.id)
                                            KifuHistoryManager.loadKifu(context, entry.id)
                                        }
                                        if (record != null) onOpen(entry.id, record)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .alpha(if (isDeleted) 0.38f else 1f)
                                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Row(Modifier.weight(0.5f), verticalAlignment = Alignment.CenterVertically) {
                                                StoneIcon(Stone.BLACK, Modifier.size(14.dp))
                                                Text(
                                                    " ${playerName(entry.blackName, Stone.BLACK)}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Row(Modifier.weight(0.5f), verticalAlignment = Alignment.CenterVertically) {
                                                StoneIcon(Stone.WHITE, Modifier.size(14.dp))
                                                Text(
                                                    " ${playerName(entry.whiteName, Stone.WHITE)}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Bottom
                                        ) {
                                            Text(
                                                entry.displayDate,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (entry.size > 0) {
                                                Text(
                                                    stringResource(R.string.ogs_games_size, entry.size),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (entry.moveCount > 0) {
                                                Text(
                                                    stringResource(R.string.history_move_count, entry.moveCount),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (entry.gameResult.isNotEmpty()) {
                                                Text(
                                                    resultText(entry.gameResult),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    // 削除はゴミ箱に入れるだけで、24時間以内なら戻せる
                                    IconButton(onClick = {
                                        val idx = historyEntries.indexOfFirst { it.id == entry.id }
                                        if (idx >= 0) historyEntries[idx] = entry.copy(
                                            deletedAt = if (isDeleted) null else System.currentTimeMillis()
                                        )
                                        if (!isDeleted) {
                                            android.widget.Toast.makeText(
                                                context, R.string.history_deleted_toast, android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        coroutineScope.launch(Dispatchers.IO) {
                                            KifuHistoryManager.setDeleted(context, entry.id, !isDeleted)
                                        }
                                    }) {
                                        if (isDeleted) Icon(painterResource(R.drawable.undo_24px), stringResource(R.string.history_restore))
                                        else Icon(painterResource(R.drawable.delete_24px), stringResource(R.string.history_delete))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }
}

/**
 * OGS で打たれている対局の一覧 (強い対局者の順)。今の局面を小さな盤で並べ、選ぶと観戦を始める。
 * 局面は画面に出ている対局の分だけ OGS から受け取り、手が打たれると盤も進む。
 * 上の切り替えで盤の大きさを絞れる。この画面は M3 Expressive の部品と動きで作る
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OgsWatchDialog(vm: GameViewModel, onDismiss: () -> Unit) {
    val games = remember { mutableStateListOf<OgsLiveGame>() }
    // 出す盤の大きさ (複数選べる。どれか1つは選ぶ)
    // 盤の大きさと並べ替えは覚えておき、次に一覧を開いたときも同じにする
    var sizeFilter by rememberSaveable { mutableStateOf(vm.ogsWatchSizes) }
    // 手数・レーティングでの並べ替え。OGS の一覧は決まった順にしか並べられないので、並べ替えるときは全部読んでから並べる
    var sortName by rememberSaveable { mutableStateOf(vm.ogsWatchSort) }
    val sort = OgsWatchSort.entries.firstOrNull { it.name == sortName } ?: OgsWatchSort.NONE
    LaunchedEffect(sizeFilter, sortName) {
        vm.ogsWatchSizes = sizeFilter
        vm.ogsWatchSort = sortName
    }
    var next by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    val coroutineScope = rememberCoroutineScope()
    fun loadMore() {
        if (loading || !hasNext) return
        loading = true
        error = null
        val sizes = sizeFilter
        loadJob = coroutineScope.launch {
            try {
                val (list, more) = vm.fetchOgsLiveGames(next, sizes)
                // このアプリで扱えない大きさの盤は出さない
                games.addAll(list.filter { g -> g.loadable && games.none { it.id == g.id } })
                next += OGS_LIVE_PAGE
                hasNext = more
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }
    /** 盤の大きさを変えたら、読み込み途中のものを捨てて最初から読み直す */
    fun selectSizes(sizes: Set<Int>) {
        if (sizes == sizeFilter || sizes.isEmpty()) return
        loadJob?.cancel()
        loading = false
        sizeFilter = sizes
        games.clear()
        next = 0
        hasNext = true
        error = null
        loadMore()
    }
    // 並べ替えを変えたら、一覧の一番上に戻る
    val gridState = rememberLazyGridState()
    var lastSort by remember { mutableStateOf(sort) }
    LaunchedEffect(sort) {
        if (sort != lastSort) {
            lastSort = sort
            gridState.scrollToItem(0)
        }
    }
    val shown = when (sort) {
        OgsWatchSort.NONE -> games
        OgsWatchSort.MOVES_ASCENDING -> games.sortedBy { it.moveNumber }
        OgsWatchSort.MOVES_DESCENDING -> games.sortedByDescending { it.moveNumber }
        // レーティングの分からない対局は後ろに置く
        OgsWatchSort.RATING_DESCENDING -> games.sortedWith(compareBy(nullsLast()) { g -> g.higherRating?.let { -it } })
        OgsWatchSort.RATING_ASCENDING -> games.sortedWith(compareBy(nullsLast()) { g -> g.lowerRating })
    }
    // 盤の大きさごとの対局の数。対局の無い大きさのボタンは押せなくする (分かるまでは押せる)
    var counts by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    DisposableEffect(Unit) { onDispose { vm.closeOgsWatchList() } }
    LaunchedEffect(Unit) { loadMore() }
    LaunchedEffect(Unit) {
        while (true) {
            try {
                counts = vm.fetchOgsLiveCounts()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            delay(OGS_LIVE_COUNT_INTERVAL_MS)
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
                Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    OgsWatchHeader(
                        sizeFilter = { fill, modifier -> OgsSizeFilter(sizeFilter, counts, ::selectSizes, modifier, fill) },
                        sortButtons = { fill, modifier ->
                            // 並べ替えのボタン。盤の大きさのボタンと同じ、つながったボタン (選んでいるほうが丸くなる)
                            Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                                OgsSortButton(
                                    sort, OgsWatchSort.MOVES, onClick = { sortName = sort.next(OgsWatchSort.MOVES).name },
                                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                                    fill = fill,
                                    modifier = if (fill) Modifier.weight(1f) else Modifier,
                                )
                                OgsSortButton(
                                    sort, OgsWatchSort.RATING, onClick = { sortName = sort.next(OgsWatchSort.RATING).name },
                                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                    fill = fill,
                                    modifier = if (fill) Modifier.weight(1f) else Modifier,
                                )
                            }
                        },
                        closeButton = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) } },
                    )
                    if (games.isEmpty() && !loading) {
                        Text(
                            error?.let { stringResource(R.string.ogs_network_error, it) } ?: stringResource(R.string.ogs_watch_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(shown, key = { it.id }) { g ->
                            OgsWatchCard(vm, g, Modifier.animateItem(), onClick = { onDismiss(); vm.watchOgsGame(g.id) })
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            // 一覧の終わりまでスクロールしたら (この欄が画面に出たら)、続きを自動で読む。
                            // 読めなかったときだけ「さらに読み込む」を出して、押して読み直せるようにする
                            LaunchedEffect(next, error, sizeFilter) {
                                if (hasNext && error == null && games.isNotEmpty()) loadMore()
                            }
                            // 手数で並べるときは、一覧の終わりまで続けて読む (途中までで並べると順番が変わってしまう)
                            LaunchedEffect(next, error, sizeFilter, sort) {
                                if (sort != OgsWatchSort.NONE && hasNext && error == null) loadMore()
                            }
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                when {
                                    loading -> LoadingIndicator(Modifier.size(48.dp))
                                    hasNext && error != null && games.isNotEmpty() ->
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

/**
 * 観戦の一覧の並べ替え (一度に1つ)。手数のボタンは 少ない順 → 多い順 → なし、
 * レーティングのボタンは 高いほうの対局者で高い順 → 低いほうの対局者で低い順 → なし と切り替わる
 */
private enum class OgsWatchSort {
    NONE, MOVES_ASCENDING, MOVES_DESCENDING, RATING_DESCENDING, RATING_ASCENDING;

    /** 並べ替えに使うもの (ボタン1つ分) */
    enum class Key { MOVES, RATING }

    val key: Key? get() = when (this) {
        NONE -> null
        MOVES_ASCENDING, MOVES_DESCENDING -> Key.MOVES
        RATING_DESCENDING, RATING_ASCENDING -> Key.RATING
    }

    /** key のボタンを押したときの次の並べ替え。ほかのボタンで並べ替えていれば、key の1つ目から */
    fun next(key: Key): OgsWatchSort = when (key) {
        Key.MOVES -> when (this) {
            MOVES_ASCENDING -> MOVES_DESCENDING
            MOVES_DESCENDING -> NONE
            else -> MOVES_ASCENDING
        }
        Key.RATING -> when (this) {
            RATING_DESCENDING -> RATING_ASCENDING
            RATING_ASCENDING -> NONE
            else -> RATING_DESCENDING
        }
    }

    companion object {
        val MOVES = Key.MOVES
        val RATING = Key.RATING
    }
}

/**
 * key で並べ替えるボタン (M3 Expressive のつながったボタンの1つ)。文字は「手数」「レーティング」だけにして、
 * key で並べ替えているあいだは選んだ見た目になり、矢印で向きを出す (読み上げでは向きも言う)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OgsSortButton(
    sort: OgsWatchSort,
    key: OgsWatchSort.Key,
    onClick: () -> Unit,
    shapes: ToggleButtonShapes,
    modifier: Modifier = Modifier,
    /** 幅を決められているか (文字が入りきらなければ流す) */
    fill: Boolean = false,
) {
    val active = sort.key == key
    val state = stringResource(
        when {
            !active -> R.string.ogs_watch_sort_off
            sort == OgsWatchSort.MOVES_ASCENDING -> R.string.ogs_watch_sort_ascending
            sort == OgsWatchSort.MOVES_DESCENDING -> R.string.ogs_watch_sort_descending
            sort == OgsWatchSort.RATING_DESCENDING -> R.string.ogs_watch_sort_rating_descending
            else -> R.string.ogs_watch_sort_rating_ascending
        }
    )
    ToggleButton(
        checked = active,
        onCheckedChange = { onClick() },
        modifier = modifier.semantics { stateDescription = state },
        shapes = shapes,
    ) {
        Icon(
            when {
                !active -> Icons.Outlined.SwapVert
                sort == OgsWatchSort.MOVES_ASCENDING || sort == OgsWatchSort.RATING_ASCENDING -> Icons.Outlined.ArrowUpward
                else -> Icons.Outlined.ArrowDownward
            },
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        MarqueeText(
            stringResource(if (key == OgsWatchSort.MOVES) R.string.ogs_watch_sort_moves else R.string.ogs_watch_sort_rating),
            marquee = fill,
        )
    }
}

/**
 * 観戦の一覧に出す盤の大きさ (M3 Expressive のつながったボタン)。複数選べるが、最後の1つは外せない
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OgsSizeFilter(
    selected: Set<Int>,
    counts: Map<Int, Int>,
    onSelect: (Set<Int>) -> Unit,
    modifier: Modifier = Modifier,
    /** 幅いっぱいに広げるか (広げなければ、ボタンは文字に合わせた幅。広げて文字が入りきらなければ流す) */
    fill: Boolean = true,
) {
    val options = OgsMatchPrefs.SIZES
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, size ->
            // いま対局の無い大きさは押せなくする (M3 の無効の見た目で薄くなる)
            val available = counts[size] != 0
            ToggleButton(
                checked = size in selected && available,
                onCheckedChange = { on -> onSelect(if (on) selected + size else selected - size) },
                enabled = available,
                modifier = (if (fill) Modifier.weight(1f) else Modifier).semantics { role = Role.Checkbox },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                MarqueeText(stringResource(R.string.board_size_format, size), marquee = fill)
            }
        }
    }
}

/** 観戦の一覧の1局: 今の局面と対局者 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OgsWatchCard(vm: GameViewModel, g: OgsLiveGame, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // 画面に出ているあいだだけ局面を受け取る
    DisposableEffect(g.id) {
        vm.startOgsPreview(g.id)
        onDispose { vm.stopOgsPreview(g.id) }
    }
    val preview = vm.ogsPreviews[g.id]
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                if (preview != null) MiniBoard(preview.board, preview.last, Modifier.fillMaxSize())
                else LoadingIndicator(Modifier.size(40.dp))
            }
            Spacer(Modifier.height(8.dp))
            for (stone in listOf(Stone.BLACK, Stone.WHITE)) {
                // 手番の側の名前を濃く、もう一方を薄くする (盤の上下の対局者と同じ)
                val toMove = preview?.toPlay?.let { it == stone } ?: true
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.alpha(if (toMove) 1f else 0.6f)) {
                    StoneIcon(stone, Modifier.size(12.dp))
                    Text(
                        " " + (if (stone == Stone.BLACK) g.blackName else g.whiteName),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 路・手目・子局は切らずに出し、入りきらなければ「レーティング」だけを流す
            val info = listOfNotNull(
                stringResource(R.string.ogs_games_size, g.size),
                stringResource(R.string.ogs_watch_moves, preview?.moveCount ?: g.moveNumber),
                g.handicap.takeIf { it > 0 }?.let { stringResource(R.string.ogs_watch_handicap, it) },
            ).joinToString("  ")
            val infoStyle = MaterialTheme.typography.labelMedium
            val infoColor = MaterialTheme.colorScheme.onSurfaceVariant
            Row {
                Text(info, style = infoStyle, color = infoColor, maxLines = 1, softWrap = false)
                if (g.ranked) MarqueeText(
                    stringResource(R.string.ogs_watch_ranked),
                    style = infoStyle,
                    color = infoColor,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** 盤の大きさごとの対局の数を読み直す間隔 */
private const val OGS_LIVE_COUNT_INTERVAL_MS = 30_000L

/** OgsClient.fetchLiveGames の1回に読む件数 */
private const val OGS_LIVE_PAGE = 30

/**
 * 観戦の一覧の上の、盤の大きさ・並べ替え・閉じるのボタン。ボタンの文字が入る幅を測り、
 * 1行に入れば1行に並べ、入らなければ 1行目に盤の大きさ (幅いっぱい) と閉じる、2行目に並べ替えにする。
 * 2行にしても入らなければ、ボタンを幅に合わせて縮め、入りきらない文字を流す。
 * sizeFilter・sortButtons の fill は、幅を決められて (幅いっぱいに広げて) 出すか
 */
@Composable
private fun OgsWatchHeader(
    sizeFilter: @Composable (fill: Boolean, modifier: Modifier) -> Unit,
    sortButtons: @Composable (fill: Boolean, modifier: Modifier) -> Unit,
    closeButton: @Composable () -> Unit,
) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        // 文字に合わせた幅 (ボタンの余白も含む) を測る
        fun natural(slot: String, content: @Composable () -> Unit) =
            subcompose(slot, content).maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val sizeWidth = natural("sizeWidth") { sizeFilter(false, Modifier) }
        val sortWidth = natural("sortWidth") { sortButtons(false, Modifier) }
        val closeWidth = natural("closeWidth") { closeButton() }
        val start = 12.dp.roundToPx()
        val end = 4.dp.roundToPx()
        val gap = 16.dp.roundToPx()
        val oneRow = start + sizeWidth + gap + sortWidth + gap + closeWidth + end <= constraints.maxWidth
        // 2行のとき、並べ替えのボタンが文字に合わせた幅で入るか
        val sortFits = start + sortWidth + start <= constraints.maxWidth
        val placeables = subcompose(if (oneRow) "oneRow" else "twoRows") {
            if (oneRow) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    sizeFilter(false, Modifier)
                    sortButtons(false, Modifier)
                    Spacer(Modifier.weight(1f))
                    closeButton()
                }
            } else {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        sizeFilter(true, Modifier.weight(1f))
                        closeButton()
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        if (sortFits) sortButtons(false, Modifier) else sortButtons(true, Modifier.fillMaxWidth())
                    }
                }
            }
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val width = placeables.maxOfOrNull { it.width } ?: 0
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) { placeables.forEach { it.place(0, 0) } }
    }
}

/** 上の対局者 (AI)・盤・下の対局者 (あなた) */
@Composable
private fun BoardArea(vm: GameViewModel, boardModifier: Modifier, onBoardBounds: (Rect) -> Unit, onEditName: (Stone) -> Unit) {
    PlayerSection(vm, top = true, onEditName = onEditName)
    Board(vm, boardModifier.fillMaxWidth().onGloballyPositioned { onBoardBounds(it.boundsInWindow()) })
    PvReplayNote(vm)
    // 盤の左下 (下の対局者の表示の左の空き) に、使っているルールを小さく書く
    Box(modifier = Modifier.fillMaxWidth()) {
        PlayerSection(vm, top = false, onEditName = onEditName)
        RulesLabel(vm, Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 4.dp))
    }
}

/** 盤の左下に小さく書く選択 (ルール)。タップするとプルダウンで選べる */
@Composable
private fun <T> SmallSelector(
    current: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * 狭い列 (横長の画面のメニューボタンの列) に置くとき。単語はハイフンを入れて音節の区切りで折り返し、
     * ▼ は文字の下に置く
     */
    narrow: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        val itemModifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled) { open = true }
            .padding(horizontal = 4.dp, vertical = 2.dp)
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        val style = MaterialTheme.typography.labelMedium
        if (narrow) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = itemModifier) {
                // 1語が列に入りきらないとき ("Japanese" など) は、音節の区切りでハイフンを入れて折り返す
                Text(
                    label(current),
                    style = style.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                    color = color,
                    textAlign = TextAlign.Center,
                )
                if (enabled) Icon(Icons.Filled.ArrowDropDown, null, modifier = Modifier.size(16.dp), tint = color)
            }
        } else Row(verticalAlignment = Alignment.CenterVertically, modifier = itemModifier) {
            Text(label(current), style = style, color = color)
            if (enabled) Icon(Icons.Filled.ArrowDropDown, null, modifier = Modifier.size(16.dp), tint = color)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(label(o)) },
                    onClick = {
                        open = false
                        onSelect(o)
                    },
                    trailingIcon = if (o == current) ({ Icon(Icons.Filled.Check, null) }) else null,
                )
            }
        }
    }
}

/**
 * 使っているルール (日本・中国・AGA) を小さく書く。タップすると、ルールを選ぶプルダウンを出す。
 * OGS の対局中は対局で決まったルールなので、選べない
 */
@Composable
private fun RulesLabel(vm: GameViewModel, modifier: Modifier = Modifier, narrow: Boolean = false) {
    SmallSelector(
        narrow = narrow,
        current = vm.settings.rules,
        options = Rules.entries,
        label = { stringResource(it.label) },
        onSelect = vm::changeRules,
        modifier = modifier,
        enabled = vm.ogsGame == null,
    )
}

/**
 * 対局者の表示。下 (top = false) があなた、上が相手 (AI)。
 * 上には AI の思考中の表示、下には対局の結果を添える
 */
@Composable
private fun PlayerSection(vm: GameViewModel, top: Boolean, alignStart: Boolean = false, onEditName: (Stone) -> Unit) {
    val game = vm.game
    val bottom = vm.bottomColor
    val stone = if (top) bottom.opponent else bottom
    val result = vm.result
    val turn = if (result == null) game.toPlay else null
    PlayerStatusSection(
        name = playerName(if (stone == Stone.BLACK) vm.blackName else vm.whiteName, stone),
        flag = vm.flagOf(if (stone == Stone.BLACK) vm.blackName else vm.whiteName),
        stone = stone,
        // AGA ルールでは、相手のパスで受け取ったパス石もアゲハマに数える
        captures = (if (stone == Stone.BLACK) game.capturedByBlack else game.capturedByWhite) +
            vm.settings.rules.passStones(game, stone.opponent),
        komi = vm.settings.komi,
        isActive = turn == stone,
        // 結果の書かれた棋譜は、最後の手まで進めなくても初手から結果を示す
        gameResult = if (!top) (result ?: vm.kifuResult)?.let { resultText(it.code) } ?: "" else "",
        timeLeft = timeLeftText(vm, stone),
        onNameClick = { onEditName(stone) },
        alignStart = alignStart,
        // AI (上側) と対局中は、ポップアップの代わりに名前の右で考え中を示す
        thinking = if (top && vm.isPlayingGame) vm.thinking && !vm.scoring else null,
        // 対局中も棋譜の再生中も、手番でない側の名前を薄くする (終局後はどちらも濃く)
        dimmed = turn != null && turn != stone,
        thinkingStartedAt = vm.thinkingStartedAt,
        thinkingTimeMs = vm.thinkingExpectedMs,
        latencyMs = vm.ogsLatency(stone),
    )
}

/**
 * OGS の対局中のチャット欄。終わった対局の棋譜を出しているあいだも出す (閉じるボタンで閉じられる)。
 * 対局していなければ何も出さない
 */
@Composable
private fun OgsChat(vm: GameViewModel, modifier: Modifier, expanded: Boolean = false, onToggleExpand: (() -> Unit)? = null) {
    val g = vm.ogsChatGame ?: return
    val finished = vm.ogsGame == null
    OgsChatPanel(
        lines = g.chat,
        myId = vm.ogsUser?.id,
        canSend = vm.ogsCanChat && vm.ogsConnected,
        onSend = vm::sendOgsChat,
        modifier = modifier,
        expanded = expanded,
        onToggleExpand = onToggleExpand,
        onClose = if (finished) vm::closeOgsFinishedChat else null,
        hint = stringResource(
            when {
                finished -> if (vm.ogsUser != null) R.string.ogs_chat_hint_finished else R.string.ogs_chat_hint_login
                !g.watching -> R.string.ogs_chat_hint
                vm.ogsUser != null -> R.string.ogs_chat_hint_spectator
                else -> R.string.ogs_chat_hint_login
            }
        ),
    )
}

/**
 * 終わった対局のチャットか、レビューのチャット欄。下に読み筋カードを続け、まとめてスクロールする。
 * レビュー中は、対局のチャット (対局中・終局後) も残して、レビューのチャットと書いた順に並べる。書くとレビューに送る
 */
@Composable
private fun OgsAfterGameChat(vm: GameViewModel, modifier: Modifier) {
    val r = vm.ogsReview ?: return OgsChat(vm, modifier)
    val gameLines = vm.ogsChatGame?.chat.orEmpty()
    // 対局のチャットとレビューのチャットで id が重ならないよう、レビューの行には印を付ける
    val lines = (gameLines + r.chat.map { it.copy(id = "review:${it.id}") }).sortedBy { it.date }
    OgsChatPanel(
        lines = lines,
        myId = vm.ogsUser?.id,
        canSend = r.loaded && vm.ogsConnected,
        onSend = vm::sendOgsReviewChat,
        modifier = modifier,
        hint = stringResource(R.string.ogs_review_chat_hint),
    )
}

/** レビューのチャット欄の高さ (読み筋カードと一緒にスクロールするので決まった高さにする) */
private val OGS_REVIEW_CHAT_HEIGHT = 220.dp
private val OGS_REVIEW_CHAT_HEIGHT_SIDE = 200.dp
private val OGS_REVIEW_CHAT_MIN_HEIGHT = 80.dp

private val OGS_CHAT_MIN_HEIGHT_PORTRAIT = 140.dp
private val OGS_CHAT_MIN_HEIGHT_SIDE = 120.dp

/**
 * AI が考えている・地を数えているあいだ、画面の上に重ねるポップアップ (キャンセルできる)。
 * 別のウィンドウ (Dialog) にすると、KataGo が CPU を使い切っている間にウィンドウの切り替えが遅れて
 * 「応答していません」になることがあるので、同じ画面の上に重ねて描く。すぐ終わる読みではちらつかないよう、少し待ってから出す
 */
@Composable
private fun ThinkingOverlay(vm: GameViewModel) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(vm.thinking) {
        show = false
        if (vm.thinking) {
            delay(THINKING_POPUP_DELAY_MS)
            show = true
        }
    }
    // AI の手を考えているときは出さない (毎手ちらつくので、対局者名の右のインジケーターで示す)。地を数えるときだけ出す
    if (!show || !vm.thinking || !vm.scoring) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f))
            // 下の盤やボタンには触れさせない
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(32.dp).widthIn(min = 280.dp)
        ) {
            Column(modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 12.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(
                        stringResource(if (vm.scoring) R.string.counting else R.string.ai_thinking),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                TextButton(
                    onClick = { show = false; vm.cancelThinking() },
                    modifier = Modifier.align(Alignment.End).padding(top = 16.dp)
                ) { Text(stringResource(android.R.string.cancel)) }
            }
        }
    }
}

/** 読み込んだ棋譜に時間が書かれていれば、今の局面での color の残り時間 ("残り 1:23:45"・秒読みの回数) */
@Composable
private fun timeLeftText(vm: GameViewModel, color: Stone): String? {
    // OGS の対局中は OGS の時計 (手番の側は減っていく)
    val (sec, periods) = vm.ogsTimeLeft(color) ?: KifuTime.remaining(vm.currentNode, color, vm.timeSettings) ?: return null
    val t = KifuTime.format(sec)
    return if (periods != null) stringResource(R.string.time_left_periods, t, periods) else stringResource(R.string.time_left, t)
}

/** 最大化したときの1行目に並べる対局者 (石・名前・アゲハマ・残り時間)。名前をタップすると編集できる */
@Composable
private fun PlayerChip(vm: GameViewModel, stone: Stone, modifier: Modifier = Modifier, onEditName: (Stone) -> Unit) {
    val game = vm.game
    val dimmed = vm.result == null && game.toPlay != stone
    // 1行目に石・名前、2行目にアゲハマ (とコミ)・残り時間。横に並べるより幅を取らないので、省略されにくい
    Row(
        modifier = modifier.clickable { onEditName(stone) }.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LatencyStoneIcon(stone, vm.ogsLatency(stone))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.flagOf(if (stone == Stone.BLACK) vm.blackName else vm.whiteName)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    text = playerName(if (stone == Stone.BLACK) vm.blackName else vm.whiteName, stone),
                    style = MaterialTheme.typography.titleMedium,
                    // 手番は太さではなく、手番でない側を薄くして示す (太さを変えると名前の幅が変わってちらつくため)
                    color = if (dimmed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // アゲハマとコミは切らない (名前は切れてもよい)
                Text(
                    text = capturesText(stone, if (stone == Stone.BLACK) game.capturedByBlack else game.capturedByWhite, vm.settings.komi),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                timeLeftText(vm, stone)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 実際に打たれた次の一手 (読み筋の分岐でない最初の子) の色と位置 */
private fun actualNextMove(node: GoNode): Pair<Stone, Move.Play>? =
    node.children.firstOrNull { !it.isPvBranch }?.move?.let { r -> (r.move as? Move.Play)?.let { r.color to it } }

/** 解析を止めた後の盤上の候補手の濃さと、そこまで薄くする時間 */
private const val STOPPED_CANDIDATE_ALPHA = 0.5f
private const val CANDIDATE_FADE_MS = 2000

/** 盤と、その上に重ねるエンジンの起動失敗の表示 */
@Composable
private fun Board(vm: GameViewModel, modifier: Modifier) {
    val game = vm.game
    val shown = vm.shownAnalysis
    // 解析中の局面では、読み筋カードの候補手を盤上にも示す
    val candidates = if (shown != null && shown.first === vm.currentNode && vm.selectedPvRank == null) {
        shown.second.candidates.sortedBy { it.order }.take(3).mapIndexedNotNull { i, c ->
            (c.move as? Move.Play)?.let { BoardCandidate(it, getPvColor(i + 1), getPvContentColor(i + 1), "${i + 1}") }
        }
    } else emptyList()
    val node = vm.currentNode
    // 候補手を出しているときは、実際に打たれた次の一手 (読み筋の分岐でない最初の子) を薄い石で示し、候補手と比べられるようにする
    val nextMove = if (candidates.isNotEmpty()) actualNextMove(node) else null
    // 解析中は候補手をはっきり出し、解析を止めたらゆっくり薄くする (解析を再開したらすぐ濃く戻す)
    val candidateAlpha = remember { Animatable(if (vm.analyzing) 1f else STOPPED_CANDIDATE_ALPHA) }
    LaunchedEffect(vm.analyzing) {
        if (vm.analyzing) candidateAlpha.snapTo(1f)
        else candidateAlpha.animateTo(STOPPED_CANDIDATE_ALPHA, tween(CANDIDATE_FADE_MS))
    }
    // OGS の整地では石そのものをタップして選ぶので、ドラッグ・ダブルタップ・決定の設定でも普通のタップにする
    val placement = if (vm.ogsGame?.phase == OgsPhase.STONE_REMOVAL) Placement.TAP else vm.settings.placement
    // 「決定」で打つときの、タップして選んだ点。局面が変わったら消す
    var confirmPoint by remember(node) { mutableStateOf<Pair<Int, Int>?>(null) }
    Box(contentAlignment = Alignment.Center) {
        GoBoardView(
            game = game,
            onTap = vm::onBoardTap,
            modifier = modifier,
            boardColor = if (node.isPvBranch) getPvColor(node.pvColorIndex) else woodBoardColor,
            boardContentColor = if (node.isPvBranch) getPvContentColor(node.pvColorIndex) else null,
            candidates = candidates,
            nextMove = nextMove,
            candidateAlpha = candidateAlpha.value,
            result = vm.shownResult,
            pvStartMove = vm.pvStartMove,
            placement = placement,
            ghostColor = vm.ghostColor,
            confirmPoint = confirmPoint,
            onConfirmPointChange = { confirmPoint = it },
        )
        val target = confirmPoint
        if (placement == Placement.CONFIRM && target != null && vm.ghostColor != null &&
            game.board[target.first, target.second] == Stone.EMPTY
        ) {
            ConfirmMovePopup {
                confirmPoint = null
                vm.onBoardTap(target.first, target.second)
            }
        }
        // OGS の整地: 死に石をタップで選び、同意する。盤に重ならないよう盤のすぐ下に出す
        // 同意した後は、死に石が変わるまで出さない
        val og = vm.ogsGame
        if (og?.phase == OgsPhase.STONE_REMOVAL && og.myColor != null && og.acceptedRemoved != og.removed) {
            BelowBoardPopup {
                OgsStoneRemovalCard(
                    secondsLeft = vm.ogsStoneRemovalLeft(),
                    onAccept = vm::ogsAcceptRemoved,
                    onResume = vm::ogsRejectRemoved,
                )
            }
        }
        PassPopup(vm.passNotice, Modifier.align(Alignment.TopCenter).padding(top = 24.dp))
        // OGS のレビュー中は盤の上に「レビュー中」と、終了する × ボタンを出す
        val review = vm.ogsReview
        val me = vm.ogsUser?.id
        val opponent = vm.ogsReviewOpponentId
        // 自分が操作していれば「相手に操作権を渡す」(タップで渡す)、相手が操作していれば「相手が操作中」
        // (自分がレビューを作った人なら、タップで取り戻す)、ほかの人が操作していればその名前
        val reviewStatus: Pair<String, (() -> Unit)?>? = when {
            review == null || !review.loaded || review.controllerId == 0L -> null
            review.controllerId == me ->
                opponent?.let { stringResource(R.string.ogs_review_give_control) to { vm.giveOgsReviewControl(it) } }
            review.controllerId == opponent -> stringResource(R.string.ogs_review_opponent_controls) to
                me?.takeIf { it == review.ownerId }?.let { { vm.giveOgsReviewControl(it) } }
            else -> review.controllerName.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ogs_review_controller, it) to null }
        }
        OgsReviewBanner(
            visible = review != null,
            status = reviewStatus?.first,
            onStatusClick = reviewStatus?.second,
            boardSize = game.size,
            onClose = { vm.ogsConfirmEndReview = true },
            modifier = Modifier.matchParentSize(),
        )
        if (vm.ogsConfirmEndReview && review != null) OgsReviewEndDialog(
            onConfirm = { vm.ogsConfirmEndReview = false; vm.endOgsReview() },
            onDismiss = { vm.ogsConfirmEndReview = false },
        )
        // 読み込み中は bottomBar のボタン (「準備中」) で分かるので、盤には起動に失敗したときだけ出す
        when (val s = vm.engineStatus) {
            is EngineStatus.Error -> Text(
                stringResource(R.string.engine_error, s.message),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            else -> {}
        }
    }
}

/** パスが打たれたら盤の上の方に「黒番パス」「白番パス」を出し、しばらくしたら薄くして消す */
@Composable
private fun PassPopup(notice: GameViewModel.PassNotice?, modifier: Modifier) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        alpha.snapTo(1f)
        delay(PASS_POPUP_SHOW_MS)
        alpha.animateTo(0f, tween(PASS_POPUP_FADE_MS))
    }
    if (notice == null || alpha.value == 0f) return
    Surface(
        modifier = modifier.alpha(alpha.value),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StoneIcon(notice.color, Modifier.size(20.dp))
            Text(
                stringResource(if (notice.color == Stone.BLACK) R.string.pass_black else R.string.pass_white),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

// 合わせて 3 秒ほどで消える
private const val PASS_POPUP_SHOW_MS = 2000L
private const val PASS_POPUP_FADE_MS = 1000

/** 「決定」で打つときの決定ボタン。盤のすぐ下に出す */
@Composable
private fun ConfirmMovePopup(onConfirm: () -> Unit) {
    BelowBoardPopup {
        Button(
            onClick = onConfirm,
            // 盤に重なっても下の石が透けて見えるよう、少し半透明にする (影は透けて汚く見えるので付けない)
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
            contentPadding = PaddingValues(horizontal = 40.dp, vertical = 12.dp),
        ) {
            Text(stringResource(R.string.confirm_move), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * 盤のすぐ下に、盤と同じ真ん中に揃えて出す Popup。画面の下に収まらなければ、上へずらして盤に重ねる
 * (Popup の窓は画面の中に押し込まれる)
 */
@Composable
private fun BelowBoardPopup(content: @Composable () -> Unit) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize,
            ): IntOffset {
                val x = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
                val y = (anchorBounds.bottom + gap).coerceAtMost(windowSize.height - popupContentSize.height - gap)
                return IntOffset(x, y.coerceAtLeast(0))
            }
        }
    }
    Popup(popupPositionProvider = position, content = content)
}

/** 読み筋で、石が取られた後に同じ点へ打った手 (盤上に番号を書けない手) を盤の外に書く */
@Composable
private fun PvReplayNote(vm: GameViewModel) {
    val start = vm.pvStartMove ?: return
    val replays = pvNumbering(vm.game, start).replays
    if (replays.isEmpty()) return
    // 新聞の棋譜と同じく「打ち直した手 [その点の盤上の石]」を並べる
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        replays.forEach { (later, at) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberedStoneIcon(later, Modifier.size(28.dp))
                Text(" [", style = MaterialTheme.typography.titleMedium)
                NumberedStoneIcon(at, Modifier.size(28.dp))
                Text("]", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** 対局者名の編集 (ShogiGUI と同じく、名前をタップすると開く) */
@Composable
private fun PlayerNameDialog(vm: GameViewModel, stone: Stone, onDismiss: () -> Unit) {
    val nameText = playerName(if (stone == Stone.BLACK) vm.blackName else vm.whiteName, stone)
    var text by remember(stone) { mutableStateOf(nameText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (stone == Stone.BLACK) R.string.player_name_title_black else R.string.player_name_title_white))
        },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { vm.renamePlayer(stone, text); onDismiss() }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** 読み筋カード: 初手と、読んだ先の形勢 (あなたから見た勝率・目数) */
@Composable
private fun PvCards(vm: GameViewModel, compact: Boolean = false) {
    val (analyzedNode, analysis) = vm.shownAnalysis ?: return
    val actual = actualNextMove(analyzedNode)
    val viewer = vm.humanColor ?: vm.shownAnalysis?.first?.game?.toPlay ?: Stone.BLACK
    val label = if (vm.humanColor != null) R.string.evaluation_format else
        if (viewer == Stone.BLACK) R.string.evaluation_format_black else R.string.evaluation_format_white
    analysis.candidates.sortedBy { it.order }.take(3).forEachIndexed { i, c ->
        val rank = i + 1
        val first = c.pv.firstOrNull() ?: c.move
        val mover = vm.shownAnalysis?.first?.game?.toPlay ?: Stone.BLACK
        val winrate = if (viewer == Stone.BLACK) c.winrateBlack else 1 - c.winrateBlack
        val lead = if (viewer == Stone.BLACK) c.scoreLeadBlack else -c.scoreLeadBlack
        PvInfoCard(
            rank = rank,
            mover = mover,
            actualStone = actual?.takeIf { it.second == c.move }?.first,
            firstMove = GtpCoord.display(first, stringResource(R.string.pass)),
            evaluation = stringResource(
                label,
                String.format(Locale.US, "%.0f", winrate * 100),
                String.format(Locale.US, "%+.1f", lead),
            ),
            dimmed = vm.selectedPvRank != null && vm.selectedPvRank != rank,
            compact = compact,
        ) { vm.onPvCardTap(rank) }
    }
}

@Composable
private fun BottomButtons(vm: GameViewModel, onResign: () -> Unit) {
    val ready = vm.engineStatus == EngineStatus.Ready
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 終わった OGS の対局の棋譜では、クリップボードからの読み込みの代わりにレビューを始める・終えるボタンを置く
        if (vm.ogsReview != null) BarButton(
            icon = { Icon(Icons.Outlined.RateReview, stringResource(R.string.ogs_review_end)) },
            label = stringResource(R.string.ogs_review_end),
            enabled = true,
            highlighted = true,
            onClick = { vm.ogsConfirmEndReview = true },
        ) else if (vm.ogsGame == null && vm.ogsReviewableGameId() != null) BarButton(
            icon = { Icon(Icons.Outlined.RateReview, stringResource(R.string.ogs_review)) },
            label = stringResource(R.string.ogs_review_short),
            enabled = !vm.ogsReviewStarting && !vm.thinking,
            onClick = vm::onOgsReview,
        ) else BarButton(
            icon = { Icon(Icons.Outlined.ContentPaste, stringResource(R.string.action_load_from_clipboard_desc)) },
            label = stringResource(R.string.action_load_from_clipboard_label),
            enabled = !vm.thinking && vm.ogsGame == null,
            onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (text.isNullOrBlank()) vm.message = context.getString(R.string.clipboard_empty)
                else vm.loadSgf(text)
            },
        )
        if (vm.ogsWatching) {
            // OGS で観戦中は、観戦をやめるボタンだけ置く (AI は使えない)
            BarButton(
                icon = { Icon(Icons.Outlined.VisibilityOff, stringResource(R.string.ogs_stop_watching)) },
                label = stringResource(R.string.ogs_stop_watching),
                enabled = true,
                onClick = vm::stopWatchingOgs,
            )
            return@Row
        }
        if (vm.ogsGame != null) {
            // OGS で対局中は、解析などの代わりにパスと投了を置く (AI は使えない)
            BarButton(
                icon = { Icon(Icons.Outlined.SkipNext, stringResource(R.string.pass)) },
                label = stringResource(R.string.pass),
                enabled = vm.canPlay,
                onClick = vm::pass,
            )
            BarButton(
                icon = { Icon(Icons.Outlined.Flag, stringResource(R.string.resign)) },
                label = stringResource(R.string.resign),
                enabled = vm.ogsGame?.let { it.myColor != null && it.phase != OgsPhase.FINISHED } == true,
                onClick = onResign,
            )
            return@Row
        }
        if (vm.isPlayingGame) {
            // AI と対局中は、解析・全て解析・本譜の代わりにパス・終局 (終局判定)・CPU 対局の中止を置く。解析などはメニューから使える
            BarButton(
                icon = { Icon(Icons.Outlined.SkipNext, stringResource(R.string.pass)) },
                label = stringResource(R.string.pass),
                enabled = vm.canPlay,
                onClick = vm::pass,
            )
            BarButton(
                icon = { Icon(Icons.Outlined.Calculate, stringResource(R.string.action_end_game)) },
                label = stringResource(R.string.action_end_game),
                enabled = ready && !vm.thinking,
                onClick = vm::judge,
            )
            // 対局中止はエンジンが考えている間でもできるようにする
            BarButton(
                icon = { Icon(painterResource(R.drawable.stop_circle_24px), stringResource(R.string.action_stop_cpu_game)) },
                label = stringResource(R.string.action_stop_cpu_game),
                enabled = true,
                onClick = vm::stopGame,
            )
            return@Row
        }
        val active = vm.analyzing && !vm.autoAnalyzing
        BarButton(
            icon = {
                Icon(
                    painterResource(if (active) R.drawable.stop_circle_24px else R.drawable.network_intelligence_24px),
                    stringResource(R.string.action_analyze),
                )
            },
            label = when {
                vm.analyzing -> stringResource(R.string.action_stop)
                !ready -> stringResource(R.string.action_preparing)
                else -> stringResource(R.string.action_analyze)
            },
            enabled = vm.analyzing || (ready && !vm.thinking),
            highlighted = active,
            onClick = vm::onAnalyzeButton,
        )
        BarButton(
            icon = {
                if (vm.autoAnalyzing) Icon(painterResource(R.drawable.stop_circle_24px), stringResource(R.string.action_stop))
                else Icon(Icons.Outlined.FastForward, stringResource(R.string.action_analyze_all))
            },
            label = if (vm.autoAnalyzing) stringResource(R.string.action_stop) else stringResource(R.string.action_analyze_all),
            enabled = vm.autoAnalyzing || (ready && !vm.thinking),
            highlighted = vm.autoAnalyzing,
            onClick = vm::onAutoAnalyzeButton,
        )
        BarButton(
            icon = { Icon(painterResource(R.drawable.undo_24px), stringResource(R.string.action_main_line)) },
            label = stringResource(R.string.action_main_line),
            enabled = !vm.isOnMainLine && !vm.thinking,
            onClick = vm::goToMainLine,
        )
    }
}

@Composable
private fun RowScope.BarButton(
    icon: @Composable () -> Unit,
    label: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.weight(0.3f).height(72.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon()
            MarqueeText(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** 既定の対局者名として使ったことのある語 (どの言語のものも)。言語を変えても既定名を今の言語で出すために使う */
private val defaultNameIds = listOf(R.string.black, R.string.white, R.string.default_black_name, R.string.default_white_name)
private val nameLocales = listOf("en", "ja", "ko", "zh", "zh-TW")

private fun defaultPlayerNames(context: Context): Set<String> = nameLocales.flatMap { tag ->
    val config = android.content.res.Configuration(context.resources.configuration)
    config.setLocale(Locale.forLanguageTag(tag))
    val res = context.createConfigurationContext(config).resources
    defaultNameIds.map { res.getString(it) }
}.toSet()

/** 対局者名が既定の名前 (「Black」「黒番」など) なら、今の言語の既定名にして返す */
@Composable
private fun playerName(name: String, stone: Stone): String {
    val context = LocalContext.current
    val defaults = remember(context) { defaultPlayerNames(context) }
    return if (name in defaults) {
        stringResource(if (stone == Stone.BLACK) R.string.default_black_name else R.string.default_white_name)
    } else name
}

@Composable
private fun colorName(s: Stone) = stringResource(if (s == Stone.BLACK) R.string.black else R.string.white)

@Composable
internal fun resultText(code: String): String {
    // "B+3.5", "W+R", "0" (持碁)
    if (code == "0") return stringResource(R.string.result_draw)
    val winner = if (code.startsWith("B")) colorName(Stone.BLACK) else colorName(Stone.WHITE)
    val detail = code.substringAfter("+", "")
    return when {
        // 長い書き方 (B+Resign など) は SgfParser でそろえるが、以前に取り込んだ棋譜にはそのまま残っている
        detail.lowercase() in setOf("r", "resign") -> stringResource(R.string.result_resign, winner)
        detail.lowercase() in setOf("t", "time") -> stringResource(R.string.result_time, winner)
        // 接続切れ (OGS で回線を切ったまま戻らなかった・対局を放棄した側の負け)。SGF に決まった書き方が無いのでこのアプリだけの書き方
        detail.equals("d", true) -> stringResource(R.string.result_disconnect, winner)
        detail.lowercase() in setOf("f", "forfeit", "illegal") -> stringResource(R.string.result_forfeit, winner)
        // 数字でなければ (他のソフトの独自の書き方) 「目勝ち」を付けずにそのまま出す
        // "B+" (理由の書いていない勝ち。OGS の運営の判断などで終わった対局)
        detail.isEmpty() -> stringResource(R.string.result_win, winner)
        detail.toDoubleOrNull() == null -> code
        else -> stringResource(R.string.result_points, winner, detail)
    }
}

@Composable
private fun SettingsDialog(initial: GameSettings, onDismiss: () -> Unit, onSave: (GameSettings) -> Unit) {
    var s by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.board_size), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BOARD_SIZES.forEach { n ->
                        FilterChip(s.boardSize == n, {
                            // こみはその盤の既定値にする。5路盤は置石を置けないので、置石も外す
                            val h = s.handicap.coerceAtMost(maxHandicap(n))
                            s = s.copy(boardSize = n, handicap = h, komi = if (h > 0) 0.5 else s.rules.defaultKomi(n))
                        }, { Text(stringResource(R.string.board_size_format, n)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                // ネットワーク: 強い (遅い) か、速い (弱い) か。変えるとエンジンを読み込み直す
                Text(stringResource(R.string.net), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetChoice.entries.forEach { c ->
                        val label = when (c) {
                            NetChoice.STRONG -> R.string.net_strong
                            NetChoice.FAST -> R.string.net_fast
                        }
                        FilterChip(s.net == c, { s = s.copy(net = c) }, { Text(stringResource(label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.placement), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Placement.entries.forEach { p ->
                        val label = when (p) {
                            Placement.TAP -> R.string.placement_tap
                            Placement.DOUBLE_TAP -> R.string.placement_double_tap
                            Placement.DRAG -> R.string.placement_drag
                            Placement.CONFIRM -> R.string.placement_confirm
                        }
                        FilterChip(s.placement == p, { s = s.copy(placement = p) }, { Text(stringResource(label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.rules), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Rules.entries.forEach { r ->
                        FilterChip(s.rules == r, {
                            s = s.copy(rules = r, komi = if (s.handicap > 0) 0.5 else r.defaultKomi(s.boardSize))
                        }, { Text(stringResource(r.label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                // 置石は 0〜9 子をスライダーで選ぶ (こみと同じく、値を大きく表示する)。5路盤は置石を置けないので出さない
                val maxH = maxHandicap(s.boardSize)
                if (maxH > 0) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(stringResource(R.string.handicap_next_reset), style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (s.handicap == 0) stringResource(R.string.handicap_none) else "${s.handicap}",
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = s.handicap.toFloat(),
                        onValueChange = {
                            val h = it.roundToInt().coerceIn(0, maxH)
                            if (h != s.handicap) s = s.copy(handicap = h, komi = if (h > 0) 0.5 else s.rules.defaultKomi(s.boardSize))
                        },
                        valueRange = 0f..maxH.toFloat(),
                        steps = maxH - 1,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // AI が1手に使う時間と、「この局面から全て解析」で1手あたりに使う時間（単発の解析は停止するまで考え続ける）。
                // 短い時間ほど細かく選べるよう、スライダーは対数目盛り（倍になるごとに同じ距離）で連続的に動かし、
                // 値は0.01秒単位に丸める。つまみは丸めた値ではなく指の位置をそのまま追うので、滑らかに動く
                var thinkSliderPos by remember { mutableFloatStateOf(thinkTimeToSlider(s.analysisTimeMs)) }
                // 表示は常に小数2桁 ("1.00") にし、数字も等幅にして、値によって行の長さが変わらないようにする
                val thinkTimeSec = "%.2f".format(Locale.US, s.analysisTimeMs / 1000.0)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(stringResource(R.string.settings_think_time_label), style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = thinkTimeSec,
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(stringResource(R.string.settings_think_time_unit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = thinkSliderPos,
                    onValueChange = {
                        thinkSliderPos = it
                        s = s.copy(analysisTimeMs = sliderToThinkTime(it))
                    },
                    valueRange = 0f..1f
                )
                Spacer(Modifier.height(8.dp))
                // コミ: 0〜10 目を 0.5 目刻みで選ぶ (思考時間と同じく、値を大きく出す)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(stringResource(R.string.komi), style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "%.1f".format(Locale.US, s.komi),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = s.komi.toFloat().coerceIn(0f, MAX_KOMI),
                    onValueChange = { s = s.copy(komi = Math.round(it * 2) / 2.0) },
                    valueRange = 0f..MAX_KOMI,
                    // 0.5 刻みの目盛りの数 (両端を除く)
                    steps = (MAX_KOMI * 2).toInt() - 1,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(s) }) { Text(stringResource(R.string.settings_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** 設定で選べるコミの上限 (目) */
private const val MAX_KOMI = 10f

/** 「AI が考えています」のポップアップを出すまでの待ち時間 [ms]。これより早く終わる読みでは出さない */
private const val THINKING_POPUP_DELAY_MS = 400L

// 設定の思考時間（AI の1手と「この局面から全て解析」の1手に使う時間 [ms]）とスライダー位置 (0..1) の対応。
// ShogiGUI と同じく対数目盛り。範囲は 0.1秒〜5秒 (MIN_THINK_TIME_MS)
private const val minThinkTimeMs = MIN_THINK_TIME_MS
private const val maxThinkTimeMs = MAX_THINK_TIME_MS
private fun thinkTimeToSlider(ms: Long): Float {
    val t = ms.coerceIn(minThinkTimeMs, maxThinkTimeMs).toDouble()
    return (kotlin.math.ln(t / minThinkTimeMs) / kotlin.math.ln(maxThinkTimeMs.toDouble() / minThinkTimeMs)).toFloat()
}
private fun sliderToThinkTime(pos: Float): Long {
    val t = minThinkTimeMs * Math.pow(maxThinkTimeMs.toDouble() / minThinkTimeMs, pos.coerceIn(0f, 1f).toDouble())
    // 0.01秒単位に丸める
    return (Math.round(t / 10.0) * 10).coerceIn(minThinkTimeMs, maxThinkTimeMs)
}

// Gemini アプリ風のメニューアイコン（短い2本線）
private val TwoLineMenuIcon: ImageVector by lazy {
    ImageVector.Builder("TwoLineMenu", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = PathParser().parsePathString("M4,8.8 L20,8.8 M4,15.2 L20,15.2").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round
        )
    }.build()
}

// 左上のハンバーガーメニューボタン (Gemini アプリ風: 白い丸に細い縁取りと淡い影)
@Composable
private fun MenuButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(TwoLineMenuIcon, stringResource(R.string.menu_content_description))
        }
    }
}

/** 盤の上に重ねるメニューボタン。盤と重なっている間は、周りをぼかしたように白くして重なりが分かるようにする */
@Composable
private fun FloatingMenuButton(overBoard: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haloAlpha by animateFloatAsState(if (overBoard) 1f else 0f, label = "menuHalo")
    val haloColor = MaterialTheme.colorScheme.surface
    MenuButton(
        modifier.drawBehind {
            if (haloAlpha > 0f) {
                val button = size.minDimension / 2
                val halo = button + 16.dp.toPx()
                drawCircle(
                    Brush.radialGradient(
                        button / halo to haloColor.copy(alpha = 0.85f),
                        1f to haloColor.copy(alpha = 0f),
                        center = center, radius = halo,
                    ),
                    radius = halo, alpha = haloAlpha,
                )
            }
        },
        onClick,
    )
}

// 画面全体を覆うメニュー (Gemini アプリ風)。左上にアプリ名、右上に ×。
// 左へスワイプすると指に付いて動き、十分に動かすか素早く払うと閉じる
@Composable
private fun FullScreenMenu(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var dragX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(0) }
    Surface(
        // うっすら半透明にして、後ろの盤面が透けて見えるようにする
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width }
            .offset { IntOffset(dragX.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> dragX = (dragX + d).coerceAtMost(0f) },
                onDragStopped = { velocity ->
                    if (dragX < -widthPx * 0.25f || velocity < -1500f) onClose()
                    else androidx.compose.animation.core.animate(dragX, 0f) { v, _ -> dragX = v }
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // 上の端には閉じるボタンだけを置く (アプリ名は出さない)
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
            }
            ScrollColumnWithMore(Modifier.weight(1f).fillMaxWidth(), Modifier.fillMaxWidth().padding(horizontal = 8.dp), content)
        }
    }
}

/**
 * 縦にスクロールする欄。下にまだ項目があるときは下向きの矢印を出して、スクロールすれば続きがあると分かるようにする
 * (矢印をタップすると下の端まで送る)
 */
@Composable
fun ScrollColumnWithMore(modifier: Modifier, contentModifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(modifier = Modifier.verticalScroll(scroll).then(contentModifier), content = content)
        ScrollMoreButton(scroll, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

/**
 * 下に続きがあるときだけ出す下向きの矢印。タップすると下の端まで送る。
 * 画面の主な操作ではないので FAB ではなくアイコンボタンにする (M3 Expressive: 押すと形が変わり、弾んで出る)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScrollMoreButton(scroll: ScrollState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 余白がわずかにはみ出しているだけなら出さない
    val slack = with(density) { 16.dp.roundToPx() }
    val more by remember(scroll, slack) { derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.maxValue - scroll.value > slack } }
    // 文字を打っているあいだは、入力欄に重ならないように出さない
    val typing = WindowInsets.ime.getBottom(density) > 0
    val motion = MotionScheme.expressive()
    AnimatedVisibility(
        visible = more && !typing,
        enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier,
    ) {
        FilledTonalIconButton(
            onClick = { scope.launch { scroll.animateScrollTo(scroll.maxValue, motion.defaultSpatialSpec()) } },
            shapes = IconButtonDefaults.shapes(),
            // 内容の上に浮いていると分かるように影を付ける
            modifier = Modifier.padding(4.dp).shadow(4.dp, CircleShape)
                .size(IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)),
        ) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.scroll_down))
        }
    }
}

// メニューの1項目
@Composable
private fun MenuItem(icon: ImageVector, text: @Composable () -> Unit, enabled: Boolean = true, onClick: () -> Unit) =
    MenuItem({ Icon(icon, contentDescription = null) }, text, enabled, onClick)

/** enabled が false なら薄くして押せなくする */
@Composable
private fun MenuItem(icon: @Composable () -> Unit, text: @Composable () -> Unit, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = CircleShape, color = Color.Transparent,
        contentColor = LocalContentColor.current.let { if (enabled) it else it.copy(alpha = 0.38f) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            icon()
            ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp)) { text() }
        }
    }
}

// 黒・白の石をアイコンの代わりに表示する
@Composable
private fun MarkIcon(stone: Stone) {
    // ほかの項目のアイコンと同じ 24dp の枠に収めて、項目名の位置をそろえる
    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        StoneIcon(stone, Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val notices = remember {
        runCatching { context.assets.open("licenses/THIRD_PARTY_NOTICES.txt").bufferedReader().use { it.readText() } }
            .getOrDefault("")
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = { TextButton(onClick = onBack) { Text("←", fontSize = 20.sp) } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.ogs_about), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.licenses), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(notices, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Spacer(Modifier.size(24.dp))
        }
    }
}

/** 画面のレイアウト。画面の大きさと縦横比から選ぶ */
private enum class ScreenLayout { PORTRAIT, SQUARE, LANDSCAPE }
