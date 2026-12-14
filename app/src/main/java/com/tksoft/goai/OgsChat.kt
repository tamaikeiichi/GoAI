package com.tksoft.goai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * OGS の対局中のチャット欄 (Material 3 Expressive)。
 * 大きな角丸の入れ物に、自分の発言は右・相手の発言は左の吹き出しで並べ、下に丸い入力欄と送信ボタンを置く。
 * 続けて同じ人が書いた吹き出しは角を小さくしてひとまとまりにし、相手のまとまりの最後には頭文字を
 * Expressive の形 (クッキー型) に入れて出す。動きは Expressive のモーション (ばね) にする
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OgsChatPanel(
    lines: List<OgsChatLine>,
    myId: Long?,
    canSend: Boolean,
    onSend: (String) -> Boolean,
    modifier: Modifier = Modifier,
    /** 下部バーを隠して大きくしているか */
    expanded: Boolean = false,
    /** 吹き出しの所をタップしたとき (大きくする・元に戻す)。null ならタップしても何もしない */
    onToggleExpand: (() -> Unit)? = null,
    /** 入力欄に薄く出す説明 */
    hint: String = stringResource(R.string.ogs_chat_hint),
    /** チャット欄を閉じる (終わった対局のチャット)。null なら閉じるボタンを出さない */
    onClose: (() -> Unit)? = null,
) {
    // アプリのテーマは標準のモーションなので、チャット欄だけ Expressive の弾むモーションを使う
    val motion = MotionScheme.expressive()
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val listState = rememberLazyListState()
            // 新しい行が来たら一番下へ
            LaunchedEffect(lines.size) {
                if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (lines.isEmpty()) EmptyChat(Modifier.align(Alignment.Center))
                else LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(lines, key = { _, l -> l.id }) { i, line ->
                        ChatBubble(
                            line = line,
                            mine = myId != null && line.playerId == myId,
                            firstOfGroup = lines.getOrNull(i - 1)?.playerId != line.playerId,
                            lastOfGroup = lines.getOrNull(i + 1)?.playerId != line.playerId,
                            modifier = Modifier.animateItem(
                                fadeInSpec = motion.fastEffectsSpec(),
                                placementSpec = motion.defaultSpatialSpec(),
                                fadeOutSpec = motion.fastEffectsSpec(),
                            ),
                        )
                    }
                }
                if (onClose != null) IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Default.Close, stringResource(R.string.ogs_chat_close))
                }
            }
            // 幅が狭いとき (正方形の画面の右の列など) は送信ボタンを小さくして、入力欄の幅を残す
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                ChatInput(canSend, hint, motion, compact = maxWidth < COMPACT_WIDTH, onSend = onSend)
            }
        }
    }
    // 入力欄と送信ボタンは自分でタップを受けるので、それ以外 (吹き出しの所) のタップで大きさを切り替える
    if (onToggleExpand != null) Surface(
        onClick = onToggleExpand,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    ) else Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    )
}

/** まだ誰も書いていないとき: クッキー型の中の吹き出しの絵と一言 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyChat(modifier: Modifier) {
    Row(
        modifier = modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialShapes.Cookie9Sided.toShape(),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(20.dp))
            }
        }
        Text(
            stringResource(R.string.ogs_chat_empty),
            style = MaterialTheme.typography.bodyMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatBubble(
    line: OgsChatLine,
    mine: Boolean,
    firstOfGroup: Boolean,
    lastOfGroup: Boolean,
    modifier: Modifier = Modifier,
) {
    val big = 20.dp
    val small = 6.dp
    // 同じ人の続きの吹き出しは、話し手の側の角を小さくしてつなげる
    val shape = if (mine) RoundedCornerShape(
        topStart = big, topEnd = if (firstOfGroup) big else small,
        bottomEnd = if (lastOfGroup) big else small, bottomStart = big,
    ) else RoundedCornerShape(
        topStart = if (firstOfGroup) big else small, topEnd = big,
        bottomEnd = big, bottomStart = if (lastOfGroup) big else small,
    )
    Column(
        modifier = modifier.fillMaxWidth().padding(top = if (firstOfGroup) 6.dp else 0.dp),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        if (firstOfGroup) {
            val move = line.moveNumber?.let { stringResource(R.string.ogs_chat_move, it) }
            val label = listOfNotNull(line.username.takeIf { !mine && it.isNotEmpty() }, move).joinToString(" · ")
            if (label.isNotEmpty()) Text(
                label,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // 相手の名前は、頭文字の列の分だけ右から始めて吹き出しとそろえる
                modifier = Modifier.padding(start = if (mine) 12.dp else AVATAR_SIZE + 8.dp + 12.dp, end = 12.dp, bottom = 2.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!mine) {
                // 相手のまとまりの最後の吹き出しの横にだけ頭文字を出す (ほかは同じ幅を空けてそろえる)
                if (lastOfGroup) Avatar(line.username)
                else Spacer(Modifier.size(AVATAR_SIZE))
            }
            Surface(
                shape = shape,
                color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(max = 280.dp),
            ) {
                Text(
                    line.body,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** 相手の名前の頭文字をクッキー型に入れたもの */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Avatar(name: String) {
    Box(
        modifier = Modifier
            .size(AVATAR_SIZE)
            .clip(MaterialShapes.Cookie6Sided.toShape()),
        contentAlignment = Alignment.Center,
    ) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxSize()) {}
        Text(
            name.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

/**
 * 丸い入力欄と送信ボタン。送信ボタンは Expressive の形の変わるアイコンボタン (押すと丸から角丸の四角へ)。
 * 書けるようになると弾んで大きくなる (それまでは少し小さく、薄い色)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatInput(canSend: Boolean, hint: String, motion: MotionScheme, compact: Boolean, onSend: (String) -> Boolean) {
    val height = if (compact) INPUT_HEIGHT_COMPACT else INPUT_HEIGHT
    var text by rememberSaveable { mutableStateOf("") }
    val ready = canSend && text.isNotBlank()
    fun send() {
        if (ready && onSend(text)) text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(MAX_CHAT_LENGTH) },
                enabled = canSend,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxWidth().heightIn(min = height),
                decorationBox = { inner ->
                    Box(
                        Modifier.heightIn(min = height).padding(horizontal = if (compact) 14.dp else 20.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        // 画面が狭くて入りきらなければ流す
                        if (text.isEmpty()) MarqueeText(hint, style = textStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                },
            )
        }
        val scale by animateFloatAsState(if (ready) 1f else 0.86f, motion.fastSpatialSpec(), label = "sendScale")
        FilledIconButton(
            onClick = { send() },
            shapes = IconButtonDefaults.shapes(),
            enabled = ready,
            modifier = Modifier
                .size(
                    if (compact) IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Uniform)
                    else IconButtonDefaults.mediumContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                )
                .graphicsLayer { scaleX = scale; scaleY = scale },
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.ogs_chat_send), Modifier.size(if (compact) 20.dp else 24.dp))
        }
    }
}

private val AVATAR_SIZE = 28.dp
private val INPUT_HEIGHT = 56.dp
private val INPUT_HEIGHT_COMPACT = 40.dp
/** これより狭ければ送信ボタンを小さくする */
private val COMPACT_WIDTH = 260.dp

/** OGS のチャットの1行の長さの上限 (サイトの入力欄と同じくらい) */
private const val MAX_CHAT_LENGTH = 500
