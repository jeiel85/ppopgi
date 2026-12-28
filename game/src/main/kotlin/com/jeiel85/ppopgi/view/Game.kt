package com.jeiel85.ppopgi.view

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.jeiel85.ppopgi.core.Family
import com.jeiel85.ppopgi.core.Gear
import com.jeiel85.ppopgi.core.Goal
import com.jeiel85.ppopgi.core.Goals
import com.jeiel85.ppopgi.core.Kind
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Rules
import com.jeiel85.ppopgi.core.Run
import com.jeiel85.ppopgi.core.Save
import com.jeiel85.ppopgi.core.Watch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Place { LOGO, TITLE, PLAY }
/** What lies over the place. */
enum class Over { NONE, PAUSE, SHOP, LOST, RESULT, GOALS, GEAR, BOOK, SETTINGS, HOW, CREDITS, WIPE }

/** The whole game: which screen is up, what its buttons do, and what is remembered. The same on a phone and in the window that its pictures are taken from. */
class Game(private val host: Host) : ApplicationAdapter() {
    lateinit var kit: Kit; private set
    lateinit var ui: Ui; private set
    private lateinit var ears: Ears
    private lateinit var save: Save
    private lateinit var goals: Goals
    private lateinit var tasks: Tasks
    var booth: Booth? = null; private set
    var place = Place.LOGO; private set
    var over = Over.NONE; private set
    private var since = 0f
    private var opened = 0f
    /** Set where time is given by hand (pictures): the length of a frame, and a size of its own. */
    var tick = 0f
    var wide = 0
    var tall = 0
    /** A seed for the next run (0: any). */
    var seed = 0
    private var revived = false
    /** Toys that came out for the first time in this run. */
    private val news = ArrayList<Kind>()
    // What the owner has on the tray between two rounds: a part that was bought leaves its place empty.
    private val stock = ArrayList<Part?>(); private var stocked = 0; private var rolls = 0; private var given = false; private var look: Part? = null
    private var beat = false
    private var earned = 0
    private var doubled = false
    private var shownCoins = 0f
    private var said = ""
    private var asked = 0
    private var still = 0f
    /** For so long a screen that came up by itself takes no touches: a finger still busy with the game would press what it never saw. */
    private var calm = 0f
    private var placed = ""
    /** Which moment of the run was last written down. */
    private var put = -1
    private var told = ""
    /** Pictures still to be got ready while the studio's mark is up, so that nothing stutters later. */
    internal val waiting = ArrayDeque(listOf("title", "logo", "bar", "slab", "room", "back", "marquee", "front", "hub", "arm", "finger", "trolley", "lamp", "token", "ticket") + List(6) { "owner$it" } + Kind.entries.flatMap { listOf("toy${it.ordinal}", "gold${it.ordinal}") } + List(Part.entries.size) { "part$it" } + List(Gear.entries.size) { "gear$it" } + List(5) { "trick${it + 1}" })

