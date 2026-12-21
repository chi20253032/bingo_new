package io.github.chi20253032.bingo

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import io.github.chi20253032.bingo.audio.AudioEngine
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BingoApp : Application() {
    lateinit var store: Store; private set
    lateinit var audio: AudioEngine; private set
    lateinit var settings: StateFlow<Settings>; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val ioLock = Mutex()
    /** Saves outlive the screen that asked for them, and run in the order they were requested. */
    fun launchIo(block: suspend () -> Unit) { scope.launch { ioLock.withLock { block() } } }

    suspend fun <T> io(block: suspend () -> T): T = ioLock.withLock { block() }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        audio = AudioEngine(this)
        settings = store.settings
            .onEach { s -> audio.setVolume(s.bgmVolume); audio.duckEnabled = s.bgmDuck; audio.loop = s.bgmLoop; audio.sfxEnabled = s.sfx; audio.voice = s.voiceStyle; Lang.apply(s.language) }
            .stateIn(scope, SharingStarted.Eagerly, Settings())
    }
}

val Context.app: BingoApp get() = applicationContext as BingoApp

fun Context.isTv(): Boolean =
    (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature("android.software.leanback_only")
