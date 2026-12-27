package com.jeiel85.ppopgi.core

/** What is bought with coins, for every run to come. */
enum class Gear(val most: Int, private val price: Int, private val dearer: Int) {
    /** The claw holds more. */ OIL(5, 60, 60), /** Tickets at the start. */ PURSE(5, 50, 50), /** Grabs more in the first round. */ THUMB(2, 80, 120), /** Golden toys come more often. */ LUCK(5, 70, 60), /** More coins for a run. */ TILL(5, 60, 60);
    fun cost(level: Int) = price + dearer * level
}

/** What is kept between runs. It is written as one line: `2;best score;round;runs;coins;gear,…;toys that came out,…;golden ones,…`. */
class Save(line: String = "") {
    var best = 0; private set
    var round = 0; private set
    var runs = 0; private set
    var coins = 0; private set
    val gear = IntArray(Gear.entries.size)
    val toys = IntArray(Kind.entries.size)
    val golds = IntArray(Kind.entries.size)

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, most: (Int) -> Int) = s.split(",").map { it.toIntOrNull() ?: -1 }.takeIf { it.size == n && it.withIndex().all { (i, v) -> v in 0..most(i) } }
        if (p.size == 8 && p[0] == "2") {
            val whole = p.subList(1, 5).map { it.toIntOrNull() ?: -1 }; val g = numbers(p[5], gear.size) { Gear.entries[it].most }; val t = numbers(p[6], toys.size) { 1_000_000_000 }; val o = numbers(p[7], golds.size) { 1_000_000_000 }
            // (All or nothing: a line that makes no sense is not half believed.)
            if (whole.all { it >= 0 } && g != null && t != null && o != null) { best = whole[0]; round = whole[1]; runs = whole[2]; coins = whole[3]; g.forEachIndexed { i, v -> gear[i] = v }; t.forEachIndexed { i, v -> toys[i] = v }; o.forEachIndexed { i, v -> golds[i] = v } }
        }
    }
    operator fun get(g: Gear) = gear[g.ordinal]
    val line get() = "2;$best;$round;$runs;$coins;${gear.joinToString(",")};${toys.joinToString(",")};${golds.joinToString(",")}"
    val found get() = toys.count { it > 0 }

    fun buy(g: Gear): Boolean { val l = this[g]; if (l >= g.most || coins < g.cost(l)) return false; coins -= g.cost(l); gear[g.ordinal]++; return true }
    /** A toy came out. Says whether it was the first of its kind. */
    fun out(t: Toy): Boolean { if (t.gold) golds[t.kind.ordinal]++; toys[t.kind.ordinal]++; return toys[t.kind.ordinal] == 1 }
    fun earn(n: Int) { coins = (coins + n).coerceAtMost(9_999_999) }
    /** A run is over. Says whether it beat the best there was. */
    fun note(score: Int, round: Int): Boolean { val beat = runs > 0 && score > best; runs++; best = maxOf(best, score); this.round = maxOf(this.round, round); return beat }
    fun wipe() { best = 0; round = 0; runs = 0; coins = 0; gear.fill(0); toys.fill(0); golds.fill(0) }
}
