package io.github.chi20253032.bingo.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.ui.components.tvFocus

enum class Mode { ONLINE_HOST, JOIN, OFFLINE }

@Composable
fun TopActions(onTheme: () -> Unit, onBgm: () -> Unit) {
    val app = LocalContext.current.app
    val now by app.audio.now.collectAsState()
    IconButton(onClick = onTheme) { Icon(Icons.Rounded.Palette, "テーマ") }
    IconToggleButton(checked = now.playing, onCheckedChange = { onBgm() }) {
        Icon(if (now.playing) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff, "BGM")
    }
}

private data class ModeItem(val mode: Mode, val title: String, val desc: String, val icon: ImageVector)

private val ONLINE = listOf(
    ModeItem(Mode.ONLINE_HOST, "ホストになる", "抽選して大画面に表示。参加者のカードに自動で配信", Icons.Rounded.Cast),
    ModeItem(Mode.JOIN, "参加する", "ルームコードやQRで参加。当たった数字は自動で開く", Icons.Rounded.QrCodeScanner),
)
private val OFFLINE = listOf(ModeItem(Mode.OFFLINE, "抽選機として使う", "数字を表示するだけ。紙のカード向け", Icons.Rounded.Casino))

@Composable
fun HomeScreen(tv: Boolean, onMode: (Mode) -> Unit, onTheme: () -> Unit, onBgm: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (tv || isWide(maxWidth, maxHeight)) WideHome(tv, maxHeight, onMode, onTheme, onBgm)
        else PhoneHome(onMode, onTheme, onBgm)
    }
}

/** Expanded width, or landscape with at least medium width. Shared by every screen. */
fun isWide(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) = w >= 840.dp || (w >= 600.dp && w > h)

@Composable
private fun PhoneHome(onMode: (Mode) -> Unit, onTheme: () -> Unit, onBgm: () -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("BINGO") },
                subtitle = { Text("みんなで遊べるビンゴ") },
                actions = { TopActions(onTheme, onBgm) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Hero()
                Section("オンライン"); ModeGroup(ONLINE, onMode)
                Section("オフライン"); ModeGroup(OFFLINE, onMode)
                Text("B 1–15 · I 16–30 · N 31–45 · G 46–60 · O 61–75", Modifier.fillMaxWidth().padding(24.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Hero() {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.primaryContainer).padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("ビンゴしよう", style = MaterialTheme.typography.headlineMediumEmphasized, color = cs.onPrimaryContainer)
            Spacer(Modifier.height(8.dp))
            Text("スマホを配って遊ぶことも、紙のカードで遊ぶこともできます。Web版とも一緒に遊べます。",
                style = MaterialTheme.typography.bodyLarge, color = cs.onPrimaryContainer.copy(alpha = .85f))
        }
        Spacer(Modifier.size(16.dp))
        Box(Modifier.size(104.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(cs.primary), contentAlignment = Alignment.Center) {
            Text("75", style = MaterialTheme.typography.displaySmallEmphasized, color = cs.onPrimary)
        }
    }
}

@Composable
fun Section(text: String) = Text(
    text, Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
    style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun ModeGroup(items: List<ModeItem>, onMode: (Mode) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val leads = listOf(cs.primaryContainer to cs.onPrimaryContainer, cs.tertiaryContainer to cs.onTertiaryContainer, cs.secondaryContainer to cs.onSecondaryContainer)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        items.forEachIndexed { i, item ->
            val (bg, fg) = leads[item.mode.ordinal]
            SegmentedListItem(
                onClick = { onMode(item.mode) },
                shapes = ListItemDefaults.segmentedShapes(i, items.size),
                leadingContent = {
                    Box(Modifier.size(52.dp).clip(MaterialShapes.Circle.toShape()).background(bg), contentAlignment = Alignment.Center) { Icon(item.icon, null, tint = fg) }
                },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                supportingContent = { Text(item.desc) },
            ) { Text(item.title, style = MaterialTheme.typography.titleMediumEmphasized) }
        }
    }
}

@Composable
private fun WideHome(tv: Boolean, height: androidx.compose.ui.unit.Dp, onMode: (Mode) -> Unit, onTheme: () -> Unit, onBgm: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tv) runCatching { first.requestFocus() } }
    val cardH = (height * 0.5f).coerceIn(180.dp, 300.dp)
    Column(
        Modifier.fillMaxSize().background(cs.surfaceContainer).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (tv) 58.dp else 24.dp, vertical = if (tv) 36.dp else 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("BINGO", style = if (tv) MaterialTheme.typography.displayLargeEmphasized else MaterialTheme.typography.displayMediumEmphasized)
                Text(if (tv) "テレビで抽選、みんなはスマホやWebから参加" else "みんなで遊べるビンゴ。Web版とも一緒に遊べます", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
            }
            TopActions(onTheme, onBgm)
        }
        Spacer(Modifier.height(if (tv) 40.dp else 24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            (ONLINE + OFFLINE).forEachIndexed { i, item ->
                val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.SoftBurst)
                val colors = listOf(cs.primaryContainer to cs.onPrimaryContainer, cs.tertiaryContainer to cs.onTertiaryContainer, cs.secondaryContainer to cs.onSecondaryContainer)
                Surface(
                    onClick = { onMode(item.mode) },
                    modifier = Modifier.weight(1f).height(cardH).then(if (i == 0) Modifier.focusRequester(first) else Modifier).tvFocus(RoundedCornerShape(36.dp)),
                    shape = RoundedCornerShape(36.dp),
                    color = colors[i].first, contentColor = colors[i].second,
                ) {
                    Column(Modifier.padding(if (tv) 28.dp else 20.dp)) {
                        Box(Modifier.size(if (cardH < 240.dp) 56.dp else 80.dp).clip(shapes[i].toShape()).background(colors[i].second), contentAlignment = Alignment.Center) {
                            Icon(item.icon, null, tint = colors[i].first, modifier = Modifier.size(40.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        Text(item.title, style = if (tv) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.titleLargeEmphasized)
                        Text(item.desc, style = MaterialTheme.typography.bodyLarge, color = Color.Unspecified)
                    }
                }
            }
        }
    }
}
