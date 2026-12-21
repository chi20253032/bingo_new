package io.github.chi20253032.bingo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BingoTest {
    @Test fun cardFollowsColumnRanges() {
        repeat(200) {
            val card = Bingo.newCard(Random(it))
            assertTrue(Bingo.isValidCard(card))
        }
    }

    @Test fun letters() {
        assertEquals('B', Bingo.letterOf(1)); assertEquals('B', Bingo.letterOf(15))
        assertEquals('I', Bingo.letterOf(16)); assertEquals('O', Bingo.letterOf(75))
    }

    @Test fun twelveLines() = assertEquals(12, Bingo.LINES.size)

    @Test fun freeCellCountsAndDiagonalBingo() {
        val card = Bingo.newCard(Random(7))
        val diag = listOf(0, 6, 18, 24).map { card[it] }
        val ev = Bingo.evaluate(card, diag)
        assertEquals(1, ev.bingo)
        assertTrue(12 in ev.lineCells)
        assertEquals(5, ev.openCount)
    }

    @Test fun reachDetectsMissingCell() {
        val card = Bingo.newCard(Random(3))
        val row = listOf(0, 1, 2, 3).map { card[it] }
        val ev = Bingo.evaluate(card, row)
        assertEquals(0, ev.bingo)
        assertTrue(ev.reach >= 1)
        assertTrue(4 in ev.reachCells)
    }

    @Test fun drawNeverRepeats() {
        val drawn = mutableListOf<Int>()
        while (true) drawn += Bingo.drawNext(drawn, Random(1)) ?: break
        assertEquals((1..75).toList(), drawn.sorted())
    }
}

class RoomCodeTest {
    @Test fun generateUsesAlphabet() {
        repeat(100) { val c = RoomCode.generate(Random(it)); assertEquals(6, c.length); assertTrue(c.all { ch -> ch in RoomCode.ALPHABET }) }
    }

    @Test fun parseLinks() {
        assertEquals("ABC234", RoomCode.fromLink("https://chi20253032.github.io/bingo_new/?room=ABC234"))
        assertEquals("ABC234", RoomCode.fromLink("bingo://join/abc234"))
        assertEquals("ABC234", RoomCode.fromLink("abc234"))
        assertNull(RoomCode.fromLink("hello world"))
        assertEquals("m3e-bingo-room-ABC234", RoomCode.peerId("ABC234"))
    }
}

class ProtocolTest {
    @Test fun jsonRoundTrip() {
        val msgs = listOf(
            Msg.Sync(listOf(1, 2, 75)), Msg.Rolling, Msg.Draw(42, listOf(3, 42)), Msg.Reset,
            Msg.Hello("たろう", "pid1", "android"), Msg.Status("pid1", 2, 1),
        )
        for (m in msgs) assertEquals(m, Protocol.decodeJson(Protocol.encodeJson(m)))
    }

    @Test fun acceptsLegacyV0WebMessages() {
        assertEquals(Msg.Draw(5, listOf(1, 5)), Protocol.decodeJson("""{"t":"draw","n":5,"drawn":[1,5]}"""))
        assertEquals(Msg.Hello("ゲスト", "x"), Protocol.decodeJson("""{"t":"hello","name":"  ","pid":"x"}"""))
    }

    @Test fun rejectsGarbage() {
        assertNull(Protocol.decodeJson("not json"))
        assertNull(Protocol.decodeJson("""{"t":"draw","n":99}"""))
        assertNull(Protocol.decodeJson("""{"t":"nope"}"""))
    }

    @Test fun versionField() = assertTrue(Protocol.encodeJson(Msg.Reset).contains("\"v\":2"))

    @Test fun peerClose() = assertTrue(Protocol.isPeerClose(Protocol.parseJsonTree("""{"__peerData":{"type":"close"}}""")))
}

