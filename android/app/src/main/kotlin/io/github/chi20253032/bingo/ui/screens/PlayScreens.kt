package io.github.chi20253032.bingo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.rememberCoroutineScope
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.game.PlayUi
import io.github.chi20253032.bingo.label
import io.github.chi20253032.bingo.tr
import io.github.chi20253032.bingo.ui.components.BingoBall
import io.github.chi20253032.bingo.ui.components.FloatingReactions
import io.github.chi20253032.bingo.ui.components.FloatingReactionsLayer
import io.github.chi20253032.bingo.ui.components.HistoryBoard
import io.github.chi20253032.bingo.ui.components.MiniBall
import io.github.chi20253032.bingo.ui.components.QrCode
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.RoomCode
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.game.PlayEvent
import io.github.chi20253032.bingo.game.PlayViewModel
import io.github.chi20253032.bingo.net.NetState
import io.github.chi20253032.bingo.ui.components.CardGrid
import io.github.chi20253032.bingo.ui.components.rememberMorphingShape

@Composable
fun JoinScreen(vm: PlayViewModel, display: Boolean, prefillCode: String?, settings: Settings, tv: Boolean, onBack: () -> Unit, onJoined: () -> Unit, onTheme: () -> Unit, onBgm: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf(prefillCode ?: "") }
    var name by rememberSaveable(settings.name) { mutableStateOf(settings.name) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(ui.joined) { if (ui.joined) onJoined() }
    LaunchedEffect(vm) { vm.events.collect { if (it == PlayEvent.HostNotFound) snack.showSnackbar(tr("ルームが見つかりません。コードを確認してください", "Room not found. Check the code")) } }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    fun submit() { if (RoomCode.isValid(code)) vm.join(code, name.trim().ifEmpty { tr("ゲスト", "Guest") }.take(20), display) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(if (display) tr("大きな画面に映す", "Use as a display") else tr("ルームに参加", "Join a room")) },
                subtitle = { Text(if (display) tr("ホストのコードを入れると抽選が映ります", "Enter the host's code to show the draw") else tr("ホストの画面のコードを入力", "Enter the code on the host's screen")) },
                navigationIcon = { IconButton(onClick = { vm.leave(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("戻る", "Back")) } },
                actions = { TopActions(onTheme, onBgm) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceBright).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = code, onValueChange = { code = RoomCode.normalize(it) },
                    label = { Text(tr("コード", "Code")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.headlineMediumEmphasized.copy(letterSpacing = 8.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = if (display) ImeAction.Go else ImeAction.Next), keyboardActions = KeyboardActions(onGo = { submit() }),
                )
                if (!display) OutlinedTextField(
                    value = name, onValueChange = { name = it.take(20) }, label = { Text(tr("ニックネーム", "Nickname")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { submit() }),
                )
                Button(
                    onClick = ::submit, enabled = RoomCode.isValid(code) && !ui.joining,
                    modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight),
                    shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    if (ui.joining) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else { Icon(Icons.Rounded.SportsEsports, null); Spacer(Modifier.size(8.dp)); Text(if (display) tr("映す", "Show") else tr("参加する", "Join"), style = MaterialTheme.typography.titleMedium) }
                }
                if (ui.joining) Text(connectionText(ui), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (ui.joining && ui.trouble) {
                    Text(tr("つながりにくいときは", "Having trouble connecting?"), style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(tr("ホストと同じWi-Fiにつなぐ、モバイル回線に切り替える、VPNを切る、のどれかを試してください。学校や会社のWi-Fiでは通信が止められていることがあります。このまま自動で試し続けます。",
                        "Try the same Wi-Fi as the host, switch to mobile data, or turn off your VPN. School and office Wi-Fi may block the connection. We will keep trying."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!tv) OutlinedButton(
                    onClick = {
                        GmsBarcodeScanning.getClient(context).startScan().addOnSuccessListener { b ->
                            RoomCode.fromLink(b.rawValue ?: "")?.let { code = it; submit() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Icon(Icons.Rounded.QrCodeScanner, null); Spacer(Modifier.size(8.dp)); Text(tr("QRコードを読み取る", "Scan QR code")) }
            }
        }
    }
}

private fun connectionText(ui: PlayUi): String = when {
    ui.net == NetState.ONLINE -> if (ui.relay) tr("接続中(中継)", "Connected (relay)") else tr("接続中", "Connected")
    ui.net == NetState.ERROR -> tr("接続エラー", "Connection error")
    ui.relay -> tr("中継サーバー経由で接続しています…", "Connecting through a relay…")
    ui.net == NetState.CONNECTING -> tr("ホストに接続しています…", "Connecting to the host…")
    else -> tr("再接続中…", "Reconnecting…")
}

@Composable
fun PlayScreen(vm: PlayViewModel, onLeave: () -> Unit, onTheme: () -> Unit, onBgm: () -> Unit, celebrate: (String, String) -> Unit) {
    KeepScreenOn()
    val ui by vm.ui.collectAsState()
    val snack = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val reactions = remember { FloatingReactions() }
    val scope = rememberCoroutineScope()
    var confirmLeave by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { confirmLeave = true }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                PlayEvent.Reach -> { haptic.performHapticFeedback(HapticFeedbackType.Confirm); scope.launch { snack.showSnackbar(tr("リーチ!", "One number away!")) } }
                is PlayEvent.BingoNow -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); celebrate(if (e.lines > 1) "${e.lines} BINGO!" else "BINGO!", tr("おめでとう!", "Congratulations!")) }
                is PlayEvent.Ranked -> celebrate(tr("${e.rank}番目!", "No. ${e.rank}!"), if (e.prize.isEmpty()) tr("おめでとう!", "Congratulations!") else "🎁 ${e.prize}")
                is PlayEvent.DisplayWon -> celebrate("BINGO!", e.rows.joinToString(" / ") { it.name + tr(" さん", "") + (it.prize?.let { p -> " 🎁 $p" } ?: "") })
                is PlayEvent.Reaction -> reactions.add(e.e, e.name)
                PlayEvent.NewGame -> scope.launch { snack.showSnackbar(tr("新しいゲームが始まりました。カードが新しくなりました", "A new game started and you have new cards")) }
                PlayEvent.HostNotFound, PlayEvent.Kicked -> {} // handled by MainActivity
            }
        }
    }
    val cs = MaterialTheme.colorScheme
    Scaffold(
        containerColor = cs.surfaceContainer,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text(if (ui.display) "BINGO" else "${ui.name} ・ ${ui.code}") },
                navigationIcon = { IconButton(onClick = { confirmLeave = true }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("退出", "Leave")) } },
                actions = { TopActions(onTheme, onBgm) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surfaceContainer),
            )
        },
    ) { pad ->
        if (ui.display) { DisplayContent(ui, Modifier.padding(pad)); return@Scaffold }
        val now: @Composable () -> Unit = { NowCard(ui.rollingNumber ?: ui.last, ui.rolling, ui.drawn.size, ui.last?.let { n -> ui.cards.any { n in it } } == true, connectionText(ui), ui.net, ui.rules.max) }
        val chips: @Composable () -> Unit = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                AssistChip(onClick = {}, label = { Text(ui.rules.pattern.label) }, leadingIcon = { Icon(Icons.Rounded.GridOn, null) })
                AssistChip(onClick = {}, label = { Text(tr("${ui.drawn.size} 個", "${ui.drawn.size} drawn")) }, leadingIcon = { Icon(Icons.Rounded.Tag, null) })
                if (ui.reach > 0) AssistChip(onClick = {}, label = { Text(tr("リーチ ${ui.reach}", "Reach ${ui.reach}")) }, leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = cs.tertiaryContainer, labelColor = cs.onTertiaryContainer))
                if (ui.bingo > 0) AssistChip(onClick = {}, label = { Text(tr("ビンゴ ${ui.bingo}", "Bingo ${ui.bingo}")) }, leadingIcon = { Icon(Icons.Rounded.EmojiEvents, null) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = cs.tertiary, labelColor = cs.onTertiary, leadingIconContentColor = cs.onTertiary))
                if (ui.bingo > 0) ui.won?.let { w -> AssistChip(onClick = {}, label = { Text(tr("${w.rank}番目", "No. ${w.rank}") + if (w.prize.isEmpty()) "" else " ・ ${w.prize}") }, leadingIcon = { Icon(Icons.Rounded.Redeem, null) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = cs.secondaryContainer, labelColor = cs.onSecondaryContainer)) }
            }
        }
        val hint: @Composable () -> Unit = {
            if (ui.canReact) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                Msg.REACTIONS.forEach { e -> FilledTonalIconButton(onClick = { vm.react(e) }, modifier = Modifier.size(48.dp), shapes = IconButtonDefaults.shapes()) { Text(e, fontSize = 22.sp) } }
            } else Text(tr("当たった数字は自動で開きます", "Your numbers open by themselves"), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
            if (isWide(maxWidth, maxHeight)) {
                // Landscape / tablet / TV: card on the right, sized to the available height so it never scrolls.
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) { now(); chips(); hint() }
                    CardsLayout(ui, Modifier.weight(if (ui.cards.size > 1) 1.6f else 1.2f).fillMaxHeight())
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        now(); chips(); CardsFlow(ui); hint()
                        Spacer(Modifier.height(80.dp))
                    }
                }
            }
        }
    }
    FloatingReactionsLayer(reactions)
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(tr("ルームを退出?", "Leave the room?")) },
        text = { Text(tr("同じコードでいつでも戻れます。", "You can come back any time with the same code.")) },
        confirmButton = { TextButton(onClick = { confirmLeave = false; vm.leave(); onLeave() }) { Text(tr("退出", "Leave")) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(tr("キャンセル", "Cancel")) } },
    )
}

