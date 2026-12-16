package com.tksoft.goai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * OGS のレビュー中に盤の上に出す表示 (Material 3 Expressive)。
 * 丸い入れ物にクッキー型のレビューの印と「レビュー中」(ほかの人が操作していればその名前) を1行に並べ、
 * 右端の形の変わる × ボタンで終了を確かめる。出るときと消えるときは Expressive のばねで弾ませる。
 * 最初は盤の上の余白 (座標の列) に、1行目の石にかからないよう下の端を石の上の端にそろえて置く
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OgsReviewBanner(
    visible: Boolean,
    /** 「相手に操作権を渡す」「相手が操作中」など、操作権の様子 (出さなければ null) */
    status: String?,
    /** status のタップ (操作権を渡す・取り戻す)。null ならタップは下の盤に届く */
    onStatusClick: (() -> Unit)?,
    /** 盤の路数 (最初の位置を石にかからない所にするため) */
    boardSize: Int,
    onClose: () -> Unit,
    /** 動かせる範囲 (盤と同じ大きさにする)。範囲そのものはタップを受けないので、盤のタップの邪魔をしない */
    modifier: Modifier = Modifier,
) {
    val motion = MotionScheme.expressive()
    // 左のクッキー型の印をつかんでドラッグすると、盤の上のどこへでも動かせる (画面を回しても覚えておく)。
    // dx は真ん中からの横のずれ、y は盤の上の端からの位置。動かすまでは最初の位置 (石にかからない所) に置く
    var moved by rememberSaveable { mutableStateOf(false) }
    var dx by rememberSaveable { mutableFloatStateOf(0f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var bannerSize by remember { mutableStateOf(IntSize.Zero) }
    val lift by animateFloatAsState(if (dragging) 1.06f else 1f, motion.fastSpatialSpec(), label = "bannerLift")
    val handleTurn by animateFloatAsState(if (dragging) 45f else 0f, motion.defaultSpatialSpec(), label = "handleTurn")
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val areaW = with(density) { maxWidth.toPx() }
        val areaH = with(density) { maxHeight.toPx() }
        // 余白が足りなければ、盤の上の端から少しだけ上にはみ出してよい
        val overTop = with(density) { BANNER_OVER_TOP.toPx() }
        val autoY = (boardStoneTop(areaW, boardSize) - bannerSize.height).coerceAtLeast(-overTop)
        // 盤からはみ出さないよう、動かせる範囲に収める
        fun clampX(x: Float) = ((areaW - bannerSize.width) / 2f).coerceAtLeast(0f).let { x.coerceIn(-it, it) }
        fun clampY(v: Float) = v.coerceIn(-overTop, (areaH - bannerSize.height).coerceAtLeast(-overTop))
        val shownY = if (moved) clampY(y) else autoY
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(clampX(dx).roundToInt(), shownY.roundToInt()) }
                .onSizeChanged { bannerSize = it }
                .graphicsLayer { scaleX = lift; scaleY = lift },
            enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) + fadeOut(motion.fastEffectsSpec()),
        ) {
            // Surface はタップを受け止めてしまうので、ただの背景にして、× ボタン以外のタップは下の盤に届ける。
            // 動かした先で石にかかっても見えるよう、半透明にして下の盤が透けて見えるようにする
            val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            Box(
                Modifier
                    .widthIn(max = maxWidth)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = BANNER_ALPHA))
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        if (!moved) { y = autoY; moved = true }
                                        dragging = true
                                    },
                                    onDragEnd = { dragging = false; dx = clampX(dx); y = clampY(y) },
                                    onDragCancel = { dragging = false },
                                ) { change, amount ->
                                    change.consume()
                                    dx = clampX(dx + amount.x)
                                    y = clampY(y + amount.y)
                                }
                            }
                            .graphicsLayer { rotationZ = handleTurn }
                            .clip(MaterialShapes.Cookie7Sided.toShape())
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = BANNER_ALPHA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.RateReview, stringResource(R.string.ogs_review_move),
                            Modifier.size(16.dp).graphicsLayer { rotationZ = -handleTurn },
                            tint = MaterialTheme.colorScheme.onTertiary,
                        )
                    }
                    Text(
                        stringResource(R.string.ogs_review_banner),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = contentColor,
                        maxLines = 1,
                    )
                    if (!status.isNullOrEmpty()) {
                        if (onStatusClick != null) {
                            // タップで操作権を渡す・取り戻すときは、押せると分かるよう小さなボタンにする
                            FilledTonalButton(
                                onClick = onStatusClick,
                                shapes = ButtonDefaults.shapes(),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                                    contentColor = contentColor,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.heightIn(min = 28.dp).height(28.dp).weight(1f, fill = false),
                            ) {
                                Text(
                                    status,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else Text(
                            status,
                            style = MaterialTheme.typography.labelMedium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                            contentColor = contentColor,
                        ),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ogs_review_end), Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** 盤の上の余白が足りないとき、盤の上の端からはみ出してよい高さ */
private val BANNER_OVER_TOP = 10.dp

/** 「レビュー中」の表示の背景の濃さ (下の盤と石が透けて見えるように) */
private const val BANNER_ALPHA = 0.72f

/** 「レビューを終了しますか？」の確認 (Expressive の形の変わるボタン) */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OgsReviewEndDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.RateReview, null) }
            }
        },
        title = { Text(stringResource(R.string.ogs_review_end_title)) },
        text = { Text(stringResource(R.string.ogs_review_end_text)) },
        confirmButton = {
            Button(onClick = onConfirm, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ogs_review_end_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ogs_review_end_cancel))
            }
        },
    )
}
