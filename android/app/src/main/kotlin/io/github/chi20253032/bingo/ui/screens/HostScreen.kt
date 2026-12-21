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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.OutlinedTextField
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.Rules
import io.github.chi20253032.bingo.core.Standing
import io.github.chi20253032.bingo.data.VoiceStyle
import io.github.chi20253032.bingo.label
import io.github.chi20253032.bingo.tr
import io.github.chi20253032.bingo.ui.components.FloatingReactions
import io.github.chi20253032.bingo.ui.components.FloatingReactionsLayer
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
    val reactions = remember { FloatingReactions() }
    var rulesOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Rules, List<String>>?>(null) }
    var person by remember { mutableStateOf<Pair<String, Standing>?>(null) }
    val scope = rememberCoroutineScope()
    KeepScreenOn()
    val ui by vm.ui.collectAsState()
    val snack = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is HostEvent.Joined -> scope.launch { snack.showSnackbar(tr("${e.name} さんが参加しました", "${e.name} joined")) }
                HostEvent.DisplayJoined -> scope.launch { snack.showSnackbar(tr("画面が接続されました", "A display connected")) }
                is HostEvent.Won -> celebrate("BINGO!", e.winners.joinToString(" / ") { it.name + tr(" さん", "") + (it.prize?.let { p -> " 🎁 $p" } ?: "") })
                is HostEvent.Reaction -> reactions.add(e.e, e.name)
                HostEvent.CodeRotated -> scope.launch { snack.showSnackbar(tr("コードが使用中のため新しいコードを発行しました", "That code was in use, so a new one was created")) }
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
                title = { Text(if (online) tr("オンライン・ホスト", "Online host") else tr("オフライン", "Offline")) },
                navigationIcon = { IconButton(onClick = { if (ui.drawn.isNotEmpty()) confirm = "home" else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("戻る", "Back")) } },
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
                    Stage(ui, vm, tv, true, drawFocus, Modifier.weight(1.25f).fillMaxSize(), onUndo = { confirm = "undo" }, onReset = { confirm = "reset" }, onRules = { rulesOpen = true })
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        SidePanels(ui, vm, online, settings, tv, onRules = { rulesOpen = true }, onPerson = { a, w -> person = a to w })
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Stage(ui, vm, tv, false, drawFocus, Modifier.fillMaxWidth(), onUndo = { confirm = "undo" }, onReset = { confirm = "reset" }, onRules = { rulesOpen = true })
                    SidePanels(ui, vm, online, settings, tv, onRules = { rulesOpen = true }, onPerson = { a, w -> person = a to w })
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }

    FloatingReactionsLayer(reactions)
    if (rulesOpen) RulesSheet(ui.rules, ui.prizes, onDismiss = { rulesOpen = false }, onApply = { r, p ->
        rulesOpen = false
        if (r != ui.rules && ui.drawn.isNotEmpty()) pending = r to p else vm.newGame(r, p, force = false)
    })
    pending?.let { (r, p) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("新しいゲームを始めますか?", "Start a new game?")) },
            text = { Text(tr("ルールを変えると、今の抽選は終了して新しいゲームになります。", "Changing the rules ends the current game and starts a new one.")) },
            confirmButton = { TextButton(onClick = { pending = null; vm.newGame(r, p, force = false) }) { Text(tr("始める", "Start")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("キャンセル", "Cancel")) } },
        )
    }
    person?.let { (what, w) ->
        var name by remember(w.pid) { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { person = null },
            title = { Text(if (what == "kick") tr("退出させますか?", "Remove player?") else tr("名前を変更", "Rename")) },
            text = {
                if (what == "kick") Text(tr("${w.name} さんは、このルームに再参加できなくなります。", "${w.name} will not be able to rejoin this room."))
                else OutlinedTextField(name, { name = it.take(20) }, singleLine = true)
            },
            confirmButton = { TextButton(onClick = { person = null; if (what == "kick") vm.kick(w.pid) else vm.rename(w.pid, name) }) { Text(if (what == "kick") tr("退出させる", "Remove") else "OK") } },
            dismissButton = { TextButton(onClick = { person = null }) { Text(tr("キャンセル", "Cancel")) } },
        )
    }

    confirm?.let { what ->
        val last = ui.last?.let { "${Bingo.letterOf(it, ui.rules.max)}-$it" }
        val (title, text, ok) = when (what) {
            "undo" -> Triple(tr("取り消す?", "Undo?"), tr("最後に抽選した「$last」を取り消します。", "This removes the last number, $last."), tr("取り消す", "Undo"))
            "reset" -> Triple(tr("リセットしますか?", "Start over?"), tr("今のゲームを記録に残して、最初からやり直します。", "The current game is saved to history and a new one starts.") + if (online) tr("参加者には新しいカードが配られます。", " Players get new cards.") else "", tr("リセット", "Start over"))
            else -> Triple(tr("ホームに戻る?", "Go back home?"), tr("抽選の記録はこの端末に保存されています。", "The draw is saved on this device.") + if (online) tr("ルームは閉じられます。", " The room will close.") else "", tr("戻る", "Go back"))
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(when (what) { "undo" -> Icons.AutoMirrored.Rounded.Undo; "reset" -> Icons.Rounded.RestartAlt; else -> Icons.AutoMirrored.Rounded.ArrowBack }, null) },
            title = { Text(title) }, text = { Text(text) },
            confirmButton = { TextButton(onClick = { confirm = null; when (what) { "undo" -> vm.undo(); "reset" -> vm.newGame(); else -> onBack() } }) { Text(ok) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("キャンセル", "Cancel")) } },
        )
    }
}

