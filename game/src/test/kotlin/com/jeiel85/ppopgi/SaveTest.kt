package com.jeiel85.ppopgi

import com.jeiel85.ppopgi.core.Breaks
import com.jeiel85.ppopgi.core.Gear
import com.jeiel85.ppopgi.core.Kind
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Rules
import com.jeiel85.ppopgi.core.Run
import com.jeiel85.ppopgi.core.Save
import com.jeiel85.ppopgi.core.Toy
import com.jeiel85.ppopgi.core.Trick
import com.jeiel85.ppopgi.view.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
}
