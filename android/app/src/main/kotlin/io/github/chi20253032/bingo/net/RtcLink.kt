package io.github.chi20253032.bingo.net

import android.content.Context
import io.github.chi20253032.bingo.core.BinaryPack
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.PeerJsSignal
import io.github.chi20253032.bingo.core.PeerJsSignal.Serialization
import io.github.chi20253032.bingo.core.Protocol
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer

/** Process-wide WebRTC factory. */
object Rtc {
    @Volatile private var factory: PeerConnectionFactory? = null

    fun factory(context: Context): PeerConnectionFactory = factory ?: synchronized(this) {
        factory ?: run {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions()
            )
            PeerConnectionFactory.builder().createPeerConnectionFactory().also { factory = it }
        }
    }

    fun config(relayOnly: Boolean = false): PeerConnection.RTCConfiguration {
        val servers = PeerJsSignal.DEFAULT_ICE.map { s ->
            PeerConnection.IceServer.builder(s.urls).apply {
                s.username?.let { setUsername(it) }
                s.credential?.let { setPassword(it) }
            }.createIceServer()
        }
        return PeerConnection.RTCConfiguration(servers).apply {
            if (relayOnly) iceTransportsType = PeerConnection.IceTransportsType.RELAY
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
    }
}

/**
 * One PeerJS-compatible DataConnection over WebRTC.
 * - Offerer (participant): creates the DataChannel and sends OFFER through [signal].
 * - Answerer (host): built from an incoming OFFER, answers, and adopts the remote DataChannel.
 * Messages are encoded with the connection's PeerJS serialization (json -> UTF-8 binary frames, binary -> BinaryPack).
 */
class RtcLink private constructor(
    context: Context,
    val remotePeer: String,
    val connectionId: String,
    val serialization: Serialization,
    private val signal: (String) -> Unit,
    private val events: Events,
    relayOnly: Boolean = false,
) {
    interface Events {
        fun onOpen(link: RtcLink)
        fun onMessage(link: RtcLink, msg: Msg)
        fun onClosed(link: RtcLink)
    }

    private var channel: DataChannel? = null
    private val pendingCandidates = mutableListOf<IceCandidate>()
    private var remoteSet = false
    @Volatile var isOpen = false; private set
    @Volatile private var closed = false
    @Volatile var wasOpen = false; private set

    private val pc: PeerConnection = Rtc.factory(context).createPeerConnection(Rtc.config(relayOnly), object : PeerConnection.Observer {
        override fun onIceCandidate(c: IceCandidate) {
            signal(PeerJsSignal.candidate(remotePeer, connectionId, c.sdp, c.sdpMid, c.sdpMLineIndex))
        }
        override fun onDataChannel(dc: DataChannel) = adopt(dc)
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            if (state == PeerConnection.IceConnectionState.FAILED || state == PeerConnection.IceConnectionState.CLOSED) close()
        }
        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            if (newState == PeerConnection.PeerConnectionState.FAILED) close()
        }
        override fun onSignalingChange(s: PeerConnection.SignalingState) {}
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
        override fun onAddStream(s: MediaStream) {}
        override fun onRemoveStream(s: MediaStream) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
    }) ?: error("Could not create PeerConnection")

    private fun adopt(dc: DataChannel) {
        channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {
                when (dc.state()) {
                    DataChannel.State.OPEN -> { isOpen = true; wasOpen = true; events.onOpen(this@RtcLink) }
                    DataChannel.State.CLOSED -> close()
                    else -> {}
                }
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                decode(bytes, buffer.binary)?.let { events.onMessage(this@RtcLink, it) }
            }
        })
        if (dc.state() == DataChannel.State.OPEN) { isOpen = true; wasOpen = true; events.onOpen(this) }
    }

    private fun decode(bytes: ByteArray, binary: Boolean): Msg? {
        val tree: Any? = when {
            serialization == Serialization.BINARY && binary -> runCatching { BinaryPack.unpack(bytes) }.getOrNull()
            else -> Protocol.parseJsonTree(String(bytes, Charsets.UTF_8))
        }
        if (Protocol.isPeerClose(tree)) { close(); return null }
        return Protocol.fromTree(tree)
    }

    fun send(msg: Msg): Boolean {
        val dc = channel ?: return false
        if (!isOpen) return false
        val bytes = if (serialization == Serialization.BINARY) Protocol.encodeBinary(msg) else Protocol.encodeJsonBytes(msg)
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), true))
    }

    fun onAnswer(sdp: String) = pc.setRemoteDescription(Sdp({ drainCandidates() }), SessionDescription(SessionDescription.Type.ANSWER, sdp))

    fun onCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int) {
        val c = IceCandidate(sdpMid ?: "0", sdpMLineIndex, candidate)
        synchronized(pendingCandidates) { if (!remoteSet) { pendingCandidates += c; return } }
        pc.addIceCandidate(c)
    }

    private fun drainCandidates() {
        val list = synchronized(pendingCandidates) { remoteSet = true; pendingCandidates.toList().also { pendingCandidates.clear() } }
        list.forEach { pc.addIceCandidate(it) }
    }

    private fun startOffer(metadata: Map<String, Any?>) {
        adopt(pc.createDataChannel(connectionId, DataChannel.Init().apply { ordered = true }))
        pc.createOffer(Sdp({ desc ->
            pc.setLocalDescription(Sdp({
                signal(PeerJsSignal.offer(remotePeer, connectionId, desc!!.description, connectionId, serialization, metadata))
            }), desc)
        }), MediaConstraints())
    }

    private fun startAnswer(offerSdp: String) {
        pc.setRemoteDescription(Sdp({
            drainCandidates()
            pc.createAnswer(Sdp({ desc ->
                pc.setLocalDescription(Sdp({ signal(PeerJsSignal.answer(remotePeer, connectionId, desc!!.description)) }), desc)
            }), MediaConstraints())
        }), SessionDescription(SessionDescription.Type.OFFER, offerSdp))
    }

    fun close() {
        if (closed) return
        closed = true; isOpen = false
        runCatching { channel?.unregisterObserver(); channel?.close() }
        runCatching { pc.close() }
        events.onClosed(this)
    }

    /** Minimal SdpObserver: calls [onOk] for create (with the description) and set (with null). */
    private inner class Sdp(val onOk: (SessionDescription?) -> Unit) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = onOk(desc)
        override fun onSetSuccess() = onOk(null)
        override fun onCreateFailure(error: String?) = close()
        override fun onSetFailure(error: String?) = close()
    }

    companion object {
        fun offerer(context: Context, hostPeer: String, signal: (String) -> Unit, events: Events, metadata: Map<String, Any?>, relayOnly: Boolean = false): RtcLink =
            RtcLink(context, hostPeer, PeerJsSignal.randomConnectionId(), Serialization.JSON, signal, events, relayOnly).also { it.startOffer(metadata) }

        fun answerer(context: Context, offer: PeerJsSignal.Incoming.Offer, signal: (String) -> Unit, events: Events): RtcLink =
            RtcLink(context, offer.src, offer.connectionId, offer.serialization, signal, events).also { it.startAnswer(offer.sdp) }
    }
}
