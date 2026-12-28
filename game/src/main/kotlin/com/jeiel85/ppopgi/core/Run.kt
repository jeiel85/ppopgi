package com.jeiel85.ppopgi.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class Phase { /** Toys rain into the box. */ POUR, /** The claw goes where the thumb is; let go, it drops. */ AIM, DROP, CLOSE, /** Loaded or not, it goes up and home. */ CARRY, OPEN, /** The round is made. */ CLEARED, LOST }

sealed class Event {
    class Down(val x: Float) : Event(); class Closed(val n: Int) : Event(); class Slip(val toy: Toy) : Event()
    class Out(val toy: Toy, val n: Int) : Event()
    /** A handful is counted: the sum of what the toys are worth, times `times`. */
    class Count(val sum: Int, val times: Int, val total: Int, val toys: List<Toy>, val pairs: Int) : Event()
    class Bang : Event(); class Cleared(val left: Int, val tickets: Int) : Event(); class Lost : Event()
}

/** The claw: a trolley on a rail, a rope that swings, and two bent fingers. */
class Claw {
    var x = 6f; var v = 0f; var rope = Rules.ROPE; var angle = 0f; var turn = 0f; var open = 1f; var scale = 1f
    val rods = List(5) { Rod() }
    var bx = 0f; private set
    var by = 0f; private set
    fun copy() = Claw().also { c -> c.x = x; c.v = v; c.rope = rope; c.angle = angle; c.turn = turn; c.open = open; c.scale = scale; c.bx = bx; c.by = by; rods.forEachIndexed { i, r -> c.rods[i].move(r.ax, r.ay, r.bx, r.by); c.rods[i].move(r.ax, r.ay, r.bx, r.by) } }
    fun wx(lx: Float, ly: Float) = bx + (lx * cos(angle) - ly * sin(angle)) * scale
    fun wy(lx: Float, ly: Float) = by + (lx * sin(angle) + ly * cos(angle)) * scale
    private fun mix(a: Float, b: Float) = a + (b - a) * open
    val elbowX get() = mix(.96f, 1.40f); val elbowY get() = mix(-.66f, -.50f); val tipX get() = mix(.05f, 1.28f); val tipY get() = mix(-1.70f, -1.72f)
    fun place() {
        bx = x + sin(angle) * rope; by = Rules.RAIL - cos(angle) * rope
        for ((i, s) in floatArrayOf(-1f, 1f).withIndex()) { rods[i * 2].move(wx(s * .24f, 0f), wy(s * .24f, 0f), wx(s * elbowX, elbowY), wy(s * elbowX, elbowY)); rods[i * 2 + 1].move(wx(s * elbowX, elbowY), wy(s * elbowX, elbowY), wx(s * tipX, tipY), wy(s * tipX, tipY)) }
        rods[4].move(wx(-.24f, 0f), wy(-.24f, 0f), wx(.24f, 0f), wy(.24f, 0f))
    }
    /** Whether a toy lies between the fingers. */
    fun around(t: Toy): Boolean { val dx = (t.x - bx) / scale; val dy = (t.y - by) / scale; val lx = dx * cos(angle) + dy * sin(angle); val ly = -dx * sin(angle) + dy * cos(angle); return abs(lx) < 1.25f && ly > -1.95f && ly < 1f }
}

/** One run at the machine: rounds of a few grabs each, with something to be made in every one. Nothing here is drawn or heard: what happens is put into `events`. */
class Run(val seed: Int, private val gear: IntArray = IntArray(Gear.entries.size)) {
    private var rng = Random(seed)
    var pile = Pile(); private set
    var claw = Claw(); private set
    val parts = IntArray(Part.entries.size)
    var phase = Phase.POUR; private set
    var round = 1; private set
    var trick = Trick.NONE; private set
    var target = 0; private set
    /** What has been made in this round, and in all. */
    var made = 0; private set
    var score = 0; private set
    var grabs = 0; private set
    var tickets = 0; private set
    /** The toys that came out in this grab, and in all. */
    val hand = ArrayList<Toy>()
    var out = 0; private set
    var bestHand = 0; private set
    var bestCount = 0; private set
    var time = 0f; private set
    private var since = 0f; private var pressed = 0; private var closedAt = 0f; private val rain = ArrayDeque<Toy>(); private var gap = 0f; private var first = true; private var empties = 0
    /** 0 fresh, 1 tired out. */
    var heat = 0f; private set
    var load = 0f; private set
    /** By how much the load is too heavy just now (0: it holds). */
    var strain = 0f; private set
    val events = ArrayList<Event>()

