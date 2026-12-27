package com.jeiel85.ppopgi

import com.jeiel85.ppopgi.core.Bot
import com.jeiel85.ppopgi.core.Event
import com.jeiel85.ppopgi.core.Gear
import com.jeiel85.ppopgi.core.Kind
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Phase
import com.jeiel85.ppopgi.core.Rules
import com.jeiel85.ppopgi.core.Run
import com.jeiel85.ppopgi.core.Toy
import com.jeiel85.ppopgi.core.grab
import com.jeiel85.ppopgi.core.play
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private fun ready(seed: Int, parts: (IntArray) -> Unit = {}): Run { val r = Run(seed); parts(r.parts); r.begin(); while (r.phase == Phase.POUR) r.step(); r.events.clear(); return r }

    /** How far each of three players gets: whoever looks gets further, and nobody is finished at once. */
    @Test fun balance() {
        val rounds = Bot.entries.associateWith { b ->
            val all = (1..if (b == Bot.SKILLED) 9 else 33).map { play(b, it) }.sortedBy { it.round }; val n = all.size
            println("$b by round: " + (0 until all.maxOf { it.made.size }).joinToString(" ") { r -> val m = all.mapNotNull { it.made.getOrNull(r) }.sorted(); val e = all.mapNotNull { it.each.getOrNull(r) }; "${r + 1}:${m[m.size / 2]}/${Rules.target(r + 1)}(${"%.1f".format(e.average())})" })
            println("$b rounds ${all[n / 4].round}/${all[n / 2].round}/${all[n * 3 / 4].round} seconds ${all.sumOf { it.seconds.toDouble() }.toInt() / n} grabs ${all.sumOf { it.grabs } / n} empty ${all.sumOf { it.empty } * 100 / all.sumOf { it.grabs }}% out/grab ${"%.2f".format(all.sumOf { it.out }.toDouble() / all.sumOf { it.grabs })} slips/grab ${"%.2f".format(all.sumOf { it.slips }.toDouble() / all.sumOf { it.grabs })} best hand ${all.maxOf { it.best }} score ${all.map { it.score }.sorted()[n / 2]}")
            all[n / 2].round
        }
        assertTrue("$rounds", rounds[Bot.MASH]!! in 2..4 && rounds[Bot.CASUAL]!! in 4..7 && rounds[Bot.SKILLED]!! >= 8 && rounds[Bot.MASH]!! < rounds[Bot.CASUAL]!! && rounds[Bot.CASUAL]!! < rounds[Bot.SKILLED]!!)
    }
    @Test fun `nothing leaves the glass, whatever the thumb does`() {
        for (seed in 1..12) {
            val r = ready(seed); val rng = Random(seed); var t = 0
            while (t++ < 5000 && r.phase != Phase.LOST && r.phase != Phase.CLEARED) {
                if (rng.nextInt(40) == 0) r.point(rng.nextFloat() * 14f - 2f); if (rng.nextInt(160) == 0) r.let(); r.step(); r.events.clear()
                for (a in r.pile.toys) assertTrue("seed $seed: ${a.kind} at ${a.x}, ${a.y}", a.x in a.r - .01f..Rules.WIDTH - a.r + .01f && a.y > -1f && a.y < Rules.RAIL + 3f)
                assertTrue("seed $seed: the claw at ${r.claw.bx}, ${r.claw.by}", r.claw.bx in .5f..9.5f && r.claw.by in -.2f..Rules.RAIL)
            }
        }
    }
    @Test fun `the box is full again in every round and nothing falls out by itself`() {
        for (seed in 1..20) { val r = ready(seed); val n = r.pile.toys.size; assertTrue("seed $seed: $n toys", n in 14..45); repeat(600) { r.step() }; assertEquals("seed $seed", n, r.pile.toys.size); assertEquals(0, r.made) }
    }
    @Test fun `what is let go over the chute costs nothing`() { val r = ready(2); r.point(1f); repeat(300) { r.step() }; assertFalse(r.let()); assertEquals(Rules.GRABS, r.grabs); assertEquals(Phase.AIM, r.phase) }
    @Test fun `a short touch is enough - the claw goes there and comes down`() {
        val r = ready(2); r.point(7f); assertTrue(r.let()); var t = 0; while (r.phase == Phase.AIM && t++ < 600) r.step()
        assertEquals(Phase.DROP, r.phase); assertEquals(7f, r.claw.x, .1f); assertEquals(Rules.GRABS - 1, r.grabs)
    }
    @Test fun `more toys at once are worth more than one by one`() {
        val r = ready(3)
        fun t(k: Kind, gold: Boolean = false) = Toy(k, 5f, 5f, gold)
        val a = t(Kind.OCTOPUS); val b = t(Kind.TOAD)
        fun worth(vararg x: Toy) = r.worth(x.toList()).let { (s, n) -> s * n }
        assertEquals(10, worth(a)); assertEquals(40, worth(a, b)); assertEquals("two alike", 20 * 4, worth(a, a)); assertEquals("gold", 50, worth(t(Kind.OCTOPUS, true))); assertEquals(0, worth())
        r.parts[Part.SEA.ordinal] = 2; assertEquals(10 * 3, worth(a)); assertEquals(20 * 4, worth(a, b)); r.parts[Part.TWINS.ordinal] = 1; assertEquals(20 * (2 + 5 + 4), worth(a, a))
    }
    @Test fun `parts do what they say`() {
        // (What comes out in 180 grabs at the same places.)
        fun carry(change: (IntArray) -> Unit): Pair<Int, Int> { var n = 0; var worth = 0; for (seed in 1..60) { val r = ready(seed, change); for (x in listOf(4.2f, 5.8f, 7.4f)) if (r.phase == Phase.AIM) grab(r, x); n += r.out; worth += r.score }; return n to worth }
        val plain = carry {}; val tried = listOf(Part.WIDE, Part.MOTOR, Part.COOLER, Part.LOW, Part.HOPPER, Part.SPRING, Part.MAGNET).associateWith { p -> carry { it[p.ordinal] = p.most } }
        println("parts by round: plain $plain, $tried"); for ((p, got) in tried) assertTrue("$p: $got, without it $plain (toys, points)", got.second >= plain.second && got.first + got.second > plain.first + plain.second)
        val r = ready(1); val h = r.grip; r.parts[Part.MOTOR.ordinal] = 1; assertTrue(r.grip > h * 1.2f)
    }
    @Test fun `a lost round can be gone on with, a made one leads to the shop and on`() {
        var lost = false; var made = false
        for (seed in 1..40) {
            val r = ready(seed); while (r.phase == Phase.AIM) grab(r, 3f + Random(seed * 7 + r.grabs).nextFloat() * 6f)
            if (r.lost && !lost) { lost = true; val was = r.made; r.revive(); assertEquals(3, r.grabs); assertEquals(was, r.made); assertEquals(Phase.AIM, r.phase); grab(r, 5f); assertTrue(r.grabs < 3) }
            if (r.phase == Phase.CLEARED && !made) {
                made = true; assertTrue(r.tickets >= Rules.TICKETS); r.gain(20); val o = r.offers(); assertEquals(3, o.toSet().size); val had = r.tickets; val p = o[0]; val price = r.price(p); assertTrue(r.buy(p)); assertEquals(1, r[p]); assertEquals(had - price, r.tickets); assertTrue(r.price(p) > price)
                r.next(); assertEquals(2, r.round); assertEquals(Phase.POUR, r.phase); assertEquals(0, r.made)
            }
        }
        assertTrue("lost $lost, made $made", lost && made)
    }
    @Test fun `no part beyond its most nor more kinds than there is room for`() {
        val r = ready(1); val g = generateSequence(1) { it + 1 }.map { ready(it) }.first { x -> while (x.phase == Phase.AIM) grab(x, 5.5f); x.phase == Phase.CLEARED }; g.gain(9999); var n = 0
        while (n++ < 400) { val o = g.offers(); if (o.isEmpty()) break; g.buy(o[n % o.size]) }
        assertEquals(Rules.SLOTS, g.parts.count { it > 0 }); for (p in Part.entries) assertTrue(g[p] <= p.most); assertEquals(0, r.parts.sum())
    }
    @Test fun `the same seed and the same hand give the same run`() {
        fun one() = ready(5).let { r -> grab(r, 6f); grab(r, 4f); r.pile.toys.map { it.x to it.y } to r.made }
        assertEquals(one(), one())
    }
    @Test fun `every third round has a trick`() { for (n in 1..9) assertEquals(n % 3 == 0, Rules.boss(n)); assertTrue(Rules.target(4) > Rules.target(3)); val g = IntArray(Gear.entries.size); g[Gear.THUMB.ordinal] = 2; assertEquals(Rules.GRABS + 2, Run(1, g).grabs) }
    @Test fun `a grab tells its story in order`() { val r = ready(6); val seen = grab(r, 5.5f); assertTrue(seen.first() is Event.Down); assertTrue(seen.any { it is Event.Closed }); assertTrue(seen.last { it !is Event.Lost && it !is Event.Cleared && it !is Event.Bang } is Event.Count) }
}
