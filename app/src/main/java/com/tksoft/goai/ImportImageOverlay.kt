package com.tksoft.goai

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// 画像から読み取った局面を直すときに、元の画像 (盤のまわり) を切り出しておく
object ImportImageCrop {
    // 盤の四隅のまわりを少し広めに切り出す
    fun crop(bitmap: Bitmap, corners: List<ImagePoint>, size: Int): Bitmap? {
        if (corners.size != 4) return null
        val l = corners.minOf { it.x }; val r = corners.maxOf { it.x }
        val t = corners.minOf { it.y }; val b = corners.maxOf { it.y }
        val cell = maxOf(r - l, b - t) / (size - 1)
        if (cell < 2) return null
        val x0 = (l - 1.2f * cell).coerceIn(0f, bitmap.width - 1f).toInt()
        val x1 = (r + 1.2f * cell).coerceIn(x0 + 1f, bitmap.width.toFloat()).toInt()
        val y0 = (t - 1.2f * cell).coerceIn(0f, bitmap.height - 1f).toInt()
        val y1 = (b + 1.2f * cell).coerceIn(y0 + 1f, bitmap.height.toFloat()).toInt()
        return runCatching { Bitmap.createBitmap(bitmap, x0, y0, x1 - x0, y1 - y0) }.getOrNull()
    }
}

/** 小窓は画面の幅の何倍まで広げられるか */
private const val MAX_WINDOW = 4f

/**
 * 元の画像を半透明の小窓で盤の上に重ねる。1 本指で動かし、ピンチで拡大・縮小し、× で閉じる。
 * 画面より大きくもできる (石を細かく見比べるため)。はじめは盤 (board、この場所の中での位置) の右上に置く
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ImportImageOverlay(image: Bitmap, board: Rect, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val img = remember(image) { image.asImageBitmap() }
    BoxWithConstraints(modifier) {
        val boxW = constraints.maxWidth.toFloat(); val boxH = constraints.maxHeight.toFloat()
        val aspect = image.width.toFloat() / image.height
        val keep = with(density) { 48.dp.toPx() }
        // 窓の幅と左上の位置。盤の大きさや場所が変わったら (たたむ・開く・回す) 置き直す
        var w by remember(image, board, boxW, boxH) { mutableFloatStateOf(board.width * 0.4f) }
        var x by remember(image, board, boxW, boxH) { mutableFloatStateOf(board.right - w - keep / 4) }
        var y by remember(image, board, boxW, boxH) { mutableFloatStateOf(board.top + board.height * 0.1f) }
        Surface(
            shape = MaterialTheme.shapes.large,
            shadowElevation = 8.dp,
            tonalElevation = 3.dp,
            modifier = Modifier
                // 画面より大きくもなるので、親の大きさに縛られずに測って置く
                .layout { measurable, constraints ->
                    val p = measurable.measure(Constraints.fixed(w.roundToInt().coerceAtLeast(1), (w / aspect).roundToInt().coerceAtLeast(1)))
                    layout(constraints.maxWidth, constraints.maxHeight) { p.place(x.roundToInt(), y.roundToInt()) }
                }
                .alpha(0.8f)  // 下の盤も透けて見えるように
                .pointerInput(board, boxW, boxH, aspect) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val newW = (w * zoom).coerceIn(minOf(boxW, boxH) * 0.2f, boxW * MAX_WINDOW)
                        val z = newW / w
                        // つまんだ所が動かないように広げる。窓が画面の外へ出きらないよう、少なくとも 48dp は残す
                        x = (x + pan.x + centroid.x * (1 - z)).coerceIn(keep - newW, boxW - keep)
                        y = (y + pan.y + centroid.y * (1 - z)).coerceIn(keep - newW / aspect, boxH - keep)
                        w = newW
                    }
                }
        ) {
            Box {
                Image(img, contentDescription = stringResource(R.string.position_source_image), contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                // × は、窓の右上が画面の外に出ていても、見えている所の右上に置く
                FilledTonalIconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .offset { IntOffset(-(x + w - boxW).coerceAtLeast(0f).roundToInt(), (-y).coerceAtLeast(0f).roundToInt()) }
                        .padding(4.dp).size(IconButtonDefaults.extraSmallContainerSize())
                ) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.position_hide_image), modifier = Modifier.size(IconButtonDefaults.extraSmallIconSize)) }
            }
        }
    }
}
