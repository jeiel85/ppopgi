package com.jeiel85.ppopgi

import com.jeiel85.ppopgi.core.*
import com.jeiel85.ppopgi.view.Words
import org.junit.Assert.*
import org.junit.Test

class SaveTest {
    private fun toy(k: Kind, gold: Boolean = false) = Toy(k, 5f, 5f, gold)
    @Test fun `what is written is read back`() {
        val s = Save(); s.earn(500); assertTrue(s.buy(Gear.OIL)); assertTrue(s.out(toy(Kind.BEAR))); assertFalse(s.out(toy(Kind.BEAR, true))); assertFalse("the first run beats nothing", s.note(1200, 5)); assertTrue(s.note(1900, 4))
        val again = Save(s.line); assertEquals(s.line, again.line); assertEquals(1900, again.best); assertEquals(5, again.round); assertEquals(2, again.runs); assertEquals(2, again.toys[Kind.BEAR.ordinal]); assertEquals(1, again.golds[Kind.BEAR.ordinal]); assertEquals(1, again[Gear.OIL]); assertEquals(500 - Gear.OIL.cost(0), again.coins); assertEquals(1, again.found)
    }
    @Test fun `a line that makes no sense starts anew`() {
        val none = Save().line; val good = Save().also { it.earn(9) }.line
        for (bad in listOf("", "hello", "1;50;2;3", good.replace(";9;", ";-9;"), good.dropLast(2), "$good;1", good.replace("2;0", "3;0"), good.replaceFirst("0,0,0,0,0;", "0,0,99,0,0;"))) assertEquals("read: $bad", none, Save(bad).line)
    }
    @Test fun `nothing is bought without coins or past the last level`() {
        val s = Save(); assertFalse(s.buy(Gear.TILL)); s.earn(9_999_999)
        for (g in Gear.entries) { repeat(g.most) { assertTrue(s.buy(g)) }; val left = s.coins; assertFalse(s.buy(g)); assertEquals(left, s.coins) }
    }
    @Test fun `what is bought helps from the start`() {
        val g = IntArray(Gear.entries.size); g[Gear.OIL.ordinal] = 5; g[Gear.PURSE.ordinal] = 3; val plain = Run(4); val geared = Run(4, g); assertTrue(geared.grip > plain.grip * 1.5f); assertEquals(3, geared.tickets); assertEquals(0, plain.tickets)
        val given = Run(4).also { it.give(Part.COIN) }; assertEquals(1, given[Part.COIN]); assertEquals(plain.grabs + 1, given.grabs); assertTrue(Rules.coins(6, 30, 5) == 2 * Rules.coins(6, 30, 0))
    }
    @Test fun `everything has words of its own`() {
        assertEquals(Kind.entries.size, Kind.entries.map(Words::name).toSet().size); assertEquals(Part.entries.size, Part.entries.map { Words.name(it) }.toSet().size); assertEquals(Part.entries.size, Part.entries.map { Words.effect(it) }.toSet().size); assertEquals(Trick.entries.size, Trick.entries.map { Words.effect(it) }.toSet().size)
        for (g in Gear.entries) for (l in 1..g.most) { assertTrue(Words.name(g).isNotEmpty()); assertTrue(Words.effect(g, l).isNotEmpty()) }
    }
    @Test fun `no ad before the second run is over nor soon after another`() {
        val b = Breaks(); assertFalse(b.due(1000)); b.finished(); assertFalse(b.due(1000)); b.finished(); assertTrue(b.due(1000)); b.shown(1000); assertFalse(b.due(1179)); assertTrue(b.due(1180))
    }

    private fun rest(r: Run) { var t = 0f; while (r.phase == Phase.POUR && t < 9f) { r.step(); t += Rules.STEP }; r.events.clear() }

    @Test fun `a run goes on just as it stood`() {
        var cleared = 0; var lost = 0
        for (seed in 1..6) {
            val r = Run(seed, IntArray(Gear.entries.size) { minOf(seed % 2, Gear.entries[it].most) }); val dice = kotlin.random.Random(seed); assertNull("toys still rain in", r.line); rest(r); var n = 0
            fun same(): Run {
                val q = Run.read(r.line!!)!!; assertEquals(r.line, q.line); assertEquals(r.phase, q.phase); assertEquals(r.target, q.target); assertEquals(r.trick, q.trick); assertEquals(r.claw.scale, q.claw.scale, .0001f); assertEquals(r.pile.wall, q.pile.wall, .0001f); assertEquals(r.grip, q.grip, 0f); assertEquals(r.pile.toys.size, q.pile.toys.size)
                for (t in Part.entries) assertEquals(r[t], q[t]); assertEquals("the dice are the same every time", q.offers(), Run.read(r.line!!)!!.offers()); return q
            }
            while (r.round < 9 && r.phase != Phase.LOST && n++ < 60) {
                same(); r.point(3.2f + dice.nextFloat() * 6f); repeat(90) { r.step() }; assertTrue(r.let()); while (r.phase == Phase.AIM) r.step(); assertNull("nothing is written while the claw is under way", r.line)
                while (r.phase != Phase.AIM && r.phase != Phase.CLEARED && r.phase != Phase.LOST) r.step(); r.events.clear()
                if (r.phase == Phase.CLEARED) { cleared++; val q = same(); r.offers().firstOrNull { r.price(it) <= r.tickets }?.let { assertTrue(r.buy(it)); same() }; q.next(); assertEquals(r.round + 1, q.round); assertEquals(Phase.POUR, q.phase); r.next(); rest(r) }
            }
            if (r.phase == Phase.LOST) { lost++; val q = same(); q.revive(); assertEquals(3, q.grabs); assertEquals(Phase.AIM, q.phase) }
            // The toys lie where they lay: nothing is thrown about when it is read.
            val q = Run.read(r.line!!)!!; val was = q.pile.toys.map { it.x to it.y }; repeat(60) { q.step() }; for ((i, t) in q.pile.toys.withIndex()) assertTrue("a toy went from ${was[i]} to ${t.x}, ${t.y}", kotlin.math.hypot(t.x - was[i].first, t.y - was[i].second) < 1.2f)
        }
        assertTrue("cleared $cleared", cleared > 1); assertTrue("lost $lost", lost > 1)
    }
    @Test fun `a line of a run that makes no sense is not believed`() {
        val good = Run(7).also { rest(it) }.line!!; assertNotNull(Run.read(good)); val p = good.split(";")
        fun with(i: Int, v: String) = p.toMutableList().also { it[i] = v }.joinToString(";")
        for (bad in listOf("", "x", "$good;1", with(0, "2"), with(2, "0"), with(2, "x"), with(3, "0"), with(3, "3"), with(3, "99"), with(4, "99"), with(6, "-1"), with(7, "100"), with(12, "2"), with(14, "0,0"), with(14, p[14].replaceFirst("0", "99")), with(15, p[15] + ",0"), with(16, "1,2,3"), with(16, "99,1000,1000,0,0"), with(16, "1,1000,1000,0,2"), with(17, "0"), with(18, "x"))) assertNull(bad, Run.read(bad))
    }
}
