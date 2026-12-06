package com.tksoft.goai

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * OGS のログイン画面。OGS のサイトを WebView で開き、利用者が OGS に直接ログインする
 * (パスワードはこのアプリを通らない)。ページを開くたびに onPage を呼び、ログインできたかを確かめる
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OgsLoginDialog(onPage: () -> Unit, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.ogs_login_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                }
                Text(
                    stringResource(R.string.ogs_login_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    CookieManager.getInstance().flush()
                                    onPage()
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val url = request?.url?.toString() ?: return false
                                    if (!isOgsRegisterUrl(url)) return false
                                    openInBrowser(context, url)
                                    return true
                                }

                                // OGS の画面はページを読み直さずに移ることがあるので、履歴が変わったときも確かめる
                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    // 新規登録の画面はアプリの中では開かない (アカウントは OGS のサイトで作ってもらう)。
                                    // ブラウザで開き、この画面はログインに戻す
                                    if (url != null && isOgsRegisterUrl(url)) {
                                        openInBrowser(context, url)
                                        view?.loadUrl(OGS_SIGN_IN_URL)
                                        return
                                    }
                                    CookieManager.getInstance().flush()
                                    onPage()
                                }
                            }
                            loadUrl(OGS_SIGN_IN_URL)
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}

/**
 * 自動マッチングの相手を探している間のポップアップ。対局条件を変えるか、キャンセルできる。
 * 相手を探しているのか、通信の不調で止まっているのかが分かるよう、OGS とのつながり・サーバーが受け付けたか・
 * 経過時間・条件に合いそうな待っている人の数を出す
 */