    override fun create() {
        kit = Kit(); ears = Ears(host); ui = Ui(kit, ears); save = Save(host.read("save")); goals = Goals(host.read("goals")); tasks = Tasks(ui, goals)
        ears.sounds = host.read("sound") != "off"; ears.music = host.read("music") != "off"; ears.shakes = host.read("feel") != "off"
        recall(); fit(); Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = object : InputAdapter() {
            private val v = Vector3(); private var onGlass = false
            private fun at(x: Int, y: Int): Vector3 { v.set(x.toFloat(), y.toFloat(), 0f); return ui.cam.unproject(v) }
            override fun touchDown(x: Int, y: Int, pointer: Int, button: Int): Boolean {
                host.tell("touch $x,$y"); if (still > 0f || calm > 0f) return true
                if (pointer != 0) return true
                if (place == Place.LOGO) { if (waiting.isEmpty()) go(Place.TITLE); return true }
                val p = at(x, y); onGlass = !ui.down(p.x, p.y) && place == Place.PLAY && over == Over.NONE; if (onGlass) booth?.point(p.x); return true
            }
            override fun touchDragged(x: Int, y: Int, pointer: Int): Boolean { if (pointer == 0 && onGlass) booth?.point(at(x, y).x); return true }
            override fun touchUp(x: Int, y: Int, pointer: Int, button: Int): Boolean { if (pointer == 0) { if (onGlass) { booth?.point(at(x, y).x); booth?.let() } else at(x, y).let { ui.up(it.x, it.y) }; onGlass = false }; return true }
            override fun touchCancelled(x: Int, y: Int, pointer: Int, button: Int): Boolean { if (pointer == 0) { booth?.run?.forget(); onGlass = false }; return true }
            override fun keyDown(key: Int): Boolean { if (key == Input.Keys.BACK || key == Input.Keys.ESCAPE) { if (still <= 0f) back(); return true }; return false }
        }
    }
    private fun fit() { val w = if (wide > 0) wide else Gdx.graphics.width; val h = if (tall > 0) tall else Gdx.graphics.height; if (w == 0 || h == 0) return; ui.resize(w, h, if (wide > 0) h / 20 else Gdx.graphics.safeInsetTop, if (wide > 0) h / 40 else Gdx.graphics.safeInsetBottom) }
    override fun resize(width: Int, height: Int) = fit()
    override fun pause() { if (place == Place.PLAY && over == Over.NONE) show(Over.PAUSE); keep(); jot() }
    private fun keep() { host.write("save", save.line); host.write("goals", goals.line) }
    private var watch: Watch? = null
    /** Writes down the run as it stands, and what lies in the shop: when the system closes the game, it goes on from there. (Nothing once its result has been shown.) */
    private fun jot() {
        val r = booth?.run; if (r == null || over == Over.RESULT) { host.write("run", ""); return }; val l = r.line ?: return
        host.write("run", listOf(l, if (revived) 1 else 0, stocked, rolls, if (given) 1 else 0, stock.joinToString(",") { "${it?.ordinal ?: -1}" }).joinToString("|")); host.write("goals", goals.line)
    }
    private fun recall() {
        val p = host.read("run").split("|"); if (p.size != 6) return; val run = Run.read(p[0]) ?: return; val n = p.subList(1, 5).map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return }
        val some = if (p[5].isEmpty()) emptyList() else p[5].split(",").map { (it.toIntOrNull() ?: return).let { i -> if (i == -1) null else Part.entries.getOrNull(i) ?: return } }; if (some.size > Rules.OFFERS) return
        booth = open(run).also { it.back() }; revived = n[0] == 1; stocked = n[1]; rolls = n[2]; given = n[3] == 1; stock += some
    }
    private fun open(run: Run) = Booth(kit, ui, ears, run) { t -> save.out(t).also { if (it) news += t.kind } }.also { it.taught = save.runs > 0; val w = Watch(goals, run) { save.found }; watch = w; it.seen = w::see }
    private fun go(to: Place) { place = to; since = 0f; show(Over.NONE) }
    fun show(o: Over) { calm = if (place == Place.PLAY && over == Over.NONE && o != Over.NONE && o != Over.PAUSE) .45f else 0f; over = o; opened = 0f; if (o != Over.NONE) booth?.run?.forget() }
    /** The back key: closes what is open, stops the game, and from the title leaves. */
    fun back() { when {
        place == Place.LOGO -> go(Place.TITLE)
        over == Over.HOW && place == Place.PLAY -> show(Over.PAUSE)
        over == Over.WIPE -> show(Over.SETTINGS)
        over == Over.PAUSE -> show(Over.NONE)
        over == Over.LOST -> Unit
        over == Over.SHOP -> show(Over.PAUSE)
        over == Over.RESULT -> home()
        over != Over.NONE -> show(Over.NONE)
        place == Place.PLAY -> show(Over.PAUSE)
        else -> host.leave()
    } }

    /** A new run, perhaps with a part already built in. */
    fun start(first: Part? = null) {
        val run = Run(if (seed != 0) seed else Random.nextInt(1, 1 shl 30), save.gear.copyOf()); if (first != null) run.give(first); news.clear()
        goals.begin(); tasks.hush(); booth = open(run); put = -1; stock.clear(); stocked = 0; revived = false; doubled = false; beat = false; go(Place.PLAY); ears.sound("clear", .5f, 1.2f)
    }
    private fun home() { between { if (booth?.run?.lost == true) booth = null; go(Place.TITLE) } }

    override fun render() {
        val dt = if (tick > 0f) tick else Gdx.graphics.deltaTime.coerceAtMost(1f / 20)
        since += dt; opened += dt; if (still > 0f) still -= dt; if (calm > 0f) calm -= if (tick > 0f) tick else Gdx.graphics.deltaTime; if (place != Place.PLAY) kit.ahead(if (place == Place.LOGO) 20 else 6)
        val b = booth
        ears.play(when { place == Place.LOGO -> ""; place == Place.PLAY && over != Over.RESULT -> "arcade"; else -> "closing" }, dt, over != Over.NONE && over != Over.SHOP && place == Place.PLAY)
        Gdx.gl.glClearColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        ui.begin(dt); kit.batch.begin()
        if (place == Place.PLAY && b != null) {
            if (over == Over.NONE || over == Over.LOST || over == Over.SHOP) b.step(dt)
            while (goals.fresh.isNotEmpty()) { val g = goals.fresh.removeFirst(); save.earn(g.pay); tasks.tell(g); ears.sound("total"); ears.knock(40, .6f); keep(); host.tell("goal $g") }
            b.draw(); val now = (b.run.round * 1000 + b.run.grabs * 10 + b.run.phase.ordinal) * 100 + b.run.out % 100; if (now != put && b.run.line != null) { put = now; jot() }
            if (over == Over.NONE && b.done > .9f) { if (!b.run.lost) { if (stocked != b.run.round) { stocked = b.run.round; stock(); rolls = 0; given = false; keep(); jot() }; show(Over.SHOP) } else if (revived) finish() else show(Over.LOST) }
        }
        when (place) { Place.LOGO -> logo(); Place.TITLE -> title(); Place.PLAY -> if (over != Over.SHOP) controls() }
        when (over) {
            Over.NONE -> Unit; Over.PAUSE -> paused(dt); Over.SHOP -> shop(); Over.LOST -> lost(); Over.RESULT -> result(dt); Over.GEAR -> gear(); Over.GOALS -> trying(); Over.BOOK -> book()
            Over.SETTINGS -> settings(); Over.HOW -> how(); Over.CREDITS -> credits(); Over.WIPE -> wipe()
        }
        if (place == Place.PLAY && (over == Over.NONE || over == Over.SHOP)) tasks.note(dt)
        kit.batch.end()
        val now = "screen $place $over"; if (now != said) { said = now; host.tell(now) }
        if (host.heard) b?.run?.let { r -> val how = "run ${r.round} ${r.phase} grabs ${r.grabs} made ${r.made}/${r.target} out ${r.out} tickets ${r.tickets} score ${r.score}"; if (how != told) { told = how; host.tell(how) } }
        if (host.heard) { val spots = ui.places; if (spots != placed) { placed = spots; host.tell("places $spots") } }
    }
    private fun finish() { val r = booth!!.run; earned = Rules.coins(r.round, r.out, save[Gear.TILL]); save.earn(earned); beat = save.note(r.score, r.round); shownCoins = 0f; host.trade.finished(); keep(); show(Over.RESULT); jot(); ears.sound("over") }
    /** What an ad gives; whoever bought the ads off gets it at once. */
    /** An ad was asked for: until the answer comes nothing can be pressed (for some seconds at most), and it counts once, on the screen that asked. */
    private fun answer(then: (Boolean) -> Unit): (Boolean) -> Unit { val mine = ++asked; val from = place to over; still = 6f; return { if (mine == asked) { asked++; still = 0f; if (from == place to over) then(it) } } }
    private fun between(then: () -> Unit) { val done = answer { then() }; host.trade.between { done(true) } }
    private fun reward(give: () -> Unit) { if (host.trade.free) give() else host.trade.watch(answer { if (it) give() }) }
    private fun gift(free: String, ad: String) = if (host.trade.free) free else if (host.trade.ready) ad else "지금은 광고가 없어요"
    private val gifts get() = host.trade.free || host.trade.ready

    private fun controls() {
        ui.round("멈춤", ui.w - .85f, ui.high - .4f, .46f, { show(Over.PAUSE) }) { x, y, r -> for (s in intArrayOf(-1, 1)) kit.box(x + s * r * .3f - r * .13f, y - r * .42f, r * .26f, r * .84f, Ink.PAPER) }
    }

    private fun logo() {
        val a = min(1f, since * 2.4f) * min(1f, max(0f, (1.9f - since) * 3f)); val y = ui.h * .54f
        kit.draw(kit.picture("bar"), ui.w / 2, y, 6.2f, 1.75f, 0f, Ink.RUST, a); ui.title("EL STUDIO", ui.w / 2, y, .8f, Ink.PAPER, alpha = a)
        repeat(3) { waiting.removeFirstOrNull()?.let(kit::picture) }
        if (since > 1.95f && waiting.isEmpty()) go(Place.TITLE)
    }
    private fun cover(name: String, alpha: Float) { val p = kit.picture(name); val k = max(ui.w / p.regionWidth, ui.h / p.regionHeight); kit.draw(p, ui.w / 2, ui.h / 2, p.regionWidth * k, p.regionHeight * k, 0f, Color.WHITE, alpha) }

    private fun title() {
        val p = kit.picture("title"); val broad = ui.w > ui.h * .72f; val k = max(ui.w / p.regionWidth, ui.h / p.regionHeight) * 1.02f; val pw = p.regionWidth * k; val ph = p.regionHeight * k
        kit.draw(p, ui.w / 2 + sin(since * .5f) * (pw - ui.w) * .3f, ui.h - ph / 2 + if (broad) (ph - ui.h) * .4f else 0f, pw, ph)
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .9f); kit.batch.draw(kit.fade, 0f, 7.4f, ui.w, -7.4f)
        val c = if (broad) ui.w * .72f else ui.w / 2; val drop = Interpolation.bounceOut.apply(min(1f, since / .7f)); val y = ui.high - 2.3f
        ui.fit("logo", ui.w / 2, y + (1 - drop) * 6f, 9f, 4.3f)
        if (save.runs > 0) { kit.draw(kit.picture("bar"), ui.w / 2, y - 2.75f, 5.4f, .9f, 0f, Ink.CREAM); ui.words("최고 %,d점 · ${save.round}판".format(save.best), ui.w / 2, y - 2.75f, .42f, Ink.DARK, within = 4.8f) }
        val b = ui.low + .3f; val going = booth != null
        if (going) { val r = booth!!.run; ui.button("이어 하기", "이어 하기", c, b + 3.75f, 6.4f, 1.55f, small = "${r.round}판 · ${commas(r.score)}점") { go(Place.PLAY) }; ui.button("새로 하기", "새로 하기", c, b + 5.35f, 4.4f, 1.05f, Ink.DENIM) { start() } }
        else ui.button("게임 시작", "게임 시작", c, b + 3.75f, 6.4f, 1.65f) { start() }
        ui.button("정비", "정비", c - 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.TEAL, icon = "gear0") { show(Over.GEAR) }
        ui.button("과제", "과제", c, b + 2.1f, 2.5f, 1.2f, Ink.TEAL, icon = "part9") { tasks.turn(); show(Over.GOALS) }
        ui.button("인형 도감", "도감", c + 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.TEAL, icon = "toy5") { show(Over.BOOK) }
        if (Gear.entries.any { save[it] < it.most && save.coins >= it.cost(save[it]) }) kit.draw(kit.disc, c - 1.5f, b + 2.6f, .34f, .34f, 0f, Ink.MUSTARD)
        for ((n, o) in listOf("놀이 방법" to Over.HOW, "설정" to Over.SETTINGS, "만든 이들" to Over.CREDITS).withIndex()) ui.link(o.first, o.first, c + (n - 1) * 2.7f, b + .75f, .4f, Ink.PAPER) { show(o.second) }
    }

    private fun paused(dt: Float) {
        ui.cover(); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8.2f, 12.2f); ui.title("잠깐 멈춤", c, m + 5f, .85f, Ink.DARK)
        ui.button("계속하기", "계속하기", c, m + 3.45f, 5.8f, 1.5f) { show(Over.NONE) }
        tasks.rows(c, m + 1.95f, 6.9f, .84f, dt)
        toggles(c, m - 1.2f)
        ui.button("놀이 방법", "놀이 방법", c, m - 2.95f, 5.8f, 1.15f, Ink.DENIM) { show(Over.HOW) }
        ui.button("처음 화면으로", "처음 화면으로", c, m - 4.4f, 5.8f, 1.15f, Ink.DARK) { go(Place.TITLE) }
    }
    private fun toggles(c: Float, y: Float) {
        fun one(n: Int, label: String, on: Boolean, flip: () -> Unit) = ui.button(label, label, c + (n - 1) * 1.98f, y, 1.85f, 1.15f, if (on) Ink.TEAL else Ink.WOOL, Ink.PAPER, small = if (on) "켜짐" else "꺼짐", act = flip)
        one(0, "소리", ears.sounds) { ears.sounds = !ears.sounds; host.write("sound", if (ears.sounds) "on" else "off") }
        one(1, "음악", ears.music) { ears.music = !ears.music; host.write("music", if (ears.music) "on" else "off") }
        one(2, "진동", ears.shakes) { ears.shakes = !ears.shakes; host.write("feel", if (ears.shakes) "on" else "off") }
    }

    // ---- Between two rounds
    private fun stock() { stock.clear(); stock += booth!!.run.offers(); look = null }
    private fun shop() {
        ui.cover(min(.93f, opened * 4f)); val r = booth!!.run; val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val top = ui.high - .3f
        // The owner behind a counter.
        val p = kit.picture("owner1"); val oh = 4.2f; val rise = Interpolation.swingOut.apply(min(1f, opened / .4f)); val ow = oh * p.regionWidth / p.regionHeight; kit.draw(p, c - w / 2 + ow / 2 + .1f, top - 4.6f + oh / 2 * rise + sin(since * 2f) * .03f, ow, oh)
        ui.title("부품 고르기", c + w / 2 - .2f, top - 1.1f, .84f, Ink.PAPER, Align.right); ui.fit("ticket", c + w / 2 - 1.75f, top - 2.35f, 1.15f, .9f); ui.title("${r.tickets}", c + w / 2 - .95f, top - 2.35f, .8f, Ink.MUSTARD, Align.left)
        ui.words("${r.round}판에서 %,d점".format(r.made), c + w / 2 - .2f, top - 3.35f, .38f, Ink.CREAM, Align.right)
        val high = top - 4.35f; val h = min(2.3f, (high - ui.low - 6.3f) / 3)
        for (i in 0 until Rules.OFFERS) {
            val y = high - h * (i + .5f); val q = stock.getOrNull(i); if (q == null) { ui.panel(c, y, w, h - .2f, Ink.DARK); continue }
            val l = r[q]; val room = r.fits(q); val can = r.tickets >= r.price(q) && room; ui.panel(c, y, w, h - .2f); ui.fit("part${q.ordinal}", c - w / 2 + 1.2f, y, 1.6f, h - .6f); val x = c - w / 2 + 2.25f
            ui.title(Words.name(q), x, y + h * .2f, .52f, Ink.DARK, Align.left); ui.words(Words.effect(q), x, y - h * .09f, .39f, Ink.DENIM, Align.left, within = w - 4.75f); if (!room) ui.words("칸이 없어요. 아래에서 하나를 떼세요", x, y - h * .3f, .32f, Ink.RUST, Align.left, within = w - 4.75f)
            if (room) for (n in 0 until q.most) kit.draw(kit.disc, x + .1f + n * .3f, y - h * .3f, .2f, .2f, 0f, if (n < l) Ink.RUST else Ink.WOOL, if (n < l) 1f else .5f)
            ui.button("달기 ${Words.name(q)}", "${r.price(q)}", c + w / 2 - 1.3f, y, 2.05f, 1.2f, if (can) Ink.TEAL else Ink.WOOL, icon = "ticket") { if (r.buy(q)) { stock[i] = null; look = q; watch?.parts(); jot(); ears.sound("bang", .5f, 1.3f); ears.sound("total", .6f) } else ears.sound("empty", .5f) }
        }
        val y1 = high - h * 3 - .7f; val cost = 1 + rolls
        ui.button("다시 고르기", "다시 고르기", c - w / 4 + .03f, y1, w / 2 - .15f, 1.15f, if (r.tickets >= cost) Ink.TEAL else Ink.WOOL, small = "표 ${cost}장") { if (r.pay(cost)) { rolls++; stock(); jot(); ears.sound("ticket") } else ears.sound("empty", .5f) }
        ui.button("표 받기", "표 3장 받기", c + w / 4 - .03f, y1, w / 2 - .15f, 1.15f, Ink.TEAL, small = if (given) "받았어요" else gift("광고 없이", "광고 보기"), on = gifts && !given) { reward { given = true; r.gain(3); jot(); ears.sound("ticket") } }
        // What is in the machine: a touch says what it does.
        val y2 = y1 - 1.45f; val some = Part.entries.filter { r[it] > 0 }; val gap = w / Rules.SLOTS
        for (i in 0 until Rules.SLOTS) { val x = c - w / 2 + gap * (i + .5f); kit.draw(kit.picture("slab"), x, y2, gap * .9f, gap * .9f, 0f, Ink.DARK); some.getOrNull(i)?.let { q -> ui.spot("부품 ${Words.name(q)}", x - gap / 2, y2 - gap / 2, gap, gap) { look = q }; ui.fit("part${q.ordinal}", x, y2, gap * .75f, gap * .75f); if (r[q] > 1) { kit.draw(kit.disc, x + gap * .3f, y2 - gap * .3f, .42f, .42f, 0f, Ink.RUST); ui.title("${r[q]}", x + gap * .3f, y2 - gap * .3f, .32f) } } }
        val q = look; if (q == null || r[q] == 0) ui.words("달아 둔 부품 ${some.size} / ${Rules.SLOTS}", c, y2 - 1.2f, .38f, Ink.CREAM, within = w) else {
            ui.title(Words.name(q), c - w / 2 + .15f, y2 - 1.02f, .38f, Ink.PAPER, Align.left, within = w - 3.3f); ui.words(Words.effect(q), c - w / 2 + .15f, y2 - 1.45f, .34f, Ink.CREAM, Align.left, within = w - 3.3f)
            ui.button("떼기", "떼기 +${r.back(q)}", c + w / 2 - 1.45f, y2 - 1.24f, 2.8f, .86f, Ink.DENIM, icon = "ticket") { if (r.sell(q)) { look = null; jot(); ears.sound("slip", .8f) } }
        }
        val next = r.round + 1; ui.button("다음 판", "다음 판", c, ui.low + 1.15f, 7f, 1.55f, small = "목표 %,d점".format(Rules.target(next)) + if (Rules.boss(next)) " · 주인이 심술을 부려요" else "") { r.next(); show(Over.NONE); booth!!.hello() }
    }

    private fun lost() {
        ui.cover(min(.65f, opened * 3f)); val r = booth!!.run; val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 7.8f, 9.2f); ui.title("%,d점 모자라요".format(max(0, r.target - r.made)), c, m + 3.4f, .7f, Ink.DARK, within = 7f)
        ui.fit("owner2", c, m + 1.35f, 4f, 3f); val w = 5.6f; kit.box(c - w / 2, m - .62f, w, .26f, Ink.WOOL, .5f); kit.box(c - w / 2, m - .62f, w * min(1f, r.made.toFloat() / r.target), .26f, Ink.TEAL); ui.words("%,d / %,d".format(r.made, r.target), c, m - 1f, .36f, Ink.DENIM)
        ui.button("세 번 더 뽑기", "세 번 더 뽑기", c, m - 2.15f, 6.2f, 1.6f, small = gift("광고 없이", "광고 보고 이어 하기"), on = gifts) { reward { revived = true; r.revive(); booth!!.more(); show(Over.NONE); jot(); ears.sound("clear", .7f) } }
        ui.link("끝내기", "끝내기", c, m - 3.7f, .46f, Ink.DARK) { finish() }
    }

    private fun result(dt: Float) {
        ui.cover(.6f); val r = booth!!.run; val c = ui.w / 2; val m = ui.h / 2 + .2f; ui.panel(c, m, 8.4f, 14.7f); if (opened > 1.9f) tasks.turn()
        ui.title("${r.round}판까지", c, m + 6.3f, .5f, Ink.TEAL); val t = Interpolation.pow3Out.apply(min(1f, opened / .9f))
        ui.title(commas((r.score * t).toInt()), c, m + 5.2f, 1.3f, Ink.DARK, within = 7.4f)
        if (beat) { kit.draw(kit.picture("bar"), c, m + 4.15f, 3f, .8f, 0f, Ink.RUST); ui.title("새 기록", c, m + 4.15f, .44f) } else ui.words("최고 %,d점".format(save.best), c, m + 4.15f, .38f, Ink.DENIM)
        ui.words("뽑은 인형 ${commas(r.out)}  ·  가장 큰 한 줌 ${commas(r.bestHand)}", c, m + 3.4f, .34f, Ink.DENIM, within = 7f)
        if (news.isNotEmpty()) { val w = 2.1f + min(6, news.size) * .85f; ui.words("처음 뽑은 인형", c - w / 2, m + 2.5f, .32f, Ink.RUST, Align.left); for ((n, k) in news.take(6).withIndex()) ui.fit("toy${k.ordinal}", c - w / 2 + 2.6f + n * .85f, m + 2.55f, .8f, .8f) }
        tasks.rows(c, m + if (news.isEmpty()) 2.1f else 1.6f, 6.9f, if (news.isEmpty()) .95f else .82f, dt)
        val all = earned * (if (doubled) 2 else 1); shownCoins += (all - shownCoins) * min(1f, dt * 6f); ui.fit("token", c - 1f, m - 1.1f, .75f, .75f); ui.title("+${(shownCoins + .5f).toInt()}", c - .35f, m - 1.1f, .64f, Ink.RUST, Align.left)
        if (!doubled) ui.button("두 배로 받기", "두 배로 받기", c, m - 2.25f, 5.6f, 1.15f, Ink.TEAL, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { doubled = true; save.earn(earned); keep(); ears.sound("total") } }
        ui.button("다시 뽑기", "다시 뽑기", c, m - 3.7f, 6.6f, 1.4f) { between { start() } }
        ui.button("부품 달고 시작", "부품 달고 시작", c, m - 5.05f, 6.6f, 1.1f, Ink.TEAL, small = gift("하나를 미리 달고 시작해요", "광고 보고 하나를 미리 달아요"), on = gifts) { reward { start(Part.entries.random()) } }
        ui.link("정비", "정비", c - 1.7f, m - 6.2f, .42f, Ink.DARK) { between { booth = null; go(Place.TITLE); show(Over.GEAR) } }
        ui.link("처음으로", "처음으로", c + 1.7f, m - 6.2f, .42f, Ink.DARK) { home() }
    }

    // ---- Pages over the title
    private fun page(name: String): Float { ui.cover(1f); cover("room", .7f); val y = ui.high - .95f; ui.title(name, ui.w / 2, y, .8f); ui.round("돌아가기", .95f, y, .55f, { back() }) { x, y0, r -> kit.line(x + r * .22f, y0 + r * .42f, x - r * .24f, y0, r * .2f, Ink.PAPER); kit.line(x - r * .24f, y0, x + r * .22f, y0 - r * .42f, r * .2f, Ink.PAPER) }; return y }

    private fun gear() {
        val top = page("정비"); ui.fit("token", ui.w - 2.3f, top, .7f, .7f); ui.title(commas(save.coins), ui.w - 1.85f, top, .5f, Ink.MUSTARD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val tall = min(2.75f, (top - ui.low - 1.2f) / Gear.entries.size)
        for ((n, g) in Gear.entries.withIndex()) {
            val y = top - 1.1f - tall * (n + .5f); val l = save[g]; ui.panel(c, y, w, tall - .22f); ui.fit("gear$n", c - w / 2 + 1.2f, y, 1.55f, tall - .8f)
            val x = c - w / 2 + 2.2f; ui.title(Words.name(g), x, y + tall * .24f, .5f, Ink.DARK, Align.left); ui.words(Words.effect(g, max(1, l)), x, y - .02f, .37f, if (l == 0) Ink.WOOL else Ink.DENIM, Align.left, within = w - 4.8f)
            for (i in 0 until g.most) kit.draw(kit.disc, x + .1f + i * .3f, y - tall * .25f, .2f, .2f, 0f, if (i < l) Ink.RUST else Ink.WOOL, if (i < l) 1f else .6f)
            if (l < g.most) ui.button("사기 ${Words.name(g)}", "${g.cost(l)}", c + w / 2 - 1.35f, y, 2.05f, 1.15f, if (save.coins >= g.cost(l)) Ink.RUST else Ink.WOOL, icon = "token") { if (save.buy(g)) { ears.sound("total"); keep() } else ears.sound("empty", .4f) } else ui.title("다 갖춤", c + w / 2 - 1.35f, y, .4f, Ink.DENIM)
        }
    }
    /** What there is to try, and how much of it is done. */
    private fun trying() {
        val top = page("과제"); ui.fit("token", ui.w - 2.3f, top, .7f, .7f); ui.title(commas(save.coins), ui.w - 1.85f, top, .5f, Ink.MUSTARD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val tall = min(3.2f, (top - ui.low - 4.6f) / Goals.OPEN)
        if (goals.all) { ui.panel(c, top - 3.4f, w, 3.4f); ui.title("과제를 모두 끝냈어요", c, top - 3.4f, .62f, Ink.DARK, within = w - 1f) }
        for (i in 0 until Goals.OPEN) {
            val g = goals[i] ?: continue; val y = top - 1.2f - tall * (i + .5f); val x = c - w / 2 + .75f; val far = max(0, goals.far(i)); val long = w - 4.2f; ui.panel(c, y, w, tall - .22f)
            ui.title(Words.goal(g), x, y + tall * .2f, .45f, Ink.DARK, Align.left, within = long); kit.box(x, y - tall * .06f, long, .16f, Ink.WOOL, .45f); if (far > 0) kit.box(x, y - tall * .06f, long * far / g.need, .16f, Ink.TEAL)
            if (g.need > 1) ui.words("${commas(far)} / ${commas(g.need)}", x, y - tall * .22f, .33f, Ink.DENIM, Align.left)
            ui.fit("token", c + w / 2 - 2.35f, y + tall * .2f, .62f, .62f); ui.title("+${g.pay}", c + w / 2 - 1.95f, y + tall * .2f, .44f, Ink.RUST, Align.left)
            ui.button("넘기기 ${i + 1}", "넘기기", c + w / 2 - 1.75f, y - tall * .17f, 2.4f, .95f, Ink.TEAL, small = gift("보상 없이", "광고 보기"), on = gifts) { reward { goals.skip(i); keep(); ears.sound("total") } }
        }
        val y = top - 1.2f - tall * Goals.OPEN - .9f; val each = Goal.entries.size; val cols = 10; ui.words("끝낸 과제 ${goals.finished} / $each", c, y, .42f, Ink.PAPER)
        for (i in 0 until each) kit.draw(kit.disc, c + (i % cols - (cols - 1) / 2f) * .74f, y - .95f - (i / cols) * .74f, .5f, .5f, 0f, if (i < goals.finished) Ink.MUSTARD else Ink.WOOL, if (i < goals.finished) 1f else .4f)
    }
    /** Every toy: a row for each family, from small to huge. */
    private fun book() {
        val top = page("인형 도감"); ui.words("${save.found} / ${Kind.entries.size}", ui.w - 1.1f, top, .42f, Ink.MUSTARD); val c = ui.w / 2; val w = min(9.5f, ui.w - .4f); val h = min(4.3f, (top - ui.low - 1.3f) / 4)
        for (f in Family.entries) {
            val y = top - 1f - h * (f.ordinal + .5f); ui.words(Words.name(f), c - w / 2 + .1f, y + h * .44f, .4f, Ink.CREAM, Align.left)
            for (s in 0 until 4) { val k = Kind.entries[s * 4 + f.ordinal]; val n = save.toys[k.ordinal]; val x = c + (s - 1.5f) * w / 4; ui.panel(x, y - h * .06f, w / 4 - .14f, h * .82f, if (n > 0) Ink.CREAM else Ink.DARK); ui.fit("toy${k.ordinal}", x, y + h * .06f, w / 4 - .5f, h * .5f, if (n > 0) Color.WHITE else SHADE, if (n > 0) 1f else .8f)
                ui.title(if (n > 0) Words.name(k) else "?", x, y - h * .27f, .36f, if (n > 0) Ink.DARK else Ink.WOOL, within = w / 4 - .4f); if (n > 0) ui.words("$n" + save.golds[k.ordinal].let { if (it > 0) " · 금 $it" else "" }, x, y - h * .385f, .27f, Ink.DENIM, within = w / 4 - .4f) }
        }
    }
    private fun settings() {
        val top = page("설정"); val c = ui.w / 2; ui.panel(c, top - 6.8f, min(8.8f, ui.w - .5f), 11.6f); toggles(c, top - 2.4f)
        ui.title("광고 영구 제거", c, top - 4.35f, .62f, Ink.DARK); ui.words("판 사이 광고가 사라지고, 이어 하기와 표 받기,", c, top - 5.1f, .37f, Ink.DENIM, within = 7.8f); ui.words("두 배 받기를 광고 없이 바로 쓸 수 있어요", c, top - 5.6f, .37f, Ink.DENIM, within = 7.8f)
        if (host.trade.free) ui.title("광고가 없는 상태예요", c, top - 6.75f, .5f, Ink.RUST) else ui.button("광고 없애기", host.trade.offer, c, top - 6.75f, 6.4f, 1.2f, if (host.trade.open) Ink.RUST else Ink.WOOL, on = host.trade.open) { host.trade.buy() }
        ui.link("구매 복원", "구매 복원", c, top - 7.8f, .38f, Ink.DENIM) { host.trade.restore() }
        ui.button("개인정보처리방침", "개인정보처리방침", c, top - 9.4f, 6.4f, 1.15f, Ink.DENIM) { host.open("https://jeiel85.github.io/ppopgi/privacy.html") }
        ui.button("기록 지우기", "기록 지우기", c, top - 10.8f, 6.4f, 1.15f, Ink.DARK) { show(Over.WIPE) }
        ui.words("인형 뽑기 ${host.version}", c, top - 12f, .34f, Ink.WOOL)
    }
    private fun wipe() {
        ui.cover(1f); cover("room", .7f); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8f, 6.4f); ui.title("기록을 지울까요?", c, m + 2f, .66f, Ink.DARK); ui.words("점수, 동전, 과제, 정비, 도감이 모두 처음으로 돌아가요", c, m + 1.15f, .36f, Ink.DENIM, within = 7f)
        ui.button("지우기", "지우기", c, m - .1f, 5.6f, 1.25f) { save.wipe(); goals.wipe(); tasks.hush(); booth = null; keep(); jot(); show(Over.SETTINGS) }; ui.button("그만두기", "그만두기", c, m - 1.7f, 5.6f, 1.25f, Ink.DENIM) { show(Over.SETTINGS) }
    }
    private fun how() {
        val top = page("놀이 방법"); val c = ui.w / 2; val rows = listOf(
            Triple("hub", "움직이고 떼기", listOf("누른 채 집게를 옮기고", "손을 떼면 그 자리로 내려가요")),
            Triple("toy4", "여럿을 한꺼번에", listOf("인형 값을 더하고 마릿수만큼 곱해요", "같은 인형이면 곱하기 2가 더 붙어요")),
            Triple("part1", "무거우면 놓쳐요", listOf("집게는 들고 가는 동안 지쳐요", "왼쪽을 눌러 서두르면 흔들려요")),
            Triple("ticket", "표로 부품 달기", listOf("목표를 넘기면 표를 받아요", "남긴 뽑기도 표가 돼요")),
            Triple("trick1", "심술 판", listOf("세 판마다 주인이", "기계에 손을 대요")))
        val h = min(3.3f, (top - ui.low - 1.3f) / rows.size); val w = min(9.4f, ui.w - .5f)
        for ((n, r) in rows.withIndex()) { val y = top - 1.1f - h * (n + .5f); ui.panel(c, y, w, h - .24f); val x = c - w / 2; ui.fit(r.first, x + 1.45f, y, 1.9f, h - .9f); ui.title(r.second, x + 2.75f, y + h * .2f, .52f, Ink.DARK, Align.left, within = 6.2f); r.third.forEachIndexed { k, s -> ui.words(s, x + 2.75f, y - h * .05f - k * .54f, .36f, Ink.DENIM, Align.left, within = 6.2f) } }
    }
    private fun credits() {
        val top = page("만든 이들"); val c = ui.w / 2; ui.panel(c, top - 6.1f, min(9.2f, ui.w - .5f), 9.8f); var y = top - 2f
        for ((a, b) in listOf("만든 곳" to listOf("EL Studio"), "그림" to listOf("이미지 생성 도구로 그리고 손질함"), "소리와 음악" to listOf("게임을 위해 직접 합성함"), "글꼴" to listOf("Black Han Sans, Pretendard (SIL OFL 1.1)"), "만드는 데 쓴 것" to listOf("libGDX (Apache 2.0)", "Google Mobile Ads, Google Play Billing"))) { ui.title(a, c, y, .46f, Ink.DARK); y -= .62f; for (s in b) { ui.words(s, c, y, .34f, Ink.DENIM, within = 8.2f); y -= .52f }; y -= .5f }
    }
    override fun dispose() { ears.dispose(); kit.dispose() }
    private companion object { val SHADE = Color(.10f, .07f, .09f, 1f) }
}
