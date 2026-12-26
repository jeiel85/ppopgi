package com.jeiel85.ppopgi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jeiel85.ppopgi.R
import com.jeiel85.ppopgi.core.*
import com.jeiel85.ppopgi.shop.Ads
import com.jeiel85.ppopgi.shop.NoAds
import java.util.Locale

private const val RULES = "화면을 누르고 있는 동안 집게가 오른쪽으로 가요. 손을 떼면 그 자리에서 내려가 인형을 집어요.\n\n" +
    "인형 한가운데 위에서 내려야 단단히 잡혀요. 비껴 잡으면 옮기다가 놓쳐요. 큰 인형일수록 놓치기 쉬워요.\n\n" +
    "한 번 내릴 때마다 동전이 하나 들어요. 동전 ${COINS}개로 시작하고, 인형을 뽑으면 하나를 돌려받아요. 동전을 다 쓰면 끝나요.\n\n" +
    "조금만 가다가 손을 떼면 집게가 그냥 돌아오고, 동전은 들지 않아요.\n\n" +
    "뽑은 인형은 '모은 인형'에 남아요."
/** How long after the last coin's try is over the end panel comes, in seconds. */
private const val END = .8f

/** Where the toys lie, as the log has it: "toys 3:41.2:7.5 0:60.0:9.5" (kind, how far right, how high). */
private fun lie(m: Machine) = "toys " + m.toys.joinToString(" ") { String.format(Locale.US, "%d:%.1f:%.1f", it.kind, it.x, it.y) }

/**
 * A run as the screens share it: left for the title and gone on with, the machine stands as it was. `game` is the machine; the rest is what the picture of it needs.
 * `marks` are when the last toy was won and when the run ended; `shelved` is how many of each kind have been put on the shelf; `shown` is whether the end panel is up, `fresh` whether the run beat the best.
 */
class Pit(game: Machine = laid()) {
    var game by mutableStateOf(game); private set
    val turns = Turns()
    /** The time in seconds; it stands still while nothing moves. Read only where things are drawn. */
    var clock by mutableFloatStateOf(10f)
    val marks = floatArrayOf(-9f, -9f)
    val shelved = IntArray(KINDS).also { game.counts.copyInto(it) }
    var shown by mutableStateOf(game.ended)
    var fresh by mutableStateOf(false)
    /** A new pit, for a new run. */
    fun renew() { game = laid(); turns.clear(); shelved.fill(0); marks.fill(-9f); shown = false; fresh = false }
    /** Whether a run was begun and not brought to its end: such a one can be gone on with. */
    val under get() = game.begun && !game.ended
    companion object { fun laid(seed: Int = 0) = Machine(if (seed != 0) seed else (System.nanoTime() % 100000).toInt() + 1) }
}

/**
 * The machine, where the game is played: the coins left and the toys won on top, and the machine, where a finger held anywhere moves the claw and letting go drops it.
 * `on` is whether it is played on (or going away, for the title); `awake` whether it is in front. `ads` is told when a run is over and asked before the next one starts; `feel` gives a little shake in the hand;
 * `leave` goes back to the title (a run that is not over is kept in `pit`).
 * `open`, `down` and `frozen` are for drawing it as a picture: a panel that is open ("pause", "rules" or none), the button held, and nothing moving by itself.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "toys …" (where they lie, at the start and whenever they have come to rest), "move", "back" (called home without a try),
 * "drop 41.3 9" (where the claw was let go, coins left), "touch 12.0" (how high its tips stopped), "grab 3 firm" or "grab 3 loose" (the kind), "miss", "slip", "won 3 2 10" (kind, toys won, coins),
 * "new", "home 9" (coins), "over 2" (toys won), "held", "resumed", "again", "leave".
 */
