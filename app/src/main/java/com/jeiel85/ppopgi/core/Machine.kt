package com.jeiel85.ppopgi.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** The machine's glass box is 100 wide; heights are counted from its floor. Times are in seconds; it goes in ticks. */
const val TICKS = 120
const val WIDE = 100f
/** Where the wall between the chute (to its left) and the pit of toys stands, how high it is, and half its thickness. */
const val CHUTE = 24f
const val WALL = 18f
const val THICK = 1f
/** Where the claw waits (over the chute), how far right it goes, and how high its tips are when it is up. */
const val HOME = 11.5f
const val RIGHT = 89f
const val UP = 76f
/** Its tips are this far to each side of its middle when open, and its palm this far above its tips and this far across to each side. */
const val SPREAD = 10f
const val PALM = 9f
const val HAND = 4.4f
/** How fast it goes sideways while the button is held, down, up, and back home. */
const val SIDE = 16f
const val DOWN = 36f
const val LIFT = 30f
const val BACK = 22f
/** Let go before it has gone this far from home, it only goes back: no coin is spent. */
const val NEAR = 6f
/** How long closing and opening take. */
const val CLOSE = .35f
const val OPEN = .3f
/** A toy up to this big is held as well as can be; a bigger one less well. */
const val FIT = 7.5f
/** How good a hold has to be to last all the way home, and to lift the toy at all. A hold between the two slips at least `SHORT` before home. */
const val FIRM = .55f
const val LOOSE = .2f
const val SHORT = 1f
const val GRAVITY = 160f
/** No toy moves faster than this, and one that lies on something and moves slower than `REST` does not move at all. */
const val FASTEST = 200f
const val REST = .6f
/** The toys in the pit, the coins a run begins with, and the kinds of toy. */
const val COUNT = 9
const val COINS = 10
const val KINDS = 12
/** How big each kind is (the radius of the ball it is). */
val SIZE = floatArrayOf(9.5f, 7.5f, 6f, 7.5f, 6f, 8.5f, 7.5f, 7.5f, 9.5f, 8.5f, 7.5f, 9.5f)

const val IDLE = 0
const val MOVING = 1
const val DROPPING = 2
const val CLOSING = 3
const val LIFTING = 4
const val RETURNING = 5
const val OPENING = 6

/** What a tick did. */
const val DROPPED = 1
const val TOUCHED = 2
const val GRABBED = 4
const val MISSED = 8
const val SLIPPED = 16
const val WON = 32
const val HOMED = 64
const val NEW = 128
const val OVER = 256

/** A toy: a ball. */
class Toy(val kind: Int, var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f
    val r get() = SIZE[kind]
    /** In the claw: it goes where the claw goes, and nothing moves it. */
    var held = false; internal set
}

/**
 * The machine. `tick(pressed)` is told whether the button is held: held, the claw goes right; let go, it goes down, closes, comes up and back home, and opens over the chute.
 * How well it holds what it closed on depends on how near the toy's middle it came down, and on the toy's size: a good hold lasts all the way home, a poorer one slips on the way.
 * A toy that falls down the chute is won, gives a coin back, and another toy drops into the pit. A run ends when the coins are spent.
 */
class Machine(seed: Int) {
    private val rng = Random(seed)
    val toys = ArrayList<Toy>()
    /** The claw: where its middle is, how high its tips are, and how far it has closed (0 open, 1 closed). */
    var x = HOME; private set
    var y = UP; private set
    var grip = 0f; private set
    var phase = IDLE; private set
    var coins = COINS; private set
    /** The toys won in this run: how many, how many of each kind, and the kind of the last. */
    var won = 0; private set
    val counts = IntArray(KINDS)
    var last = -1; private set
    var holding: Toy? = null; private set
    /** Whether the hold on what is carried lasts all the way. */
    var firm = false; private set
    var ended = false; private set
    private var ox = 0f; private var oy = 0f
    /** How far the claw has carried what it holds, and after how far it slips. */
    private var gone = 0f; private var slipAt = 0f
    private var wait = 0f
    /** The button has to be let go once after it set the claw off, before it sets it off again (a finger still down when the claw was called back does not send it out anew). */
    private var armed = true
    /** Toys still to drop into the pit: the seconds until each. */
    private val coming = ArrayList<Float>()
    /** Whether anything was done with it yet: the claw is out, a coin is spent, or a toy is won. */
    val begun get() = phase != IDLE || coins != COINS || won != 0
    /** For how many ticks on end nothing has moved. */
    var calm = 0; private set