    operator fun get(p: Part) = parts[p.ordinal]
    private fun g(x: Gear) = gear[x.ordinal]
    val grip get() = (Rules.GRIP + .22f * g(Gear.OIL)) * (1 + .28f * this[Part.MOTOR])
    val holds get() = grip * (1 - .78f * heat)
    private val tired get() = Rules.TIRED * (1 + .35f * this[Part.COOLER]) * if (trick == Trick.SLIPPERY) .6f else 1f
    val slots get() = Rules.SLOTS
    val lost get() = phase == Phase.LOST

    init { tickets = g(Gear.PURSE); begin() }
    /** A round begins. (Tests call it again after putting parts in.) */
    internal fun begin() {
        made = 0; first = true; empties = 0; target = Rules.target(round); trick = if (Rules.boss(round)) Trick.entries[1 + rng.nextInt(Trick.entries.size - 1)] else Trick.NONE
        grabs = Rules.GRABS + this[Part.COIN] + (if (round == 1) g(Gear.THUMB) else 0) - if (trick == Trick.FEWER) 1 else 0
        pile.wall = Rules.WALL - .6f * this[Part.LOW]; claw.scale = Rules.CLAW * (1 + .13f * this[Part.WIDE]) * if (trick == Trick.SMALL) .82f else 1f
        rain.clear(); var full = pile.toys.sumOf { it.kind.area.toDouble() }.toFloat(); while (full < Rules.FULL + Rules.MORE * this[Part.HOPPER]) { val t = toy(); rain += t; full += t.kind.area }; gap = 0f; since = 0f; pile.shut = true; phase = Phase.POUR; claw.open = 1f
    }
    /** A part that is there from the start. */
    fun give(p: Part) { if (round != 1 || out > 0) return; parts[p.ordinal]++; begin() }
    private fun toy(): Toy {
        val size = rng.nextInt(100).let { if (it < 46) 0 else if (it < 80) 1 else if (it < 95) 2 else 3 }; val kind = Kind.entries[size * 4 + rng.nextInt(4)]
        return Toy(kind, Rules.CHUTE + 1.3f + rng.nextFloat() * 5.4f, Rules.RAIL + 1.2f + rng.nextFloat(), rng.nextFloat() < .03f + .01f * g(Gear.LUCK) + .06f * this[Part.GILD]).also { it.turn = (rng.nextFloat() - .5f) * 110f }
    }

    // ---- The thumb
    private var thumb = Float.NaN
    /** Where the claw goes to come down, once the thumb is gone. */
    private var goal = Float.NaN
    fun point(x: Float) { thumb = x.coerceIn(.9f, Rules.WIDTH - 1.15f); goal = Float.NaN }
    /** The thumb is taken away. While aiming, the claw goes to where it was and comes down there (over the chute it does not). */
    fun let(): Boolean { val at = thumb; thumb = Float.NaN; if (phase != Phase.AIM || at.isNaN() || at < Rules.CHUTE + .5f) return false; goal = at; return true }
    fun forget() { thumb = Float.NaN; goal = Float.NaN }

    fun step() {
        val dt = Rules.STEP; time += dt; since += dt
        if (phase == Phase.CLEARED || phase == Phase.LOST) { rods(); pile.step(claw.rods); outs(); return }
        if (phase == Phase.POUR) { gap -= dt; if (gap <= 0f) rain.removeFirstOrNull()?.let { gap = .055f; pile.toys += it }; if (rain.isEmpty() && since > .9f && (since > 3.5f || pile.toys.none { it.y > 7.5f || it.vy < -2.5f })) { phase = Phase.AIM; since = 0f; pile.shut = false } }
        trolley(dt); if (phase == Phase.AIM && abs(claw.x - goal) < .08f) { goal = Float.NaN; phase = Phase.DROP; since = 0f; pressed = 0; grabs--; hand.clear(); events += Event.Down(claw.x) }
        fingers(dt); rods()
        val m = this[Part.MAGNET]; val pull = if (m > 0 && (phase == Phase.DROP || phase == Phase.CLOSE)) 26f * m else 0f
        // (What rains in falls past the claw; and what rode home on its back falls through when it opens.)
        pile.step(if (phase == Phase.POUR || phase == Phase.OPEN && claw.open > .6f) emptyList() else claw.rods, claw.wx(0f, -1.1f), claw.wy(0f, -1.1f), pull); carried(); outs()
    }
    private fun rods() = claw.place()

