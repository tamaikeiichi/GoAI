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
 * 丸い入れ物にクッキー型のレビューの印と「レビュー中」(ほかの人が操作していればその名前) を並べ、
 * 右端の形の変わる × ボタンで終了を確かめる。出るときと消えるときは Expressive のばねで弾ませる
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OgsReviewBanner(
    visible: Boolean,
    /** 操作している人の名前 (自分が操作していれば null) */
    controllerName: String?,
    onClose: () -> Unit,
    /** 動かせる範囲 (盤と同じ大きさにする)。範囲そのものはタップを受けないので、盤のタップの邪魔をしない */
    modifier: Modifier = Modifier,
) {
    val motion = MotionScheme.expressive()
    // 左のクッキー型の印をつかんでドラッグすると、盤の上のどこへでも動かせる (画面を回しても覚えておく)
    var dx by rememberSaveable { mutableFloatStateOf(0f) }
    var dy by rememberSaveable { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var bannerSize by remember { mutableStateOf(IntSize.Zero) }
    val lift by animateFloatAsState(if (dragging) 1.06f else 1f, motion.fastSpatialSpec(), label = "bannerLift")
    val handleTurn by animateFloatAsState(if (dragging) 45f else 0f, motion.defaultSpatialSpec(), label = "handleTurn")
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val areaW = with(density) { maxWidth.toPx() }
        val areaH = with(density) { maxHeight.toPx() }
        val top = with(density) { BANNER_TOP.toPx() }
        // 盤からはみ出さないよう、動かせる範囲に収める (TopCenter からのずれ)
        fun clampX(x: Float) = ((areaW - bannerSize.width) / 2f).coerceAtLeast(0f).let { x.coerceIn(-it, it) }
        fun clampY(y: Float) = y.coerceIn(-top, (areaH - bannerSize.height - top).coerceAtLeast(-top))
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = BANNER_TOP)
                .offset { IntOffset(clampX(dx).roundToInt(), clampY(dy).roundToInt()) }
                .onSizeChanged { bannerSize = it }
                .graphicsLayer { scaleX = lift; scaleY = lift },
            enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) + fadeOut(motion.fastEffectsSpec()),
        ) {
            // Surface はタップを受け止めてしまうので、ただの背景にして、× ボタン以外のタップは下の盤に届ける。
            // 石を置く所に少しかかるので、半透明にして下の盤が透けて見えるようにする
            val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = BANNER_ALPHA))
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { dragging = true },
                                    onDragEnd = { dragging = false; dx = clampX(dx); dy = clampY(dy) },
                                    onDragCancel = { dragging = false },
                                ) { change, amount ->
                                    change.consume()
                                    dx = clampX(dx + amount.x)
                                    dy = clampY(dy + amount.y)
                                }
                            }
                            .graphicsLayer { rotationZ = handleTurn }
                            .clip(MaterialShapes.Cookie7Sided.toShape())
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = BANNER_ALPHA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.RateReview, stringResource(R.string.ogs_review_move),
                            Modifier.size(18.dp).graphicsLayer { rotationZ = -handleTurn },
                            tint = MaterialTheme.colorScheme.onTertiary,
                        )
                    }
                    Column {
                        Text(
                            stringResource(R.string.ogs_review_banner),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = contentColor,
                            maxLines = 1,
                        )
                        if (!controllerName.isNullOrEmpty()) Text(
                            stringResource(R.string.ogs_review_controller, controllerName),
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                        modifier = Modifier.size(IconButtonDefaults.extraSmallContainerSize()),
                    ) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ogs_review_end), Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private val BANNER_TOP = 4.dp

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