    init {
        // The pit is filled by dropping the toys in, one after another (each when the one before has fallen clear of where it comes in), and letting them come to rest.
        // (One that rolls over the wall and down the chute meanwhile is not a toy won: another is dropped in for it.)
        var n = 0
        while (calm < TICKS && n < 600 * TICKS) {
            if (n++ % (TICKS * 2 / 3) == 0) { toys.removeAll { it.y < -it.r }; if (toys.size < COUNT) add() }
            move(1f / TICKS); calm = if (toys.size == COUNT && still()) calm + 1 else 0
        }
    }

    /** A toy comes in from above the box, somewhere over the pit (not next to the chute). */
    private fun add() { toys += Toy(rng.nextInt(KINDS), CHUTE + 14f + rng.nextFloat() * (WIDE - CHUTE - 26f), WIDE + 12f) }
    /** Whether nothing moves: every toy lies where it lay (see `REST`). */
    private fun still() = toys.all { it.held || it.vx == 0f && it.vy == 0f }

    /** Whether a point is in a toy. */
    private fun hits(px: Float, py: Float, t: Toy) = (px - t.x) * (px - t.x) + (py - t.y) * (py - t.y) <= t.r * t.r

    /** Whether the claw, coming down, has met something: a toy under a tip or under its palm, the wall under a tip or under its palm, or the floor. */
    private fun met(): Boolean {
        if (y <= 1f) return true
        for (side in -1..1 step 2) { val tx = x + side * SPREAD; if (abs(tx - CHUTE) <= THICK + .5f && y <= WALL + THICK) return true }
        if (abs(x - CHUTE) <= THICK + HAND && y + PALM <= WALL + THICK) return true
        for (t in toys) if (hits(x - SPREAD, y, t) || hits(x + SPREAD, y, t) || hits(x, y + PALM, t)) return true
        return false
    }

    /** How well the claw, closed where it is, would hold a toy: 0 not at all. */
    fun hold(t: Toy): Float {
        val dx = abs(t.x - x); if (dx >= .9f * t.r || y > t.y + t.r) return 0f
        val q = (1f - dx / (.9f * t.r)) * min(1f, FIT / t.r)
        // (Stopped on something else before its tips were down beside the toy, it has only the top of it.)
        return if (y > t.y + t.r * .5f) q * .5f else q
    }

    /** The toy a careful player goes for: one that nothing lies on, far enough from home, that the claw holds best. */
    fun aim() = toys.filter { t -> t.x - HOME >= NEAR && t.x <= RIGHT && toys.none { o -> o !== t && o.y > t.y && abs(o.x - t.x) < SPREAD + o.r } }.maxByOrNull { t -> FIT / max(FIT, t.r) + t.y / 100f }

    /** The claw closes: it takes the toy it holds best, if it holds any well enough; the others it touched are pushed a little aside. */
    private fun take(): Int {
        var best: Toy? = null; var q = 0f
        for (t in toys) { val v = hold(t); if (v > q) { q = v; best = t } }
        if (best == null || q < LOOSE) best = null
        for (t in toys) if (t !== best && (hits(x - SPREAD * .6f, y, t) || hits(x + SPREAD * .6f, y, t) || hits(x, y + PALM, t))) t.vx += if (t.x >= x) 9f else -9f
        if (best == null) return MISSED
        best.held = true; best.vx = 0f; best.vy = 0f; holding = best; firm = q >= FIRM; ox = best.x - x; oy = best.y - y; gone = 0f
        // (A hold that is not good slips before the claw is home, however nearly good it was: at the latest a little short of it.)
        slipAt = if (firm) Float.MAX_VALUE else (q - LOOSE) / (FIRM - LOOSE) * ((UP - y) + (x - HOME) - SHORT)
        return GRABBED
    }

