package com.jeiel85.ppopgi.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jeiel85.ppopgi.R
import com.jeiel85.ppopgi.core.*
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private lateinit var best: Best
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    private var resumed = false
    private var focused = false
    /** Whether the game is in front: resumed, and its window the one that is touched (not under the notification shade or a system dialog). */
    private var awake by mutableStateOf(false)
    /** In a build that can be debugged, what the machine does is also written to the log (tag "ppopgi"), for tools/play.py: the machine is a picture. */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("ppopgi", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        best = Best(kept.getString("best", "").orEmpty())
        // (Dark marks over the pale wall at the top, light ones over the ground at the bottom.)
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.dark(0))
        // (A debug build can be started with a pit of its own, for tools/play.py: --ei seed N.)
        val seed = if (tell != null) intent.getIntExtra("seed", 0) else 0
        setContent {
            var on by remember { mutableStateOf(kept.getBoolean("sound", true)) }
            sound.on = on
            MaterialTheme(lightColorScheme(primary = PLUM, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
                Arcade(best, sound, on, setSound = { on = !on; kept.edit { putBoolean("sound", on) } }, save = { kept.edit { putString("best", best.log) } }, awake = awake, seed = seed, tell = tell)
            }
        }
    }
    override fun onResume() { super.onResume(); resumed = true; awake = focused }
    // (The motor's hum is stopped here and now: what stops it otherwise waits for a frame, and with the screen turned off none may come.)
    override fun onPause() { resumed = false; awake = false; sound.motor(0f); super.onPause() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); focused = hasFocus; awake = resumed && focused }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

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
 * The whole screen: the coins left and the toys won on top, and the machine, where a finger held anywhere moves the claw and letting go drops it.
 * `awake` is whether it is in front. `seed` (if not 0) is the pit to begin with. `open`, `at`, `down`, `record` and `frozen` are for drawing it as a picture:
 * a panel that is open ("rules", "shelf" or none), a machine as it stands, the button held, whether the run beat the best, and nothing moving by itself.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "toys …" (where they lie, at the start and whenever they have come to rest), "move", "back" (called home without a try),
 * "drop 41.3 9" (where the claw was let go, coins left), "touch 12.0" (how high its tips stopped), "grab 3 firm" or "grab 3 loose" (the kind), "miss", "slip", "won 3 2 10" (kind, toys won, coins),
 * "new", "home 9" (coins), "over 2" (toys won), "again".
 */
