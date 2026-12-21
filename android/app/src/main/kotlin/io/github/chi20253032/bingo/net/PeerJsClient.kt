package io.github.chi20253032.bingo.net

import io.github.chi20253032.bingo.core.PeerJsSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Connection to the PeerJS signalling server (same server and wire format as peerjs 1.5 in the web app).
 * Callbacks are delivered on OkHttp's thread; callers hop to their own dispatcher.
 */
class PeerJsClient(
    val id: String,
    private val scope: CoroutineScope,
    private val listener: Listener,
) {
    interface Listener {
        fun onOpen()
        fun onMessage(msg: PeerJsSignal.Incoming)
        fun onDisconnected(reason: String)
    }

    private val token = PeerJsSignal.randomToken()
    private var socket: WebSocket? = null
    private var heartbeat: Job? = null
    private var reconnectJob: Job? = null
    @Volatile var isOpen = false; private set
    @Volatile private var destroyed = false
    private var attempts = 0

    fun start() {
        if (destroyed) return
        val req = Request.Builder().url(socketUrl(id, token)).build()
        socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val m = PeerJsSignal.parse(text) ?: return
                if (m is PeerJsSignal.Incoming.Open) {
                    isOpen = true; attempts = 0
                    startHeartbeat()
                    listener.onOpen()
                } else listener.onMessage(m)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(t.message ?: "failure")
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost("closed $code")
        })
    }

    private fun lost(reason: String) {
        isOpen = false
        heartbeat?.cancel()
        if (destroyed) return
        listener.onDisconnected(reason)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay((1_000L shl attempts.coerceAtMost(4)).coerceAtMost(15_000L))
            attempts++
            if (!destroyed) start()
        }
    }

    private fun startHeartbeat() {
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (isActive) {
                delay(PeerJsSignal.HEARTBEAT_MS)
                socket?.send(PeerJsSignal.heartbeat())
            }
        }
    }

    fun send(text: String): Boolean = socket?.send(text) ?: false

    fun destroy() {
        destroyed = true
        heartbeat?.cancel(); reconnectJob?.cancel()
        isOpen = false
        socket?.close(1000, "bye"); socket = null
    }

    companion object {
        /** `host:port` of a local PeerServer over plain ws. Only debug builds ever set this (see MainActivity). */
        @Volatile var testServer: String? = null
        private fun socketUrl(id: String, token: String): String = testServer?.split(":")?.let { (h, p) ->
            PeerJsSignal.socketUrl(id, token, host = h, port = p.toInt(), scheme = "ws")
        } ?: PeerJsSignal.socketUrl(id, token)

        val http: OkHttpClient by lazy {
            OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).connectTimeout(10, TimeUnit.SECONDS).build()
        }
    }
}
