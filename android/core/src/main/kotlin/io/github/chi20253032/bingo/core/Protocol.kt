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
    /** Sent before the first [Sync] and whenever a new game starts. [game] identifies the game the cards belong to. */
    data class RulesInfo(val game: String, val rules: Rules, val prizes: Int = 0) : Msg
    data class Name(val name: String) : Msg
    data class Prize(val rank: Int, val prize: String) : Msg
    data object Kick : Msg
    /** To displays only. */
    data class Roster(val list: List<Row>, val prizes: List<String>) : Msg {
        data class Row(val name: String, val bingo: Int, val reach: Int, val at: Int?, val rank: Int?, val prize: String?)
    }

    // both directions: participant registers cards; host returns the registered ones if they differ
    data class Cards(val game: String, val cards: List<List<Int>>) : Msg
    /** Participant -> host -> displays (with [name]). */
    data class React(val e: String, val name: String? = null) : Msg

    // participant -> host
    data class Hello(val name: String, val pid: String, val client: String? = null, val display: Boolean = false) : Msg
    data class Status(val pid: String, val reach: Int, val bingo: Int) : Msg

    companion object {
        const val VERSION = 2
        val REACTIONS = listOf("👏", "🎉", "😆", "😭", "🔥", "🙏")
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
            is Msg.RulesInfo -> mapOf("t" to "rules", "game" to m.game, "pattern" to m.rules.pattern.id, "cards" to m.rules.cards, "max" to m.rules.max, "prizes" to m.prizes)
            is Msg.Name -> mapOf("t" to "name", "name" to m.name)
            is Msg.Prize -> mapOf("t" to "prize", "rank" to m.rank, "prize" to m.prize)
            Msg.Kick -> mapOf("t" to "kick")
            is Msg.Roster -> mapOf("t" to "roster", "prizes" to m.prizes, "list" to m.list.map {
                mapOf("name" to it.name, "bingo" to it.bingo, "reach" to it.reach, "at" to it.at, "rank" to it.rank, "prize" to it.prize)
            })
            is Msg.Cards -> mapOf("t" to "cards", "game" to m.game, "cards" to m.cards)
            is Msg.React -> buildMap { put("t", "react"); put("e", m.e); m.name?.let { put("name", it) } }
            is Msg.Hello -> buildMap {
                put("t", "hello"); put("name", m.name); put("pid", m.pid)
                put("role", if (m.display) "display" else "player")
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
                display = str("role") == "display",
            )
            "status" -> Msg.Status(str("pid") ?: return null, int("reach") ?: 0, int("bingo") ?: 0)
            "rules" -> Msg.RulesInfo(str("game") ?: return null, Rules.of(str("pattern"), int("cards"), int("max")), int("prizes") ?: 0)
            "name" -> Msg.Name((str("name") ?: return null).take(Msg.MAX_NAME))
            "prize" -> Msg.Prize(int("rank") ?: 0, (str("prize") ?: "").take(40))
            "kick" -> Msg.Kick
            "cards" -> Msg.Cards(
                str("game") ?: return null,
                (o["cards"] as? List<*>)?.map { c -> (c as? List<*>)?.map { (it as? Number)?.toInt() ?: -1 } ?: return null } ?: return null,
            )
            "react" -> str("e")?.takeIf { it in Msg.REACTIONS }?.let { Msg.React(it, str("name")?.take(Msg.MAX_NAME)) }
            "roster" -> Msg.Roster(
                (o["list"] as? List<*>)?.take(50)?.mapNotNull { r ->
                    val x = r as? Map<*, *> ?: return@mapNotNull null
                    fun n(k: String) = (x[k] as? Number)?.toInt()
                    Msg.Roster.Row((x["name"] as? String ?: "").take(Msg.MAX_NAME), n("bingo") ?: 0, n("reach") ?: 0, n("at"), n("rank"), (x["prize"] as? String)?.take(40))
                } ?: emptyList(),
                (o["prizes"] as? List<*>)?.mapNotNull { (it as? String)?.take(40) } ?: emptyList(),
            )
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
