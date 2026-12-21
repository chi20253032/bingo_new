package io.github.chi20253032.bingo.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.Judge
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.Rules
import io.github.chi20253032.bingo.core.newCards
import io.github.chi20253032.bingo.core.validCards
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

/** State of a participant, or of a big-screen display when [display] is true. */
data class PlayUi(
    val display: Boolean = false,
    val code: String = "",
    val name: String = "",
    val joining: Boolean = false,
    val joined: Boolean = false,
    val rules: Rules = Rules(),
    val cards: List<List<Int>> = emptyList(),
    val evals: List<Bingo.Evaluation> = emptyList(),
    val drawn: List<Int> = emptyList(),
    val net: NetState = NetState.CONNECTING,
    val relay: Boolean = false,
    val trouble: Boolean = false,
    val rolling: Boolean = false,
    val rollingNumber: Int? = null,
    val freshNumber: Int? = null,
    val won: Msg.Prize? = null,
    val canReact: Boolean = false,
    val roster: List<Msg.Roster.Row> = emptyList(),
) {
    val last: Int? get() = drawn.lastOrNull()
    val bingo: Int get() = evals.sumOf { it.bingo }
    val reach: Int get() = evals.sumOf { it.reach }
}

sealed interface PlayEvent {
    data object HostNotFound : PlayEvent
    data object Reach : PlayEvent
    data class BingoNow(val lines: Int) : PlayEvent
    data class Ranked(val rank: Int, val prize: String) : PlayEvent
    data class DisplayWon(val rows: List<Msg.Roster.Row>) : PlayEvent
    data class Reaction(val e: String, val name: String) : PlayEvent
    data object NewGame : PlayEvent
    data object Kicked : PlayEvent
}

class PlayViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val _ui = MutableStateFlow(PlayUi())
    val ui: StateFlow<PlayUi> = _ui
    internal fun setUiForTest(ui: PlayUi) { _ui.value = ui }
    private val _events = MutableSharedFlow<PlayEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<PlayEvent> = _events
    private var net: ClientNet? = null
    private var pid = ""
    private var gameId: String? = null
    private var v2 = false
    private var rosterGame: String? = null
    private var rollJob: Job? = null
    private var reactAt = 0L

    fun join(code: String, name: String, display: Boolean = false) {
        leave()
        viewModelScope.launch {
            val saved = if (display) null else { app.store.update { it.copy(name = name) }; app.io { app.store.loadPlay(code) } }
            val rules = saved?.rules ?: Rules()
            val old = saved?.cards?.ifEmpty { listOf(saved.card) }
            val cards = if (display) emptyList() else old?.takeIf { validCards(it, rules) } ?: newCards(rules)
            pid = saved?.pid ?: UUID.randomUUID().toString().take(8)
            gameId = saved?.game; v2 = false; rosterGame = null
            val drawn = saved?.drawn ?: emptyList()
            _ui.value = PlayUi(display = display, code = code, name = name, joining = true, rules = rules, cards = cards, drawn = drawn, evals = eval(cards, drawn, rules))
            persist()
            val kind = if (getApplication<Application>().isTv()) "tv" else "android"
            net = ClientNet(getApplication(), code, kind, object : ClientNet.Callbacks {
                override fun onState(state: NetState, detail: String?) = _ui.update { it.copy(net = state, relay = detail == "relay") }
                override fun onConnected() {
                    net?.send(Msg.Hello(name, if (display) "display-$pid" else pid, kind, display))
                    _ui.update { it.copy(joining = false, joined = true, trouble = false) }
                }
                override fun onHostMissing() {
                    if (!_ui.value.joined) { _events.tryEmit(PlayEvent.HostNotFound); leave() }
                }
                override fun onTrouble() = _ui.update { it.copy(trouble = true) }
                override fun onMessage(msg: Msg) = handle(msg)
            }).also { it.start() }
        }
    }

    private fun eval(cards: List<List<Int>>, drawn: List<Int>, rules: Rules) = cards.map { Judge.evaluate(it, drawn, rules.pattern) }

    private fun handle(msg: Msg) {
        val s = _ui.value
        when (msg) {
            Msg.Rolling -> startRoll()
            is Msg.RulesInfo -> {
                val first = !v2; v2 = true
                if (msg.game != gameId) {
                    val had = gameId != null
                    gameId = msg.game; stopRoll()
                    replaceCards(if (s.display) emptyList() else newCards(msg.rules), msg.rules)
                    if (!s.display && (had || !first)) _events.tryEmit(PlayEvent.NewGame)
                }
                _ui.update { it.copy(canReact = !it.display) }
                if (!s.display) net?.send(Msg.Cards(msg.game, _ui.value.cards))
            }
            is Msg.Cards -> if (msg.game == gameId && msg.cards != s.cards && validCards(msg.cards, s.rules)) {
                // The host already had cards for us (this device lost them): use those.
                _ui.update { it.copy(cards = msg.cards, evals = eval(msg.cards, it.drawn, it.rules)) }; persist()
            }
            Msg.Reset -> if (!v2) { // v2 hosts already sent new rules
                stopRoll(); replaceCards(newCards(s.rules), s.rules)
                _events.tryEmit(PlayEvent.NewGame); sendStatus()
            }
            is Msg.Sync -> apply(msg.drawn, null)
            is Msg.Draw -> apply(msg.drawn, msg.n)
            is Msg.Name -> { _ui.update { it.copy(name = msg.name) }; viewModelScope.launch { app.store.update { it.copy(name = msg.name) } } }
            is Msg.Prize -> { _ui.update { it.copy(won = msg) }; _events.tryEmit(PlayEvent.Ranked(msg.rank, msg.prize)) }
            Msg.Kick -> { _events.tryEmit(PlayEvent.Kicked); leave() }
            is Msg.React -> _events.tryEmit(PlayEvent.Reaction(msg.e, msg.name ?: ""))
            is Msg.Roster -> {
                val before = s.roster.filter { it.at != null }.map { it.rank to it.name }.toSet()
                val fresh = msg.list.filter { it.at != null && (it.rank to it.name) !in before }
                if (rosterGame == gameId && fresh.isNotEmpty()) { _events.tryEmit(PlayEvent.DisplayWon(fresh)); app.audio.bingo() }
                rosterGame = gameId
                _ui.update { it.copy(roster = msg.list) }
            }
            else -> {}
        }
    }

    private fun replaceCards(cards: List<List<Int>>, rules: Rules) {
        _ui.update { it.copy(rules = rules, cards = cards, drawn = emptyList(), evals = eval(cards, emptyList(), rules), freshNumber = null, won = null) }
        persist()
    }

    private fun apply(all: List<Int>, fresh: Int?) {
        stopRoll()
        val s = _ui.value
        val drawn = all.filter { it <= s.rules.max }
        val ev = eval(s.cards, drawn, s.rules)
        _ui.update { it.copy(drawn = drawn, evals = ev, freshNumber = fresh) }
        persist()
        if (fresh != null) {
            if (s.display) { app.audio.hit(); if (app.settings.value.voice) app.audio.speak(fresh, s.rules.max) }
            else if (s.cards.any { fresh in it }) app.audio.open()
        }
        val bingo = ev.sumOf { it.bingo }
        if (bingo > s.bingo) { _events.tryEmit(PlayEvent.BingoNow(bingo)); app.audio.bingo() }
        else if (ev.sumOf { it.reach } > s.reach) { _events.tryEmit(PlayEvent.Reach); app.audio.reach() }
        sendStatus()
    }

    fun react(e: String) {
        val now = System.currentTimeMillis()
        if (now - reactAt < 500) return
        reactAt = now
        net?.send(Msg.React(e)); _events.tryEmit(PlayEvent.Reaction(e, ""))
    }

    private fun startRoll() {
        rollJob?.cancel()
        if (_ui.value.display) app.audio.roll(1.8)
        rollJob = viewModelScope.launch {
            _ui.update { it.copy(rolling = true) }
            val t0 = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - t0 < 6_000) {
                _ui.update { it.copy(rollingNumber = (1..it.rules.max).random()) }
                delay(70)
            }
            _ui.update { it.copy(rolling = false, rollingNumber = null) }
        }
    }

    private fun stopRoll() {
        rollJob?.cancel(); rollJob = null
        _ui.update { it.copy(rolling = false, rollingNumber = null) }
    }

    private fun sendStatus() {
        val s = _ui.value
        if (!s.display) net?.send(Msg.Status(pid, s.reach, s.bingo))
    }

    private fun persist() {
        val s = _ui.value
        if (s.code.isEmpty() || s.display) return
        val st = PlayState(pid = pid, drawn = s.drawn, cards = s.cards, game = gameId, rules = s.rules)
        app.launchIo { app.store.savePlay(s.code, st) }
    }

    fun leave() {
        stopRoll()
        net?.stop(); net = null
        _ui.update { it.copy(joining = false, joined = false) }
    }

    override fun onCleared() = leave()
}
