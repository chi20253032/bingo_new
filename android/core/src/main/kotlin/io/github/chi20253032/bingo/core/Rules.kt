package io.github.chi20253032.bingo.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Winning shape. [lines] = completed lines needed; [mask] = cells that must all be open. Must match rules.js. */
enum class Pattern(val id: String, val ja: String, val en: String, val lines: Int = 0, val mask: List<Int>? = null) {
    LINE1("line1", "1列", "1 line", lines = 1),
    LINE2("line2", "2列", "2 lines", lines = 2),
    LINE3("line3", "3列", "3 lines", lines = 3),
    CORNERS("corners", "四隅", "Corners", mask = listOf(0, 4, 20, 24)),
    X("x", "バツ", "X", mask = cells { r, c -> r == c || r + c == 4 }),
    PLUS("plus", "十字", "Plus", mask = cells { r, c -> r == 2 || c == 2 }),
    HEART("heart", "ハート", "Heart", mask = listOf(1, 3, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 18, 22)),
    FRAME("frame", "外周", "Frame", mask = cells { r, c -> r == 0 || r == 4 || c == 0 || c == 4 }),
    FULL("full", "全部", "Full house", mask = cells { _, _ -> true });

    /** Cells to show in a small preview of the shape. */
    val preview: Set<Int> get() = mask?.toSet() ?: when (lines) {
        1 -> setOf(10, 11, 12, 13, 14)
        2 -> setOf(10, 11, 12, 13, 14, 2, 7, 17, 22)
        else -> setOf(10, 11, 12, 13, 14, 2, 7, 17, 22, 0, 6, 18, 24)
    }

    companion object { fun of(id: String?): Pattern = entries.firstOrNull { it.id == id } ?: LINE1 }
}

private fun cells(f: (Int, Int) -> Boolean) = (0 until 25).filter { f(it / 5, it % 5) }

@Serializable
data class Rules(val pattern: Pattern = Pattern.LINE1, val cards: Int = 1, val max: Int = 75) {
    val isStandard: Boolean get() = this == Rules()

    companion object {
        val MAXES = listOf(75, 50, 30)
        const val MAX_CARDS = 4
        fun of(pattern: String?, cards: Int?, max: Int?) =
            Rules(Pattern.of(pattern), (cards ?: 1).coerceIn(1, MAX_CARDS), max?.takeIf { it in MAXES } ?: 75)
    }
}

/** A participant as the host knows them. [regAt] = numbers already drawn when their cards were registered. */
@Serializable
data class Player(
    val pid: String,
    val name: String,
    val seq: Int,
    val regAt: Int = 0,
    val cards: List<List<Int>>? = null,
    val legacyBingo: Int = 0,
    val legacyReach: Int = 0,
    val legacyAt: Int? = null,
)

data class Standing(
    val pid: String, val name: String, val seq: Int, val bingo: Int, val reach: Int,
    val at: Int?, val rank: Int?, val prize: String?,
)

object Judge {
    private fun score(open: BooleanArray, p: Pattern): Int {
        p.mask?.let { m -> return if (m.all { open[it] }) 1 else 0 }
        return maxOf(0, Bingo.LINES.count { l -> l.all { open[it] } } - p.lines + 1)
    }

    fun evaluate(card: List<Int>, drawn: Collection<Int>, p: Pattern = Pattern.LINE1): Bingo.Evaluation {
        val set = drawn.toHashSet()
        val open = BooleanArray(25) { card[it] == Bingo.FREE || card[it] in set }
        val bingo = score(open, p)
        val reachCells = LinkedHashSet<Int>()
        for (i in 0 until 25) if (!open[i]) {
            open[i] = true
            if (score(open, p) > bingo) reachCells += i
            open[i] = false
        }
        val lineCells = sortedSetOf<Int>()
        if (p.mask != null) { if (bingo > 0) lineCells += p.mask }
        else Bingo.LINES.forEach { l -> if (l.all { open[it] }) l.forEach { lineCells += it } }
        val reach = if (p == Pattern.LINE1) Bingo.LINES.count { l -> l.count { open[it] } == 4 } else reachCells.size
        return Bingo.Evaluation(open.toList(), bingo, reach, lineCells, reachCells)
    }

    /** Numbers drawn when any of [cards] first won, never earlier than [regAt]; null while not won. */
    fun winAt(cards: List<List<Int>>, drawn: List<Int>, p: Pattern, regAt: Int): Int? =
        (maxOf(0, regAt)..drawn.size).firstOrNull { k ->
            val d = drawn.subList(0, k)
            cards.any { evaluate(it, d, p).bingo > 0 }
        }

    /** Ranking decided by the host: winning draw first, then join order. Prizes are handed out in that order. */
    fun standings(players: Collection<Player>, drawn: List<Int>, rules: Rules, prizes: List<String>): List<Standing> {
        val rows = players.map { p ->
            var bingo = 0; var reach = 0; var at: Int? = null
            if (!p.cards.isNullOrEmpty()) {
                p.cards.forEach { c -> evaluate(c, drawn, rules.pattern).let { bingo += it.bingo; reach += it.reach } }
                if (bingo > 0) at = winAt(p.cards, drawn, rules.pattern, p.regAt)
            } else if (rules.isStandard) {
                bingo = p.legacyBingo; reach = p.legacyReach
                if (bingo > 0) at = p.legacyAt ?: drawn.size
            }
            Standing(p.pid, p.name, p.seq, bingo, reach, at, null, null)
        }.sortedWith(compareBy<Standing> { it.at == null }.thenBy { it.at ?: 0 }.thenByDescending { if (it.at == null) it.reach else 0 }.thenBy { it.seq })
        return rows.mapIndexed { i, r -> if (r.at != null) r.copy(rank = i + 1, prize = prizes.getOrNull(i)) else r }
    }
}

fun newCards(rules: Rules, random: Random = Bingo.secureRandom): List<List<Int>> = List(rules.cards) { Bingo.newCard(random, rules.max) }

fun validCards(cards: List<List<Int>>, rules: Rules): Boolean = cards.size == rules.cards && cards.all { Bingo.isValidCard(it, rules.max) }
