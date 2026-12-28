package com.jeiel85.ppopgi.core

import kotlin.math.max

/** How a goal is counted: over all runs, anew in every run, or as the most there was at a time. */
enum class Sort { ALL, RUN, ONCE }

/** Things to try, the easy ones first. Later ones ask for what one would not do by oneself. */
enum class Goal(val sort: Sort, val need: Int, val pay: Int) {
    /** Toys brought home. */ OUT_10(Sort.ALL, 10, 30), /** Rounds made. */ CLEAR_2(Sort.RUN, 2, 30), /** Toys in one grab. */ HAND_3(Sort.ONCE, 3, 30),
    /** Two of a kind in one grab. */ TWINS_3(Sort.ALL, 3, 30), /** Different parts fitted. */ PARTS_3(Sort.ONCE, 3, 30), /** Made with one grab. */ WORTH_100(Sort.ONCE, 100, 40),
    /** Large and huge ones. */ BIG_5(Sort.ALL, 5, 40), CLEAR_4(Sort.RUN, 4, 40), /** Made with grabs left over. */ SPARE_3(Sort.ALL, 3, 50),
    GOLD_1(Sort.ALL, 1, 60), HAND_5(Sort.ONCE, 5, 60), /** One part, as far as it goes. */ LEVEL_3(Sort.ONCE, 3, 60),
    SEA_20(Sort.ALL, 20, 60), /** Rounds made while the owner was up to something. */ TRICK_4(Sort.ALL, 4, 60), WORTH_500(Sort.ONCE, 500, 60),
    HUGE_3(Sort.ALL, 3, 70), /** One of each family in one grab. */ FOUR_1(Sort.ALL, 1, 70), CLEAR_6(Sort.RUN, 6, 80),
    /** Grabs in a row that brought something and dropped nothing. */ SAFE_4(Sort.ONCE, 4, 80), NIGHT_30(Sort.ALL, 30, 70), /** Tickets kept. */ TICKET_15(Sort.ONCE, 15, 80),
    HAND_7(Sort.ONCE, 7, 90), WORTH_2000(Sort.ONCE, 2000, 100), /** Three of a kind in one grab. */ TRIPLE_1(Sort.ALL, 1, 100),
    CLEAR_8(Sort.RUN, 8, 110), /** Every toy there is. */ FOUND_16(Sort.ONCE, KINDS, 120), OUT_80(Sort.RUN, 80, 120),
    TRICK_12(Sort.ALL, 12, 120), CLEAR_10(Sort.RUN, 10, 150), WORTH_9000(Sort.ONCE, 9000, 200)
}