@Composable
private fun Stage(ui: HostUi, vm: HostViewModel, tv: Boolean, wideStage: Boolean, drawFocus: FocusRequester, modifier: Modifier, onUndo: () -> Unit, onReset: () -> Unit, onRules: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = {}, label = { Text("${ui.drawn.size} / ${ui.rules.max}") }, leadingIcon = { Icon(Icons.Rounded.Tag, null) })
            Spacer(Modifier.size(8.dp))
            AssistChip(onClick = onRules, label = { Text(ui.rules.pattern.label + if (ui.rules.cards > 1) " ×${ui.rules.cards}" else "") }, leadingIcon = { Icon(Icons.Rounded.GridOn, tr("ルール", "Rules")) },
                colors = AssistChipDefaults.assistChipColors(containerColor = cs.tertiaryContainer, labelColor = cs.onTertiaryContainer, leadingIconContentColor = cs.onTertiaryContainer), border = null)
            Spacer(Modifier.weight(1f))
            if (ui.online) AssistChip(onClick = {}, label = { Text("${ui.players}") }, leadingIcon = { Icon(Icons.Rounded.Group, null) })
        }
        BingoBall(ui.display, ui.drawn.size, ui.rolling, (if (wideStage) Modifier.weight(1f, fill = false) else Modifier.fillMaxWidth(.85f)).widthIn(max = if (tv) 520.dp else 440.dp), ui.rules.max)
        val recent: @Composable (Int, Modifier) -> Unit = { n, m ->
            Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.drawn.takeLast(n).reversed().forEachIndexed { i, x -> MiniBall(x, i == 0) }
            }
        }
        val toolbar: @Composable () -> Unit = {
            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = vm::draw, modifier = Modifier.focusRequester(drawFocus)) {
                        Icon(Icons.Rounded.Casino, tr("抽選", "Draw"), Modifier.size(28.dp))
                    }
                },
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            ) {
                IconButton(onClick = onUndo, enabled = ui.drawn.isNotEmpty() && !ui.rolling) { Icon(Icons.AutoMirrored.Rounded.Undo, tr("1つ取り消し", "Undo last")) }
                IconButton(onClick = onReset, enabled = ui.drawn.isNotEmpty() && !ui.rolling) { Icon(Icons.Rounded.RestartAlt, tr("リセット", "Start over")) }
                IconToggleButton(checked = ui.auto, onCheckedChange = { vm.toggleAuto() }) { Icon(if (ui.auto) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("自動で抽選", "Draw automatically")) }
            }
        }
        // TVs are only 540 dp tall: share one row so the ball gets the height.
        if (tv) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { recent(3, Modifier.weight(1f)); toolbar() }
        else { recent(8, Modifier); toolbar() }
        if (!tv) Text(tr("残り ", "Left: ") + ui.remaining, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        LinearWavyProgressIndicator(progress = { ui.drawn.size / ui.rules.max.toFloat() }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SidePanels(ui: HostUi, vm: HostViewModel, online: Boolean, settings: Settings, tv: Boolean, onRules: () -> Unit, onPerson: (String, Standing) -> Unit) {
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
                        NetState.ONLINE -> tr("ルーム公開中", "Room is open"); NetState.CONNECTING -> tr("ルーム作成中…", "Creating room…")
                        NetState.RECONNECTING -> if (ui.netDetail == "restore") tr("ルームを復元中…", "Restoring room…") else tr("再接続中…", "Reconnecting…")
                        NetState.ERROR -> tr("接続エラー:", "Connection error: ") + (ui.netDetail ?: "")
                    },
                    style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("ルームコード", "Room code"), style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer.copy(alpha = .8f))
                    Text(ui.code, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = if (tv) 3.sp else 5.sp, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                    Text(tr("QRを読み取るか「参加する」でコードを入力。「画面に映す」でテレビにも出せます。", "Scan the QR code, or choose Join and enter the code. Use as a display shows the draw on a TV."), style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer.copy(alpha = .85f))
                    if (!tv) TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tr("ビンゴに参加しよう!コード ", "Join my bingo game! Code ") + "${ui.code}\n${RoomCode.joinUrl(ui.code)}")
                        context.startActivity(Intent.createChooser(send, tr("参加リンクを共有", "Share join link")))
                    }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.size(6.dp)); Text(tr("リンクを共有", "Share link")) }
                }
                if (ui.code.isNotEmpty()) QrCode(RoomCode.joinUrl(ui.code), Modifier.size(if (tv) 148.dp else 132.dp))
            }
        }
    }
    Section(tr("抽選履歴", "Drawn numbers"))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(16.dp)) {
        HistoryBoard(ui.drawn, cell = if (tv) 28.dp else 22.dp, max = ui.rules.max)
    }
    if (ui.prizes.isNotEmpty()) {
        Section(tr("景品", "Prizes"))
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ui.prizes.forEachIndexed { i, p ->
                val w = ui.ranking.firstOrNull { it.rank == i + 1 }
                SegmentedListItem(onClick = onRules, shapes = ListItemDefaults.segmentedShapes(i, ui.prizes.size), leadingContent = { RankBadge(i + 1, w != null) },
                    supportingContent = { Text(w?.let { it.name + tr(" さん", "") } ?: tr("まだ決まっていません", "Not won yet")) }) { Text(p) }
            }
        }
    }
    if (online) {
        Section(tr("参加者", "Players"))
        RosterList(ui.ranking.map { Msg.Roster.Row(it.name, it.bingo, it.reach, it.at, it.rank, it.prize) }, offline = { ui.ranking[it].pid !in ui.onlinePids }) { i ->
            IconButton(onClick = { onPerson("rename", ui.ranking[i]) }) { Icon(Icons.Rounded.Edit, tr("名前を変更", "Rename")) }
            IconButton(onClick = { onPerson("kick", ui.ranking[i]) }) { Icon(Icons.Rounded.PersonRemove, tr("退出させる", "Remove")) }
        }
    }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onRules, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Tune, null); Spacer(Modifier.size(8.dp)); Text(tr("ルールと景品", "Rules and prizes")) }
        if (!tv) FilledTonalButton(onClick = {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.resultText()), tr("結果を共有", "Share results")))
        }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.size(8.dp)); Text(tr("結果を共有", "Share results")) }
    }
    Section(tr("設定", "Settings"))
    SettingSwitches(
        listOf(
            SwitchRow(tr("抽選演出", "Draw animation"), tr("数字がルーレットのように回る", "Numbers spin like a roulette"), settings.animation, Icons.Rounded.Animation) { v -> scope.launch { app.store.update { it.copy(animation = v) } } },
            SwitchRow(tr("効果音", "Sound effects"), tr("ドラムロールと決定音", "Drum roll and hit"), settings.sfx, Icons.Rounded.GraphicEq) { v -> scope.launch { app.store.update { it.copy(sfx = v) } } },
            SwitchRow(tr("読み上げ", "Voice"), tr("「B の 5」のように音声で", "Calls out each number"), settings.voice, Icons.Rounded.RecordVoiceOver) { v -> scope.launch { app.store.update { it.copy(voice = v) } } },
        ),
    )
    SectionTitle(tr("読み上げの声", "Voice style"))
    ConnectedChoice(listOf(Triple(VoiceStyle.NORMAL, tr("ふつう", "Normal"), null), Triple(VoiceStyle.SLOW, tr("ゆっくり", "Slow"), null), Triple(VoiceStyle.HIGH, tr("高め", "High"), null), Triple(VoiceStyle.LOW, tr("低め", "Low"), null)), settings.voiceStyle) { v ->
        scope.launch { app.store.update { it.copy(voiceStyle = v) } }
    }
    SectionTitle(tr("自動抽選の間隔", "Automatic draw every"))
    ConnectedChoice(listOf(5, 10, 20, 30).map { Triple(it, tr("${it}秒", "$it s"), null) }, settings.autoSec) { v -> scope.launch { app.store.update { it.copy(autoSec = v) } } }
    Spacer(Modifier.height(24.dp))
}

