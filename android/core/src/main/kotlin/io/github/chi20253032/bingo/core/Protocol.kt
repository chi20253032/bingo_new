package io.github.chi20253032.bingo.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Application messages (docs/PROTOCOL.md §2). Unknown or malformed input decodes to null. */
sealed interface Msg {
    // host -> participant
    data class Sync(val drawn: List<Int>) : Msg
    data object Rolling : Msg
    data class Draw(val n: Int, val drawn: List<Int>) : Msg
    data object Reset : Msg

    // participant -> host
    data class Hello(val name: String, val pid: String, val client: String? = null) : Msg
    data class Status(val pid: String, val reach: Int, val bingo: Int) : Msg

    companion object {
        const val VERSION = 1
        const val MAX_NAME = 20
    }
}

object Protocol {
    private val json = Json { ignoreUnknownKeys = true }

    // ---------- generic value tree <-> Msg ----------

    /** Converts a message to a plain value tree (Map/List/Int/String) usable by JSON or BinaryPack. */
    fun toTree(m: Msg): Map<String, Any?> {
        val body: Map<String, Any?> = when (m) {
            is Msg.Sync -> mapOf("t" to "sync", "drawn" to m.drawn)
            Msg.Rolling -> mapOf("t" to "rolling")
            is Msg.Draw -> mapOf("t" to "draw", "n" to m.n, "drawn" to m.drawn)
            Msg.Reset -> mapOf("t" to "reset")
            is Msg.Hello -> buildMap {
                put("t", "hello"); put("name", m.name); put("pid", m.pid)
                m.client?.let { put("client", it) }
            }
            is Msg.Status -> mapOf("t" to "status", "pid" to m.pid, "reach" to m.reach, "bingo" to m.bingo)
        }
        return mapOf<String, Any?>("v" to Msg.VERSION) + body
    }

    fun fromTree(tree: Any?): Msg? {
        val o = tree as? Map<*, *> ?: return null
        fun int(k: String): Int? = (o[k] as? Number)?.toInt()
        fun str(k: String): String? = o[k] as? String
        fun ints(k: String): List<Int>? = (o[k] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
            ?.filter { it in 1..Bingo.MAX }?.distinct()
        return when (str("t")) {
            "sync" -> Msg.Sync(ints("drawn") ?: emptyList())
            "rolling" -> Msg.Rolling
            "draw" -> {
                val n = int("n")?.takeIf { it in 1..Bingo.MAX } ?: return null
                Msg.Draw(n, ints("drawn") ?: listOf(n))
            }
            "reset" -> Msg.Reset
            "hello" -> Msg.Hello(
                name = (str("name") ?: "").trim().ifEmpty { "ゲスト" }.take(Msg.MAX_NAME),
                pid = str("pid") ?: return null,
                client = str("client"),
            )
            "status" -> Msg.Status(str("pid") ?: return null, int("reach") ?: 0, int("bingo") ?: 0)
            else -> null
        }
    }

    // ---------- JSON ----------

    fun encodeJson(m: Msg): String = toJsonElement(toTree(m)).toString()

    /** PeerJS "json" serialization sends UTF-8 bytes in binary DataChannel frames (TextEncoder). */
    fun encodeJsonBytes(m: Msg): ByteArray = encodeJson(m).toByteArray(Charsets.UTF_8)

    /** True when a decoded tree is PeerJS's internal `{__peerData:{type:"close"}}` control message. */
    fun isPeerClose(tree: Any?): Boolean = ((tree as? Map<*, *>)?.get("__peerData") as? Map<*, *>)?.get("type") == "close"

    fun parseJsonTree(text: String): Any? = try { fromJsonElement(json.parseToJsonElement(text)) } catch (_: Exception) { null }

    fun decodeJson(text: String): Msg? = try {
        fromTree(fromJsonElement(json.parseToJsonElement(text)))
    } catch (_: Exception) {
        null
    }

    // ---------- BinaryPack (legacy PeerJS "binary" serialization) ----------

    fun encodeBinary(m: Msg): ByteArray = BinaryPack.pack(toTree(m))

    fun decodeBinary(bytes: ByteArray): Msg? = try {
        fromTree(BinaryPack.unpack(bytes))
    } catch (_: Exception) {
        null
    }

    // ---------- helpers ----------

    fun toJsonElement(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is String -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJsonElement(x) })
        is List<*> -> JsonArray(v.map { toJsonElement(it) })
        is IntArray -> JsonArray(v.map { JsonPrimitive(it) })
        else -> JsonPrimitive(v.toString())
    }

    fun fromJsonElement(e: JsonElement): Any? = when (e) {
        is JsonNull -> null
        is JsonObject -> e.mapValues { fromJsonElement(it.value) }
        is JsonArray -> e.map { fromJsonElement(it) }
        is JsonPrimitive -> when {
            e.isString -> e.content
            e.booleanOrNull != null -> e.booleanOrNull
            e.longOrNull != null -> e.longOrNull
            else -> e.doubleOrNull
        }
    }
}
