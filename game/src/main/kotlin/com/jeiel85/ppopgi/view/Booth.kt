package com.jeiel85.ppopgi.view

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import com.jeiel85.ppopgi.core.Event
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Phase
import com.jeiel85.ppopgi.core.Rules
import com.jeiel85.ppopgi.core.Run
import com.jeiel85.ppopgi.core.Toy
import com.jeiel85.ppopgi.core.Trick
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Told when a toy came out; says whether it was the first of its kind ever. */
fun interface Diary { fun out(toy: Toy): Boolean }

/** The machine as it is seen, heard and felt: the glass with the toys and the claw, the board above it, the front with the tray below, and the owner. All lengths are those of `ui`. */
class Booth(private val kit: Kit, private val ui: Ui, private val feel: Feel, val run: Run, private val diary: Diary) {
    private val bits = Bits(kit); private val dice = Random(4)
    var time = 0f; private set
    private var owed = 0f; private var stop = 0f; private var slow = 0f; private var shake = 0f; private var flash = 0f
    // Where the glass is: a place (x, y) of the machine is at (ox + x k, oy + y k).
    private var k = .93f; private var ox = 0f; private var oy = 0f; private var top = 0f; private var wide = 0f; private var post = 0f
    /** How large the things on the front are: tall screens have more room there. */
    private var u = 1f
    private fun gx(x: Float) = ox + x * k
    private fun gy(y: Float) = oy + y * k

    /** A toy on its way out of the chute to its place in the tray. */
    private class Flyer(val toy: Toy, val n: Int, val news: Boolean) { var age = 0f; var landed = false; var turn = toy.turn }
    private val tray = ArrayList<Flyer>()
    /** A handful being counted. */
    private var count: Event.Count? = null; private var counted = 0f; private var sum = 0; private var popped = 0f
    /** What the board shows, and what it is on its way to. */
    private var shown = 0f; private var known = 0; private var thump = 0f
    /** The owner looks in from the side: how, what they say, for how long. */
    private var pose = 0; private var says = ""; private var under = ""; private var stay = 0f; private var there = 0f
    private var idle = 0f; private var ratchet = 0f; private var creak = 0f; private var lamps = 0f; private var party = 0f
    private val falls = HashMap<Toy, Float>(); private val soft = HashMap<Toy, Float>()
    private var over = false
    /** Seconds since the round was made or lost and everything had been counted. */
    var done = 0f; private set
    /** Whether the player has played before: then nothing is explained. */
    var taught = true
    private var grabs = 0

    init { if (run.trick == Trick.NONE) hello() }
    /** Three more grabs in a round that seemed lost. */
    fun more() { over = false; done = 0f; stay = 0f }
    /** A round begins: the owner says what is to be made. */
    fun hello() { known = 0; shown = 0f; done = 0f; over = false; tray.clear(); count = null; if (run.trick != Trick.NONE) visit(5, Words.name(run.trick), Words.effect(run.trick), 2.6f) else if (run.round > 1) visit(0, "${run.round}판", "목표 %,d점".format(run.target), 1.6f) }
    /** A run that was gone on with: nothing is said again, and what had been made stands on the board at once. */
    fun back() { known = run.made; shown = run.made.toFloat(); stay = 0f; over = run.phase == Phase.CLEARED || run.lost; done = if (over) .5f else 0f }
    private fun visit(p: Int, word: String, small: String, long: Float) { pose = p; says = word; under = small; stay = long; feel.sound("visit", .5f, if (p == 5) .8f else 1.1f) }

    fun point(x: Float) { idle = 0f; run.point((x - ox) / k) }
    fun let() { if (run.let()) grabs++ }

    private fun lay() {
        val head = 2.95f; k = min(.93f, (ui.high - head - 3.75f - ui.low) / GLASS); wide = 10 * k; ox = (ui.w - wide) / 2; top = ui.high - head; oy = top - GLASS * k; post = min(1.5f, (ui.w - wide) / 2); u = ((oy - ui.low - .1f) / 3.85f).coerceIn(.9f, 1.32f)
    }

