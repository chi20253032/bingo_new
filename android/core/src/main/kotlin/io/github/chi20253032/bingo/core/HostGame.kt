package io.github.chi20253032.bingo.core

/**
 * Pure host-side game state (no Android, no networking). The ranking is always recomputed from the registered cards and
 * the drawn numbers, so undo, late joiners and restarts need no special handling.
 */
class HostGame(
    var gameId: String,
    var rules: Rules = Rules(),
    var prizes: List<String> = emptyList(),
    drawn: List<Int> = emptyList(),
    players: Collection<Player> = emptyList(),
    announced: Collection<String> = emptyList(),
    banned: Collection<String> = emptyList(),
    private val renamed: MutableSet<String> = HashSet(),
) {
    val drawn = drawn.filter { it in 1..rules.max }.toMutableList()
    val players = LinkedHashMap<String, Player>().apply { players.forEach { put(it.pid, it) } }
    val announced = announced.toMutableSet()
    val banned = banned.toMutableSet()

    sealed interface CardResult {
        data object Accepted : CardResult
        data object Rejected : CardResult
        /** Cards are locked for the whole game: the ones registered first are returned. */
        data class Keep(val cards: List<List<Int>>) : CardResult
    }

    fun ranking(): List<Standing> = Judge.standings(players.values, drawn, rules, prizes)

    /** Adds or updates a player; null when they were removed from this room. */
    fun hello(pid: String, name: String): Player? {
        if (pid in banned) return null
        val old = players[pid]
        val p = when {
            old == null -> Player(pid, name, (players.values.maxOfOrNull { it.seq } ?: 0) + 1)
            pid in renamed -> old
            else -> old.copy(name = name)
        }
        players[pid] = p
        return p
    }

    fun isRenamed(pid: String) = pid in renamed

    fun registerCards(pid: String, game: String, cards: List<List<Int>>): CardResult {
        val p = players[pid]
        if (p == null || game != gameId) return CardResult.Rejected
        p.cards?.let { return CardResult.Keep(it) }
        if (!validCards(cards, rules)) return CardResult.Rejected
        players[pid] = p.copy(cards = cards, regAt = drawn.size, legacyBingo = 0, legacyReach = 0, legacyAt = null)
        return CardResult.Accepted
    }

    /** Self-reported result of an old client. Ignored once cards are registered. */
    fun legacyStatus(pid: String, reach: Int, bingo: Int) {
        val p = players[pid] ?: return
        if (p.cards != null) return
        players[pid] = p.copy(legacyBingo = bingo, legacyReach = reach, legacyAt = if (bingo <= 0) null else if (p.legacyBingo > 0) p.legacyAt else drawn.size)
    }

    /** Marks the current winners as announced and returns those who were not announced before. */
    fun takeNewWinners(): List<Standing> {
        val won = ranking().filter { it.at != null }
        val fresh = won.filter { it.pid !in announced }
        announced.clear(); announced += won.map { it.pid }
        return fresh
    }

    fun rename(pid: String, name: String) { players[pid]?.let { players[pid] = it.copy(name = name); renamed += pid } }

    fun kick(pid: String) { players.remove(pid); announced.remove(pid); banned += pid }

    fun renamedPids(): Set<String> = renamed

    fun newGame(id: String, rules: Rules, prizes: List<String>, online: Set<String>) {
        gameId = id; this.rules = rules; this.prizes = prizes
        drawn.clear(); announced.clear()
        val keep = players.values.filter { it.pid in online }.map { Player(it.pid, it.name, it.seq) }
        players.clear(); keep.forEach { players[it.pid] = it }
    }

    /** True while somebody is one number away and has not won yet: used only for a longer build-up. */
    fun tension(): Boolean = ranking().any { it.reach > 0 && it.at == null }
}
