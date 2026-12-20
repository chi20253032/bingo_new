package io.github.chi20253032.bingo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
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
fun JoinScreen(vm: PlayViewModel, prefillCode: String?, settings: Settings, tv: Boolean, onBack: () -> Unit, onJoined: () -> Unit, onTheme: () -> Unit, onBgm: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf(prefillCode ?: "") }
    var name by rememberSaveable(settings.name) { mutableStateOf(settings.name) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(ui.joined) { if (ui.joined) onJoined() }
    LaunchedEffect(vm) { vm.events.collect { if (it == PlayEvent.HostNotFound) snack.showSnackbar("ルームが見つかりません。コードを確認してください") } }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    fun submit() { if (RoomCode.isValid(code)) vm.join(code, name.trim().ifEmpty { "ゲスト" }.take(20)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("ルームに参加") }, subtitle = { Text("ホストの画面のコードを入力") },
                navigationIcon = { IconButton(onClick = { vm.leave(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る") } },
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
                    label = { Text("コード") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.headlineMediumEmphasized.copy(letterSpacing = 8.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(20) }, label = { Text("ニックネーム") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { submit() }),
                )
                Button(
                    onClick = ::submit, enabled = RoomCode.isValid(code) && !ui.joining,
                    modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight),
                    shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    if (ui.joining) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else { Icon(Icons.Rounded.SportsEsports, null); Spacer(Modifier.size(8.dp)); Text("参加する", style = MaterialTheme.typography.titleMedium) }
                }
                if (!tv) OutlinedButton(
                    onClick = {
                        GmsBarcodeScanning.getClient(context).startScan().addOnSuccessListener { b ->
                            RoomCode.fromLink(b.rawValue ?: "")?.let { code = it; submit() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Icon(Icons.Rounded.QrCodeScanner, null); Spacer(Modifier.size(8.dp)); Text("QRコードを読み取る") }
            }
        }
    }
}

@Composable
fun PlayScreen(vm: PlayViewModel, onLeave: () -> Unit, onTheme: () -> Unit, onBgm: () -> Unit, celebrate: (String, String) -> Unit) {
    KeepScreenOn()
    val ui by vm.ui.collectAsState()
    val snack = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    var confirmLeave by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { confirmLeave = true }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                PlayEvent.Reach -> { haptic.performHapticFeedback(HapticFeedbackType.Confirm); snack.showSnackbar("リーチ!") }
                is PlayEvent.BingoNow -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); celebrate(if (e.lines > 1) "${e.lines} BINGO!" else "BINGO!", "おめでとう!") }
                PlayEvent.NewGame -> snack.showSnackbar("新しいゲームが始まりました。カードが新しくなりました")
                PlayEvent.HostNotFound -> {}
            }
        }
    }
    val cs = MaterialTheme.colorScheme
    Scaffold(
        containerColor = cs.surfaceContainer,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text("${ui.name} ・ ${ui.code}") },
                navigationIcon = { IconButton(onClick = { confirmLeave = true }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "退出") } },
                actions = { TopActions(onTheme, onBgm) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surfaceContainer),
            )
        },
    ) { pad ->
        val now: @Composable () -> Unit = { NowCard(ui.rollingNumber ?: ui.last, ui.rolling, ui.drawn.size, ui.last?.let { it in ui.card } == true, ui.net) }
        val chips: @Composable () -> Unit = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                AssistChip(onClick = {}, label = { Text("${ui.drawn.size} 個") }, leadingIcon = { Icon(Icons.Rounded.Tag, null) })
                AssistChip(onClick = {}, label = { Text("${ui.eval?.openCount ?: 1} マス") }, leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) })
                val ev = ui.eval
                if (ev != null && ev.reach > 0) AssistChip(onClick = {}, label = { Text("リーチ ${ev.reach}") }, leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = cs.tertiaryContainer, labelColor = cs.onTertiaryContainer))
                if (ev != null && ev.bingo > 0) AssistChip(onClick = {}, label = { Text("ビンゴ ${ev.bingo}") }, leadingIcon = { Icon(Icons.Rounded.EmojiEvents, null) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = cs.tertiary, labelColor = cs.onTertiary))
            }
        }
        val hint: @Composable () -> Unit = {
            Text("当たった数字は自動で開きます", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
            if (isWide(maxWidth, maxHeight)) {
                // Landscape / tablet / TV: card on the right, sized to the available height so it never scrolls.
                val cardW = minOf((maxHeight - 16.dp) / 1.2f, maxWidth * .55f)
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) { now(); chips(); hint() }
                    CardGrid(ui.card, ui.eval, ui.freshNumber, Modifier.width(cardW))
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        now(); chips(); CardGrid(ui.card, ui.eval, ui.freshNumber, Modifier.fillMaxWidth()); hint()
                        Spacer(Modifier.height(80.dp))
                    }
                }
            }
        }
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("ルームを退出?") },
        text = { Text("カードはこの端末に保存され、同じコードで再参加できます。") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; vm.leave(); onLeave() }) { Text("退出") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("キャンセル") } },
    )
}

@Composable
private fun NowCard(n: Int?, rolling: Boolean, count: Int, hit: Boolean, net: NetState) {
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
                Text(n?.let { Bingo.letterOf(it).toString() } ?: "-", color = cs.onPrimary.copy(alpha = .85f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(n?.toString() ?: "--", color = cs.onPrimary, style = MaterialTheme.typography.headlineLargeEmphasized)
            }
        }
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text("最新の数字", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Text(
                when { rolling -> "抽選中…"; n == null -> "ホストの抽選を待っています"; hit -> "${Bingo.letterOf(n)}-$n あった!"; else -> "${Bingo.letterOf(n)}-$n" },
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (net != NetState.ONLINE) LoadingIndicator(Modifier.size(20.dp))
                Text(when (net) { NetState.ONLINE -> "接続中"; NetState.ERROR -> "接続エラー"; else -> "再接続中…" },
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}