/** Three goals at a time. What is done stays in its place until the next run begins (or `turn`). It is written as one line: `1;done (0 or 1),…;the open ones (-1: none left);how far each is (-1: no more in this run)`. */
class Goals(line: String = "") {
    private val done = IntArray(Goal.entries.size)
    private val open = IntArray(OPEN) { it }
    private val count = IntArray(OPEN)
    /** Done since this was last looked at. */
    val fresh = ArrayDeque<Goal>()

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, within: IntRange) = s.split(",").map { it.toIntOrNull() ?: -9 }.takeIf { it.size == n && it.all { v -> v in within } }
        if (p.size == 4 && p[0] == "1") {
            val d = numbers(p[1], done.size, 0..1); val o = numbers(p[2], OPEN, -1 until done.size); val c = numbers(p[3], OPEN, -1..Int.MAX_VALUE)
            // (All or nothing: a line that makes no sense is not half believed.)
            if (d != null && o != null && c != null && o.filter { it >= 0 }.let { it.toSet().size == it.size }) { d.forEachIndexed { i, v -> done[i] = v }; o.forEachIndexed { i, v -> open[i] = v }; c.forEachIndexed { i, v -> count[i] = v }; if (o.any { it < 0 }) turn() }
        }
    }
    val line get() = "1;${done.joinToString(",")};${open.joinToString(",")};${count.joinToString(",")}"
    operator fun get(slot: Int): Goal? = open[slot].takeIf { it >= 0 }?.let { Goal.entries[it] }
    /** How far the one in this place is; -1: no more in this run. */
    fun far(slot: Int) = count[slot]
    fun has(g: Goal) = done[g.ordinal] == 1
    val finished get() = done.sum()
    val all get() = finished == done.size

    private fun set(g: Goal, to: (Int) -> Int) {
        val i = open.indexOf(g.ordinal); if (i < 0 || has(g) || count[i] < 0) return
        count[i] = to(count[i]).coerceAtMost(g.need); if (count[i] >= g.need) { done[g.ordinal] = 1; fresh += g }
    }
    fun add(g: Goal, n: Int = 1) = set(g) { it + n }
    fun top(g: Goal, n: Int) = set(g) { max(it, n) }
    /** It cannot be done in this run any more. */
    fun fail(g: Goal) { val i = open.indexOf(g.ordinal); if (i >= 0 && !has(g)) count[i] = -1 }
    /** A run begins. */
    fun begin() { turn(); for (i in open.indices) if (this[i]?.sort == Sort.RUN) count[i] = 0 }
    /** The next ones take the place of those that are done. Says which places changed. */
    fun turn(): List<Int> = open.indices.filter { i -> open[i] < 0 || done[open[i]] == 1 }.filter { i -> val was = open[i]; open[i] = done.indices.firstOrNull { done[it] == 0 && it !in open } ?: -1; count[i] = 0; open[i] != was }
    /** Lets one be, without its coins. */
    fun skip(slot: Int) { val g = this[slot] ?: return; done[g.ordinal] = 1; turn() }
    fun wipe() { done.fill(0); count.fill(0); for (i in open.indices) open[i] = i; fresh.clear() }
    companion object { const val OPEN = 3 }
}

private const val KINDS = 16

/** Looks on while a run is played, and counts what the goals ask for. `found`: how many toys are in the book. */
class Watch(private val goals: Goals, private val run: Run, private val found: () -> Int) {
    private var slipped = false; private var safe = 0
    fun see(e: Event) {
        when (e) {
            is Event.Down -> { slipped = false; parts() }
            is Event.Slip -> slipped = true
            is Event.Out -> {
                goals.add(Goal.OUT_10); goals.top(Goal.OUT_80, run.out); val k = e.toy.kind; if (k.size >= 2) goals.add(Goal.BIG_5); if (k.size == 3) goals.add(Goal.HUGE_3); if (e.toy.gold) goals.add(Goal.GOLD_1)
                if (k.family == Family.SEA) goals.add(Goal.SEA_20); if (k.family == Family.NIGHT) goals.add(Goal.NIGHT_30)
            }
            is Event.Count -> {
                for (g in listOf(Goal.HAND_3, Goal.HAND_5, Goal.HAND_7)) goals.top(g, e.toys.size); for (g in listOf(Goal.WORTH_100, Goal.WORTH_500, Goal.WORTH_2000, Goal.WORTH_9000)) goals.top(g, e.total)
                if (e.pairs > 0) goals.add(Goal.TWINS_3); if (e.toys.groupBy { it.kind }.any { it.value.size >= 3 }) goals.add(Goal.TRIPLE_1); if (e.toys.map { it.kind.family }.toSet().size == Family.entries.size) goals.add(Goal.FOUR_1)
                safe = if (e.toys.isEmpty() || slipped) 0 else safe + 1; goals.top(Goal.SAFE_4, safe); goals.top(Goal.FOUND_16, found())
            }
            is Event.Cleared -> {
                for (g in listOf(Goal.CLEAR_2, Goal.CLEAR_4, Goal.CLEAR_6, Goal.CLEAR_8, Goal.CLEAR_10)) goals.top(g, run.round); if (e.left >= SPARE) goals.add(Goal.SPARE_3); if (run.trick != Trick.NONE) { goals.add(Goal.TRICK_4); goals.add(Goal.TRICK_12) }; goals.top(Goal.TICKET_15, run.tickets)
            }
            else -> Unit
        }
    }
    /** What is built in; also asked when something is bought. */
    fun parts() { goals.top(Goal.PARTS_3, run.parts.count { it > 0 }); goals.top(Goal.LEVEL_3, run.parts.max()) }
    companion object { const val SPARE = 2 }
}
