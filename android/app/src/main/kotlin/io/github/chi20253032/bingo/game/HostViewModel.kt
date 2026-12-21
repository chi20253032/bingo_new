package io.github.chi20253032.bingo.game

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.core.HostGame
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.RoomCode
import io.github.chi20253032.bingo.core.Rules
import io.github.chi20253032.bingo.core.Standing
import io.github.chi20253032.bingo.data.HostState
import io.github.chi20253032.bingo.data.PastGame
import io.github.chi20253032.bingo.data.PastWinner
import io.github.chi20253032.bingo.label
import io.github.chi20253032.bingo.net.HostNet
import io.github.chi20253032.bingo.net.NetState
import io.github.chi20253032.bingo.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class HostUi(
    val online: Boolean = false,
    val loaded: Boolean = false,
    val code: String = "",
    val rules: Rules = Rules(),
    val prizes: List<String> = emptyList(),
    val drawn: List<Int> = emptyList(),
    val display: Int? = null,
    val rolling: Boolean = false,
    val auto: Boolean = false,
    val net: NetState = NetState.CONNECTING,
    val netDetail: String? = null,
    val players: Int = 0,
    val ranking: List<Standing> = emptyList(),
    val onlinePids: Set<String> = emptySet(),
) {
    val last: Int? get() = drawn.lastOrNull()
    val remaining: Int get() = rules.max - drawn.size
    val finished: Boolean get() = drawn.size >= rules.max
}

sealed interface HostEvent {
    data class Joined(val name: String) : HostEvent
    data object DisplayJoined : HostEvent
    data class Won(val winners: List<Standing>) : HostEvent
    data class Reaction(val e: String, val name: String) : HostEvent
    data object CodeRotated : HostEvent
}

class HostViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val _ui = MutableStateFlow(HostUi())
    val ui: StateFlow<HostUi> = _ui
    internal fun setUiForTest(ui: HostUi) { _ui.value = ui }
    private val _events = MutableSharedFlow<HostEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<HostEvent> = _events

    private class Conn(var pid: String? = null, var display: Boolean = false, var reactAt: Long = 0)

    private var net: HostNet? = null
    private val conns = HashMap<String, Conn>() // connectionId -> who it is
    private var game = HostGame(newId())
    private var started = false
    private var drawJob: Job? = null
    private var autoJob: Job? = null

    private fun newId() = UUID.randomUUID().toString().take(8)

    fun start(online: Boolean) {
        if (started) return
        started = true
        viewModelScope.launch {
            val s = app.io { app.store.loadHost(online) }
            game = HostGame(s?.game ?: newId(), s?.rules ?: Rules(), s?.prizes ?: emptyList(), s?.drawn ?: emptyList(), s?.players ?: emptyList(),
                s?.announced ?: emptyList(), s?.banned ?: emptyList(), (s?.renamed ?: emptyList()).toMutableSet())
            _ui.value = HostUi(online = online, loaded = true, code = s?.code ?: RoomCode.generate(), display = game.drawn.lastOrNull())
            publish(); save()
            if (online && started) startNet(_ui.value.code)
        }
    }

    /** Closes the room. The game stays saved and [start] resumes it. */
    fun stop() {
        started = false
        drawJob?.cancel(); setAuto(false); app.audio.duck(false)
        net?.stop(); net = null; conns.clear()
        _ui.value = HostUi()
    }

    private fun startNet(code: String) {
        net = HostNet(getApplication(), code, object : HostNet.Callbacks {
            override fun onState(state: NetState, detail: String?) = _ui.update { it.copy(net = state, netDetail = detail) }
            override fun onCodeChanged(code: String) {
                _ui.update { it.copy(code = code) }; save(); _events.tryEmit(HostEvent.CodeRotated)
            }
            override fun onPeerJoined(peer: String) {
                conns[peer] = Conn()
                net?.send(peer, rulesMsg()); net?.send(peer, Msg.Sync(game.drawn.toList()))
            }
            override fun onPeerLeft(peer: String) { conns.remove(peer); publish() }
            override fun onMessage(peer: String, msg: Msg) = handle(peer, msg)
        }).also { it.start() }
    }

    private fun rulesMsg() = Msg.RulesInfo(game.gameId, game.rules, game.prizes.size)

    private fun handle(peer: String, msg: Msg) {
        val c = conns[peer] ?: return
        if (msg is Msg.Hello) {
            if (msg.display) { c.display = true; pushRoster(); _events.tryEmit(HostEvent.DisplayJoined); return }
            val known = msg.pid in game.players
            val p = game.hello(msg.pid, msg.name)
            if (p == null) { net?.send(peer, Msg.Kick); conns.remove(peer); net?.close(peer); return }
            c.pid = p.pid
            if (game.isRenamed(p.pid)) net?.send(peer, Msg.Name(p.name))
            if (!known) _events.tryEmit(HostEvent.Joined(p.name))
            afterChange(); return
        }
        val pid = c.pid ?: return
        when (msg) {
            is Msg.Cards -> when (val r = game.registerCards(pid, msg.game, msg.cards)) {
                HostGame.CardResult.Accepted -> afterChange()
                is HostGame.CardResult.Keep -> net?.send(peer, Msg.Cards(game.gameId, r.cards))
                HostGame.CardResult.Rejected -> {}
            }
            is Msg.Status -> if (game.players[pid]?.cards == null) { game.legacyStatus(pid, msg.reach, msg.bingo); afterChange() }
            is Msg.React -> {
                val now = System.currentTimeMillis()
                if (now - c.reactAt >= 400) {
                    c.reactAt = now
                    val name = game.players[pid]?.name ?: ""
                    _events.tryEmit(HostEvent.Reaction(msg.e, name)); toDisplays(Msg.React(msg.e, name))
                }
            }
            else -> {}
        }
    }

    private fun toDisplays(m: Msg) = conns.forEach { (k, c) -> if (c.display) net?.send(k, m) }
    private fun sendTo(pid: String, m: Msg) = conns.forEach { (k, c) -> if (c.pid == pid) net?.send(k, m) }
    private fun pushRoster() {
        if (conns.values.none { it.display }) return
        toDisplays(Msg.Roster(game.ranking().take(50).map { Msg.Roster.Row(it.name, it.bingo, it.reach, it.at, it.rank, it.prize) }, game.prizes))
    }

    /** Copies the game into the UI state. */
    private fun publish() {
        val pids = conns.values.mapNotNull { it.pid }.toSet()
        _ui.update {
            it.copy(rules = game.rules, prizes = game.prizes, drawn = game.drawn.toList(), ranking = game.ranking(), onlinePids = pids, players = pids.size)
        }
    }

    /** Announces new winners, then publishes, saves and updates displays. */
    private fun afterChange() {
        val fresh = game.takeNewWinners()
        publish(); save()
        if (fresh.isNotEmpty()) {
            setAuto(false)
            _events.tryEmit(HostEvent.Won(fresh)); app.audio.bingo()
            fresh.forEach { sendTo(it.pid, Msg.Prize(it.rank ?: 0, it.prize ?: "")) }
        }
        pushRoster()
    }

    fun draw() {
        val s = _ui.value
        if (s.rolling || s.finished || !s.loaded) return
        val max = game.rules.max
        val n = Bingo.drawNext(game.drawn, max = max) ?: return
        autoJob?.cancel()
        _ui.update { it.copy(rolling = true) }
        net?.broadcast(Msg.Rolling)
        drawJob = viewModelScope.launch {
            val settings = app.settings.value
            if (settings.animation) {
                app.audio.duck(true)
                val remain = (1..max).filter { it !in game.drawn }
                // Longer build-up while somebody is one number away. It never depends on the number itself.
                val dur = if (game.tension()) 2_600L else 1_800L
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
            game.drawn += n
            _ui.update { it.copy(display = n, rolling = false) }
            app.audio.hit()
            if (settings.voice) app.audio.speak(n, max)
            net?.broadcast(Msg.Draw(n, game.drawn.toList()))
            afterChange(); scheduleAuto()
        }
    }

    fun setAuto(on: Boolean) {
        autoJob?.cancel()
        _ui.update { it.copy(auto = on) }
    }

    fun toggleAuto() {
        val on = !_ui.value.auto
        setAuto(on)
        if (on) { if (_ui.value.rolling) return else draw() }
    }

    private fun scheduleAuto() {
        autoJob?.cancel()
        if (!_ui.value.auto) return
        if (_ui.value.finished) { setAuto(false); return }
        autoJob = viewModelScope.launch { delay(app.settings.value.autoSec * 1_000L); draw() }
    }

    fun undo() {
        if (_ui.value.rolling || game.drawn.isEmpty()) return
        setAuto(false)
        game.drawn.removeAt(game.drawn.lastIndex)
        _ui.update { it.copy(display = game.drawn.lastOrNull()) }
        net?.broadcast(Msg.Sync(game.drawn.toList())); afterChange()
    }

    /** Applies [rules] and [prizes]. Changing the rules (or [force]) starts a new game. Returns true if it did. */
    fun newGame(rules: Rules = game.rules, prizes: List<String> = game.prizes, force: Boolean = true): Boolean {
        if (_ui.value.rolling) return false
        if (!force && rules == game.rules) { game.prizes = prizes; afterChange(); return false }
        archive(); setAuto(false)
        game.newGame(newId(), rules, prizes, conns.values.mapNotNull { it.pid }.toSet())
        _ui.update { it.copy(display = null) }
        net?.broadcast(rulesMsg()); net?.broadcast(Msg.Reset)
        afterChange()
        return true
    }

    fun rename(pid: String, name: String) {
        val v = name.trim().take(Msg.MAX_NAME).ifEmpty { return }
        game.rename(pid, v); sendTo(pid, Msg.Name(v)); afterChange()
    }

    fun kick(pid: String) {
        game.kick(pid)
        conns.filterValues { it.pid == pid }.keys.toList().forEach { net?.send(it, Msg.Kick); conns.remove(it); net?.close(it) }
        afterChange()
    }

    private fun archive() {
        if (game.drawn.isEmpty()) return
        val g = PastGame(System.currentTimeMillis(), _ui.value.online, game.rules, game.drawn.toList(), game.players.size,
            game.ranking().mapNotNull { r -> r.at?.let { PastWinner(r.name, it, r.prize) } })
        app.launchIo { app.store.addHistory(g) }
    }

    fun resultText(): String = buildString {
        appendLine("BINGO ${game.rules.pattern.label} — ${game.drawn.size}/${game.rules.max}")
        game.ranking().filter { it.at != null }.forEach { appendLine("${it.rank}. ${it.name} (${it.at})" + (it.prize?.let { p -> " 🎁 $p" } ?: "")) }
        append(tr("数字: ", "Numbers: ") + game.drawn.joinToString())
    }

    private fun save() {
        val s = _ui.value
        if (!s.loaded) return
        val st = HostState(s.code, game.drawn.toList(), game.gameId, game.rules, game.prizes, game.players.values.toList(), game.announced.toList(), game.banned.toList(), game.renamedPids().toList())
        app.launchIo { app.store.saveHost(s.online, st) }
    }

    override fun onCleared() { net?.stop(); net = null }
}
