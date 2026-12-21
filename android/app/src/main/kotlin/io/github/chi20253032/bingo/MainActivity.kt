package io.github.chi20253032.bingo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import io.github.chi20253032.bingo.game.PlayEvent
import io.github.chi20253032.bingo.net.PeerJsClient
import io.github.chi20253032.bingo.ui.components.LocalLook
import io.github.chi20253032.bingo.ui.screens.HistorySheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.chi20253032.bingo.core.RoomCode
import io.github.chi20253032.bingo.game.HostViewModel
import io.github.chi20253032.bingo.game.PlayViewModel
import io.github.chi20253032.bingo.ui.components.Confetti
import io.github.chi20253032.bingo.ui.screens.BgmSheet
import io.github.chi20253032.bingo.ui.screens.HomeScreen
import io.github.chi20253032.bingo.ui.screens.HostScreen
import io.github.chi20253032.bingo.ui.screens.JoinScreen
import io.github.chi20253032.bingo.ui.screens.Mode
import io.github.chi20253032.bingo.ui.screens.PlayScreen
import io.github.chi20253032.bingo.ui.screens.ThemeSheet
import io.github.chi20253032.bingo.ui.theme.BingoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val deepLinkCode = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) intent?.getStringExtra("peerServer")?.let { PeerJsClient.testServer = it }
        handle(intent)
        setContent {
            val settings by app.settings.collectAsState()
            BingoTheme(settings) { CompositionLocalProvider(LocalLook provides settings) { BingoRoot(deepLinkCode) } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent?.dataString?.let { RoomCode.fromLink(it) }?.let { deepLinkCode.value = it }
    }

    override fun onDestroy() {
        if (isFinishing) app.audio.stop()
        super.onDestroy()
    }
}

private enum class Screen { HOME, HOST_ONLINE, HOST_OFFLINE, JOIN, PLAY }

@Composable
private fun BingoRoot(deepLink: MutableStateFlow<String?>) {
    val context = LocalContext.current
    val app = context.app
    val tv = remember { context.isTv() }
    val settings by app.settings.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var prefill by rememberSaveable { mutableStateOf<String?>(null) }
    var asDisplay by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var celebration by remember { mutableStateOf<Triple<Long, String, String>?>(null) }
    val link by deepLink.collectAsState()

    val hostOnline: HostViewModel = viewModel(key = "host-online")
    val hostOffline: HostViewModel = viewModel(key = "host-offline")
    val play: PlayViewModel = viewModel(key = "play")
    LaunchedEffect(link) { link?.let { play.leave(); hostOnline.stop(); hostOffline.stop(); prefill = it; asDisplay = false; screen = Screen.JOIN; deepLink.value = null } }
    LaunchedEffect(play) { play.events.collect { if (it == PlayEvent.Kicked) { screen = Screen.HOME; notice = tr("ホストがあなたを退出させました", "The host removed you from the room") } } }
    // The process was recreated while in a room: rejoining needs the code, so go through the join screen.
    LaunchedEffect(Unit) { if (screen == Screen.PLAY && !play.ui.value.joined) screen = Screen.JOIN }
    val home = { hostOnline.stop(); hostOffline.stop(); screen = Screen.HOME }
    val celebrate: (String, String) -> Unit = { t, s -> celebration = Triple(System.nanoTime(), t, s) }
    val openTheme = { sheet = "theme" }
    val openBgm = { sheet = "bgm" }

    BackHandler(enabled = screen != Screen.HOME && screen != Screen.PLAY) { if (screen == Screen.JOIN) play.leave(); home() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        AnimatedContent(screen, transitionSpec = { (fadeIn() + scaleIn(initialScale = .96f)) togetherWith fadeOut() }, label = "screen") { s ->
            when (s) {
                Screen.HOME -> HomeScreen(tv, onMode = { m ->
                    screen = when (m) { Mode.ONLINE_HOST -> Screen.HOST_ONLINE; Mode.OFFLINE -> Screen.HOST_OFFLINE; Mode.JOIN, Mode.DISPLAY -> { asDisplay = m == Mode.DISPLAY; Screen.JOIN } }
                }, onTheme = openTheme, onBgm = openBgm, onHistory = { sheet = "history" })
                Screen.HOST_ONLINE -> HostScreen(hostOnline, true, tv, settings, home, openTheme, openBgm, celebrate)
                Screen.HOST_OFFLINE -> HostScreen(hostOffline, false, tv, settings, home, openTheme, openBgm, celebrate)
                Screen.JOIN -> JoinScreen(play, asDisplay, prefill, settings, tv, { screen = Screen.HOME }, { screen = Screen.PLAY }, openTheme, openBgm)
                Screen.PLAY -> PlayScreen(play, { screen = Screen.HOME }, openTheme, openBgm, celebrate)
            }
        }
        celebration?.let { (key, title, sub) -> Celebration(key, title, sub) { celebration = null } }
    }
    notice?.let { AlertDialog(onDismissRequest = { notice = null }, text = { Text(it) }, confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }) }
    when (sheet) {
        "theme" -> ThemeSheet(settings) { sheet = null }
        "bgm" -> BgmSheet(settings) { sheet = null }
        "history" -> HistorySheet { sheet = null }
    }
}

@Composable
private fun Celebration(key: Long, title: String, sub: String, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scale = remember(key) { Animatable(0f) }
    val spin = remember(key) { Animatable(-90f) }
    LaunchedEffect(key) {
        kotlinx.coroutines.coroutineScope {
            launch { spin.animateTo(0f, androidx.compose.animation.core.spring(0.55f, 120f)) }
            scale.animateTo(1f, androidx.compose.animation.core.spring(0.5f, 160f))
        }
        delay(2600); onDone()
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .25f)).clickable(onClick = onDone), contentAlignment = Alignment.Center) {
        Box(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(.8f).aspectRatio(1f)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = spin.value }
                .clip(MaterialShapes.SoftBurst.toShape()).background(cs.tertiary),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.displayLargeEmphasized, color = cs.onTertiary, textAlign = TextAlign.Center)
                Text(sub, style = MaterialTheme.typography.headlineSmallEmphasized, color = cs.onTertiary, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth(.7f))
            }
        }
        Confetti(key)
    }
}