    private fun trolley(dt: Float) {
        val auto = when (phase) { Phase.CARRY -> if (claw.rope < 4.2f) 1.05f else claw.x; Phase.OPEN -> 1.05f; else -> Float.NaN }
        val to = if (phase == Phase.DROP || phase == Phase.CLOSE) claw.x else if (!thumb.isNaN() && phase != Phase.OPEN) thumb else if (!goal.isNaN()) goal else if (auto.isNaN()) claw.x else auto
        val dash = if (!thumb.isNaN() || phase != Phase.CARRY) Rules.DASH else Rules.HOME; val want = ((to - claw.x) * 7f).coerceIn(-dash, dash); val dv = (want - claw.v).coerceIn(-Rules.PULL * dt, Rules.PULL * dt)
        claw.v += dv; claw.x += claw.v * dt; val l = claw.rope + .8f
        val wind = if (trick == Trick.WINDY && phase != Phase.CLOSE) sin(time * 1.9f) * 3.4f else 0f
        claw.turn += (-Rules.FALL / l * sin(claw.angle) - dv / dt / l * Rules.SWING * cos(claw.angle) + wind / l - claw.turn * 1.5f) * dt; claw.angle = (claw.angle + claw.turn * dt).coerceIn(-.9f, .9f)
        // The glass stops it on either side.
        val least = asin(((.8f - claw.x) / claw.rope).coerceIn(-1f, 0f)); val most = asin(((Rules.WIDTH - 1f - claw.x) / claw.rope).coerceIn(0f, 1f)); if (claw.angle < least) { claw.angle = least; claw.turn *= -.3f } else if (claw.angle > most) { claw.angle = most; claw.turn *= -.3f }
    }

    private fun fingers(dt: Float) {
        when (phase) {
            Phase.DROP -> {
                val top = pile.top(claw.bx); val near = claw.by - 1.8f * claw.scale < top + 1f; claw.rope += (if (near) Rules.DOWN * .55f else Rules.DOWN) * dt
                if (pile.press > .045f) pressed++ else pressed = max(0, pressed - 1)
                if (pressed > 9 || claw.wy(0f, claw.tipY) < .16f || claw.rope > Rules.RAIL - .6f || since > 3f) { phase = Phase.CLOSE; since = 0f }
            }
            Phase.CLOSE -> {
                // The fingers slide over what is in their way: that lifts the claw a little, as far as it must.
                if (pile.press < .05f) claw.open = max(0f, claw.open - Rules.CLOSING * dt) else { claw.rope -= Rules.SLIDE * dt; claw.open = max(0f, claw.open - Rules.CLOSING * .3f * dt) }
                if (since > .85f || claw.open <= 0f) { phase = Phase.CARRY; since = 0f; closedAt = claw.rope; heat = 0f; events += Event.Closed(pile.toys.count { claw.around(it) }) }
            }
            Phase.CARRY -> {
                claw.rope = max(Rules.ROPE, claw.rope - Rules.UP * dt); heat = min(1f, heat + dt / tired)
                // The fingers give way a little at a time while the load is too heavy; what falls out makes it lighter, and they close again.
                val shake = abs(claw.turn) * .10f; val much = load * (1 + shake) * if (trick == Trick.HEAVY) 1.3f else 1f; strain = max(0f, much - holds)
                if (strain > 0f) claw.open = min(1f, claw.open + min(2f, .30f + strain * 1.2f) * dt) else if (pile.press < .035f) claw.open = max(0f, claw.open - .5f * dt)
                if ((claw.x < 1.35f || claw.x < Rules.CHUTE - .65f && abs(claw.v) < .5f) && claw.by > pile.wall + 1.7f * claw.scale) { phase = Phase.OPEN; since = 0f; strain = 0f }
            }
            Phase.OPEN -> { claw.open = min(1f, claw.open + 4.5f * dt); if (since > 1.15f && pile.toys.none { it.x < Rules.CHUTE && it.y < pile.wall + 1f } || since > 2.6f) count() }
            else -> { claw.rope += ((Rules.ROPE - claw.rope).coerceIn(-Rules.UP * dt, Rules.UP * dt)); claw.open = min(1f, claw.open + 3f * dt) }
        }
    }
    /** What goes along with the claw is carried by it. */
    private fun carried() {
        if (phase != Phase.CARRY) { if (load > 0f) { load = 0f; for (t in pile.toys) t.held = false }; return }
        val up = closedAt - claw.rope > .55f; var w = 0f
        for (t in pile.toys) { val with = up && claw.around(t) && t.vy > -3f; if (t.held && !with) events += Event.Slip(t); t.held = with; if (with) w += t.weight }
        load = w
    }
    private fun outs() {
        val i = pile.toys.iterator(); while (i.hasNext()) { val t = i.next(); if (t.x < Rules.CHUTE && t.y < pile.wall - 2.2f) { i.remove(); hand += t; out++; events += Event.Out(t, hand.size) } }
    }

