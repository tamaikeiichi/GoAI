package com.tksoft.goai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import android.view.Surface
import androidx.camera.core.CameraInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 映像の中では、これくらいよく合うときだけ枠を出す (盤でないものに枠がちらつかないように) */
private const val LIVE_MIN_SCORE = 0.72f

// カメラで盤を写す画面。映像の中から盤の枠をその場で探して重ねて見せ、シャッターで撮った写真と枠を返す
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CameraBoardScreen(
    onCaptured: (bitmap: Bitmap, found: FoundBoard) -> Unit,
    onCancel: () -> Unit,
    // 前に使ったときの拡大率。戻ってきたときに同じ拡大で始める
    zoom: Float = 1f,
    onZoomChanged: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) onCancel()
    }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    // 映像の縦横比 (幅/高さ)。画面の回転と、カメラの取り付けの向き (ふつうは 90°) で決まる
    var sensorDegrees by remember { mutableIntStateOf(90) }
    val config = LocalConfiguration.current
    val rootView = LocalView.current
    val displayDegrees = remember(config) { (rootView.display?.rotation ?: Surface.ROTATION_0) * 90 }
    val aspect = if ((sensorDegrees - displayDegrees + 360) % 180 == 90) 3f / 4f else 4f / 3f
    val currentAspect by rememberUpdatedState(aspect)
    val captured by rememberUpdatedState(onCaptured)
    val zoomChanged by rememberUpdatedState(onZoomChanged)
    val startZoom by rememberUpdatedState(zoom)
    // 並べ方が変わっても (たたむ・開く・回す)、カメラをつなぎ直さずに映像ごと動かす
    val camera = remember {
        movableContentOf<Modifier> { m -> CameraWithGrid({ b, f -> captured(b, f) }, startZoom, { zoomChanged(it) }, currentAspect, { sensorDegrees = it }, m) }
    }
    val cancel: @Composable () -> Unit = {
        OutlinedButton(onClick = onCancel, modifier = Modifier.height(56.dp),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(android.R.string.cancel), maxLines = 1)
        }
    }
    val view: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m, contentAlignment = Alignment.Center) {
            // 幅と高さの両方に収める (幅だけに合わせると、正方形に近い画面で下のシャッターがはみ出す)
            val w = minOf(maxWidth, maxHeight * aspect)
            if (granted) camera(Modifier.size(w, w / aspect))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        if (panelAtSide(maxWidth, maxHeight, aspect, sideWidth = 180.dp, bottomHeight = 88.dp)) Row(verticalAlignment = Alignment.CenterVertically) {
            view(Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(180.dp), contentAlignment = Alignment.Center) { cancel() }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            view(Modifier.weight(1f).fillMaxWidth())
            Box(Modifier.padding(16.dp)) { cancel() }
        }
    }
}

/**
 * 操作欄を下ではなく横に置くか。盤や映像 (縦横比 aspect = 幅/高さ) が大きく見えるほうにする。
 * 縦長のスマホでは下、横長や、折りたたみを開いた正方形に近い画面では横になることが多い
 */
fun panelAtSide(width: Dp, height: Dp, aspect: Float, sideWidth: Dp, bottomHeight: Dp): Boolean =
    minOf(width - sideWidth, height * aspect) > minOf(width, (height - bottomHeight) * aspect)

