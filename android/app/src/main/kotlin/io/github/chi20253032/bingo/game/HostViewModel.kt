package io.github.chi20253032.bingo.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.RoomCode
import io.github.chi20253032.bingo.data.HostState
import io.github.chi20253032.bingo.data.Winner
import io.github.chi20253032.bingo.net.HostNet
import io.github.chi20253032.bingo.net.NetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HostUi(
    val online: Boolean = false,
    val loaded: Boolean = false,
    val code: String = "",
    val drawn: List<Int> = emptyList(),
    val display: Int? = null,
    val rolling: Boolean = false,
    val net: NetState = NetState.CONNECTING,
    val netDetail: String? = null,
    val players: Int = 0,
    val winners: List<Winner> = emptyList(),
) {
    val last: Int? get() = drawn.lastOrNull()
    val remaining: Int get() = Bingo.MAX - drawn.size
    val finished: Boolean get() = drawn.size >= Bingo.MAX
}

sealed interface HostEvent {
    data class Joined(val name: String) : HostEvent
    data class BingoBy(val name: String) : HostEvent
    data object CodeRotated : HostEvent
}

class HostViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val _ui = MutableStateFlow(HostUi())
    val ui: StateFlow<HostUi> = _ui
    internal fun setUiForTest(ui: HostUi) { _ui.value = ui }
    private val _events = MutableSharedFlow<HostEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HostEvent> = _events

    private var net: HostNet? = null
    private val names = HashMap<String, String>()   // connectionId -> name
    private val pids = HashMap<String, String>()    // connectionId -> pid
    private var winners = LinkedHashMap<String, Winner>()
    private var started = false

    fun start(online: Boolean) {
        if (started) return
        started = true
        viewModelScope.launch {
            val saved = app.store.loadHost(online)
            winners = LinkedHashMap(saved?.winners ?: emptyMap())
            val code = saved?.code ?: RoomCode.generate()
            _ui.value = HostUi(online = online, loaded = true, code = code, drawn = saved?.drawn ?: emptyList(),
                display = saved?.drawn?.lastOrNull(), winners = sortedWinners())
            save()
            if (online) startNet(code)
        }
    }

    private fun startNet(code: String) {
        net = HostNet(getApplication(), code, object : HostNet.Callbacks {
            override fun onState(state: NetState, detail: String?) = _ui.update { it.copy(net = state, netDetail = detail) }
            override fun onCodeChanged(code: String) {
                _ui.update { it.copy(code = code) }; save(); _events.tryEmit(HostEvent.CodeRotated)
            }
            override fun onPeerJoined(peer: String) {
                net?.send(peer, Msg.Sync(_ui.value.drawn)); refreshPlayers()
            }
            override fun onPeerLeft(peer: String) { names.remove(peer); pids.remove(peer); refreshPlayers() }
            override fun onMessage(peer: String, msg: Msg) = handle(peer, msg)
        }).also { it.start() }
    }

    private fun refreshPlayers() = _ui.update { it.copy(players = net?.peerCount ?: 0) }

    private fun handle(peer: String, msg: Msg) {
        when (msg) {
            is Msg.Hello -> {
                names[peer] = msg.name; pids[peer] = msg.pid
                _events.tryEmit(HostEvent.Joined(msg.name))
            }
            is Msg.Status -> {
                val name = names[peer] ?: "ゲスト"
                val key = msg.pid
                val prev = winners[key]
                var at = prev?.at
                if (msg.bingo > (prev?.bingo ?: 0)) {
                    at = _ui.value.drawn.size
                    _events.tryEmit(HostEvent.BingoBy(name)); app.audio.bingo()
                }
                if (msg.reach > 0 || msg.bingo > 0) winners[key] = Winner(name, msg.reach, msg.bingo, at) else winners.remove(key)
                _ui.update { it.copy(winners = sortedWinners()) }
                save()
            }
            else -> {}
        }
    }

    private fun sortedWinners() = winners.values.sortedWith(
        compareByDescending<Winner> { it.bingo }.thenBy { it.at ?: 999 }.thenByDescending { it.reach }
    )

    fun draw() {
        val s = _ui.value
        if (s.rolling || s.finished || !s.loaded) return
        val n = Bingo.drawNext(s.drawn) ?: return
        viewModelScope.launch {
            _ui.update { it.copy(rolling = true) }
            net?.broadcast(Msg.Rolling)
            val settings = app.settings.value
            if (settings.animation) {
                app.audio.duck(true)
                val remain = (1..Bingo.MAX).filter { it !in s.drawn }
                val dur = 1_800L
                app.audio.roll(dur / 1000.0)
                val t0 = System.currentTimeMillis()
                while (true) {
                    val k = (System.currentTimeMillis() - t0).toFloat() / dur
                    if (k >= 1f) break
                    _ui.update { it.copy(display = remain.random()) }
                    delay((40 + k * k * 160).toLong())
                }
                viewModelScope.launch { delay(900); app.audio.duck(false) }
            }
            val drawn = s.drawn + n
            _ui.update { it.copy(drawn = drawn, display = n, rolling = false) }
            app.audio.hit()
            if (settings.voice) app.audio.speak(n)
            save()
            net?.broadcast(Msg.Draw(n, drawn))
        }
    }

    fun undo() {
        val s = _ui.value
        if (s.rolling || s.drawn.isEmpty()) return
        val drawn = s.drawn.dropLast(1)
        _ui.update { it.copy(drawn = drawn, display = drawn.lastOrNull()) }
        save(); net?.broadcast(Msg.Sync(drawn))
    }

    fun reset() {
        if (_ui.value.rolling) return
        winners.clear()
        _ui.update { it.copy(drawn = emptyList(), display = null, winners = emptyList()) }
        save(); net?.broadcast(Msg.Reset)
    }

    private fun save() {
        val s = _ui.value
        if (!s.loaded) return
        viewModelScope.launch { app.store.saveHost(s.online, HostState(s.code, s.drawn, winners.toMap())) }
    }

    override fun onCleared() {
        net?.stop(); net = null
    }
}