    fun step(dt: Float) {
        lay(); time += dt; if (stop > 0f) stop -= dt else { owed = min(owed + dt * if (slow > 0f) { slow -= dt; .42f } else 1f, .07f) }
        while (owed >= Rules.STEP) { owed -= Rules.STEP; run.step(); hear() }
        val still = if (stop > 0f) 0f else dt; bits.step(still); shake = max(0f, shake - dt * (1.2f + shake * 3f)); flash = max(0f, flash - dt * 2.4f); thump = max(0f, thump - dt * 3.5f); popped = max(0f, popped - dt * 5f); party = max(0f, party - dt); lamps += dt * if (party > 0f) 14f else if (run.phase == Phase.CARRY) 6f else 1.6f
        // Toys that come down hard are heard, and give a little.
        for (t in run.pile.toys) { val was = falls[t] ?: 0f; val v = t.vy; if (was < -4.5f && v > was + 3.5f) { feel.sound("thump", min(.5f, -was * .03f), 1.35f - t.r * .5f); soft[t] = min(.22f, -was * .014f) }; falls[t] = v; soft[t]?.let { if (it > .004f) soft[t] = it * (1 - min(1f, dt * 9f)) else soft.remove(t) } }
        if (falls.size > run.pile.toys.size + 20) { falls.keys.retainAll(run.pile.toys.toSet()); soft.keys.retainAll(run.pile.toys.toSet()) }
        val c = run.claw; ratchet += abs(c.v) * dt; if (ratchet > .5f) { ratchet = 0f; feel.sound("tick", .12f, .7f + dice.nextFloat() * .1f) }
        if (run.phase == Phase.CARRY && run.strain > 0f) { creak -= dt; if (creak <= 0f) { creak = .3f; feel.sound("creak", .5f, .85f + min(.5f, run.strain * .3f)); feel.knock(18, .35f) } } else creak = 0f
        stay -= dt; there += ((if (stay > 0f) 1f else 0f) - there) * min(1f, dt * 9f)
        if (run.phase == Phase.AIM) { idle += dt; if (idle > 14f && stay <= 0f) { idle = 4f; visit(4, "", "", 5f) } } else idle = 0f
        tally(dt)
        if (over && count == null && tray.isEmpty()) { if (done == 0f) { if (run.lost) { feel.sound("lost"); visit(2, "", "", 9f) } else { feel.sound("clear"); party = 3f; bits.strips(ui.w / 2, oy + 2f, 46, 4f, 15f) } }; done += dt }
    }

    /** The toys hop into the tray one after another, are added up, and the number goes up to the board. */
    private fun tally(dt: Float) {
        for (f in tray) { f.age += dt; if (!f.landed && f.age > .34f) { f.landed = true; popped = 1f; val v = run.worth(listOf(f.toy)).first; sum += v; feel.sound("note", .5f, step(f.n)); feel.knock(12, .4f); val (x, y) = seat(f.n, tray.size); bits.word("+$v", x, y + .85f, .5f, if (f.toy.gold) Ink.MUSTARD else Ink.PAPER, .7f); if (f.news) bits.word("새 인형", x, y + 1.4f, .42f, Ink.MUSTARD, 1.1f) } }
        val e = count ?: return; if (tray.any { !it.landed }) return
        val was = counted; counted += dt; fun at(t: Float) = was < t && counted >= t
        if (e.toys.isEmpty()) { if (at(.01f)) { feel.sound("empty", .7f); if (stay <= 0f && dice.nextInt(3) == 0) visit(2, "", "", 1.4f) }; if (counted > .55f) { count = null; tray.clear() }; return }
        if (at(.16f)) { sum = e.sum; popped = 1f; feel.sound("tick", .8f, 1.3f) }
        if (at(.42f)) {
            val big = e.toys.size > 1 && e.total * 2 >= run.target || e.times >= 12; popped = 1f; feel.sound(if (big) "jackpot" else "total", .9f, 1f); feel.knock(if (big) 160 else 40, if (big) 1f else .6f); bits.sparks(sumX(), ty(), if (big) 26 else 10, if (big) 11f else 6f, Ink.MUSTARD, 1.2f)
            if (big) { shake = max(shake, .5f); flash = .5f; party = 2.2f; bits.strips(ui.w / 2, oy + 3f, 30, 3.6f, 14f); bits.word(commas(e.total), ui.w / 2, gy(7.6f), 1.9f, Ink.MUSTARD, 1.3f); visit(3, "", "", 1.4f) }
            if (e.pairs > 0) bits.word("같은 인형 ${e.pairs + 1}", ui.w / 2, gy(6.2f), .55f, Ink.PAPER, 1.2f)
        }
        if (at(1.05f)) { known += e.total; thump = 1f; feel.sound("tick", .7f, 1.6f) }
        if (counted > 1.25f) { count = null; tray.clear(); sum = 0 }
        shown += (known - shown) * min(1f, dt * 9f)
    }
    /** The steps of a scale, higher with every toy. */
    private fun step(n: Int): Float { val steps = intArrayOf(0, 2, 4, 7, 9); val i = (n - 1).coerceIn(0, 14); return Math.pow(2.0, (steps[i % 5] + 12 * (i / 5)) / 12.0).toFloat() * .75f }