/** Golden bytes produced by peerjs-js-binarypack 2.x (`pack()`), see docs/PROTOCOL.md. */
class BinaryPackTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private val golden = mapOf(
        "sync" to "83b17601b174b473796e63b5647261776e93010f4b",
        "draw" to "84b17601b174b464726177b16e2ab5647261776e92032a",
        "hello" to "83b174b568656c6c6fb46e616d65b9e3819fe3828de38186b3706964b6616263313233",
        "status" to "84b174b6737461747573b3706964b170b5726561636802b562696e676f00",
        "neg" to "85b161fbb162d1ff38b163cd012cb164ce00011170b165cb3ff8000000000000",
    )

    @Test fun packMatchesJs() {
        assertEquals(golden["sync"], BinaryPack.pack(mapOf("v" to 1, "t" to "sync", "drawn" to listOf(1, 15, 75))).hex())
        assertEquals(golden["draw"], BinaryPack.pack(mapOf("v" to 1, "t" to "draw", "n" to 42, "drawn" to listOf(3, 42))).hex())
        assertEquals(golden["hello"], BinaryPack.pack(mapOf("t" to "hello", "name" to "たろう", "pid" to "abc123")).hex())
        assertEquals(golden["neg"], BinaryPack.pack(mapOf("a" to -5, "b" to -200, "c" to 300, "d" to 70000, "e" to 1.5)).hex())
    }

    @Test fun unpackJsBytes() {
        assertEquals(Msg.Hello("たろう", "abc123"), Protocol.decodeBinary(hex(golden["hello"]!!)))
        assertEquals(Msg.Status("p", 2, 0), Protocol.decodeBinary(hex(golden["status"]!!)))
        assertEquals(Msg.Draw(42, listOf(3, 42)), Protocol.decodeBinary(hex(golden["draw"]!!)))
        val neg = BinaryPack.unpack(hex(golden["neg"]!!)) as Map<*, *>
        assertEquals(-5L, neg["a"]); assertEquals(-200L, neg["b"]); assertEquals(70000L, neg["d"]); assertEquals(1.5, neg["e"])
    }

    @Test fun msgRoundTrip() {
        val m = Msg.Sync((1..75).toList())
        assertEquals(m, Protocol.decodeBinary(Protocol.encodeBinary(m)))
    }
}

class PeerJsSignalTest {
    @Test fun socketUrlMatchesPeerJs() = assertEquals(
        "wss://0.peerjs.com:443/peerjs?key=peerjs&id=me&token=tok&version=1.5.4",
        PeerJsSignal.socketUrl("me", "tok"),
    )

    @Test fun parseOfferFromWeb() {
        val raw = """{"type":"OFFER","src":"web-1","dst":"m3e-bingo-room-ABC234","payload":{"sdp":{"type":"offer","sdp":"v=0"},
            "type":"data","connectionId":"dc_x","metadata":{"app":"m3e-bingo","v":1},"label":"dc_x","reliable":true,"serialization":"json"}}"""
        val o = PeerJsSignal.parse(raw) as PeerJsSignal.Incoming.Offer
        assertEquals("web-1", o.src); assertEquals("dc_x", o.connectionId); assertEquals("v=0", o.sdp)
        assertEquals(PeerJsSignal.Serialization.JSON, o.serialization); assertTrue(o.reliable)
    }

    @Test fun legacyOfferDefaultsToBinary() {
        val raw = """{"type":"OFFER","src":"a","payload":{"sdp":{"type":"offer","sdp":"x"},"type":"data","connectionId":"dc_1","reliable":true,"serialization":"binary"}}"""
        assertEquals(PeerJsSignal.Serialization.BINARY, (PeerJsSignal.parse(raw) as PeerJsSignal.Incoming.Offer).serialization)
    }

    @Test fun parseCandidateAndExpire() {
        val c = PeerJsSignal.parse("""{"type":"CANDIDATE","src":"a","payload":{"candidate":{"candidate":"candidate:1","sdpMid":"0","sdpMLineIndex":0},"type":"data","connectionId":"dc_1"}}""")
        assertTrue(c is PeerJsSignal.Incoming.Candidate)
        assertEquals(PeerJsSignal.Incoming.Expire("m3e-bingo-room-X"), PeerJsSignal.parse("""{"type":"EXPIRE","src":"m3e-bingo-room-X"}"""))
        assertEquals(PeerJsSignal.Incoming.Open, PeerJsSignal.parse("""{"type":"OPEN"}"""))
        assertFalse(PeerJsSignal.parse("""{"type":"ID-TAKEN","payload":{"msg":"taken"}}""") is PeerJsSignal.Incoming.Open)
    }

    @Test fun offerJsonShape() {
        val s = PeerJsSignal.offer("dst", "dc_1", "sdp", "dc_1", PeerJsSignal.Serialization.JSON, mapOf("app" to "m3e-bingo", "v" to 1))
        assertTrue(s.contains("\"serialization\":\"json\"")); assertTrue(s.contains("\"reliable\":true")); assertTrue(s.contains("\"dst\":\"dst\""))
    }
}
