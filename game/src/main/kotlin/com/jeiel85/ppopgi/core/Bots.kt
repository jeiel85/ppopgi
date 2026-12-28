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

fun play(bot: Bot, seed: Int, most: Int = 30, gear: IntArray = IntArray(Gear.entries.size), see: (Run, Event) -> Unit = { _, _ -> }): Played {
    val rng = Random(seed); val run = Run(seed, gear); var grabs = 0; var empty = 0; var slips = 0; val made = ArrayList<Int>(); val each = ArrayList<Float>(); var was = 0; var had = 0
    while (!run.lost && run.round <= most) {
        while (run.phase == Phase.POUR) run.step(); run.events.clear()
        if (run.phase == Phase.CLEARED) {
            made += run.made; each += (run.out - was).toFloat() / (grabs - had); was = run.out; had = grabs
            repeat(4) { val o = run.offers().filter { run.price(it) <= run.tickets }; val p = if (bot == Bot.SKILLED) o.maxByOrNull { (if (run[it] > 0) 2 else 0) + if (it in GOOD) 1 else 0 } else o.randomOrNull(rng)
                // (Who knows what helps takes out what does not.)
                if (p != null) { if (bot == Bot.SKILLED && !run.fits(p) && p in GOOD) Part.entries.filter { run[it] == 1 && it !in GOOD }.minByOrNull { it.price }?.let(run::sell); run.buy(p) } }
            run.next(); continue
        }
        var x = 3f + rng.nextFloat() * 6.2f
        if (bot != Bot.MASH) { var top = -1f; repeat(bot.looks) { val a = 3f + rng.nextFloat() * 6.2f; val c = run.copy(); val was = c.score; grab(c, a, bot == Bot.SKILLED); val w = c.score - was + c.hand.size + .1f; if (w > top) { top = w; x = a } } }
        // (A hand is not as steady as a thought.)
        x += (rng.nextFloat() - .5f) * if (bot == Bot.SKILLED) .15f else .5f
        val seen = grab(run, x.coerceIn(2.9f, 9.1f), bot == Bot.SKILLED); seen.forEach { see(run, it) }; grabs++; if (seen.any { it is Event.Count && it.toys.isEmpty() }) empty++; slips += seen.count { it is Event.Slip }
    }
    return Played(run.round, run.score, run.time, grabs, empty, run.out, slips, run.bestHand, made + run.made, each + (run.out - was).toFloat() / maxOf(1, grabs - had))
}
private val GOOD = setOf(Part.WIDE, Part.MOTOR, Part.COOLER, Part.TWINS, Part.TRIO, Part.COIN, Part.LAST, Part.BIG)

/** One who plays run after run and tries for the goals. `then` is told after each: the run, the goals and the minutes gone by. */
fun career(bot: Bot, seed: Int, runs: Int, then: (Int, Goals, Double) -> Unit) { val goals = Goals(); val save = Save(); var t = 0.0; repeat(runs) { t += one(bot, seed * 1009 + it, goals, save) / 60; goals.fresh.clear(); then(it, goals, t) } }
/** How many are done after each run, the minutes, and for how many runs each goal stood open. */
fun pace(runs: Int, who: Int = 5, bots: List<Pair<Bot, Int>> = listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4)) {
    for ((bot, many) in bots) {
        val done = Array(many) { IntArray(who) }; val min = DoubleArray(many); val open = IntArray(Goal.entries.size)
        (0 until who).toList().parallelStream().forEach { w -> val seen = IntArray(Goal.entries.size); career(bot, w + 1, many) { n, g, t -> done[n][w] = g.finished; synchronized(min) { min[n] += t / who }; for (i in 0 until Goals.OPEN) g[i]?.let { seen[it.ordinal]++ } }; synchronized(open) { seen.forEachIndexed { i, v -> open[i] += v } } }
        println("$bot, goals done after a run: " + done.indices.filter { it < 5 || it % 5 == 4 }.joinToString("  ") { "${it + 1}: ${done[it].sorted()[who / 2]} (%.0f min)".format(min[it]) }); println("   runs each stood open: " + Goal.entries.joinToString(" ") { "$it %.1f".format(open[it.ordinal].toFloat() / who) })
    }
}
/** One run of a bot that also tries for the goals; about how many seconds a person takes for it. */
private fun one(bot: Bot, seed: Int, goals: Goals, save: Save): Double { goals.begin(); var watch: Watch? = null; val p = play(bot, seed, 14, save.gear.copyOf()) { r, e -> val w = watch ?: Watch(goals, r) { save.found }.also { watch = it }; if (e is Event.Out) save.out(e.toy); w.see(e) }; save.note(p.score, p.round); return p.seconds + p.round * 8.0 + p.grabs }

/** ./gradlew :game:balance -Pruns=20 */
fun main(args: Array<String>) { val runs = args.firstOrNull()?.toInt() ?: 20; pace(runs, 3, listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4)) }