@Composable
private fun NowCard(n: Int?, rolling: Boolean, count: Int, hit: Boolean, status: String, net: NetState, max: Int) {
    val cs = MaterialTheme.colorScheme
    val shape = rememberMorphingShape(if (rolling) MaterialShapes.Gem else listOf(MaterialShapes.Cookie12Sided, MaterialShapes.Sunny, MaterialShapes.Cookie9Sided)[count % 3])
    val pop = remember { Animatable(1f) }
    val popSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(n, rolling) { if (!rolling && n != null) { pop.snapTo(.5f); pop.animateTo(1f, popSpec) } }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(88.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(shape).background(cs.primary), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(n?.let { Bingo.letterOf(it, max).toString() } ?: "-", color = cs.onPrimary.copy(alpha = .85f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(n?.toString() ?: "--", color = cs.onPrimary, style = MaterialTheme.typography.headlineLargeEmphasized)
            }
        }
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("最新の数字", "Latest number"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Text(
                when { rolling -> tr("抽選中…", "Drawing…"); n == null -> tr("ホストの抽選を待っています", "Waiting for the first draw"); hit -> "${Bingo.letterOf(n, max)}-$n " + tr("あった!", "hit!"); else -> "${Bingo.letterOf(n, max)}-$n" },
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (net != NetState.ONLINE) LoadingIndicator(Modifier.size(20.dp))
                Text(status,
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

/** Phone portrait: one card per row, or two compact columns when there are several. */
@Composable
private fun CardsFlow(ui: PlayUi) {
    val goal = ui.rules.pattern.mask
    if (ui.cards.size == 1) CardGrid(ui.cards[0], ui.evals.getOrNull(0), ui.freshNumber, Modifier.fillMaxWidth(), goal)
    else ui.cards.indices.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { i -> CardGrid(ui.cards[i], ui.evals.getOrNull(i), ui.freshNumber, Modifier.weight(1f), goal, compact = true) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Wide screens: every card fits the available area without scrolling. */
@Composable
private fun CardsLayout(ui: PlayUi, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val n = ui.cards.size
        // A card is taller than wide by its header and paddings (34 dp compact, 56 dp regular); keep the largest that fits.
        fun fit(h: androidx.compose.ui.unit.Dp) = if (h - 56.dp >= 260.dp) h - 56.dp else minOf(h - 34.dp, 259.dp)
        val (cols, w) = (1..n.coerceAtLeast(1)).map { c ->
            val rows = (n + c - 1) / c
            c to minOf((maxWidth - 12.dp * (c - 1)) / c, fit((maxHeight - 12.dp * (rows - 1)) / rows.coerceAtLeast(1)))
        }.maxBy { it.second }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ui.cards.indices.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { i -> CardGrid(ui.cards[i], ui.evals.getOrNull(i), ui.freshNumber, Modifier.width(w), ui.rules.pattern.mask, compact = w < 260.dp, numberSize = ((w.value - 28) / 5 * .46f).coerceIn(8f, 40f)) }
                }
            }
        }
    }
}

/** Big-screen view: ball, join code, board and ranking. */
@Composable
fun DisplayContent(ui: PlayUi, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val ball: @Composable (Modifier) -> Unit = { m ->
        Column(m.clip(RoundedCornerShape(32.dp)).background(cs.surfaceBright).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            BingoBall(ui.rollingNumber ?: ui.last, ui.drawn.size, ui.rolling, Modifier.weight(1f, fill = false), ui.rules.max)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { ui.drawn.takeLast(7).reversed().forEachIndexed { i, n -> MiniBall(n, i == 0) } }
        }
    }
    val side: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.primaryContainer).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ui.code.isNotEmpty()) QrCode(RoomCode.joinUrl(ui.code), Modifier.size(112.dp))
            Column(Modifier.padding(start = 16.dp)) {
                Text(tr("参加はこちら", "Join here"), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer)
                Text(ui.code, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer, maxLines = 1)
                Text("${ui.drawn.size} / ${ui.rules.max} ・ ${ui.rules.pattern.label}" + if (ui.net == NetState.ONLINE) "" else " ・ " + connectionText(ui), style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
            }
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceBright).padding(14.dp)) { HistoryBoard(ui.drawn, max = ui.rules.max) }
        RosterList(ui.roster.take(12))
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        if (isWide(maxWidth, maxHeight)) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ball(Modifier.weight(1.1f).fillMaxHeight())
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { side() }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ball(Modifier.fillMaxWidth().height(maxOf(360.dp, width))); side(); Spacer(Modifier.height(24.dp))
        }
    }
}
