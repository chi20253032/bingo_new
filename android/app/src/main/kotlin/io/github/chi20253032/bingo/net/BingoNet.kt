package io.github.chi20253032.bingo.net

import android.content.Context
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.PeerJsSignal
import io.github.chi20253032.bingo.core.PeerJsSignal.Incoming
import io.github.chi20253032.bingo.core.RoomCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

enum class NetState { CONNECTING, ONLINE, RECONNECTING, ERROR }

/**
 * Host side: registers `m3e-bingo-room-<code>` on the PeerJS server and accepts any number of
 * participant connections (web or Android). All callbacks arrive on the main thread.
 */
class HostNet(
    private val context: Context,
    initialCode: String,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onState(state: NetState, detail: String? = null)
        fun onCodeChanged(code: String)
        fun onPeerJoined(peer: String)
        fun onPeerLeft(peer: String)
        fun onMessage(peer: String, msg: Msg)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var code: String = initialCode; private set
    private var client: PeerJsClient? = null
    private val links = ConcurrentHashMap<String, RtcLink>() // connectionId -> link
    private var idTakenRetries = 0
    private var retryJob: Job? = null

    val peerCount: Int get() = links.values.count { it.isOpen }

    fun start() {
        callbacks.onState(NetState.CONNECTING)
        client?.destroy()
        client = PeerJsClient(RoomCode.peerId(code), scope, object : PeerJsClient.Listener {
            override fun onOpen() = main { idTakenRetries = 0; callbacks.onState(NetState.ONLINE) }
            override fun onDisconnected(reason: String) = main { callbacks.onState(NetState.RECONNECTING, reason) }
            override fun onMessage(msg: Incoming) = main { handle(msg) }
        }).also { it.start() }
    }

    private fun handle(m: Incoming) {
        when (m) {
            is Incoming.IdTaken -> {
                // After a restart the server may still hold our id for a few seconds: retry, then give up and rotate.
                client?.destroy(); client = null
                idTakenRetries++
                retryJob?.cancel()
                if (idTakenRetries <= 6) {
                    callbacks.onState(NetState.RECONNECTING, "restore")
                    retryJob = scope.launch { delay(3_000); start() }
                } else {
                    idTakenRetries = 0
                    code = RoomCode.generate(); callbacks.onCodeChanged(code); start()
                }
            }
            is Incoming.Error -> callbacks.onState(NetState.ERROR, m.msg)
            is Incoming.Offer -> {
                val link = RtcLink.answerer(context, m, ::signal, linkEvents)
                links[m.connectionId] = link
            }
            is Incoming.Candidate -> links[m.connectionId]?.onCandidate(m.candidate, m.sdpMid, m.sdpMLineIndex)
            is Incoming.Leave, is Incoming.Expire -> {
                val src = (m as? Incoming.Leave)?.src ?: (m as Incoming.Expire).src
                links.values.filter { it.remotePeer == src }.forEach { it.close() }
            }
            else -> {}
        }
    }

    private val linkEvents = object : RtcLink.Events {
        override fun onOpen(link: RtcLink) = main { callbacks.onPeerJoined(link.connectionId) }
        override fun onMessage(link: RtcLink, msg: Msg) = main { callbacks.onMessage(link.connectionId, msg) }
        override fun onClosed(link: RtcLink) = main {
            if (links.remove(link.connectionId) != null) callbacks.onPeerLeft(link.connectionId)
        }
    }

    private fun signal(text: String) { client?.send(text) }

    fun send(peer: String, msg: Msg) { links[peer]?.send(msg) }
    fun close(peer: String) { scope.launch { delay(300); links[peer]?.close() } }
    fun broadcast(msg: Msg) { links.values.forEach { it.send(msg) } }

    fun stop() {
        retryJob?.cancel()
        links.values.toList().forEach { it.close() }
        links.clear()
        client?.destroy(); client = null
        scope.cancel()
    }

    private fun main(block: () -> Unit) { scope.launch { block() } }
}