    /** What a handful is worth: (the sum, the times). */
    fun worth(toys: List<Toy>): Pair<Int, Int> {
        if (toys.isEmpty()) return 0 to 0
        var sum = 0; for (t in toys) { var v = t.kind.worth; if (t.kind.size == 0) v += 8 * this[Part.TINY]; if (t.kind.size >= 2) v = (v * (1 + .5f * this[Part.BIG])).toInt(); if (t.gold) v *= 5; sum += v }
        var times = toys.size + pairs(toys) * (2 + 3 * this[Part.TWINS])
        for ((f, p) in listOf(Family.SEA to Part.SEA, Family.WOOD to Part.WOOD, Family.KITCHEN to Part.KITCHEN, Family.NIGHT to Part.NIGHT)) times += this[p] * toys.count { it.kind.family == f }
        if (first) times += 3 * this[Part.FIRST]; times += 4 * this[Part.EMPTY] * empties
        var by = 1f; if (grabs == 0) by *= 1 + this[Part.LAST]; if (toys.size >= 3) by *= 1 + .5f * this[Part.TRIO]
        return sum to (times * by).toInt()
    }
    /** How many toys have another like them before them in the hand. */
    fun pairs(toys: List<Toy>) = toys.size - toys.map { it.kind }.toSet().size

    private fun count() {
        val (sum, times) = worth(hand); val total = sum * times; made += total; score += total; bestHand = max(bestHand, total); bestCount = max(bestCount, hand.size); events += Event.Count(sum, times, total, ArrayList(hand), pairs(hand))
        if (hand.isEmpty()) empties++ else empties = 0; first = false; hand.clear(); since = 0f
        if (this[Part.SPRING] > 0) { events += Event.Bang(); for (t in pile.toys) { val k = (.7f + rng.nextFloat() * .6f) * this[Part.SPRING]; t.px = t.x + 2.2f * k * Rules.STEP; t.py = t.y - 5.5f * k * Rules.STEP } }
        if (made >= target) { val gain = Rules.TICKETS + grabs + (if (trick != Trick.NONE) 2 else 0); tickets += gain; phase = Phase.CLEARED; events += Event.Cleared(grabs, gain) } else if (grabs <= 0) { phase = Phase.LOST; events += Event.Lost() } else phase = Phase.AIM
    }

    // ---- Between rounds
    /** Three parts that can still be built in; those already in more likely than not, all the more when every place is taken (for a new one another has to go first). */
    fun offers(): List<Part> {
        val full = parts.count { it > 0 } >= slots; val can = Part.entries.filter { this[it] < it.most }.toMutableList(); val some = ArrayList<Part>()
        while (some.size < Rules.OFFERS && can.isNotEmpty()) { val w = can.map { if (this[it] > 0) 3 else if (full) 1 else 2 }; var k = rng.nextInt(w.sum()); var i = 0; while (k >= w[i]) k -= w[i++]; some += can.removeAt(i) }
        return some
    }
    fun price(p: Part) = p.price + this[p] * 2
    fun buy(p: Part): Boolean { if (phase != Phase.CLEARED || tickets < price(p) || this[p] >= p.most || !fits(p)) return false; tickets -= price(p); parts[p.ordinal]++; return true }
    /** Whether there is a place for it. */
    fun fits(p: Part) = this[p] > 0 || parts.count { it > 0 } < slots
    /** What is given back for a part, whatever its steps have cost. */
    fun back(p: Part) = this[p] * Rules.BACK
    /** A part is taken out, with all its steps. */
    fun sell(p: Part): Boolean { if (phase != Phase.CLEARED || this[p] == 0) return false; tickets += back(p); parts[p.ordinal] = 0; return true }
    fun pay(n: Int): Boolean { if (tickets < n) return false; tickets -= n; return true }
    fun gain(n: Int) { tickets += n }
    fun next() { if (phase != Phase.CLEARED) return; round++; begin() }
    /** Three more grabs in the round that was lost. */
    fun revive() { if (phase != Phase.LOST) return; grabs = 3; phase = Phase.AIM; since = 0f }

