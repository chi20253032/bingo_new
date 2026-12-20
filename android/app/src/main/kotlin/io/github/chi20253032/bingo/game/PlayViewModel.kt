package io.github.chi20253032.bingo.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.data.PlayState
import io.github.chi20253032.bingo.isTv
import io.github.chi20253032.bingo.net.ClientNet
import io.github.chi20253032.bingo.net.NetState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class PlayUi(
    val code: String = "",
    val name: String = "",
    val joining: Boolean = false,
    val joined: Boolean = false,
    val card: List<Int> = emptyList(),
    val drawn: List<Int> = emptyList(),
    val eval: Bingo.Evaluation? = null,
    val net: NetState = NetState.CONNECTING,
    val rolling: Boolean = false,
    val rollingNumber: Int? = null,
    val freshNumber: Int? = null,
) {
    val last: Int? get() = drawn.lastOrNull()
}

sealed interface PlayEvent {
    data object HostNotFound : PlayEvent
    data object Reach : PlayEvent
    data class BingoNow(val lines: Int) : PlayEvent
    data object NewGame : PlayEvent
}

class PlayViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val _ui = MutableStateFlow(PlayUi())
    val ui: StateFlow<PlayUi> = _ui
    internal fun setUiForTest(ui: PlayUi) { _ui.value = ui }
    private val _events = MutableSharedFlow<PlayEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PlayEvent> = _events
    private var net: ClientNet? = null
    private var pid = ""
    private var rollJob: Job? = null

    fun join(code: String, name: String) {
        leave()
        viewModelScope.launch {
            app.store.update { it.copy(name = name) }
            val saved = app.store.loadPlay(code)
            val card = saved?.card?.takeIf { Bingo.isValidCard(it) } ?: Bingo.newCard()
            pid = saved?.pid ?: UUID.randomUUID().toString().take(8)
            val drawn = saved?.drawn ?: emptyList()
            _ui.value = PlayUi(code = code, name = name, joining = true, card = card, drawn = drawn, eval = Bingo.evaluate(card, drawn))
            persist()
            val kind = if (getApplication<Application>().isTv()) "tv" else "android"
            net = ClientNet(getApplication(), code, kind, object : ClientNet.Callbacks {
                override fun onState(state: NetState, detail: String?) = _ui.update { it.copy(net = state) }
                override fun onConnected() {
                    _ui.update { it.copy(joining = false, joined = true) }
                    net?.send(Msg.Hello(name, pid, kind))
                }
                override fun onHostMissing() {
                    if (!_ui.value.joined) { _events.tryEmit(PlayEvent.HostNotFound); leave() }
                }
                override fun onMessage(msg: Msg) = handle(msg)
            }).also { it.start() }
        }
    }

    private fun handle(msg: Msg) {
        when (msg) {
            Msg.Rolling -> startRoll()
            Msg.Reset -> {
                stopRoll()
                val card = Bingo.newCard()
                _ui.update { it.copy(card = card, drawn = emptyList(), eval = Bingo.evaluate(card, emptyList()), freshNumber = null) }
                persist(); _events.tryEmit(PlayEvent.NewGame); sendStatus()
            }
            is Msg.Sync -> apply(msg.drawn, null)
            is Msg.Draw -> apply(msg.drawn, msg.n)
            else -> {}
        }
    }

    private fun apply(drawn: List<Int>, fresh: Int?) {
        stopRoll()
        val s = _ui.value
        val before = s.eval
        val ev = Bingo.evaluate(s.card, drawn)
        _ui.update { it.copy(drawn = drawn, eval = ev, freshNumber = fresh) }
        persist()
        if (fresh != null && fresh in s.card) app.audio.open()
        if (before != null) {
            if (ev.bingo > before.bingo) { _events.tryEmit(PlayEvent.BingoNow(ev.bingo)); app.audio.bingo() }
            else if (ev.reach > before.reach) { _events.tryEmit(PlayEvent.Reach); app.audio.reach() }
        }
        sendStatus()
    }

    private fun startRoll() {
        rollJob?.cancel()
        rollJob = viewModelScope.launch {
            _ui.update { it.copy(rolling = true) }
            val t0 = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - t0 < 5_000) {
                _ui.update { it.copy(rollingNumber = (1..Bingo.MAX).random()) }
                delay(70)
            }
            stopRoll()
        }
    }

    private fun stopRoll() {
        rollJob?.cancel(); rollJob = null
        _ui.update { it.copy(rolling = false, rollingNumber = null) }
    }

    private fun sendStatus() {
        val ev = _ui.value.eval ?: return
        net?.send(Msg.Status(pid, ev.reach, ev.bingo))
    }

    private fun persist() {
        val s = _ui.value
        if (s.code.isEmpty()) return
        viewModelScope.launch { app.store.savePlay(s.code, PlayState(s.card, pid, s.drawn)) }
    }

    fun leave() {
        stopRoll()
        net?.stop(); net = null
        _ui.update { it.copy(joining = false, joined = false) }
    }

    override fun onCleared() = leave()
}
