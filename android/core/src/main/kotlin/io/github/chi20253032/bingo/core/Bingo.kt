package io.github.chi20253032.bingo.core

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** Game rules shared by host and participant. Must match docs/PROTOCOL.md §3 and the web version. */
object Bingo {
    const val MAX = 75
    const val FREE = 0
    const val LETTERS = "BINGO"

    fun letterOf(n: Int): Char = LETTERS[(n - 1) / 15]

    /** 12 lines over a row-major 5x5 card: 5 rows, 5 columns, 2 diagonals. */
    val LINES: List<IntArray> = buildList {
        for (i in 0 until 5) {
            add(IntArray(5) { j -> i * 5 + j })
            add(IntArray(5) { j -> j * 5 + i })
        }
        add(intArrayOf(0, 6, 12, 18, 24))
        add(intArrayOf(4, 8, 12, 16, 20))
    }

    /** Row-major 25 numbers, centre (index 12) is [FREE]. Column c takes 5 distinct numbers from c*15+1..c*15+15. */
    fun newCard(random: Random = secureRandom): List<Int> {
        val cols = List(5) { c -> (c * 15 + 1..c * 15 + 15).shuffled(random).take(5) }
        return List(25) { i ->
            val r = i / 5
            val c = i % 5
            if (r == 2 && c == 2) FREE else cols[c][r]
        }
    }

    fun isValidCard(card: List<Int>): Boolean {
        if (card.size != 25 || card[12] != FREE) return false
        val seen = HashSet<Int>()
        for (i in card.indices) {
            if (i == 12) continue
            val n = card[i]
            val c = i % 5
            if (n !in c * 15 + 1..c * 15 + 15 || !seen.add(n)) return false
        }
        return true
    }

    data class Evaluation(
        val open: List<Boolean>,
        val bingo: Int,
        val reach: Int,
        val lineCells: Set<Int>,
        val reachCells: Set<Int>,
    ) {
        val openCount: Int get() = open.count { it }
    }

    fun evaluate(card: List<Int>, drawn: Collection<Int>): Evaluation {
        val set = drawn.toHashSet()
        val open = card.map { it == FREE || it in set }
        var bingo = 0
        var reach = 0
        val lineCells = HashSet<Int>()
        val reachCells = HashSet<Int>()
        for (line in LINES) {
            val k = line.count { open[it] }
            if (k == 5) {
                bingo++; line.forEach { lineCells += it }
            } else if (k == 4) {
                reach++; line.filterTo(reachCells) { !open[it] }
            }
        }
        return Evaluation(open, bingo, reach, lineCells, reachCells)
    }

    /** Picks a not-yet-drawn number uniformly, or null when all 75 are drawn. */
    fun drawNext(drawn: Collection<Int>, random: Random = secureRandom): Int? {
        val remain = (1..MAX).filter { it !in drawn }
        return if (remain.isEmpty()) null else remain[random.nextInt(remain.size)]
    }

    val secureRandom: Random = SecureRandom().asKotlinRandom()
}

object RoomCode {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6
    const val PEER_PREFIX = "m3e-bingo-room-"

    fun generate(random: Random = Bingo.secureRandom): String =
        String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    /** Upper-cases and drops characters the web input would drop (A–Z, 0–9). */
    fun normalize(input: String): String =
        input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(LENGTH)

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in 'A'..'Z' || it in '0'..'9' }

    fun peerId(code: String): String = PEER_PREFIX + code

    /** Extracts a room code from a join link (`…?room=XXXXXX`, `bingo://join/XXXXXX`) or a bare code. */
    fun fromLink(text: String): String? {
        val t = text.trim()
        Regex("[?&]room=([A-Za-z0-9]{6})").find(t)?.let { return it.groupValues[1].uppercase() }
        Regex("^bingo://join/([A-Za-z0-9]{6})", RegexOption.IGNORE_CASE).find(t)?.let { return it.groupValues[1].uppercase() }
        val bare = normalize(t)
        return if (t.length == LENGTH && isValid(bare)) bare else null
    }

    fun joinUrl(code: String, base: String = WEB_BASE): String = "$base?room=$code"

    const val WEB_BASE = "https://chi20253032.github.io/bingo_new/"
}