// 映像の縦横比にそろえたプレビュー (大きさは modifier で決める) と、見つけた枠
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CameraWithGrid(
    onCaptured: (Bitmap, FoundBoard) -> Unit, zoom: Float, onZoomChanged: (Float) -> Unit,
    aspect: Float, onSensorDegrees: (Int) -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 見つけた盤 (四隅は映像の幅・高さに対する 0..1 の位置)。見つからなければ null
    var grid by remember { mutableStateOf<FoundBoard?>(null) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val shape by rememberUpdatedState(aspect)
    // 画面の向きと、カメラの情報 (映像を画面と同じ向きに直すのに使う)
    val rootView = LocalView.current
    val missed = remember { mutableIntStateOf(0) }
    val cameraInfo = remember { AtomicReference<CameraInfo?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val ratio = remember {
        ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
    }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            previewResolutionSelector = ratio
            imageCaptureResolutionSelector = ratio
            imageAnalysisResolutionSelector = ratio
            imageAnalysisBackpressureStrategy = androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            setImageAnalysisAnalyzer(analysisExecutor) { image ->
                // 古い映像は捨てて、最新の 1 枚だけ盤を探す (小さく縮めて探すので速い)
                // 端末の傾きではなく画面の向きに合わせる (画面の回転を止めていても、プレビューと枠がずれないように)
                val rotation = rootView.display?.rotation ?: Surface.ROTATION_0
                val bmp = image.toUprightBitmap(cameraInfo.get()?.getSensorRotationDegrees(rotation) ?: image.imageInfo.rotationDegrees)
                image.close()
                val small = bmp.toPixelImage(480)
                // ふだんは速く探し、続けて見つからなければ時々じっくり探す (石の多い盤は候補を絞ると漏れやすい)
                val found = if (++missed.intValue % 4 != 0) BoardLocator.findQuick(small, 480, LIVE_MIN_SCORE) else BoardLocator.find(small, listOf(480), LIVE_MIN_SCORE)
                if (found != null) missed.intValue = 0
                val k = 480f / maxOf(bmp.width, bmp.height).coerceAtLeast(480)
                grid = found?.let { b -> FoundBoard(b.corners.map { ImagePoint(it.x / (bmp.width * k), it.y / (bmp.height * k)) }, b.size, b.score) }
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        // カメラの準備ができたら前の拡大率に戻し、それからは指で拡大するたびに覚えておく
        controller.initializationFuture.addListener({
            if (zoom > 1f) controller.setZoomRatio(zoom)
            controller.zoomState.observe(lifecycleOwner) { controller.cameraInfo?.let { i -> cameraInfo.set(i); onSensorDegrees(i.sensorRotationDegrees) }; onZoomChanged(it.zoomRatio) }
        }, ContextCompat.getMainExecutor(context))
        onDispose { controller.zoomState.removeObservers(lifecycleOwner); controller.unbind(); analysisExecutor.shutdown() }
    }

    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                    this.controller = controller
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        val color = MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxSize()) {
            val g = grid ?: return@Canvas
            val p = g.corners.map { Offset(it.x * size.width, it.y * size.height) }
            fun lerp(a: Offset, b: Offset, t: Float) = a + (b - a) * t
            // 見つけた路数の線を四隅から描く
            val last = g.size - 1
            for (i in 0..last) {
                val t = i.toFloat() / last
                val w = if (i == 0 || i == last) 3.dp.toPx() else 1.dp.toPx()
                drawLine(color, lerp(p[0], p[1], t), lerp(p[3], p[2], t), w)
                drawLine(color, lerp(p[0], p[3], t), lerp(p[1], p[2], t), w)
            }
            val outline = Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }
            drawPath(outline, color.copy(alpha = 0.15f))
            drawPath(outline, color, style = Stroke(3.dp.toPx()))
        }
        // 盤が見つかるまでと、撮った写真から探している間は、探していることを知らせる
        if (busy || grid == null) Surface(
            color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White, shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
        ) {
            Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(32.dp), color = Color.White)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.searching_board), style = MaterialTheme.typography.bodyMedium)
            }
        }
        // シャッター。枠が見つかっているときは目立つ色になる
        Button(
            onClick = {
                busy = true
                controller.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val raw = image.toUprightBitmap()
                        image.close()
                        // 大きすぎる写真は長い辺 2000px までに縮める (読み取りにはそれで十分)
                        val s = minOf(1f, 2000f / maxOf(raw.width, raw.height))
                        val bmp = if (s < 1f) Bitmap.createScaledBitmap(raw, (raw.width * s).toInt(), (raw.height * s).toInt(), true) else raw
                        // 撮った写真でもう一度探す。見つからなければ、直前の映像で見つけた枠を使う
                        val live = grid.takeIf { (bmp.width > bmp.height) == (shape > 1f) }
                        scope.launch {
                            val found = withContext(Dispatchers.Default) { BoardLocator.find(bmp.toPixelImage()) }
                                ?: live?.let { b -> FoundBoard(b.corners.map { ImagePoint(it.x * bmp.width, it.y * bmp.height) }, b.size, b.score) }
                                ?: FoundBoard(BoardLocator.fallback(bmp.width, bmp.height), 19, 0f)
                            busy = false
                            onCaptured(bmp, found)
                        }
                    }
                    override fun onError(exception: ImageCaptureException) { busy = false }
                })
            },
            enabled = !busy,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).size(72.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
        ) {
            if (busy) LoadingIndicator(Modifier.size(32.dp))
            else Icon(Icons.Outlined.CameraAlt, contentDescription = stringResource(R.string.camera_shutter), modifier = Modifier.size(32.dp))
        }
    }
}

// カメラの画像を、画面で見たとおりの向き (縦長に持てば縦長) の Bitmap にする
private fun ImageProxy.toUprightBitmap(deg: Int = imageInfo.rotationDegrees): Bitmap {
    val bmp = toBitmap()
    if (deg == 0) return bmp
    val m = android.graphics.Matrix().apply { postRotate(deg.toFloat()) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}