@Composable
fun OgsSearchDialog(
    prefs: OgsMatchPrefs,
    connected: Boolean,
    confirmed: Boolean,
    sentAt: Long,
    startedAt: Long,
    /** 自分の棋力の幅で待っている人の数 (条件ごと、多い順) */
    waiting: List<Pair<Triple<Int, OgsSpeed, OgsTimeSystem>, Int>>,
    onChangeSettings: () -> Unit,
    onCancel: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val noReply = connected && !confirmed && now - sentAt > SEARCH_NO_REPLY_MS
    val trouble = !connected || noReply
    val statusText = when {
        !connected -> stringResource(R.string.ogs_search_disconnected)
        noReply -> stringResource(R.string.ogs_search_no_reply)
        !confirmed -> stringResource(R.string.ogs_search_sending)
        else -> stringResource(R.string.ogs_searching)
    }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        text = {
            // 背の低い画面 (横にしたスマホなど) でも全部見られるようにスクロールさせる
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (trouble) Icon(
                        Icons.Outlined.CloudOff, null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.error,
                    ) else CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (trouble) MaterialTheme.colorScheme.error else LocalContentColor.current,
                    )
                }
                // 受け付けられていれば、経過時間と、棋力の幅で待っている人の条件 (条件を変えればすぐ打てるかの目安)
                if (confirmed && connected) {
                    val sec = ((now - startedAt) / 1000).coerceAtLeast(0)
                    Text(
                        stringResource(R.string.ogs_search_elapsed, "%d:%02d".format(sec / 60, sec % 60)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (waiting.isEmpty()) Text(
                        stringResource(R.string.ogs_search_waiting_none),
                        style = MaterialTheme.typography.bodyMedium,
                    ) else {
                        val lines = waiting.take(4).map { (c, n) ->
                            val (size, speed, system) = c
                            val label = listOf(
                                stringResource(R.string.board_size_format, size),
                                stringResource(speedLabel(speed)),
                                stringResource(if (system == OgsTimeSystem.BYOYOMI) R.string.ogs_byoyomi else R.string.ogs_fischer),
                            ).joinToString("・")
                            stringResource(R.string.ogs_search_waiting_entry, label, n)
                        }
                        Text(
                            stringResource(R.string.ogs_search_waiting_title) + "\n" + lines.joinToString("\n"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Text(
                    ogsPrefsSummary(prefs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
        dismissButton = { TextButton(onClick = onChangeSettings) { Text(stringResource(R.string.ogs_change_settings)) } },
    )
}

/** find_match を送ってからこれだけたってもサーバーが受け付けなければ、通信の不調として知らせる */
private const val SEARCH_NO_REPLY_MS = 10_000L

/** 対局条件を1行にまとめたもの ("9路・13路 / ラピッド / 秒読み / 日本ルール") */
@Composable
private fun ogsPrefsSummary(p: OgsMatchPrefs): String {
    val sizes = p.sizes.sorted().map { stringResource(R.string.board_size_format, it) }
    val speeds = p.speeds.sortedBy { it.ordinal }.map { stringResource(speedLabel(it)) }
    return listOf(
        sizes.joinToString("・"),
        speeds.joinToString("・"),
        stringResource(if (p.system == OgsTimeSystem.BYOYOMI) R.string.ogs_byoyomi else R.string.ogs_fischer),
        stringResource(ogsRulesLabel(p.rules)),
    ).joinToString(" / ")
}

private fun speedLabel(s: OgsSpeed) = when (s) {
    OgsSpeed.BLITZ -> R.string.ogs_speed_blitz
    OgsSpeed.RAPID -> R.string.ogs_speed_rapid
    OgsSpeed.LIVE -> R.string.ogs_speed_live
}

/** OGS の対局条件。盤の大きさと速さは複数選べる (どれか1つは選ぶ) */
@Composable
fun OgsMatchSettingsDialog(
    initial: OgsMatchPrefs,
    user: OgsUser?,
    available: Collection<OgsAvailableEntry>,
    recent: Map<String, Map<String, Map<String, Int>>>?,
    onRankRangeChange: (lower: Int, upper: Int) -> Unit,
    onDismiss: () -> Unit,
    onSave: (OgsMatchPrefs) -> Unit,
    onSignOut: () -> Unit,
) {
    var p by remember { mutableStateOf(initial) }
    // ログインの確認が後から終わって段級位が分かったときも取り直す
    LaunchedEffect(p.lowerRankDiff, p.upperRankDiff, user?.ranking) { onRankRangeChange(p.lowerRankDiff, p.upperRankDiff) }
    // OGS のサイトと同じく、今待っている人がいる条件は緑、最近よく選ばれている条件は灰色の枠にする
    val activity = OgsActivityModel(
        available, recent, user?.id, user?.ranking?.takeIf { !it.isNaN() }, p.lowerRankDiff, p.upperRankDiff,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        // ログインしていれば、タイトルにアカウント名・段級位・レーティングを出す
        title = {
            if (user == null) Text(stringResource(R.string.ogs_match_settings))
            else {
                // 「アカウント名 [段級位] レーティング」
                val rank = OgsCoord.rankText(user.ranking)?.let { " [$it]" } ?: ""
                val rating = user.rating.takeIf { !it.isNaN() }?.let { " ${it.roundToInt()}" } ?: ""
                Text(user.username + rank + rating)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActivityLegend()
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ogs_board_size), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsMatchPrefs.SIZES.forEach { n ->
                        val on = n in p.sizes
                        FilterChip(on, {
                            val next = if (on) p.sizes - n else p.sizes + n
                            if (next.isNotEmpty()) p = p.copy(sizes = next)
                        }, { Text(stringResource(R.string.board_size_format, n)) }, border = activityBorder(on, activity.size(n)))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ogs_speed), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsSpeed.entries.forEach { s ->
                        val on = s in p.speeds
                        FilterChip(on, {
                            val next = if (on) p.speeds - s else p.speeds + s
                            if (next.isNotEmpty()) p = p.copy(speeds = next)
                        }, { Text(stringResource(speedLabel(s))) }, border = activityBorder(on, activity.speed(p.sizes, s, p.system)))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ogs_time_system), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsTimeSystem.entries.forEach { t ->
                        val label = if (t == OgsTimeSystem.BYOYOMI) R.string.ogs_byoyomi else R.string.ogs_fischer
                        FilterChip(
                            p.system == t, { p = p.copy(system = t) }, { Text(stringResource(label)) },
                            border = activityBorder(p.system == t, activity.system(p.sizes, p.speeds, t)),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.rules), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // null は「こだわらない」
                    (Rules.entries + null).forEach { r ->
                        FilterChip(p.rules == r, { p = p.copy(rules = r) }, { Text(stringResource(ogsRulesLabel(r))) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ogs_handicap), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsHandicap.entries.forEach { h ->
                        val label = when (h) {
                            OgsHandicap.STANDARD -> R.string.ogs_handicap_standard
                            OgsHandicap.ENABLED -> R.string.ogs_handicap_enabled
                            OgsHandicap.DISABLED -> R.string.ogs_handicap_disabled
                        }
                        FilterChip(p.handicap == h, { p = p.copy(handicap = h) }, { Text(stringResource(label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.ogs_rank_range), style = MaterialTheme.typography.labelLarge)
                RankDiffSlider(stringResource(R.string.ogs_rank_lower, p.lowerRankDiff), p.lowerRankDiff) {
                    p = p.copy(lowerRankDiff = it)
                }
                RankDiffSlider(stringResource(R.string.ogs_rank_upper, p.upperRankDiff), p.upperRankDiff) {
                    p = p.copy(upperRankDiff = it)
                }
                if (user != null) {
                    Spacer(Modifier.height(8.dp))
                    // アカウント名はタイトルに出しているので、ここはログアウトのボタンだけ
                    TextButton(onClick = onSignOut, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.ogs_sign_out))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(p) }) { Text(stringResource(R.string.settings_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** 今待っている人がいる条件の枠の色 (緑)。暗いテーマでは明るい緑 */
@Composable
private fun waitingColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF6DD58C) else Color(0xFF1E8E3E)

/** 対局条件のボタンの枠: 待っている人がいれば緑、よく選ばれていれば灰色の、やや太い線 */
@Composable
private fun activityBorder(selected: Boolean, a: OgsActivity): BorderStroke {
    val color = when (a) {
        OgsActivity.WAITING -> waitingColor()
        OgsActivity.POPULAR -> MaterialTheme.colorScheme.outline
        OgsActivity.NONE -> null
    }
    return if (color == null) FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
    else BorderStroke(ACTIVITY_BORDER_WIDTH, color)
}

private val ACTIVITY_BORDER_WIDTH = 2.dp

/** 枠の色の意味 */
@Composable
private fun ActivityLegend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendItem(waitingColor(), stringResource(R.string.ogs_activity_waiting))
        LegendItem(MaterialTheme.colorScheme.outline, stringResource(R.string.ogs_activity_popular))
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width = 20.dp, height = 12.dp).border(ACTIVITY_BORDER_WIDTH, color, RoundedCornerShape(4.dp)))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RankDiffSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt().coerceIn(0, OgsMatchPrefs.MAX_RANK_DIFF)) },
        valueRange = 0f..OgsMatchPrefs.MAX_RANK_DIFF.toFloat(),
        steps = OgsMatchPrefs.MAX_RANK_DIFF - 1,
    )
}

/** 整地中に盤の下に出すカード: 死に石をタップで選び、同意するか対局に戻る */
@Composable
fun OgsStoneRemovalCard(
    secondsLeft: Double?,
    onAccept: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp,
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 12.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.ogs_stone_removal), style = MaterialTheme.typography.bodyMedium)
            // OGS のサイトと同じく、整地が自動で終わるまでの残り時間を出す
            secondsLeft?.let {
                val sec = ceil(it).toInt()
                Text(
                    stringResource(R.string.ogs_stone_removal_left, "%d:%02d".format(sec / 60, sec % 60)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sec <= 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onResume) { Text(stringResource(R.string.ogs_resume)) }
                TextButton(onClick = onAccept) { Text(stringResource(R.string.ogs_accept)) }
            }
        }
    }
}

private fun ogsRulesLabel(r: Rules?) = r?.label ?: R.string.ogs_rules_any

/** OGS の新規登録の画面か (アプリの中ではアカウントを作らせない) */
private fun isOgsRegisterUrl(url: String): Boolean {
    val uri = android.net.Uri.parse(url)
    val host = uri.host ?: return false
    return (host == "online-go.com" || host.endsWith(".online-go.com")) &&
        (uri.path ?: "").trimEnd('/').let { it == "/register" || it.startsWith("/register/") }
}

private fun openInBrowser(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** OGS の対局中に接続が切れて、つなぎ直しているあいだに出す帯 */
@Composable
fun OgsReconnectingBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            Text(stringResource(R.string.ogs_reconnecting), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * OGS のボットを選ぶ画面。盤の大きさと速さを選び、受けてくれそうなボットをタップすると挑戦状を送る。
 * 対局はレーティングなし・互先 (デバッグや練習のため、段級位は動かない)。受けないボットは薄くする
 */
@Composable
fun OgsBotsDialog(
    bots: List<OgsBot>,
    prefs: OgsMatchPrefs,
    onChallenge: (bot: OgsBot, size: Int, speed: OgsSpeed) -> Unit,
    onDismiss: () -> Unit,
) {
    var size by remember { mutableStateOf(prefs.sizes.minOrNull() ?: 9) }
    var speed by remember { mutableStateOf(prefs.speeds.minByOrNull { it.ordinal } ?: OgsSpeed.RAPID) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ogs_bots)) },
        text = {
            // 条件の選択とボットの一覧は、どちらも自分の中でスクロールする。背の低い画面 (横長) では高さを分け合い、
            // どちらかが画面を占めてもう一方が見えなくなることがないようにする
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                Text(
                    stringResource(R.string.ogs_bots_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsMatchPrefs.SIZES.forEach { n ->
                        FilterChip(size == n, { size = n }, { Text(stringResource(R.string.board_size_format, n)) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OgsSpeed.entries.forEach { s ->
                        FilterChip(speed == s, { speed = s }, { Text(stringResource(speedLabel(s))) })
                    }
                }
                }
                HorizontalDivider()
                if (bots.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 16.dp)) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(16.dp))
                        Text(stringResource(R.string.ogs_bots_loading), style = MaterialTheme.typography.bodyMedium)
                    }
                } else Column(Modifier.heightIn(max = 360.dp).weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    // 受けてくれそうなボットを先に
                    val sorted = bots.sortedBy { it.timeControlFor(size, speed, prefs.system) == null }
                    sorted.forEach { bot ->
                        val ok = bot.timeControlFor(size, speed, prefs.system) != null
                        val rank = OgsCoord.rankText(bot.ranking)?.let { " [$it]" } ?: ""
                        Surface(
                            onClick = { onChallenge(bot, size, speed) },
                            enabled = ok,
                            shape = RoundedCornerShape(12.dp),
                            color = androidx.compose.ui.graphics.Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                bot.username + rank,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (ok) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** ボットに挑戦状を送って、受けてもらうのを待っているあいだのポップアップ */
@Composable
fun OgsBotWaitingDialog(botName: String, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.ogs_bot_waiting, botName), style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}