    /** Whoever else wants to know what happens (the goals). */
    var seen: (Event) -> Unit = {}
    private fun hear() {
        if (run.events.isEmpty()) return
        val all = ArrayList(run.events); run.events.clear(); val c = run.claw; all.forEach(seen)
        for (e in all) when (e) {
            is Event.Down -> { feel.sound("down", .6f); feel.knock(10, .3f) }
            is Event.Closed -> { feel.sound("clamp", .8f, if (e.n > 0) 1f else 1.2f); feel.knock(35, .8f); shake = max(shake, .12f); if (e.n >= 3) slow = .3f; bits.tufts(gx(c.wx(0f, -1.4f)), gy(c.wy(0f, -1.4f)), 6, 3f, Ink.CREAM) }
            is Event.Slip -> { feel.sound("slip", .7f, 1.2f - e.toy.r * .3f); feel.knock(25, .6f); bits.tufts(gx(e.toy.x), gy(e.toy.y), 7, 3.4f, Ink.CREAM, 1.2f) }
            is Event.Out -> { if (tray.isEmpty() || count != null) { count = null; tray.clear(); sum = 0 }; tray += Flyer(e.toy, e.n, diary.out(e.toy)); feel.sound("slip", .3f, .6f) }
            is Event.Count -> { count = e; counted = 0f }
            is Event.Bang -> { feel.sound("bang", .9f); shake = max(shake, .5f); feel.knock(70, 1f) }
            is Event.Cleared, is Event.Lost -> over = true
        }
    }

