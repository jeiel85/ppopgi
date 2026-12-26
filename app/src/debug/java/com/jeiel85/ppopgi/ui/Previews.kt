package com.jeiel85.ppopgi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.ppopgi.R
import com.jeiel85.ppopgi.core.*
import com.jeiel85.ppopgi.shop.*

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nobody moves in any of them. */
private object Mute : Sounds { override fun motor(pitch: Float) {}; override fun coin() {}; override fun clack() {}; override fun got() {}; override fun missed() {}; override fun slipped() {}; override fun won() {}; override fun end() {} }

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nothing moves by itself in any of them. */
@Composable
private fun Screen(at: () -> Machine, best: (Machine) -> String = { "" }, open: String = "", down: Boolean = false, record: Boolean = false) {
    MaterialTheme(lightColorScheme(primary = PLUM, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
        val m = remember { at() }
        Arcade(remember { Pit(m).also { it.fresh = record } }, remember { Best(best(m)) }, Mute, true, {}, {}, open = open, down = down, frozen = true)
    }
}

/** Holds the button until the claw is over a place, lets go, and goes on until something is so (or the claw is home again). */
private fun go(m: Machine, to: Float, until: (Machine) -> Boolean = { false }): Machine {
    m.tick(false); var n = 0; while (m.x < to && n++ < 20 * TICKS) m.tick(true)
    n = 0; while (n++ < 40 * TICKS && !until(m)) if (m.tick(false) and HOMED != 0) break
    return m
}
private fun rest(m: Machine): Machine { var n = 0; repeat(TICKS / 4) { m.tick(false) }; while (m.calm < TICKS && n++ < 20 * TICKS) m.tick(false); return m }
/** A run played with care until so many toys are won (or the coins are spent). */
private fun played(seed: Int, toys: Int): Machine { val m = Machine(seed); var n = 0; while (!m.ended && m.won < toys && n++ < 60) { rest(m); go(m, m.aim()?.x ?: 60f) }; return rest(m) }
/** A run played to its end: with care for a while, then anywhere. */
private fun ended(seed: Int, care: Int): Machine { val m = played(seed, care); var n = 0; while (!m.ended && n++ < 60) { go(m, RIGHT); rest(m) }; return m }

@Preview(widthDp = 411, heightDp = 914) @Composable fun First() = Screen({ Machine(7) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Moving() = Screen({ Machine(7).also { m -> m.tick(false); repeat(2 * TICKS + 40) { m.tick(true) } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" }, down = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Closing() = Screen({ Machine(7).let { m -> go(m, m.aim()!!.x) { it.phase == CLOSING && it.grip > .6f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Carrying() = Screen({ Machine(7).let { m -> go(m, m.aim()!!.x) { it.phase == RETURNING && it.holding != null && it.x < 52f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Won() = Screen({ played(7, 2) }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Over() = Screen({ ended(5, 4) }, best = { "1;${it.won};3;${it.counts.joinToString(",")}" }, record = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Paused() = Screen({ played(7, 1) }, open = "pause")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen({ Machine(7) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen({ Machine(7).let { m -> go(m, m.aim()!!.x) { it.phase == LIFTING && it.y > 40f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Screen({ played(3, 1) })

/** The screens around the machine. A shop that says what it is told to, and no ads: neither can be had where the pictures are drawn. */
@Composable
private fun Shell(first: Screen = Screen.Title, page: String = "", record: String = "1;5;7;3,1,0,2,0,1,0,4,0,0,2,1", offer: Offer = Offer.Closed(Why.NotOnSale), going: Boolean = false, ads: Ads = NoAds) {
    val shop = remember { object : Shop { override val offer = offer; override fun buy(activity: android.app.Activity) {}; override fun ask() {} } }
    MaterialTheme(lightColorScheme(primary = PLUM, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
        App(remember { Best(record) }, Mute, remember { Taste(true, true) { _, _ -> } }, shop, ads, {}, {}, "0.2.0", first = first, at = remember { if (going) played(7, 1) else Machine(7) }, page = page, frozen = true)
    }
}
/** A band where the ad would be, drawn grey. */
private object Band : Ads {
    override val on = true
    @Composable override fun Banner(modifier: Modifier) = Box(modifier.fillMaxWidth().height(58.dp).background(Color(0x66000000)), contentAlignment = Alignment.Center) { Text("광고 자리", color = Color.White, fontSize = 13.sp) }
    override fun finished() {}
    override fun between(then: () -> Unit) = then()
}
@Preview(widthDp = 411, heightDp = 914) @Composable fun Mark() = Shell(Screen.Logo)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Menu() = Shell(record = "")
@Preview(widthDp = 411, heightDp = 914) @Composable fun MenuGoing() = Shell(going = true, ads = Band)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Shelves() = Shell(page = "shelf")
@Preview(widthDp = 411, heightDp = 1500) @Composable fun HowTo() = Shell(page = "how")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Setting() = Shell(page = "settings")
@Preview(widthDp = 411, heightDp = 914) @Composable fun SettingSale() = Shell(page = "settings", record = "", offer = Offer.Open("₩2,500"))
@Preview(widthDp = 411, heightDp = 914) @Composable fun SettingOwned() = Shell(page = "settings", offer = Offer.Owned)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Credit() = Shell(page = "credits")
@Preview(widthDp = 914, heightDp = 411) @Composable fun MenuWide() = Shell(going = true, ads = Band)
@Preview(widthDp = 320, heightDp = 480) @Composable fun MenuSmall() = Shell(going = true, ads = Band)
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.6f) @Composable fun MenuLarge() = Shell(ads = Band)
@Preview(widthDp = 600, heightDp = 960) @Composable fun MenuTablet() = Shell(ads = Band)

// ---------------------------------------------------------------- the store's pictures (tools/store.sh)
private const val PHONE = "spec:width=1080px,height=1920px,dpi=420"
private const val COVER = "spec:width=1024px,height=500px,dpi=160"
/** The wide picture at the head of the store page: the machine's sign and the toys right under it, with a few more of them to either side. */
@Preview(device = COVER) @Composable fun StoreCover() = Box(Modifier.fillMaxSize().background(DARK)) {
    val picture = ImageBitmap.imageResource(R.drawable.title); val art = art()
    Canvas(Modifier.fillMaxSize()) {
        // The sign, then the picture from the toys' ears down: the air over them is left out.
        val left = 162; val u = 700f / 1024; fun rows(from: Int, to: Int, top: Int) = drawImage(picture, IntOffset(0, from), IntSize(1024, to - from), IntOffset(left, top), IntSize(700, ((to - from) * u).toInt() + 1))
        rows(0, 372, -8); rows(496, 880, -8 + (372 * u).toInt())
        for ((k, at) in listOf(Triple(4, 78f, 404f), Triple(10, 70f, 228f), Triple(5, 948f, 408f), Triple(7, 958f, 232f)).withIndex()) toy(art, at.first, at.second, at.third, 78f + k % 2 * 6f)
    }
    Box(Modifier.offset(162.dp, (-8).dp)) { Name(700.dp, null, true) }
}
@Preview(device = PHONE) @Composable fun Store1() = Shell()
@Preview(device = PHONE) @Composable fun Store2() = Screen({ Machine(7).also { m -> m.tick(false); repeat(2 * TICKS + 40) { m.tick(true) } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" }, down = true)
@Preview(device = PHONE) @Composable fun Store3() = Screen({ Machine(7).let { m -> go(m, m.aim()!!.x) { it.phase == RETURNING && it.holding != null && it.x < 52f } } }, best = { "1;3;2;1,0,2,0,0,1,0,0,0,0,1,0" })
@Preview(device = PHONE) @Composable fun Store4() = Shell(page = "shelf")
@Preview(device = PHONE) @Composable fun Store5() = Screen({ ended(5, 4) }, best = { "1;${it.won};3;${it.counts.joinToString(",")}" }, record = true)