@Composable
fun RankBadge(rank: Int, on: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(40.dp).clip((if (on) MaterialShapes.SoftBurst else MaterialShapes.Circle).toShape()).background(if (on) cs.tertiary else cs.primaryContainer), contentAlignment = Alignment.Center) {
        Text("$rank", fontWeight = FontWeight.Bold, color = if (on) cs.onTertiary else cs.onPrimaryContainer)
    }
}

/** Ranked players, shared by the host and display screens. */
@Composable
fun RosterList(rows: List<Msg.Roster.Row>, offline: (Int) -> Boolean = { false }, actions: (@Composable (Int) -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        if (rows.isEmpty()) SegmentedListItem(onClick = {}, shapes = ListItemDefaults.segmentedShapes(0, 1)) { Text(tr("まだいません", "Nobody yet"), color = cs.onSurfaceVariant) }
        rows.forEachIndexed { i, w ->
            SegmentedListItem(
                onClick = {}, shapes = ListItemDefaults.segmentedShapes(i, rows.size),
                leadingContent = {
                    if (w.rank != null) RankBadge(w.rank!!, true)
                    else Box(Modifier.size(40.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(if (w.reach > 0) Icons.Rounded.Bolt else Icons.Rounded.Person, null, tint = cs.onPrimaryContainer) }
                },
                supportingContent = {
                    Text(listOfNotNull(
                        w.at?.let { tr("ビンゴ(${it}個目)", "Bingo at #$it") + if (w.bingo > 1) " ×${w.bingo}" else "" },
                        if (w.reach > 0) tr("リーチ ${w.reach}", "Reach ${w.reach}") else null,
                        w.prize?.let { "🎁 $it" },
                    ).joinToString(" ・ ").ifEmpty { tr("参加中", "Playing") })
                },
                trailingContent = actions?.let { a -> { Row { a(i) } } },
            ) { Text(w.name + if (offline(i)) tr("(切断中)", " (offline)") else "", maxLines = 1) }
        }
    }
}