    /** The claw is called back before it was let go (the game was put aside while the button was held): it goes home, and no coin is spent. */
    fun cancel() { if (phase == MOVING) phase = RETURNING }

    /** A tick. `pressed` is whether the button is held. Says what happened, added up. */
    fun tick(pressed: Boolean): Int {
        val dt = 1f / TICKS; var did = 0; var carried = 0f
        // (Let go at any time, the button counts again: pressed anew while the claw is still on its way back, it sets off as soon as it is home and open.)
        if (!pressed) armed = true
        when (phase) {
            IDLE -> if (pressed && armed && coins > 0 && !ended) { armed = false; phase = MOVING }
            MOVING -> if (pressed) x = min(RIGHT, x + SIDE * dt) else if (x - HOME < NEAR) phase = RETURNING else { coins--; phase = DROPPING; did = did or DROPPED }
            DROPPING -> { y -= DOWN * dt; if (met()) { phase = CLOSING; wait = CLOSE; did = did or TOUCHED } }
            CLOSING -> { wait -= dt; grip = (1f - wait / CLOSE).coerceIn(0f, 1f); if (wait <= 0f) { did = did or take(); phase = LIFTING } }
            LIFTING -> { val up = min(LIFT * dt, UP - y); y += up; carried = up; if (y >= UP) phase = RETURNING }
            RETURNING -> { val left = min(BACK * dt, x - HOME); x -= left; carried = left; if (x <= HOME) { x = HOME; phase = OPENING; wait = OPEN; holding?.let { it.held = false; holding = null } } }
            OPENING -> { wait -= dt; grip = min(grip, (wait / OPEN).coerceIn(0f, 1f)); if (wait <= 0f) { grip = 0f; phase = IDLE; did = did or HOMED } }
        }
        holding?.let { t ->
            t.x = x + ox; t.y = y + oy; gone += carried
            if (!firm && gone >= slipAt) { t.held = false; t.vx = if (phase == RETURNING) -BACK else 0f; t.vy = 0f; holding = null; did = did or SLIPPED }
        }
        move(dt)
        // Down the chute: won.
        val each = toys.iterator()
        while (each.hasNext()) { val t = each.next(); if (t.y < -t.r - 2f) { each.remove(); won++; counts[t.kind]++; last = t.kind; coins++; coming += .5f; did = did or WON } }
        // (One at a time: the next comes in when the one before has fallen clear of where it comes in.)
        for (i in coming.indices) coming[i] -= dt
        if (coming.isNotEmpty() && coming[0] <= 0f && toys.none { it.y > WIDE - 10f }) { coming.removeAt(0); add(); did = did or NEW }
        calm = if (still()) calm + 1 else 0
        if (!ended && coins == 0 && phase == IDLE && coming.isEmpty() && calm > TICKS / 2) { ended = true; did = did or OVER }
        return did
    }

