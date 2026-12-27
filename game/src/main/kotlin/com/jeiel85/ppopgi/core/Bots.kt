package com.jeiel85.ppopgi.core

import kotlin.random.Random

/** Plays by itself, to see how hard the machine is and whether aiming matters. */
enum class Bot(val looks: Int) { /** Drops anywhere. */ MASH(1), /** Looks at a few places and takes the best. */ CASUAL(3), /** Looks at many, and buys what helps. */ SKILLED(12) }

class Played(val round: Int, val score: Int, val seconds: Float, val grabs: Int, val empty: Int, val out: Int, val slips: Int, val best: Int, /** What was made in each round, against what was asked. */ val made: List<Int>, /** Toys for each grab in each round. */ val each: List<Float>)

/** Lets the claw go to x, drops it, and waits until the handful has been counted. */
fun grab(run: Run, x: Float, dash: Boolean = false): List<Event> {
    val seen = ArrayList<Event>(); var t = 0f
    run.point(x); while (t < 2.2f && (kotlin.math.abs(run.claw.x - x) > .05f || kotlin.math.abs(run.claw.turn) > .35f)) { run.step(); t += Rules.STEP }
    if (!run.let()) return seen; t = 0f; while (run.phase == Phase.AIM && t < 3f) { run.step(); t += Rules.STEP }
    while (run.phase != Phase.AIM && run.phase != Phase.CLEARED && run.phase != Phase.LOST) { if (dash && run.phase == Phase.CARRY && run.claw.rope < 6f) run.point(1f); run.step(); seen += run.events; run.events.clear(); t += Rules.STEP; check(t < 30f) { "a grab without end: ${run.phase} seed ${run.seed}" } }
    run.forget(); return seen
}

fun play(bot: Bot, seed: Int, most: Int = 30, gear: IntArray = IntArray(Gear.entries.size)): Played {
    val rng = Random(seed); val run = Run(seed, gear); var grabs = 0; var empty = 0; var slips = 0; val made = ArrayList<Int>(); val each = ArrayList<Float>(); var was = 0; var had = 0
    while (!run.lost && run.round <= most) {
        while (run.phase == Phase.POUR) run.step(); run.events.clear()
        if (run.phase == Phase.CLEARED) {
            made += run.made; each += (run.out - was).toFloat() / (grabs - had); was = run.out; had = grabs
            repeat(4) { val o = run.offers().filter { run.price(it) <= run.tickets }; val p = if (bot == Bot.SKILLED) o.maxByOrNull { (if (run[it] > 0) 2 else 0) + if (it in GOOD) 1 else 0 } else o.randomOrNull(rng); if (p != null) run.buy(p) }
            run.next(); continue
        }
        var x = 3f + rng.nextFloat() * 6.2f
        if (bot != Bot.MASH) { var top = -1f; repeat(bot.looks) { val a = 3f + rng.nextFloat() * 6.2f; val c = run.copy(); val was = c.score; grab(c, a, bot == Bot.SKILLED); val w = c.score - was + c.hand.size + .1f; if (w > top) { top = w; x = a } } }
        // (A hand is not as steady as a thought.)
        x += (rng.nextFloat() - .5f) * if (bot == Bot.SKILLED) .15f else .5f
        val seen = grab(run, x.coerceIn(2.9f, 9.1f), bot == Bot.SKILLED); grabs++; if (seen.any { it is Event.Count && it.toys.isEmpty() }) empty++; slips += seen.count { it is Event.Slip }
    }
    return Played(run.round, run.score, run.time, grabs, empty, run.out, slips, run.bestHand, made + run.made, each + (run.out - was).toFloat() / maxOf(1, grabs - had))
}
private val GOOD = setOf(Part.WIDE, Part.MOTOR, Part.COOLER, Part.TWINS, Part.TRIO, Part.COIN, Part.LAST, Part.BIG)