    // ---- What is seen
    fun draw() {
        lay(); val s = shake * shake * .5f; val jx = sin(time * 71f) * s; val jy = sin(time * 93f) * s; ox += jx; oy += jy
        room(); glass(); board(); front(); owner(); bits.draw(); bits.words(ui.px)
        if (flash > 0f) kit.box(0f, 0f, ui.w, ui.h, Ink.CREAM, flash * .25f)
    }
    private fun room() {
        val p = kit.picture("room"); val z = max(ui.w / p.regionWidth, ui.h / p.regionHeight); kit.draw(p, ui.w / 2, ui.h / 2, p.regionWidth * z, p.regionHeight * z)
    }
    private fun glass() {
        val b = kit.picture("back"); val h = GLASS * k; val z = max(wide / b.regionWidth, h / b.regionHeight); kit.batch.flush()
        kit.draw(b, ox + wide / 2, oy + h - b.regionHeight * z / 2, b.regionWidth * z, b.regionHeight * z)
        // The chute is dark, and so is the bottom of the box.
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .75f); kit.batch.draw(kit.fade, ox, gy(run.pile.wall + 1.5f), Rules.CHUTE * k, -(run.pile.wall + 1.5f) * k); kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .4f); kit.batch.draw(kit.fade, ox, gy(4f), wide, -4f * k)
        aim(); val c = run.claw
        // The trolley and its rope hang behind the toys that lie before it; the claw is among them.
        val rail = gy(Rules.RAIL + .2f); kit.box(ox, rail - .07f, wide, .2f, Ink.NIGHT, .5f); kit.box(ox, rail, wide, .17f, BRASS); kit.box(ox, rail + .10f, wide, .04f, Ink.CREAM, .5f)
        for (t in run.pile.toys) kit.draw(kit.soft, gx(t.x) + .08f, gy(t.y) - .12f, t.r * k * 2.9f, t.r * k * 2.9f, 0f, Ink.NIGHT, .55f)
        for (t in run.pile.toys) if (!t.held) toy(t, gx(t.x), gy(t.y), t.r * k, t.turn, soft[t] ?: 0f)
        wall(); val hx = gx(c.bx); val hy = gy(c.by); val tx = gx(c.x)
        kit.line(tx, rail, hx, hy + .3f * k, .13f, Ink.NIGHT); kit.line(tx - .015f, rail, hx - .015f, hy + .3f * k, .05f, WIRE)
        ui.fit("trolley", tx, rail + .12f, 1.7f * k, 1.1f * k)
        val tremble = if (run.strain > 0f) sin(time * 60f) * min(.05f, run.strain * .03f) else 0f
        for (m in floatArrayOf(-1f, 1f)) kit.limb(kit.picture("arm"), gx(c.wx(m * .2f, -.02f)), gy(c.wy(m * .2f, -.02f)), gx(c.wx(m * c.elbowX, c.elbowY)) + tremble, gy(c.wy(m * c.elbowX, c.elbowY)), .34f * k * c.scale, .10f * k)
        for (t in run.pile.toys) if (t.held) toy(t, gx(t.x), gy(t.y), t.r * k, t.turn, soft[t] ?: 0f)
        for (m in floatArrayOf(-1f, 1f)) kit.limb(kit.picture("finger"), gx(c.wx(m * c.elbowX, c.elbowY)) + tremble, gy(c.wy(m * c.elbowX, c.elbowY)), gx(c.wx(m * c.tipX, c.tipY)) + tremble, gy(c.wy(m * c.tipX, c.tipY)), .62f * k * c.scale, .10f * k, m < 0f)
        val hub = kit.picture("hub"); val hw = 1.05f * k * c.scale; kit.draw(hub, hx, hy + .06f * k, hw, hw * hub.regionHeight / hub.regionWidth, c.angle * MathUtils.radiansToDegrees)
        gauge(tx, rail)
        // The glass itself: two streaks of light, darker towards its edges.
        for ((x, w) in arrayOf(.16f to .55f, .26f to .18f)) kit.draw(kit.dot, ox + wide * x + 1.2f, oy + h * .55f, w, h * 1.15f, -14f, Ink.PAPER, .045f)
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .7f); kit.batch.draw(kit.fade, ox, top - 1.5f, wide, 1.6f)
        if (there > .1f) return
        if (run.phase == Phase.AIM && !taught && grabs < 2) hint(if (grabs == 0) "누른 채 움직이고, 떼면 내려가요" else "여럿을 한꺼번에 뽑으면 점수가 곱해져요")
        else if (run.phase == Phase.CARRY && !taught && grabs == 1 && run.load > 0f) hint("무거우면 가는 길에 놓쳐요")
    }
    private fun hint(s: String) { val y = gy(7f); ui.panel(ui.w / 2, y, min(8.6f, wide - .5f), 1.15f, Ink.CREAM); ui.words(s, ui.w / 2, y, .44f, Ink.DARK, within = wide - 1.5f) }

    fun toy(t: Toy, x: Float, y: Float, r: Float, turn: Float, give: Float = 0f) {
        val p = kit.picture(if (t.gold) "gold${t.kind.ordinal}" else "toy${t.kind.ordinal}"); val z = r * 2.36f / ((p.regionWidth + p.regionHeight) * .5f); kit.draw(p, x, y - r * give * .6f, p.regionWidth * z * (1 + give), p.regionHeight * z * (1 - give), turn)
        if (t.gold && (time * 1.3f + t.r * 9f) % 1.7f < .35f) kit.draw(kit.soft, x + r * .4f, y + r * .45f, r * .9f, r * .9f, 0f, Ink.PAPER, .8f)
    }
    private fun wall() {
        val p = kit.picture("bar"); val h = run.pile.wall * k + .1f; val w = .44f * k; val x = gx(Rules.CHUTE)
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .5f); kit.batch.draw(p, x - h / 2 + .08f, oy + h / 2 - w / 2 - .06f, h / 2, w / 2, h, w, 1f, 1f, 90f)
        kit.batch.setColor(Ink.BRICK); kit.batch.draw(p, x - h / 2, oy + h / 2 - w / 2, h / 2, w / 2, h, w, 1f, 1f, 90f); kit.draw(kit.disc, x, oy + h, w * 1.2f, w * 1.2f, 0f, Ink.MUSTARD)
    }
    /** Where the claw would come down: a line of stitches, and how wide it opens. */
    private fun aim() {
        if (run.phase != Phase.AIM) return
        val c = run.claw; val no = c.x < Rules.CHUTE + .5f; val foot = if (no) 0f else run.pile.top(c.bx); var y = c.by - 2f * c.scale; val col = if (no) Ink.RUST else Ink.PAPER; val run = (time * 1.6f) % .5f; y -= run
        while (y > foot + .1f) { kit.box(gx(c.bx) - .035f, gy(y) - .2f * k, .07f, .24f * k, col, .5f); y -= .5f }
        val r = 1.3f * c.scale * k; for (m in intArrayOf(-1, 1)) { kit.box(gx(c.bx) + m * r - .035f, gy(foot) - .1f, .07f, .42f, col, .6f) }; kit.box(gx(c.bx) - r, gy(foot) - .1f, 2 * r, .05f, col, .35f)
    }
    /** How much the claw still holds, and how heavy its load is. */
    private fun gauge(x: Float, y: Float) {
        if (run.phase != Phase.CARRY || run.load <= 0f) return
        val w = 2.5f; val h = .26f; val full = run.grip; val cx = x.coerceIn(ox + w / 2 + .3f, ox + wide - w / 2 - .3f); val b = y - .85f; val bad = run.strain > 0f; val j = if (bad) sin(time * 50f) * .04f else 0f
        kit.draw(kit.picture("bar"), cx + j, b, w + .3f, h + .3f, 0f, Ink.NIGHT, .9f); kit.box(cx - w / 2 + j, b - h / 2, w, h, Ink.WOOL, .35f); kit.box(cx - w / 2 + j, b - h / 2, w * min(1f, run.holds / full), h, if (bad) Ink.RUST else Ink.TEAL)
        val at = min(1.02f, run.load / full); kit.box(cx - w / 2 + w * at - .05f + j, b - h * .85f, .1f, h * 1.7f, Ink.MUSTARD)
    }

    private fun board() {
        val w = min(ui.w, wide + 2 * post) + .1f; val p = kit.picture("marquee"); val h = min(3.3f, w * p.regionHeight / p.regionWidth); val y = top + 1.42f; val c = ui.w / 2
        // The posts of the machine.
        val g = kit.picture("bar"); for (m in intArrayOf(-1, 1)) { val x = c + m * (wide / 2 + post / 2); kit.batch.setColor(Ink.BRICK); kit.batch.draw(g, x - GLASS * k / 2, oy + GLASS * k / 2 - (post + .1f) / 2, GLASS * k / 2, (post + .1f) / 2, GLASS * k + .4f, post + .1f, 1f, 1f, 90f); kit.box(c + m * (wide / 2) - .04f, oy, .08f, GLASS * k, BRASS) }
        if (top + 2.9f < ui.h) kit.box(c - w / 2, top + 2.7f, w, ui.h - top - 2.7f, Ink.NIGHT)
        kit.draw(p, c, y, w, h)
        val made = (shown + .5f).toInt(); val pop = 1 + .22f * thump; val left = c - w * .40f; ui.words("${run.round}판", left, y - (if (run.trick != Trick.NONE) .06f else .3f), .46f, Ink.MUSTARD, Align.left); if (run.trick != Trick.NONE) ui.words(Words.name(run.trick), left, y - .56f, .33f, Ink.PAPER, Align.left, within = 1.9f)
        val a = ui.title(commas(made), c - .1f, y - .28f, .92f * pop, if (made >= run.target) Ink.MUSTARD else Ink.PAPER, Align.center, within = 3.4f); ui.words("/ %,d".format(run.target), c + a / 2 + .12f, y - .4f, .44f, Ink.WOOL, Align.left)
        val bw = w * .74f; val f = min(1f, shown / run.target); kit.box(c - bw / 2, y - 1.02f, bw, .2f, Ink.NIGHT); kit.box(c - bw / 2, y - 1.02f, bw * f, .2f, if (f >= 1f) Ink.MUSTARD else Ink.TEAL)
        // Bulbs under the board, one after another.
        val n = 11; for (i in 0 until n) { val x = c + (i - (n - 1) / 2f) * w * .086f; val on = if (party > 0f) (lamps.toInt() + i) % 2 == 0 else (lamps.toInt() + i) % 4 != 0; val ly = top + .08f; if (on) kit.draw(kit.soft, x, ly, 1.1f, 1.1f, 0f, Ink.MUSTARD, .55f); ui.fit("lamp", x, ly, .36f, .36f, if (on) Color.WHITE else DIM) }
    }

    private fun seat(n: Int, of: Int): Pair<Float, Float> { return trayX() + .8f * u + (n - 1) * gap(of) to ty() }
    /** How far apart the toys lie in the tray: with many of them, closer and smaller. */
    private fun gap(of: Int) = min(1.05f * u, (if (of < 4) sumX() - 1.75f - trayX() - .8f * u else wide * .19f) / max(1, of - 1))
    private fun trayX() = max(ox + Rules.CHUTE * k + .45f, ui.w / 2 - frontW() / 2 + frontW() * .395f)
    private fun frontW() = min(ui.w, wide + 2 * post) + .1f
    /** How far everything on the front lies below its upper edge, to come to lie in the sunk panel of the picture, as far as there is room for it. */
    private fun sunk() = min(frontW() * .115f, max(0f, oy - ui.low * .5f - 3.8f * u))
    private fun sumX() = ox + wide - wide * .19f
    private fun ty() = oy - .98f * u - sunk()
    private fun front() {
        val w = min(ui.w, wide + 2 * post) + .1f; val c = ui.w / 2; val p = kit.picture("front"); val z = w / p.regionWidth; kit.draw(p, c, oy - p.regionHeight * z / 2, w, p.regionHeight * z); if (oy > p.regionHeight * z) kit.box(c - w / 2, 0f, w, oy - p.regionHeight * z + .05f, Ink.DARK)
        // The tray: what came out, what it is worth, how often.
        val tx = trayX(); val tw = ox + wide - .1f - tx; kit.draw(kit.picture("bar"), tx + tw / 2, ty(), tw, 1.6f * u, 0f, Ink.NIGHT, .92f)
        val e = count; val landed = tray.count { it.landed }
        for (f in tray) { val (sx, sy) = seat(f.n, tray.size); val t = min(1f, f.age / .34f); val fx = gx(Rules.CHUTE * .5f); val fy = oy - 2.2f; val leave = if (e != null && counted > 1.0f) (counted - 1f) * 5f else 0f; val r = min(u * min(.6f, .40f + f.toy.r * .25f), .36f + gap(tray.size) * .28f)
            toy(f.toy, MathUtils.lerp(fx, sx, t), MathUtils.lerp(fy, sy, t) + sin(t * MathUtils.PI) * 1.5f - leave * leave, r, f.turn * (1 - t), if (f.landed) max(0f, .3f - (f.age - .34f) * 1.6f) else 0f) }
        if (landed > 0 && !(e != null && counted > 1.05f)) {
            val pop = 1 + .28f * popped
            if (e != null && counted > .42f) { val up = Interpolation.pow2In.apply(((counted - .75f) / .3f).coerceIn(0f, 1f)); ui.title(commas(e.total), MathUtils.lerp(sumX(), ui.w / 2, up), MathUtils.lerp(ty(), top + 1.14f, up), 1.05f * u * pop, Ink.MUSTARD, within = 3f) }
            else { ui.title("$sum", sumX() - .28f, ty(), .72f * u * (if (e == null) pop else 1f), Ink.PAPER, Align.right, within = 1.5f); if (e != null && counted > .16f) ui.title("× ${e.times}", sumX() - .08f, ty(), .72f * u * pop, Ink.EMBER, Align.left, within = 1.6f) }
        } else if (e != null && e.toys.isEmpty()) ui.words("빈손", tx + tw / 2, ty(), .52f, Ink.WOOL)
        // What is built in, and how many grabs and tickets are left.
        val some = Part.entries.filter { run[it] > 0 }; val y = oy - 2.36f * u - sunk(); val gap = min(1.08f, tw / Rules.SLOTS)
        for (i in 0 until Rules.SLOTS) { val x = tx + gap * (i + .5f); kit.draw(kit.picture("slab"), x, y, gap * .92f, gap * .92f * min(1.1f, u), 0f, Ink.NIGHT, .55f); some.getOrNull(i)?.let { q -> ui.fit("part${q.ordinal}", x, y, gap * .8f, gap * .8f); if (run[q] > 1) { kit.draw(kit.disc, x + gap * .3f, y - gap * .3f, .36f, .36f, 0f, Ink.RUST); ui.title("${run[q]}", x + gap * .3f, y - gap * .3f, .27f) } } }
        val g = oy - 3.38f * u - sunk(); val most = max(run.grabs, Rules.GRABS); val next = min(.62f * u, (tw - 2f) / most); for (i in 0 until most) ui.fit("token", tx + .35f * u + i * next, g, .57f * u, .57f * u, if (i < run.grabs) Color.WHITE else GONE, if (i < run.grabs) 1f else .45f)
        kit.draw(kit.picture("bar"), ox + wide - 1.02f, g, 1.75f, .78f, 0f, Ink.NIGHT, .6f); ui.fit("ticket", ox + wide - 1.4f, g, .75f, .6f); ui.title("${run.tickets}", ox + wide - .85f, g, .5f, Ink.CREAM, Align.left)
    }

    /** The owner leans in from the right, before the glass. */
    private fun owner() {
        if (there < .02f) return
        val p = kit.picture("owner$pose"); val h = 3.5f; val z = h / kit.picture("owner0").regionHeight; val w = p.regionWidth * z; val x = ox + wide - w * .42f + (1 - there) * (w + .5f); val y = gy(5.4f) + p.regionHeight * z / 2 + sin(time * 2.2f) * .04f; kit.draw(p, x, y, w, p.regionHeight * z, -3f)
        if (says.isNotEmpty()) { val cx = ox + wide * .36f; val cy = gy(8.6f); val a = there; kit.draw(kit.picture("bar"), cx + .07f, cy - .1f, 5.6f * a, 1.9f * a, 0f, Ink.NIGHT, .6f); kit.draw(kit.picture("bar"), cx, cy, 5.6f * a, 1.9f * a, 0f, Ink.CREAM); if (a > .7f) { ui.title(says, cx, cy + .34f, .68f, if (pose == 5) Ink.RUST else Ink.DARK, within = 4.8f); ui.words(under, cx, cy - .42f, .42f, Ink.DARK, within = 4.9f) } }
    }

    private companion object {
        /** How high the glass is, from the floor to the board. */
        const val GLASS = 12.7f
        val BRASS: Color = Color.valueOf("B98A3E"); val WIRE: Color = Color.valueOf("8B8178"); val DIM: Color = Color.valueOf("7A6258"); val GONE: Color = Color.valueOf("4A3A3A")
    }
}