    /** The toys fall and push each other apart; the floor, the glass and the chute's wall hold them. A toy in the claw is not moved, and pushes the others away. */
    private fun move(dt: Float) {
        val n = toys.size; val px = FloatArray(n); val py = FloatArray(n)
        for (i in 0 until n) { val t = toys[i]; px[i] = t.x; py[i] = t.y; if (t.held) continue; t.vy -= GRAVITY * dt; t.x += t.vx * dt; t.y += t.vy * dt }
        var floored = 0; var touched = 0
        repeat(6) {
            for (i in 0 until n) {
                val a = toys[i]
                for (j in i + 1 until n) {
                    val b = toys[j]; if (a.held && b.held) continue
                    var dx = b.x - a.x; var dy = b.y - a.y; var d = sqrt(dx * dx + dy * dy); val need = a.r + b.r; if (d >= need) continue
                    if (d < .001f) { dx = .01f; dy = 1f; d = 1f }
                    // (The lighter of two gives way more: a toy weighs as its size squared.)
                    val wa = if (a.held) 0f else 1f / (a.r * a.r); val wb = if (b.held) 0f else 1f / (b.r * b.r); val push = (need - d) / d / (wa + wb)
                    a.x -= dx * push * wa; a.y -= dy * push * wa; b.x += dx * push * wb; b.y += dy * push * wb; touched = touched or (1 shl i) or (1 shl j)
                }
                if (a.held) continue
                // The wall of the chute: a post with a round top.
                val wy = a.y.coerceIn(0f, WALL); val ex = a.x - CHUTE; val ey = a.y - wy; val e = sqrt(ex * ex + ey * ey)
                if (e < a.r + THICK) { touched = touched or (1 shl i); if (e < .001f) a.x += a.r + THICK else { val k = (a.r + THICK - e) / e; a.x += ex * k; a.y += ey * k } }
                if (a.x < a.r) a.x = a.r
                if (a.x > WIDE - a.r) a.x = WIDE - a.r
                // (The floor is under the pit only: left of the wall is the chute.)
                if (a.x > CHUTE && a.y < a.r) { a.y = a.r; floored = floored or (1 shl i) }
            }
        }
        for (i in 0 until n) {
            val t = toys[i]; if (t.held) continue
            t.vx = (t.x - px[i]) / dt * .995f; t.vy = (t.y - py[i]) / dt
            // (Pushed out of another toy it does not fly off: a toy is never faster than one fallen the whole height of the box.)
            val fast = sqrt(t.vx * t.vx + t.vy * t.vy); if (fast > FASTEST) { t.vx *= FASTEST / fast; t.vy *= FASTEST / fast }
            // (Plush on the floor does not slide far.)
            if (floored and (1 shl i) != 0) t.vx *= .9f
            // Plush does not creep on plush either: lying on something and all but still, it stays where it was.
            if ((floored or touched) and (1 shl i) != 0 && t.vx * t.vx + t.vy * t.vy < REST * REST) { t.x = px[i]; t.y = py[i]; t.vx = 0f; t.vy = 0f }
        }
    }
}

/** What is remembered between runs: the most toys in a run, the runs ended, and how many of each kind were ever won. */
class Best(saved: String = "") {
    var most = 0; private set
    var runs = 0; private set
    val kept = IntArray(KINDS)

    init {
        val p = saved.split(";"); val each = p.getOrNull(3)?.split(",")?.map { it.toIntOrNull() }
        val m = p.getOrNull(1)?.toIntOrNull(); val r = p.getOrNull(2)?.toIntOrNull()
        if (p.size == 4 && p[0] == "1" && m != null && r != null && each != null && each.size == KINDS && each.all { it != null && it in 0..999_999 } && m in 0..9999 && r in 0..999_999 && m <= each.sumOf { it!! } && (r > 0 || m == 0)) {
            most = m; runs = r; for (i in 0 until KINDS) kept[i] = each[i]!!
        }
    }

    /** A toy won: kept at once (a run left unfinished keeps its toys). */
    fun keep(kind: Int) { kept[kind]++ }
    /** A run ended with so many toys. Says whether it beat the most there was. */
    fun note(toys: Int): Boolean { val beat = runs > 0 && toys > most; runs++; most = max(most, toys); return beat }
    /** How many of the kinds have been won at least once. */
    val kinds get() = kept.count { it > 0 }

    /** Forgets everything: the toys on the shelf too. */
    fun wipe() { most = 0; runs = 0; kept.fill(0) }

    val log get() = "1;$most;$runs;${kept.joinToString(",")}"
}
