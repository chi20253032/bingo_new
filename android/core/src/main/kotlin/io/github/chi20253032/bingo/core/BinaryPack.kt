package io.github.chi20253032.bingo.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal port of peerjs-js-binarypack (PeerJS "binary" serialization) so an Android host can
 * talk to web clients that predate the JSON switch. Values: null, Boolean, Long/Double, String,
 * ByteArray, List, Map<String, Any?>. Big-endian like the JS implementation.
 */
object BinaryPack {

    fun pack(value: Any?): ByteArray = ByteArrayOutputStream().also { write(it, value) }.toByteArray()

    fun unpack(bytes: ByteArray): Any? = Reader(ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)).read()

    // ---------------- writer ----------------

    private fun write(o: ByteArrayOutputStream, v: Any?) {
        when (v) {
            null -> o.write(0xc0)
            is Boolean -> o.write(if (v) 0xc3 else 0xc2)
            is Int, is Long, is Short, is Byte -> writeInt(o, (v as Number).toLong())
            is Float, is Double -> {
                val d = (v as Number).toDouble()
                if (d == Math.floor(d) && !d.isInfinite() && kotlin.math.abs(d) < 9.0E15) writeInt(o, d.toLong())
                else { o.write(0xcb); o.write(ByteBuffer.allocate(8).putDouble(d).array()) }
            }
            is String -> {
                val b = v.toByteArray(Charsets.UTF_8)
                when {
                    b.size < 0x10 -> o.write(0xb0 or b.size)
                    b.size <= 0xffff -> { o.write(0xd8); u16(o, b.size) }
                    else -> { o.write(0xd9); u32(o, b.size.toLong()) }
                }
                o.write(b)
            }
            is ByteArray -> {
                when {
                    v.size < 0x10 -> o.write(0xa0 or v.size)
                    v.size <= 0xffff -> { o.write(0xda); u16(o, v.size) }
                    else -> { o.write(0xdb); u32(o, v.size.toLong()) }
                }
                o.write(v)
            }
            is IntArray -> write(o, v.toList())
            is List<*> -> {
                when {
                    v.size < 0x10 -> o.write(0x90 or v.size)
                    v.size <= 0xffff -> { o.write(0xdc); u16(o, v.size) }
                    else -> { o.write(0xdd); u32(o, v.size.toLong()) }
                }
                v.forEach { write(o, it) }
            }
            is Map<*, *> -> {
                when {
                    v.size < 0x10 -> o.write(0x80 or v.size)
                    v.size <= 0xffff -> { o.write(0xde); u16(o, v.size) }
                    else -> { o.write(0xdf); u32(o, v.size.toLong()) }
                }
                v.forEach { (k, x) -> write(o, k.toString()); write(o, x) }
            }
            else -> write(o, v.toString())
        }
    }

    private fun writeInt(o: ByteArrayOutputStream, n: Long) {
        when {
            n in 0..0x7f -> o.write(n.toInt())
            n in -0x20..-1 -> o.write((n and 0xff).toInt())
            n in 0..0xff -> { o.write(0xcc); o.write(n.toInt()) }
            n in -0x80..0x7f -> { o.write(0xd0); o.write((n and 0xff).toInt()) }
            n in 0..0xffff -> { o.write(0xcd); u16(o, n.toInt()) }
            n in -0x8000..0x7fff -> { o.write(0xd1); u16(o, (n and 0xffff).toInt()) }
            n in 0..0xffffffffL -> { o.write(0xce); u32(o, n) }
            n in Int.MIN_VALUE..Int.MAX_VALUE -> { o.write(0xd2); u32(o, n and 0xffffffffL) }
            else -> { o.write(0xd3); o.write(ByteBuffer.allocate(8).putLong(n).array()) }
        }
    }

    private fun u16(o: ByteArrayOutputStream, n: Int) { o.write((n shr 8) and 0xff); o.write(n and 0xff) }
    private fun u32(o: ByteArrayOutputStream, n: Long) {
        o.write(((n shr 24) and 0xff).toInt()); o.write(((n shr 16) and 0xff).toInt())
        o.write(((n shr 8) and 0xff).toInt()); o.write((n and 0xff).toInt())
    }

    // ---------------- reader ----------------

    private class Reader(val b: ByteBuffer) {
        fun u8() = b.get().toInt() and 0xff
        fun u16() = b.short.toInt() and 0xffff
        fun u32() = b.int.toLong() and 0xffffffffL
        fun bytes(n: Int) = ByteArray(n).also { b.get(it) }
        fun str(n: Int) = String(bytes(n), Charsets.UTF_8)
        fun arr(n: Int) = List(n) { read() }
        fun map(n: Int): Map<String, Any?> = LinkedHashMap<String, Any?>().also { m -> repeat(n) { m[read().toString()] = read() } }

        fun read(): Any? {
            val t = u8()
            return when {
                t < 0x80 -> t.toLong()
                (t xor 0xe0) < 0x20 -> ((t xor 0xe0) - 0x20).toLong()
                (t xor 0xa0) <= 0x0f -> bytes(t xor 0xa0)
                (t xor 0xb0) <= 0x0f -> str(t xor 0xb0)
                (t xor 0x90) <= 0x0f -> arr(t xor 0x90)
                (t xor 0x80) <= 0x0f -> map(t xor 0x80)
                else -> when (t) {
                    0xc0, 0xc1, 0xd4, 0xd5, 0xd6, 0xd7 -> null
                    0xc2 -> false
                    0xc3 -> true
                    0xca -> b.float.toDouble()
                    0xcb -> b.double
                    0xcc -> u8().toLong()
                    0xcd -> u16().toLong()
                    0xce -> u32()
                    0xcf -> b.long
                    0xd0 -> b.get().toLong()
                    0xd1 -> b.short.toLong()
                    0xd2 -> b.int.toLong()
                    0xd3 -> b.long
                    0xd8 -> str(u16())
                    0xd9 -> str(u32().toInt())
                    0xda -> bytes(u16())
                    0xdb -> bytes(u32().toInt())
                    0xdc -> arr(u16())
                    0xdd -> arr(u32().toInt())
                    0xde -> map(u16())
                    0xdf -> map(u32().toInt())
                    else -> throw IllegalArgumentException("Unknown BinaryPack type 0x" + t.toString(16))
                }
            }
        }
    }
}