    /** The run as it stands, as one line: what is left of it when the system closes the game. Null while the claw is under way or toys rain in (then the line before serves: the grab is given back). `1;seed;round;phase;trick;made;score;grabs;tickets;out;best hand;most in a hand;first grab (1);empty grabs;parts,…;gear,…;kind,x,y,turn,gold/…;size of the claw;height of the wall` (x and y in thousandths, the last two in ten-thousandths: parts that were bought are fitted when the next round begins). */
    val line: String? get() = if (phase != Phase.AIM && phase != Phase.CLEARED && phase != Phase.LOST) null else (listOf(1, seed, round, phase.ordinal, trick.ordinal, made, score, grabs, tickets, out, bestHand, bestCount, if (first) 1 else 0, empties, parts.joinToString(","), gear.joinToString(",")) + pile.toys.joinToString("/") { "${it.kind.ordinal},${(it.x * 1000).roundToInt()},${(it.y * 1000).roundToInt()},${it.turn.roundToInt()},${if (it.gold) 1 else 0}" } + listOf(claw.scale, pile.wall).map { "${(it * 10000).roundToInt()}" }).joinToString(";")

    fun copy(): Run {
        val c = Run(seed, gear); c.rng = Random(rng.nextInt()); c.pile = pile.copy(); c.claw = claw.copy(); parts.copyInto(c.parts); c.phase = phase; c.round = round; c.trick = trick; c.target = target; c.made = made; c.score = score; c.grabs = grabs; c.tickets = tickets; c.hand.clear(); c.hand += hand.map { it.copy() }
        c.out = out; c.bestHand = bestHand; c.bestCount = bestCount; c.time = time; c.since = since; c.pressed = pressed; c.closedAt = closedAt; c.rain += rain.map { it.copy() }; c.gap = gap; c.first = first; c.empties = empties; c.heat = heat; c.load = load; c.strain = strain; c.thumb = thumb; c.goal = goal; return c
    }

    companion object {
        /** The run that wrote this line; null where the line makes no sense. */
        fun read(line: String): Run? {
            val p = line.split(";"); if (p.size != 19 || p[0] != "1") return null; val claw = p[17].toIntOrNull()?.takeIf { it in 3000..30000 } ?: return null; val wall = p[18].toIntOrNull()?.takeIf { it in 10000..60000 } ?: return null
            val n = p.subList(0, 14).map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return null }; val phase = Phase.entries.getOrNull(n[3]) ?: return null; val trick = Trick.entries.getOrNull(n[4]) ?: return null
            if (n[2] !in 1..9999 || n[7] > 99 || n[12] > 1 || phase != Phase.AIM && phase != Phase.CLEARED && phase != Phase.LOST) return null
            fun numbers(s: String, most: List<Int>) = s.split(",").map { it.toIntOrNull() ?: -1 }.takeIf { it.size == most.size && it.indices.all { i -> it[i] in 0..most[i] } }
            val parts = numbers(p[14], Part.entries.map { it.most }) ?: return null; val gear = numbers(p[15], Gear.entries.map { it.most }) ?: return null
            val toys = if (p[16].isEmpty()) emptyList() else p[16].split("/").map { t -> t.split(",").map { it.toIntOrNull() ?: return null }.takeIf { it.size == 5 && it[0] in Kind.entries.indices && it[4] in 0..1 } ?: return null }; if (toys.size > 400) return null
            val r = Run(n[1], gear.toIntArray()); parts.forEachIndexed { i, v -> r.parts[i] = v }; r.round = n[2]; r.begin(); r.rain.clear(); r.pile.toys.clear(); r.pile.shut = false
            for (t in toys) r.pile.toys += Toy(Kind.entries[t[0]], (t[1] / 1000f).coerceIn(0f, Rules.WIDTH), (t[2] / 1000f).coerceIn(0f, Rules.RAIL + 3f), t[4] == 1).also { it.turn = t[3].toFloat() }
            // (Dice of its own from here on, the same every time this line is read.)
            r.rng = Random(line.hashCode()); r.phase = phase; r.trick = trick; r.claw.scale = claw / 10000f; r.pile.wall = wall / 10000f
            r.made = n[5]; r.score = n[6]; r.grabs = n[7]; r.tickets = n[8]; r.out = n[9]; r.bestHand = n[10]; r.bestCount = n[11]; r.first = n[12] == 1; r.empties = n[13]; return r
        }
    }
}
