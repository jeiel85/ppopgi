package com.jeiel85.ppopgi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jeiel85.ppopgi.core.*
import kotlin.math.abs

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nothing moves by itself in any of them. */
@Composable
private fun Screen(at: () -> Machine, best: (Machine) -> String = { "" }, open: String = "", down: Boolean = false, record: Boolean = false) {
    val sound = remember { object : Sounds { override fun motor(pitch: Float) {}; override fun coin() {}; override fun clack() {}; override fun got() {}; override fun missed() {}; override fun slipped() {}; override fun won() {}; override fun end() {} } }
    MaterialTheme(lightColorScheme(primary = PLUM, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
        val m = remember { at() }
        Arcade(remember { Best(best(m)) }, sound, true, {}, {}, open = open, at = m, down = down, record = record, frozen = true)
    }
}

/** The toy a careful player would go for, as the rule test picks it: the one nothing lies on that the claw holds best. */
private fun pick(m: Machine) = m.toys.filter { t -> t.x - HOME >= NEAR && t.x <= RIGHT && m.toys.none { o -> o !== t && o.y > t.y && abs(o.x - t.x) < SPREAD + o.r } }.maxByOrNull { t -> FIT / maxOf(FIT, t.r) + t.y / 100f }
/** Holds the button until the claw is over a place, lets go, and goes on until something is so (or the claw is home again). */
private fun go(m: Machine, to: Float, until: (Machine) -> Boolean = { false }): Machine {
    m.tick(false); var n = 0; while (m.x < to && n++ < 20 * TICKS) m.tick(true)
    n = 0; while (n++ < 40 * TICKS && !until(m)) if (m.tick(false) and HOMED != 0) break
    return m
}
private fun rest(m: Machine): Machine { var n = 0; repeat(TICKS / 4) { m.tick(false) }; while (m.calm < TICKS && n++ < 20 * TICKS) m.tick(false); return m }
/** A run played with care until so many toys are won (or the coins are spent). */
private fun played(seed: Int, toys: Int): Machine { val m = Machine(seed); var n = 0; while (!m.ended && m.won < toys && n++ < 60) { rest(m); go(m, pick(m)?.x ?: 60f) }; return rest(m) }
/** A run played to its end: with care for a while, then anywhere. */
private fun ended(seed: Int, care: Int): Machine { val m = played(seed, care); var n = 0; while (!m.ended && n++ < 60) { go(m, RIGHT); rest(m) }; return m }

@Preview(widthDp = 411, heightDp = 914) @Composable fun First() = Screen({ Machine(7) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Moving() = Screen({ Machine(7).also { m -> m.tick(false); repeat(2 * TICKS + 40) { m.tick(true) } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" }, down = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Closing() = Screen({ Machine(7).let { m -> go(m, pick(m)!!.x) { it.phase == CLOSING && it.grip > .6f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Carrying() = Screen({ Machine(7).let { m -> go(m, pick(m)!!.x) { it.phase == RETURNING && it.holding != null && it.x < 52f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Won() = Screen({ played(7, 2) }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Over() = Screen({ ended(5, 4) }, best = { "1;${it.won};3;${it.counts.joinToString(",")}" }, record = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Shelf() = Screen({ played(7, 1) }, best = { "1;5;7;3,1,0,2,0,1,0,4,0,0,2,1" }, open = "shelf")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen({ Machine(7) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen({ Machine(7).let { m -> go(m, pick(m)!!.x) { it.phase == LIFTING && it.y > 40f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Screen({ played(3, 1) })