@Composable
fun Arcade(best: Best, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, awake: Boolean = true, seed: Int = 0, open: String = "", at: Machine? = null,
           down: Boolean = false, record: Boolean = false, frozen: Boolean = false, tell: ((String) -> Unit)? = null) {
    var game by remember { mutableStateOf(at ?: Machine(if (seed != 0) seed else (System.nanoTime() % 100000).toInt() + 1)) }
    var beat by remember { mutableIntStateOf(0) }
    // What moves, read only where things are drawn: the time in seconds (it stands still while nothing moves), and whether a finger is down.
    var clock by remember { mutableFloatStateOf(10f) }
    var pressed by remember { mutableStateOf(down) }
    val turns = remember { Turns() }
    // When the last toy was won and when the run ended; how many of each kind have been put on the shelf.
    val marks = remember { floatArrayOf(-9f, -9f) }
    val shelved = remember { IntArray(KINDS).also { s -> at?.counts?.copyInto(s) } }
    var moved by remember { mutableStateOf(at != null && (at.coins != COINS || at.won != 0 || at.phase != IDLE)) }
    var shown by remember { mutableStateOf(game.ended) }
    var fresh by remember { mutableStateOf(record) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    val art = Art(listOf(R.drawable.bear, R.drawable.rabbit, R.drawable.chick, R.drawable.pig, R.drawable.frog, R.drawable.panda, R.drawable.penguin, R.drawable.fox, R.drawable.whale, R.drawable.octopus, R.drawable.cat, R.drawable.lion).map { ImageBitmap.imageResource(it) })
    val density = LocalDensity.current

    // (The machine is not something Compose watches: whatever changes what is shown as words counts `beat` up, and it is read here, after it.)
    val g = beat.let { game }
    // (What is said of the run is taken out here, as numbers: a description that only held the machine itself would be taken for unchanged, and what is read out would stay as it was.)
    val coins = g.coins; val won = g.won; val over = g.ended
    val still = sheet != "" || !awake || frozen || (over && shown)

    /** Put aside (a panel opened, another window in front): a claw on its way out comes home without a try, and no finger counts as down. */
    fun aside() { if (game.phase == MOVING) { game.cancel(); tell?.invoke("back") }; pressed = false }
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
                if (q.ended) { if (!shown) { clock += passed; if (clock - marks[1] >= END) shown = true }; continue }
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
                    if (did and TOUCHED != 0) sound.clack()
                    if (did and GRABBED != 0) sound.got()
                    if (did and MISSED != 0) sound.missed()
                    if (did and SLIPPED != 0) sound.slipped()
                    if (did and WON != 0) {
                        // Every toy won goes on the shelf at once: a run left unfinished keeps its toys.
                        for (k in 0 until KINDS) while (shelved[k] < q.counts[k]) { best.keep(k); shelved[k]++ }
                        marks[0] = clock; sound.won(); save()
                    }
                    if (did and OVER != 0) { marks[1] = clock; sound.end(); fresh = best.note(q.won); save() }
                    if (did and (DROPPED or WON or OVER) != 0) beat++
                }
                // (The picture is drawn anew only while something in it moves.)
                if (q.phase != IDLE || q.calm < TICKS || pressed || clock - marks[0] < 1f) clock += passed
            }
        } finally { sound.motor(0f) }
    }

    /** Whether a finger is on the machine. (While a panel is up, a touch beside the panel is none.) */
    val press by rememberUpdatedState { on: Boolean -> pressed = on && sheet == "" && !game.ended }
    val taken by rememberUpdatedState { aside() }
    fun show(which: String) { aside(); sheet = which }
    fun again() {
        game = Machine((System.nanoTime() % 100000).toInt() + 1); turns.clear(); shelved.fill(0); marks[0] = -9f; marks[1] = -9f
        shown = false; fresh = false; moved = false; pressed = false; tell?.invoke("again"); beat++
    }

    BackHandler(sheet != "") { sheet = "" }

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
            machine(art, game, turns, Look(clock, pressed, marks[0]), inset + if (size.width > size.height * 1.3f) bar * .1f else bar, size.height - foot)
        }

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x80FFFFFF)).padding(horizontal = 8.dp, vertical = 5.dp).clearAndSetSemantics { contentDescription = "동전 ${coins}개" }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(GOLD_LOW), contentAlignment = Alignment.Center) { Box(Modifier.size(14.dp).clip(CircleShape).background(GOLD)) }
                    Text("$coins", Modifier.padding(start = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false)
                }
                Row(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x80FFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp).clearAndSetSemantics { contentDescription = "뽑은 인형 ${won}개" }, verticalAlignment = Alignment.CenterVertically) {
                    Image(art.toys[0], null, Modifier.size(26.dp))
                    Text("$won", Modifier.padding(start = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.weight(1f))
                Round(Icons.Outlined.GridView, "모은 인형") { show("shelf") }
                Round(Icons.AutoMirrored.Outlined.HelpOutline, "놀이 방법") { show("rules") }
                Round(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", setSound)
            }
            if (!moved && !over && sheet == "") Text(
                if (best.runs == 0 && best.kinds == 0) "화면을 누르고 있으면 집게가 오른쪽으로 가요\n손을 떼면 그 자리에서 내려가 집어요" else "누르고 있다가 떼면 집게가 내려가요",
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 14.dp).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .95f)).padding(horizontal = 16.dp, vertical = 9.dp),
                fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
            )
        }

        if (over && shown && sheet == "") Panel("인형 ${won}개", null) {
            // The toys of this run, six to a row.
            val mine = (0 until KINDS).flatMap { k -> List(g.counts[k]) { k } }
            for (line in mine.chunked(6)) Row { for (k in line) Image(art.toys[k], NAMES[k], Modifier.size(40.dp)) }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("한 판 최고 ${best.most}개", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
                if (fresh) Text("새 기록", Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(RED).padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Button({ again() }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("다시 하기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
        if (sheet == "shelf") Panel("모은 인형", { sheet = "" }) {
            // (Read after `beat`: the shelf changes as toys are won.)
            val have = beat.let { best.kept.copyOf() }
            Text("${KINDS}가지 가운데 ${have.count { it > 0 }}가지", fontSize = 15.sp, color = INK)
            for (line in (0 until KINDS).chunked(4)) Row(Modifier.padding(top = 10.dp)) {
                for (k in line) Column(Modifier.width(66.dp).clearAndSetSemantics { contentDescription = if (have[k] > 0) "${NAMES[k]} ${have[k]}개" else "아직 못 뽑은 인형" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    // (One not won yet is only its outline.)
                    Image(art.toys[k], null, Modifier.size(52.dp), colorFilter = if (have[k] > 0) null else ColorFilter.tint(INK.copy(alpha = .16f)))
                    Text(if (have[k] > 0) NAMES[k] else "?", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = INK.copy(alpha = if (have[k] > 0) 1f else .5f), maxLines = 1, softWrap = false)
                    Text(if (have[k] > 0) "${have[k]}개" else " ", fontSize = 12.sp, color = INK.copy(alpha = .7f), maxLines = 1, softWrap = false)
                }
            }
            Text("한 판 최고 ${best.most}개", Modifier.padding(top = 12.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK)
            TextButton({ sheet = "" }, Modifier.padding(top = 2.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "rules") Panel("놀이 방법", { sheet = "" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            TextButton({ sheet = "" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, says: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, says, tint = INK) }

/** A panel over the machine. A touch beside it closes it, if it can be closed. */
@Composable
private fun Panel(title: String, close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x99322050)).then(if (close != null) Modifier.pointerInput(close) { detectTapGestures { close() } } else Modifier).safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}