/** Participant side: connects to a host by room code, reconnecting automatically. Callbacks on main thread. */
class ClientNet(
    private val context: Context,
    val code: String,
    private val clientKind: String,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onState(state: NetState, detail: String? = null)
        fun onConnected()
        fun onHostMissing()
        /** Direct and relayed attempts both timed out; attempts continue. */
        fun onTrouble() {}
        fun onMessage(msg: Msg)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var client: PeerJsClient? = null
    private var link: RtcLink? = null
    private var retry: Job? = null
    private var stopped = false
    private var watchdog: Job? = null
    private var relay = false
    private var fails = 0
    private val hostPeer = RoomCode.peerId(code)

    fun start() {
        callbacks.onState(NetState.CONNECTING)
        client = PeerJsClient(PeerJsSignal.randomPeerId(), scope, object : PeerJsClient.Listener {
            override fun onOpen() = main { connect() }
            override fun onDisconnected(reason: String) = main { callbacks.onState(NetState.RECONNECTING, reason) }
            override fun onMessage(msg: Incoming) = main { handle(msg) }
        }).also { it.start() }
    }

    private fun connect() {
        if (stopped || link?.isOpen == true) return
        val stale = link; link = null; stale?.close()
        retry?.cancel(); watchdog?.cancel()
        callbacks.onState(if (fails == 0) NetState.CONNECTING else NetState.RECONNECTING, if (relay) "relay" else "direct")
        // A blocked network never reports an error by itself: give up after a while and alternate direct / relay.
        watchdog = scope.launch {
            delay(12_000)
            if (stopped || link?.isOpen == true) return@launch
            fails++; relay = !relay
            if (fails >= 2) callbacks.onTrouble()
            connect()
        }
        link = RtcLink.offerer(context, hostPeer, { client?.send(it) }, object : RtcLink.Events {
            override fun onOpen(link: RtcLink) = main {
                if (this@ClientNet.link !== link) return@main
                watchdog?.cancel(); fails = 0
                callbacks.onState(NetState.ONLINE, if (relay) "relay" else null); callbacks.onConnected()
            }
            override fun onMessage(link: RtcLink, msg: Msg) = main { if (this@ClientNet.link === link) callbacks.onMessage(msg) }
            override fun onClosed(link: RtcLink) = main {
                if (this@ClientNet.link === link) { this@ClientNet.link = null; if (!stopped) {
                    if (!link.wasOpen) { fails++; relay = !relay; if (fails >= 2) callbacks.onTrouble() }
                    callbacks.onState(NetState.RECONNECTING); scheduleRetry()
                } }
            }
        }, mapOf("app" to "m3e-bingo", "v" to Msg.VERSION, "client" to clientKind), relay)
    }

    private fun handle(m: Incoming) {
        when (m) {
            is Incoming.Answer -> link?.takeIf { it.connectionId == m.connectionId }?.onAnswer(m.sdp)
            is Incoming.Candidate -> link?.takeIf { it.connectionId == m.connectionId }?.onCandidate(m.candidate, m.sdpMid, m.sdpMLineIndex)
            is Incoming.Expire -> if (m.src == hostPeer && link?.isOpen != true) {
                watchdog?.cancel(); val l = link; link = null; l?.close()
                callbacks.onHostMissing(); scheduleRetry()
            }
            is Incoming.Leave -> if (m.src == hostPeer) { link?.close() }
            is Incoming.Error -> callbacks.onState(NetState.ERROR, m.msg)
            else -> {}
        }
    }

    private fun scheduleRetry() {
        retry?.cancel()
        retry = scope.launch { delay(3_000); if (client?.isOpen == true) connect() else scheduleRetry() }
    }

    fun send(msg: Msg) { link?.send(msg) }

    fun stop() {
        stopped = true
        retry?.cancel(); watchdog?.cancel()
        link?.close(); link = null
        client?.destroy(); client = null
        scope.cancel()
    }

    private fun main(block: () -> Unit) { scope.launch { block() } }
}
