package io.github.chi20253032.bingo.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * PeerJS signalling server messages (peerjs 1.5 / peerjs-server), see docs/PROTOCOL.md §1.
 * Kept free of Android/WebRTC types so it can be unit-tested on the JVM.
 */
object PeerJsSignal {
    const val HOST = "0.peerjs.com"
    const val PORT = 443
    const val PATH = "/"
    const val KEY = "peerjs"
    const val CLIENT_VERSION = "1.5.4"
    const val HEARTBEAT_MS = 5_000L
    const val BROWSER = "android"

    data class IceServer(val urls: List<String>, val username: String? = null, val credential: String? = null)

    /** Same defaults as PeerJS 1.5 `util.defaultConfig`. */
    val DEFAULT_ICE = listOf(
        IceServer(listOf("stun:stun.l.google.com:19302")),
        IceServer(
            listOf(
                "turn:eu-0.turn.peerjs.com:3478", "turn:us-0.turn.peerjs.com:3478",
                "turn:eu-0.turn.peerjs.com:3478?transport=tcp", "turn:us-0.turn.peerjs.com:3478?transport=tcp",
            ),
            username = "peerjs", credential = "peerjsp",
        ),
    )

    fun socketUrl(id: String, token: String, host: String = HOST, port: Int = PORT, path: String = PATH, key: String = KEY, scheme: String = "wss"): String =
        "$scheme://$host:$port$path" + "peerjs?key=$key&id=$id&token=$token&version=$CLIENT_VERSION"

    enum class Serialization(val wire: String) {
        JSON("json"), BINARY("binary"), BINARY_UTF8("binary-utf8"), RAW("raw"), NONE("none");
        companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } ?: BINARY }
    }

    sealed interface Incoming {
        data object Open : Incoming
        data class IdTaken(val msg: String?) : Incoming
        data class Error(val msg: String?) : Incoming
        data class Offer(
            val src: String,
            val connectionId: String,
            val sdp: String,
            val label: String,
            val serialization: Serialization,
            val reliable: Boolean,
            val metadata: JsonObject?,
        ) : Incoming
        data class Answer(val src: String, val connectionId: String, val sdp: String) : Incoming
        data class Candidate(val src: String, val connectionId: String, val candidate: String, val sdpMid: String?, val sdpMLineIndex: Int) : Incoming
        data class Leave(val src: String) : Incoming
        data class Expire(val src: String) : Incoming
        data class Other(val type: String) : Incoming
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Incoming? = try {
        val o = json.parseToJsonElement(text).jsonObject
        val type = o["type"]?.jsonPrimitive?.contentOrNull ?: return null
        val src = o["src"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val p = o["payload"] as? JsonObject
        fun ps(k: String) = (p?.get(k) as? JsonPrimitive)?.contentOrNull
        when (type) {
            "OPEN" -> Incoming.Open
            "ID-TAKEN" -> Incoming.IdTaken(ps("msg"))
            "ERROR", "INVALID-KEY" -> Incoming.Error(ps("msg") ?: type)
            "OFFER" -> {
                val sdp = (p?.get("sdp") as? JsonObject)?.get("sdp")?.jsonPrimitive?.contentOrNull ?: return null
                val cid = ps("connectionId") ?: return null
                if (ps("type") != null && ps("type") != "data") return Incoming.Other("OFFER-media")
                Incoming.Offer(
                    src = src, connectionId = cid, sdp = sdp,
                    label = ps("label") ?: cid,
                    serialization = Serialization.of(ps("serialization")),
                    reliable = ps("reliable")?.toBooleanStrictOrNull() ?: false,
                    metadata = p["metadata"] as? JsonObject,
                )
            }
            "ANSWER" -> {
                val sdp = (p?.get("sdp") as? JsonObject)?.get("sdp")?.jsonPrimitive?.contentOrNull ?: return null
                Incoming.Answer(src, ps("connectionId") ?: return null, sdp)
            }
            "CANDIDATE" -> {
                val c = p?.get("candidate") as? JsonObject ?: return null
                Incoming.Candidate(
                    src = src,
                    connectionId = ps("connectionId") ?: return null,
                    candidate = c["candidate"]?.jsonPrimitive?.contentOrNull ?: return null,
                    sdpMid = c["sdpMid"]?.jsonPrimitive?.contentOrNull,
                    sdpMLineIndex = c["sdpMLineIndex"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            }
            "LEAVE" -> Incoming.Leave(src)
            "EXPIRE" -> Incoming.Expire(src)
            else -> Incoming.Other(type)
        }
    } catch (_: Exception) {
        null
    }

    fun heartbeat(): String = """{"type":"HEARTBEAT"}"""

    fun offer(dst: String, connectionId: String, sdp: String, label: String, serialization: Serialization, metadata: Map<String, Any?>): String =
        buildJsonObject {
            put("type", "OFFER"); put("dst", dst)
            putJsonObject("payload") {
                putJsonObject("sdp") { put("type", "offer"); put("sdp", sdp) }
                put("type", "data"); put("connectionId", connectionId); put("label", label)
                put("reliable", true); put("serialization", serialization.wire)
                put("metadata", Protocol.toJsonElement(metadata)); put("browser", BROWSER)
            }
        }.toString()

    fun answer(dst: String, connectionId: String, sdp: String): String = buildJsonObject {
        put("type", "ANSWER"); put("dst", dst)
        putJsonObject("payload") {
            putJsonObject("sdp") { put("type", "answer"); put("sdp", sdp) }
            put("type", "data"); put("connectionId", connectionId); put("browser", BROWSER)
        }
    }.toString()

    fun candidate(dst: String, connectionId: String, candidate: String, sdpMid: String?, sdpMLineIndex: Int): String = buildJsonObject {
        put("type", "CANDIDATE"); put("dst", dst)
        putJsonObject("payload") {
            putJsonObject("candidate") { put("candidate", candidate); put("sdpMid", sdpMid); put("sdpMLineIndex", sdpMLineIndex) }
            put("type", "data"); put("connectionId", connectionId)
        }
    }.toString()

    fun leave(dst: String): String = """{"type":"LEAVE","dst":${JsonPrimitive(dst)}}"""

    fun randomToken(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
    fun randomConnectionId(): String = "dc_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
    fun randomPeerId(): String = java.util.UUID.randomUUID().toString()
}