@Composable
fun Arcade(pit: Pit, best: Best, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, on: Boolean = true, awake: Boolean = true, open: String = "",
           down: Boolean = false, frozen: Boolean = false, ads: Ads = NoAds, feel: (Shake) -> Unit = {}, leave: () -> Unit = {}, tell: ((String) -> Unit)? = null) {
    val game = pit.game; val turns = pit.turns; val marks = pit.marks
    var beat by remember { mutableIntStateOf(0) }
    // (Whether a finger is down is read only where things are drawn.)
    var pressed by remember { mutableStateOf(down) }
    var moved by remember(game) { mutableStateOf(game.begun) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    val art = art()
    val density = LocalDensity.current

    // (The machine is not something Compose watches: whatever changes what is shown as words counts `beat` up, and it is read here, after it.)
    val g = beat.let { game }
    // (What is said of the run is taken out here, as numbers: a description that only held the machine itself would be taken for unchanged, and what is read out would stay as it was.)
    val coins = g.coins; val won = g.won; val over = g.ended; val shown = pit.shown
    val still = !on || sheet != "" || !awake || frozen || (over && shown)

    /** Put aside (a panel opened, another window in front): a claw on its way out comes home without a try, and no finger counts as down. */
    fun aside() { if (game.phase == MOVING) { game.cancel(); tell?.invoke("back") }; pressed = false }
    /** Held: nothing moves until the player says to go on. */
    fun hold() { if (on && sheet == "") { aside(); sheet = "pause"; tell?.invoke("held") } }
    fun resume() { sheet = ""; tell?.invoke("resumed") }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { aside() }
    LaunchedEffect(awake) { if (!awake) aside() }
    LaunchedEffect(game) { tell?.invoke(lie(game)) }

    LaunchedEffect(still, game) {
        if (still) return@LaunchedEffect
        var last = 0L; var owed = 0f; var hum = 0f
        try {
            while (true) {
                val now = withFrameNanos { it }; val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(.05f); last = now
                val q = game
                if (q.ended) { if (!pit.shown) { pit.clock += passed; if (pit.clock - marks[1] >= END) pit.shown = true }; continue }
                owed += passed * TICKS; var did = 0
                while (owed >= 1f) {
                    owed -= 1f; val was = q.phase; val d = q.tick(pressed); did = did or d
                    // (Told tick by tick: several things can happen within one frame, and their order matters to whoever reads the log.)
                    if (tell != null) {
                        if (was == IDLE && q.phase == MOVING) tell("move")
                        if (was == MOVING && q.phase == RETURNING) tell("back")
                        if (d and DROPPED != 0) tell(String.format(Locale.US, "drop %.1f %d", q.x, q.coins))
                        if (d and TOUCHED != 0) tell(String.format(Locale.US, "touch %.1f", q.y))
                        if (d and GRABBED != 0) tell("grab ${q.holding?.kind} ${if (q.firm) "firm" else "loose"}")
                        if (d and MISSED != 0) tell("miss")
                        if (d and SLIPPED != 0) tell("slip")
                        if (d and WON != 0) tell("won ${q.last} ${q.won} ${q.coins}")
                        if (d and NEW != 0) tell("new")
                        if (d and HOMED != 0) tell("home ${q.coins}")
                        if (d and OVER != 0) tell("over ${q.won}")
                        if (q.calm == TICKS) tell(lie(q))
                    }
                }
                turns.follow(q.toys)
                val want = when (q.phase) { MOVING, RETURNING -> 1f; DROPPING -> .8f; LIFTING -> 1.2f; else -> 0f }
                if (want != hum) { hum = want; sound.motor(want) }
                if (!moved && q.phase != IDLE) moved = true
                if (did != 0) {
                    if (did and DROPPED != 0) sound.coin()
                    if (did and TOUCHED != 0) { sound.clack(); feel(Shake.Tick) }
                    if (did and GRABBED != 0) sound.got()
                    if (did and MISSED != 0) sound.missed()
                    if (did and SLIPPED != 0) { sound.slipped(); feel(Shake.Bad) }
                    if (did and WON != 0) {
                        // Every toy won goes on the shelf at once: a run left unfinished keeps its toys.
                        for (k in 0 until KINDS) while (pit.shelved[k] < q.counts[k]) { best.keep(k); pit.shelved[k]++ }
                        marks[0] = pit.clock; sound.won(); feel(Shake.Good); save()
                    }
                    if (did and OVER != 0) { marks[1] = pit.clock; sound.end(); pit.fresh = best.note(q.won); save(); ads.finished() }
                    if (did and (DROPPED or WON or OVER) != 0) beat++
                }
                // (The picture is drawn anew only while something in it moves.)
                if (q.phase != IDLE || q.calm < TICKS || pressed || pit.clock - marks[0] < 1f) pit.clock += passed
            }
        } finally { sound.motor(0f) }
    }

    /** Whether a finger is on the machine. (While a panel is up, a touch beside the panel is none.) */
    val press by rememberUpdatedState { held: Boolean -> pressed = held && on && sheet == "" && !game.ended }
    val taken by rememberUpdatedState { aside() }
    fun again() { pit.renew(); pressed = false; tell?.invoke("again"); beat++ }
    fun away() { sheet = ""; tell?.invoke("leave"); leave() }

    // (Back stops the game rather than leaving it. From the end panel it goes to the title.)
    BackHandler(on) { when { sheet == "rules" -> sheet = "pause"; sheet == "pause" -> resume(); over && shown -> away(); else -> hold() } }

    Box(Modifier.fillMaxSize()) {
        val inset = with(density) { WindowInsets.safeDrawing.getTop(this).toFloat() }; val bar = with(density) { 58.dp.toPx() }; val foot = with(density) { WindowInsets.safeDrawing.getBottom(this).toFloat() }
        Canvas(
            Modifier.fillMaxSize()
                .semantics { contentDescription = "인형 뽑기 기계. 누르고 있으면 집게가 오른쪽으로 가고, 떼면 내려가요" }
                .pointerInput(Unit) {
                    // Down is any finger on the screen; up is none left. A touch that is taken away (the system takes the gesture for its own: going home, pulling the shade down)
                    // comes as fingers lifted whose lifting was already used up: that is no letting go, and the claw is called back instead of dropped.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val on = e.changes.any { it.pressed }
                            if (!on && e.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }) taken() else press(on)
                            for (c in e.changes) c.consume()
                        }
                    }
                },
        ) {
            // (On a screen lying on its side the machine stands between what is written at the top's two ends, and may be as high as the screen.)
            machine(art, game, turns, Look(pit.clock, pressed, marks[0]), inset + if (size.width > size.height * 1.3f) bar * .1f else bar, size.height - foot)
        }

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).background(PANEL).padding(horizontal = 8.dp, vertical = 5.dp).clearAndSetSemantics { contentDescription = "동전 ${coins}개" }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(GOLD_LOW), contentAlignment = Alignment.Center) { Box(Modifier.size(14.dp).clip(CircleShape).background(GOLD)) }
                    Text("$coins", Modifier.padding(start = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false)
                }
                Row(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(12.dp)).background(PANEL).padding(horizontal = 8.dp, vertical = 3.dp).clearAndSetSemantics { contentDescription = "뽑은 인형 ${won}개" }, verticalAlignment = Alignment.CenterVertically) {
                    Image(art.toys[0], null, Modifier.size(26.dp))
                    Text("$won", Modifier.padding(start = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.weight(1f))
                IconButton({ hold() }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Pause, "잠깐 멈춤", tint = PANEL) }
            }
            if (on && !moved && !over && sheet == "") Text(
                if (best.runs == 0 && best.kinds == 0) "화면을 누르고 있으면 집게가 오른쪽으로 가요\n손을 떼면 그 자리에서 내려가 집어요" else "누르고 있다가 떼면 집게가 내려가요",
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 14.dp).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .95f)).padding(horizontal = 16.dp, vertical = 9.dp),
                fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
            )
        }

        if (on && over && shown && sheet == "") Panel("인형 ${won}개", null) {
            // The toys of this run, six to a row.
            val mine = (0 until KINDS).flatMap { k -> List(g.counts[k]) { k } }
            for (line in mine.chunked(6)) Row { for (k in line) Image(art.toys[k], NAMES[k], Modifier.size(40.dp)) }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("한 판 최고 ${best.most}개", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
                if (pit.fresh) Text("새 기록", Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(RED).padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            // (Between two runs is where a full-screen ad may come, now and then.)
            Button({ ads.between { again() } }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("다시 하기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            TextButton({ ads.between { away() } }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("처음 화면으로", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "pause") Panel("잠깐 멈춤", { resume() }) {
            Button({ resume() }, Modifier.heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("계속하기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton({ sheet = "rules" }, Modifier.padding(top = 8.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("놀이 방법", fontSize = 16.sp, color = INK) }
            Row(
                Modifier.padding(top = 4.dp).width(200.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).toggleable(soundOn, role = Role.Switch) { setSound() }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) { Text("소리", fontSize = 16.sp, color = INK); Switch(soundOn, null) }
            TextButton({ away() }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("처음 화면으로", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "rules") Panel("놀이 방법", { sheet = "pause" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            TextButton({ sheet = "pause" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
    }
}

/** The toys' pictures. */
@Composable
internal fun art() = Art(listOf(R.drawable.bear, R.drawable.rabbit, R.drawable.chick, R.drawable.pig, R.drawable.frog, R.drawable.panda, R.drawable.penguin, R.drawable.fox, R.drawable.whale, R.drawable.octopus, R.drawable.cat, R.drawable.lion).map { ImageBitmap.imageResource(it) })

/** A panel over the machine. A touch beside it closes it, if it can be closed. */
@Composable
private fun Panel(title: String, close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0xA62A1540)).then(if (close != null) Modifier.pointerInput(close) { detectTapGestures { close() } } else Modifier).safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}
