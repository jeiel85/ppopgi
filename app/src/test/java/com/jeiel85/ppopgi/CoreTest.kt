package com.jeiel85.ppopgi

import com.jeiel85.ppopgi.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class CoreTest {
    /** How far two toys are in each other (0 when they only touch or are apart). */
    private fun Machine.deepest(): Float { var worst = 0f; for (i in toys.indices) for (j in i + 1 until toys.size) { val a = toys[i]; val b = toys[j]; worst = maxOf(worst, a.r + b.r - sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))) }; return worst }
    /** Every toy is in the box: on or over the floor of the pit (or in the chute, on its way down), between the glass walls, and not in the chute's wall. */
    private fun Machine.boxed(slack: Float = .6f): Boolean = toys.all { t ->
        t.x >= t.r - slack && t.x <= WIDE - t.r + slack && (t.x <= CHUTE || t.y >= t.r - slack) &&
            (t.y > WALL + t.r || abs(t.x - CHUTE) >= t.r + THICK - slack || t.y - WALL > 0f && sqrt((t.x - CHUTE) * (t.x - CHUTE) + (t.y - WALL) * (t.y - WALL)) >= t.r + THICK - slack)
    }
    /** Ticks with the button as it is, until the claw is home again and open (or so many ticks are over). Gives what happened, added up. */
    private fun Machine.rest(most: Int = 40 * TICKS): Int { var did = 0; var n = 0; while (n++ < most) { val d = tick(false); did = did or d; if (d and HOMED != 0) break }; return did }
    /** Holds the button until the claw is over a place, lets go, and waits for it to be home again. Gives what happened. */
    private fun Machine.go(to: Float): Int { tick(false); var n = 0; while (x < to && n++ < 20 * TICKS) tick(true); return rest() }
    /** Lets everything come to rest. */
    private fun Machine.settle() { repeat(TICKS / 4) { tick(false) }; var n = 0; while (calm < TICKS && n++ < 20 * TICKS) tick(false) }
    /** The toys nothing lies on: those no other toy is over within the claw's spread. */
    private fun Machine.open() = toys.filter { t -> toys.none { o -> o !== t && o.y > t.y && abs(o.x - t.x) < SPREAD + o.r } }

    @Test fun `the pit is filled with toys that lie in the box, on each other and not in each other, at rest`() {
        for (seed in 1..40) {
            val m = Machine(seed); assertEquals(COUNT, m.toys.size); assertTrue("seed $seed: in each other by ${m.deepest()}", m.deepest() < .5f); assertTrue("seed $seed", m.boxed())
            assertTrue("none over the chute", m.toys.all { it.x > CHUTE && it.y < WIDE }); assertTrue("at rest", m.toys.all { it.vx == 0f && it.vy == 0f })
            // Left alone for ten seconds, nothing has moved to speak of.
            val was = m.toys.map { it.x to it.y }; repeat(10 * TICKS) { m.tick(false) }
            for ((i, t) in m.toys.withIndex()) assertTrue("seed $seed toy $i crept from ${was[i]} to ${t.x}, ${t.y}", t.x == was[i].first && t.y == was[i].second)
            assertEquals(IDLE, m.phase); assertEquals(COINS, m.coins); assertEquals(0, m.won); assertFalse(m.ended)
        }
        // The same seed, the same pit; another seed, another.
        assertEquals(Machine(5).toys.map { Triple(it.kind, it.x, it.y) }, Machine(5).toys.map { Triple(it.kind, it.x, it.y) }); assertNotEquals(Machine(5).toys.map { it.x }, Machine(6).toys.map { it.x })
        assertTrue("every kind comes", (1..40).flatMap { s -> Machine(s).toys.map { it.kind } }.toSet().size == KINDS)
    }

    @Test fun `held, the claw goes right at its pace and no farther than its rail - let go at once it only goes back, and no coin is spent`() {
        val m = Machine(1); assertEquals(HOME, m.x, 0f); assertEquals(UP, m.y, 0f)
        m.tick(true); assertEquals(MOVING, m.phase); repeat(TICKS) { m.tick(true) }; assertEquals(HOME + SIDE, m.x, .01f); assertEquals(UP, m.y, 0f); assertEquals(COINS, m.coins)
        repeat(20 * TICKS) { m.tick(true) }; assertEquals(RIGHT, m.x, 0f); assertEquals(MOVING, m.phase)
        // Let go close to home: back, without a try.
        val near = Machine(1); near.tick(true); repeat((NEAR / SIDE * TICKS).toInt() - 3) { near.tick(true) }; assertTrue(near.x - HOME < NEAR)
        val did = near.rest(); assertEquals(HOMED, did); assertEquals(COINS, near.coins); assertEquals(HOME, near.x, 0f); assertEquals(IDLE, near.phase)
        // Pressed again while the claw is still on its way back, and held: it sets off again as soon as it is home and open, and that costs nothing until it is let go.
        val once = Machine(1); once.tick(true); repeat(TICKS) { once.tick(true) }; once.tick(false); var n = 0; var homed = false
        while (!homed && n++ < 40 * TICKS) homed = once.tick(true) and HOMED != 0
        assertTrue(homed); assertEquals(IDLE, once.phase); val coins = once.coins; once.tick(true); assertEquals(MOVING, once.phase); repeat(TICKS) { once.tick(true) }; assertEquals(coins, once.coins); assertEquals(HOME + SIDE, once.x, .2f)
    }

    @Test fun `called back while the button is held, the claw goes home without a try - and only while it is on its way out`() {
        val m = Machine(2); m.tick(true); repeat(3 * TICKS) { m.tick(true) }; assertTrue(m.x - HOME > NEAR); val was = m.toys.map { it.x to it.y }
        m.cancel(); assertEquals(RETURNING, m.phase); var did = 0; var n = 0; while (did and HOMED == 0 && n++ < 20 * TICKS) did = did or m.tick(true)
        assertEquals(HOMED, did); assertEquals(COINS, m.coins); assertEquals(HOME, m.x, 0f); assertEquals(UP, m.y, 0f); assertEquals(was, m.toys.map { it.x to it.y })
        // (Still held, it does not set off again.)
        repeat(TICKS) { m.tick(true) }; assertEquals(IDLE, m.phase); m.tick(false); m.tick(true); assertEquals(MOVING, m.phase)
        // Once let go, it is too late: the try is made.
        val late = Machine(2); late.tick(true); repeat(3 * TICKS) { late.tick(true) }; late.tick(false); assertEquals(DROPPING, late.phase); late.cancel(); assertEquals(DROPPING, late.phase); assertEquals(COINS - 1, late.coins)
        val idle = Machine(2); idle.cancel(); assertEquals(IDLE, idle.phase)
    }

    @Test fun `let go over the middle of a toy nothing lies on, the claw comes down on it, holds it all the way home and drops it down the chute`() {
        var tried = 0
        for (seed in 1..40) {
            val m = Machine(seed); val t = m.open().filter { it.x - HOME >= NEAR && it.x <= RIGHT && it.r <= 8.5f }.maxByOrNull { it.y } ?: continue
            // (Only where the tips come down clear of its neighbours: the claw has to get its palm onto the toy.)
            if (m.toys.any { o -> o !== t && abs(abs(o.x - t.x) - SPREAD) < o.r && o.y + o.r > t.y + t.r - PALM }) continue
            tried++; val kind = t.kind; m.tick(false); var n = 0; while (m.x < t.x && n++ < 20 * TICKS) m.tick(true)
            var did = 0; var d = 0; n = 0; while (d and TOUCHED == 0 && n++ < 10 * TICKS) { d = m.tick(false); did = did or d }
            assertTrue(did and DROPPED != 0); assertEquals(COINS - 1, m.coins); assertEquals("seed $seed: the palm lies on the toy", t.y + t.r - PALM, m.y, DOWN / TICKS + .3f); assertTrue(m.hold(t) >= FIRM)
            n = 0; while (m.phase == CLOSING && n++ < TICKS) did = did or m.tick(false)
            assertTrue(did and GRABBED != 0); assertSame(t, m.holding); assertTrue(m.firm); assertTrue(t.held)
            did = m.rest(); assertEquals(0, did and SLIPPED); assertNull(m.holding); assertFalse(t.held); assertEquals(HOME, m.x, 0f)
            // It falls down the chute: won, a coin back, and another toy drops in.
            n = 0; while (did and WON == 0 && n++ < 4 * TICKS) did = did or m.tick(false)
            assertTrue("seed $seed", did and WON != 0); assertEquals(1, m.won); assertEquals(kind, m.last); assertEquals(1, m.counts[kind]); assertEquals(COINS, m.coins); assertFalse(t in m.toys); assertEquals(COUNT - 1, m.toys.size)
            n = 0; while (did and NEW == 0 && n++ < 2 * TICKS) did = did or m.tick(false)
            assertTrue(did and NEW != 0); assertEquals(COUNT, m.toys.size); m.settle(); assertTrue("seed $seed: ${m.deepest()}", m.deepest() < .6f && m.boxed())
        }
        assertTrue("tried in $tried pits", tried >= 10)
    }

    @Test fun `how well it holds depends on how near the middle it came down and on the toy's size`() {
        val small = Toy(2, 50f, 20f); val large = Toy(0, 50f, 20f)
        /** How well a claw let down over a place, to a height, would hold a toy. (In a machine whose own toys are taken out of the way: they would stop it.) */
        fun at(x: Float, y: Float, t: Toy): Float {
            val c = Machine(1); c.tick(false); while (c.x < x) c.tick(true); c.toys.clear(); c.tick(false); var n = 0
            while (c.y > y + DOWN / TICKS && c.phase == DROPPING && n++ < 10 * TICKS) c.tick(false)
            assertEquals(x, c.x, SIDE / TICKS + .01f); assertEquals(y, c.y, DOWN / TICKS + .01f); return c.hold(t)
        }
        assertEquals(1f, at(50f, 17f, small), .03f); assertEquals(FIT / SIZE[0], at(50f, 20f, large), .03f)
        assertTrue("less off the middle", at(52f, 17f, small) < at(51f, 17f, small) && at(51f, 17f, small) < at(50f, 17f, small))
        assertEquals("not at all from its edge", 0f, at(50f + .9f * small.r, 17f, small), .02f); assertEquals(0f, at(60f, 17f, small), 0f)
        assertEquals("half as well from on top", at(50f, 17f, small) / 2, at(50f, 24f, small), .03f); assertEquals("not at all from above it", 0f, at(50f, 27f, small), 0f)
        assertTrue(FIRM > LOOSE && FIRM < FIT / SIZE.max())
    }

    @Test fun `a poorer hold slips on the way, and the toy falls back among the others or down the chute - a good one never slips`() {
        var slips = 0; var back = 0; var lucky = 0; var held = 0
        for (seed in 1..60) for (off in listOf(.2f, .45f, .6f)) {
            val m = Machine(seed); val t = m.open().filter { it.x - HOME >= NEAR + 8f && it.x <= RIGHT - 8f }.maxByOrNull { it.y } ?: continue
            m.tick(false); var n = 0; while (m.x < t.x - off * t.r && n++ < 20 * TICKS) m.tick(true)
            var did = 0; n = 0; while (m.phase != LIFTING && n++ < 10 * TICKS) did = did or m.tick(false)
            if (did and GRABBED == 0) { assertTrue(did and MISSED != 0); continue }
            val firm = m.firm; val got = m.holding!!; did = m.rest()
            if (firm) { held++; assertEquals("seed $seed: a good hold slipped", 0, did and SLIPPED); continue }
            assertTrue("seed $seed: a hold that is not good slips", did and SLIPPED != 0); slips++
            m.settle(); assertTrue(m.deepest() < .6f && m.boxed()); assertEquals(COINS - 1 + m.won, m.coins); if (got in m.toys) back++ else { lucky++; assertTrue(m.won >= 1) }
            assertEquals(COUNT, m.toys.size)
        }
        assertTrue("$slips slips: $back fell back, $lucky went down the chute; $held held", slips >= 8 && back >= 3 && held >= 8)
    }

    @Test fun `a hold that is only just not good still slips before the claw is home`() {
        // A small toy alone on the floor, so far off the claw's middle that the hold is a hair under good.
        for (far in listOf(30f, 55f, 85f)) {
            val m = Machine(1); m.tick(false); var n = 0; while (m.x < far && n++ < 20 * TICKS) m.tick(true)
            m.toys.clear(); val t = Toy(2, m.x + .9f * SIZE[2] * (1f - FIRM) + .0005f, SIZE[2]); m.toys += t
            var did = 0; n = 0; while (m.phase != LIFTING && n++ < 10 * TICKS) did = did or m.tick(false)
            assertTrue(did and GRABBED != 0); assertFalse(m.firm); assertTrue("as good as a hold that is not good can be: ${m.hold(t)}", FIRM - m.hold(t) < .001f)
            var slipped = -1f; n = 0; var d = 0
            while (d and HOMED == 0 && n++ < 40 * TICKS) { d = m.tick(false); if (d and SLIPPED != 0) slipped = m.x }
            assertTrue("from $far: it slipped at $slipped", slipped >= HOME + SHORT * .5f && slipped <= HOME + SHORT + 1f)
        }
    }

    @Test fun `closing on nothing is a miss, and costs its coin`() {
        // Room is made in the pit, and the claw let down where no toy is under its middle.
        var seen = 0
        for (seed in 1..30) {
            val m = Machine(seed); m.toys.removeAll { abs(it.x - 60f) < it.r + 9f }; val left = m.toys.size; m.settle()
            val gap = (52..68).map { it.toFloat() }.firstOrNull { x -> m.toys.all { abs(it.x - x) > it.r + 1f } } ?: continue
            val did = m.go(gap); assertTrue(did and DROPPED != 0 && did and TOUCHED != 0); assertTrue("it closes on something or on nothing", (did and MISSED != 0) != (did and GRABBED != 0))
            // (A toy that rolled into the room made, while the claw was on its way, may be taken: that is no miss.)
            if (did and GRABBED != 0) continue
            seen++; assertNull(m.holding); assertEquals(COINS - 1, m.coins); assertEquals(0, m.won); assertEquals(left, m.toys.size)
            m.settle(); assertTrue(m.deepest() < .6f && m.boxed())
        }
        assertTrue("$seen misses", seen >= 10)
    }

    @Test fun `let go over the chute's wall, the claw comes down astride it and stops with its palm on the wall`() {
        for (seed in 1..10) for (at in listOf(CHUTE - 4f, CHUTE, CHUTE + 4f)) for (empty in listOf(true, false)) {
            val m = Machine(seed); m.tick(false); var n = 0; while (m.x < at && n++ < 20 * TICKS) m.tick(true)
            // (With the pit emptied nothing else can stop it first. With the toys in it, one under a tip may: then it stops higher, never lower.)
            if (empty) m.toys.clear()
            var d = 0; n = 0; while (d and TOUCHED == 0 && n++ < 10 * TICKS) d = m.tick(false)
            assertTrue(d and TOUCHED != 0)
            if (empty) assertEquals("seed $seed at $at", WALL + THICK - PALM, m.y, DOWN / TICKS + .01f) else assertTrue("seed $seed at $at: ${m.y}", m.y >= WALL + THICK - PALM - DOWN / TICKS - .01f)
            val did = m.rest(); assertTrue((did and MISSED != 0) != (did and GRABBED != 0)); if (empty) assertTrue(did and MISSED != 0)
            m.settle(); assertEquals(COINS - 1 + m.won, m.coins)
        }
        // Beside the wall it goes on down, to the floor of the chute.
        val m = Machine(1); m.tick(false); var n = 0; while (m.x < CHUTE - THICK - HAND - 1f && n++ < 20 * TICKS) m.tick(true)
        m.toys.clear(); var d = 0; n = 0; while (d and TOUCHED == 0 && n++ < 10 * TICKS) d = m.tick(false)
        assertEquals(1f, m.y, DOWN / TICKS + .01f)
    }

    @Test fun `whatever is done, the toys stay in the box and out of each other, their number comes back to nine, and the coins add up`() {
        for (seed in 1..12) {
            val m = Machine(seed); val chance = Random(seed); var tries = 0; var spent = 0; var deep = 0f
            while (!m.ended && tries++ < 60) {
                m.tick(false); val to = HOME + chance.nextFloat() * (RIGHT - HOME); var n = 0; while (m.x < to && n++ < 20 * TICKS) { m.tick(true); assertTrue(m.boxed(1.5f)) }
                if (m.x - HOME >= NEAR) spent++
                n = 0; var d = 0
                while (d and HOMED == 0 && n++ < 40 * TICKS) { d = m.tick(false); assertTrue("seed $seed try $tries: out of the box", m.boxed(1.5f)); assertTrue(m.toys.size in COUNT - 3..COUNT); deep = maxOf(deep, m.deepest()) }
                assertTrue("seed $seed try $tries: the claw came home", d and HOMED != 0)
                m.settle(); assertTrue("seed $seed try $tries: ${m.deepest()}", m.deepest() < .7f); assertEquals(COUNT, m.toys.size)
                assertEquals("seed $seed try $tries", COINS - spent + m.won, m.coins); assertEquals(m.won, m.counts.sum())
            }
            assertTrue("seed $seed: as much as $deep in each other while moving", deep < 3f)
        }
    }

    @Test fun `a run ends when the coins are spent and everything has come to rest - then the claw does not go`() {
        val m = Machine(3); var tries = 0; var over = 0
        while (!m.ended && tries++ < 200) {
            // (Dropped on the pit's far end every time: mostly misses.)
            m.tick(false); var n = 0; while (m.x < RIGHT && n++ < 20 * TICKS) m.tick(true)
            n = 0; while (n++ < 30 * TICKS) { val d = m.tick(false); if (d and OVER != 0) over++; if (m.phase == IDLE && (m.coins > 0 || m.ended)) break }
        }
        assertTrue(m.ended); assertEquals(1, over); assertEquals(0, m.coins); assertEquals(tries, COINS + m.won); assertEquals(m.won, m.counts.sum())
        m.tick(false); repeat(TICKS) { assertEquals(0, m.tick(true)) }; assertEquals(IDLE, m.phase); assertEquals(HOME, m.x, 0f)
        // Not before everything lies still: played with care or anywhere, with toys slipping and falling back, the end is said only when the claw is home, the pit is full again and nothing moves.
        for (seed in 1..12) for (care in listOf(true, false)) {
            val g = Machine(seed); val chance = Random(seed); var n = 0; var said = 0
            fun step(pressed: Boolean): Int {
                val d = g.tick(pressed)
                if (d and OVER != 0) { said++; assertEquals(IDLE, g.phase); assertEquals(COUNT, g.toys.size); assertTrue("seed $seed: something still moves", g.toys.all { it.vx == 0f && it.vy == 0f && !it.held }); assertTrue(g.calm > TICKS / 2); assertEquals(0, g.coins) }
                return d
            }
            while (!g.ended && n++ < 60) {
                repeat(TICKS / 4) { step(false) }; var k = 0; while (g.calm < TICKS && !g.ended && k++ < 20 * TICKS) step(false)
                if (g.ended) break
                val to = if (care) (g.open().filter { it.x - HOME >= NEAR && it.x <= RIGHT }.maxByOrNull { it.y }?.let { it.x - .5f * it.r } ?: 60f) else HOME + NEAR + chance.nextFloat() * (RIGHT - HOME - NEAR)
                step(false); k = 0; while (g.x < to && k++ < 20 * TICKS) step(true)
                k = 0; while (k++ < 40 * TICKS) { val d = step(false); if (g.ended || d and HOMED != 0) break }
            }
            assertTrue("seed $seed", g.ended); assertEquals("seed $seed", 1, said)
        }
    }

    @Test fun `a player who lets go over the middle of the best toy to be had wins far more often than one who lets go anywhere`() {
        fun play(seed: Int, aimed: Boolean): Pair<Int, Int> {
            val m = Machine(seed); val chance = Random(seed * 31); var tries = 0
            while (!m.ended && tries < 40) {
                m.settle(); if (m.ended) break
                val best = m.open().filter { it.x - HOME >= NEAR && it.x <= RIGHT }.maxByOrNull { t -> FIT / maxOf(FIT, t.r) + t.y / 100f }
                val to = if (aimed && best != null) best.x else HOME + NEAR + chance.nextFloat() * (RIGHT - HOME - NEAR)
                m.go(to); tries++
            }
            m.settle(); return m.won to tries
        }
        var aimed = 0; var aimedTries = 0; var any = 0; var anyTries = 0
        for (seed in 1..12) { play(seed, true).let { aimed += it.first; aimedTries += it.second }; play(seed, false).let { any += it.first; anyTries += it.second } }
        val a = aimed.toFloat() / aimedTries; val b = any.toFloat() / anyTries
        assertTrue("aimed $aimed of $aimedTries, anywhere $any of $anyTries", a >= .4f && b <= .3f && a > b * 2)
    }

    @Test fun `the most toys in a run and every toy ever won are kept, and a wrong save is not read`() {
        val best = Best(); assertEquals("1;0;0;0,0,0,0,0,0,0,0,0,0,0,0", best.log); assertEquals(0, best.kinds)
        // Toys are kept as they are won, before the run has ended.
        best.keep(3); best.keep(3); best.keep(11); assertEquals(2, best.kinds); assertEquals("1;0;0;0,0,0,2,0,0,0,0,0,0,0,1", best.log); assertEquals(best.log, Best(best.log).log)
        assertFalse("a first run beats nothing", best.note(3)); assertEquals("1;3;1;0,0,0,2,0,0,0,0,0,0,0,1", best.log)
        val again = Best(best.log); assertEquals(best.log, again.log); again.keep(0); assertFalse(again.note(1)); assertEquals(3, again.most); assertEquals(2, again.runs)
        repeat(4) { again.keep(5) }; assertFalse("as many is not more", again.note(3)); assertTrue(again.note(4)); assertEquals("1;4;4;1,0,0,2,0,4,0,0,0,0,0,1", again.log); assertEquals(4, again.kinds)
        for (wrong in listOf("", "2;3;1;0,0,0,2,0,0,0,0,0,0,0,1", "1;3;1;0,0,0,2,0,0,0,0,0,0,0", "1;3;1;0,0,0,2,0,0,0,0,0,0,0,1,0", "1;x;1;0,0,0,2,0,0,0,0,0,0,0,1", "1;3;1;0,0,0,-2,0,0,0,0,0,0,0,1", "1;4;1;0,0,0,2,0,0,0,0,0,0,0,1", "1;3;0;0,0,0,2,0,0,0,0,0,0,0,1", "1;3;1;0,0,0,2,0,0,0,0,0,0,0,1;9"))
            assertEquals(wrong, "1;0;0;0,0,0,0,0,0,0,0,0,0,0,0", Best(wrong).log)
    }

    @Test fun `what is kept can be wiped, and is then as new`() {
        val best = Best(); best.keep(3); best.keep(11); best.note(2); best.wipe()
        assertEquals(Best().log, best.log); assertEquals(0, best.kinds); assertEquals(0, best.most); assertEquals(0, best.runs)
        best.keep(1); assertFalse("the first run after it beats nothing", best.note(1)); assertEquals(best.log, Best(best.log).log)
    }

    @Test fun `a run is begun once the claw has set off, and stays so while a coin is spent or a toy won`() {
        val m = Machine(7); assertFalse(m.begun); m.tick(false); assertFalse(m.begun); m.tick(true); assertTrue(m.begun)
        // Called home without a try, the machine is as it was.
        var n = 0; while (m.tick(false) and HOMED == 0 && n++ < 10 * TICKS) Unit; assertEquals(COINS, m.coins); assertFalse(m.begun)
        m.tick(false); val to = m.aim()!!.x; n = 0; while (m.x < to && n++ < 20 * TICKS) m.tick(true); n = 0; while (m.tick(false) and HOMED == 0 && n++ < 40 * TICKS) Unit; assertTrue(m.begun)
    }

    @Test fun `the toy aimed at lies free and within the claw's reach`() {
        for (seed in 1..20) {
            val m = Machine(seed); val t = m.aim() ?: continue
            assertTrue("seed $seed: ${t.x}", t.x - HOME >= NEAR && t.x <= RIGHT); assertTrue("seed $seed", m.toys.none { it !== t && it.y > t.y && kotlin.math.abs(it.x - t.x) < SPREAD + it.r })
        }
    }

    @Test fun `a full-screen ad comes after the first two games, and not again for a while`() {
        val b = Breaks(); assertFalse(b.due(0)); b.finished(); assertFalse(b.due(500)); b.finished(); assertTrue(b.due(500)); b.shown(500); b.finished()
        assertFalse(b.due(501)); assertFalse(b.due(649)); assertTrue(b.due(650))
    }
}
