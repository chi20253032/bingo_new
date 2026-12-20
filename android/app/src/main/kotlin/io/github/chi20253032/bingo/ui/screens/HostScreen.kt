package io.github.chi20253032.bingo.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.RoomCode
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.game.HostEvent
import io.github.chi20253032.bingo.game.HostUi
import io.github.chi20253032.bingo.game.HostViewModel
import io.github.chi20253032.bingo.net.NetState
import io.github.chi20253032.bingo.ui.components.BingoBall
import io.github.chi20253032.bingo.ui.components.HistoryBoard
import io.github.chi20253032.bingo.ui.components.MiniBall
import io.github.chi20253032.bingo.ui.components.QrCode
import kotlinx.coroutines.launch

@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
}

@Composable
fun HostScreen(vm: HostViewModel, online: Boolean, tv: Boolean, settings: Settings, onBack: () -> Unit, onTheme: () -> Unit, onBgm: () -> Unit, celebrate: (String, String) -> Unit) {
    LaunchedEffect(Unit) { vm.start(online) }
    KeepScreenOn()
    val ui by vm.ui.collectAsState()
    val snack = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is HostEvent.Joined -> snack.showSnackbar("${e.name} さんが参加しました")
                is HostEvent.BingoBy -> celebrate("BINGO!", "${e.name} さん")
                HostEvent.CodeRotated -> snack.showSnackbar("コードが使用中のため新しいコードを発行しました")
            }
        }
    }
    androidx.activity.compose.BackHandler { if (ui.drawn.isNotEmpty()) confirm = "home" else onBack() }
    val drawFocus = remember { FocusRequester() }
    LaunchedEffect(tv, ui.loaded) { if (tv && ui.loaded) runCatching { drawFocus.requestFocus() } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text(if (online) "オンライン・ホスト" else "オフライン") },
                navigationIcon = { IconButton(onClick = { if (ui.drawn.isNotEmpty()) confirm = "home" else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る") } },
                actions = { TopActions(onTheme, onBgm) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
        modifier = Modifier.onPreviewKeyEvent { ev ->
            // Remote / keyboard: centre, Enter or Space draws (web: Space / Enter).
            if (ev.type == KeyEventType.KeyUp && (ev.key == Key.MediaPlayPause || ev.key == Key.Spacebar)) { vm.draw(); true } else false
        },
    ) { pad ->
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
            val wide = tv || isWide(maxWidth, maxHeight)
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = if (tv) 48.dp else 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Stage(ui, vm, tv, true, drawFocus, Modifier.weight(1.25f).fillMaxSize(), onUndo = { confirm = "undo" }, onReset = { confirm = "reset" })
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        SidePanels(ui, online, settings, tv)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Stage(ui, vm, tv, false, drawFocus, Modifier.fillMaxWidth(), onUndo = { confirm = "undo" }, onReset = { confirm = "reset" })
                    SidePanels(ui, online, settings, tv)
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }

    confirm?.let { what ->
        val last = ui.last
        val (title, text, ok) = when (what) {
            "undo" -> Triple("取り消す?", "最後に抽選した「${last?.let { "${Bingo.letterOf(it)}-$it" }}」を取り消します。", "取り消す")
            "reset" -> Triple("リセットしますか?", "抽選履歴をすべて消して最初からやり直します。" + if (online) "参加者には新しいカードが配られます。" else "", "リセット")
            else -> Triple("ホームに戻る?", "抽選の記録はこの端末に保存されています。" + if (online) "ルームは閉じられます。" else "", "戻る")
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(when (what) { "undo" -> Icons.AutoMirrored.Rounded.Undo; "reset" -> Icons.Rounded.RestartAlt; else -> Icons.AutoMirrored.Rounded.ArrowBack }, null) },
            title = { Text(title) }, text = { Text(text) },
            confirmButton = { TextButton(onClick = { confirm = null; when (what) { "undo" -> vm.undo(); "reset" -> vm.reset(); else -> onBack() } }) { Text(ok) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun Stage(ui: HostUi, vm: HostViewModel, tv: Boolean, wideStage: Boolean, drawFocus: FocusRequester, modifier: Modifier, onUndo: () -> Unit, onReset: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = {}, label = { Text("${ui.drawn.size} / 75") }, leadingIcon = { Icon(Icons.Rounded.Tag, null) })
            Spacer(Modifier.weight(1f))
            if (ui.online) AssistChip(onClick = {}, label = { Text("${ui.players} 人") }, leadingIcon = { Icon(Icons.Rounded.Group, null) })
        }
        BingoBall(ui.display, ui.drawn.size, ui.rolling, (if (wideStage) Modifier.weight(1f, fill = false) else Modifier.fillMaxWidth(.85f)).widthIn(max = if (tv) 520.dp else 440.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ui.drawn.takeLast(8).reversed().forEachIndexed { i, n -> MiniBall(n, i == 0) }
        }
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = vm::draw, modifier = Modifier.focusRequester(drawFocus)) {
                    Icon(Icons.Rounded.Casino, "抽選", Modifier.size(28.dp))
                }
            },
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        ) {
            IconButton(onClick = onUndo, enabled = ui.drawn.isNotEmpty() && !ui.rolling) { Icon(Icons.AutoMirrored.Rounded.Undo, "1つ取り消し") }
            IconButton(onClick = onReset, enabled = ui.drawn.isNotEmpty() && !ui.rolling) { Icon(Icons.Rounded.RestartAlt, "リセット") }
        }
        Text(if (tv) "決定ボタンで抽選" else "残り ${ui.remaining}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        LinearWavyProgressIndicator(progress = { ui.drawn.size / 75f }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SidePanels(ui: HostUi, online: Boolean, settings: Settings, tv: Boolean) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    if (online) {
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.primaryContainer).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (ui.net) {
                    NetState.ONLINE -> Box(Modifier.size(10.dp).clip(CircleShape).background(cs.primary))
                    NetState.ERROR -> Box(Modifier.size(10.dp).clip(CircleShape).background(cs.error))
                    else -> LoadingIndicator(Modifier.size(24.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    when (ui.net) {
                        NetState.ONLINE -> "ルーム公開中"; NetState.CONNECTING -> "ルーム作成中…"
                        NetState.RECONNECTING -> if (ui.netDetail == "restore") "ルームを復元中…" else "再接続中…"
                        NetState.ERROR -> "接続エラー:${ui.netDetail ?: ""}"
                    },
                    style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ルームコード", style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer.copy(alpha = .8f))
                    Text(ui.code, fontSize = if (tv) 56.sp else 40.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                    Text("QRを読み取るか「参加する」でコードを入力。Web版からも参加できます。", style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer.copy(alpha = .85f))
                    if (!tv) TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "ビンゴに参加しよう!コード ${ui.code}\n${RoomCode.joinUrl(ui.code)}")
                        context.startActivity(Intent.createChooser(send, "参加リンクを共有"))
                    }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.size(6.dp)); Text("リンクを共有") }
                }
                if (ui.code.isNotEmpty()) QrCode(RoomCode.joinUrl(ui.code), Modifier.size(if (tv) 180.dp else 132.dp))
            }
        }
    }
    Section("抽選履歴")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(16.dp)) {
        HistoryBoard(ui.drawn, cell = if (tv) 28.dp else 22.dp)
    }
    if (online) {
        Section("ビンゴ・リーチ")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            if (ui.winners.isEmpty()) {
                SegmentedListItem(onClick = {}, shapes = ListItemDefaults.segmentedShapes(0, 1)) { Text("まだいません", color = cs.onSurfaceVariant) }
            }
            ui.winners.forEachIndexed { i, w ->
                SegmentedListItem(
                    onClick = {}, shapes = ListItemDefaults.segmentedShapes(i, ui.winners.size),
                    leadingContent = {
                        Box(Modifier.size(40.dp).clip((if (w.bingo > 0) MaterialShapes.SoftBurst else MaterialShapes.Circle).toShape())
                            .background(if (w.bingo > 0) cs.tertiary else cs.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(if (w.bingo > 0) Icons.Rounded.EmojiEvents else Icons.Rounded.Bolt, null, tint = if (w.bingo > 0) cs.onTertiary else cs.onPrimaryContainer)
                        }
                    },
                    supportingContent = {
                        Text(listOfNotNull(
                            if (w.bingo > 0) "ビンゴ ${w.bingo} 列" + (w.at?.let { "($it 個目)" } ?: "") else null,
                            if (w.reach > 0) "リーチ ${w.reach}" else null,
                        ).joinToString(" "))
                    },
                ) { Text(w.name) }
            }
        }
    }
    Section("設定")
    SettingSwitches(
        listOf(
            SwitchRow("抽選演出", "数字がルーレットのように回る", settings.animation, Icons.Rounded.Animation) { v -> scope.launch { app.store.update { it.copy(animation = v) } } },
            SwitchRow("効果音", "ドラムロールと決定音", settings.sfx, Icons.Rounded.GraphicEq) { v -> scope.launch { app.store.update { it.copy(sfx = v) } } },
            SwitchRow("読み上げ", "「B の 5」のように音声で", settings.voice, Icons.Rounded.RecordVoiceOver) { v -> scope.launch { app.store.update { it.copy(voice = v) } } },
        ),
    )
    Spacer(Modifier.height(24.dp))
}
