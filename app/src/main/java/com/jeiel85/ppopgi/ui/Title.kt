package com.jeiel85.ppopgi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.ppopgi.R
import com.jeiel85.ppopgi.core.KINDS
import com.jeiel85.ppopgi.shop.Ads
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

// Where things are in the picture (res/drawable-nodpi/title.webp, 1024 wide, see tools/art.py), in its own rows and columns: the foot of the sign, the air in the glass box over the toys,
// the frame at the box's foot, and where the plain front of the machine begins.
private const val WIDTH = 1024
private const val SIGN = 340
private const val AIR = 372
private const val EARS = 500
private const val SILL = 988
private const val FRONT = 1040
/** The claw hangs here in the picture, and its picture (claw.webp) is so big. */
private const val CLAW_X = 388
private const val CLAW_Y = 362
private const val CLAW_W = 246
private const val CLAW_H = 214
/** The bulbs around the sign, one after the other. */
private val BULBS = listOf(
    129 to 72, 191 to 55, 254 to 55, 319 to 55, 383 to 55, 447 to 55, 511 to 55, 575 to 55, 640 to 55, 704 to 55, 768 to 55, 832 to 55, 894 to 72, 936 to 105, 960 to 146, 971 to 201, 951 to 257,
    899 to 292, 832 to 293, 768 to 293, 704 to 293, 640 to 293, 575 to 293, 511 to 293, 447 to 293, 383 to 293, 319 to 293, 254 to 293, 190 to 293, 126 to 292, 73 to 257, 53 to 201, 63 to 146, 88 to 105,
)
/** The room the machine stands in, behind the pages too. */
val DARK = Color(0xFF52296C)
val DARK_LOW = Color(0xFF3D1D55)

/** Rows `from` to `to` of the picture, laid over the whole width of the machine from `top` to `foot` (whole pixels, so that no seam shows between two of them). */
private fun DrawScope.rows(im: ImageBitmap, from: Int, to: Int, left: Float, wide: Float, top: Float, foot: Float) {
    val k = im.width / WIDTH.toFloat(); val a = top.roundToInt(); val b = foot.roundToInt(); if (b <= a) return
    val y0 = (from * k).roundToInt(); drawImage(im, IntOffset(0, y0), IntSize(im.width, ((to * k).roundToInt() - y0).coerceAtLeast(1)), IntOffset(left.roundToInt(), a), IntSize(wide.roundToInt(), b - a))
}

/**
 * The title is the front of the machine: the game's name on its sign, the toys behind the glass with the claw going to and fro over them, and the menu for the buttons under it.
 * Where the screen is low the glass box is made lower: first the air over the toys goes, then the front comes up over their feet. On its side the machine stands to the left, and the buttons on a board beside it.
 * `going` is whether a run was left unfinished: then it can be gone on with. `ads` has the foot of the screen.
 */
@Composable
fun Title(record: Record, going: Boolean, sound: Sounds, ads: Ads, frozen: Boolean = false, start: () -> Unit, resume: () -> Unit, show: (String) -> Unit) {
    val picture = ImageBitmap.imageResource(R.drawable.title); val claw = ImageBitmap.imageResource(R.drawable.claw); val density = LocalDensity.current
    // The claw's time in seconds, read only where it is drawn.
    var clock by remember { mutableFloatStateOf(0f) }
    if (!frozen) LaunchedEffect(Unit) { var last = withFrameNanos { it }; while (true) withFrameNanos { clock += ((it - last) / 1e9f).coerceAtMost(.05f); last = it } }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DARK, DARK_LOW)))) {
        // The band of ads has the foot of the screen to itself, before the machine's front.
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val across = maxWidth; val high = maxHeight; val wide = across > high
                val low = !wide && high < 620.dp
                // What the buttons need, and what is left over the glass box's foot with the machine as wide as the screen.
                val told = !low && !wide && record.any
                val need = ((if (low) 160.dp else if (going) 254.dp else 196.dp) + if (told) 46.dp else 0.dp) * density.fontScale.coerceIn(1f, 1.25f)
                val s = if (wide) high / (FRONT - 16) else minOf(across / WIDTH, (high - need) / (FRONT - 16 - 112 - 110))
                val short = if (wide) 0.dp else (need - (high - s * (FRONT - 16))).coerceAtLeast(0.dp)
                val air = minOf(short, s * 112); val feet = short - air
                val machine = s * WIDTH; val left = if (wide) 0.dp else (across - machine) / 2; val front = s * (FRONT - 16) - short
                Canvas(Modifier.fillMaxSize()) {
                    val u = s.toPx(); val x = left.toPx(); val w = machine.toPx(); val up = -16 * u; val gone = air.toPx(); val face = front.toPx()
                    // (Drawn past its own bounds: up behind the system's bar, and down behind the ads.)
                    rows(picture, 0, 2, x, w, up - 200.dp.toPx(), up + 1); rows(picture, 0, AIR, x, w, up, up + AIR * u); rows(picture, AIR, EARS, x, w, up + AIR * u, up + EARS * u - gone)
                    clipRect(0f, 0f, size.width, face) { rows(picture, EARS, SILL, x, w, up + EARS * u - gone, up + SILL * u - gone) }
                    // The claw goes to and fro along its rail, now and then a little faster.
                    val at = if (frozen) 0f else sin(clock * .55f) * .8f + sin(clock * 1.3f) * .2f; val small = 1f - .5f * gone / (112 * u); val cw = CLAW_W * u * small
                    val cx = x + (CLAW_X + CLAW_W / 2 + at * 300f) * u - cw / 2
                    drawImage(claw, IntOffset.Zero, IntSize(claw.width, claw.height), IntOffset(cx.roundToInt(), (up + CLAW_Y * u).roundToInt()), IntSize(cw.roundToInt(), (CLAW_H * u * small).roundToInt()))
                    rows(picture, SILL, FRONT, x, w, face - (FRONT - SILL) * u, face); rows(picture, FRONT, 1536, x, w, face, maxOf(face + (1536 - FRONT) * u, size.height + 200.dp.toPx()))
                }
                Box(Modifier.offset(left, s * -16).size(machine, s * SIGN)) { Name(machine, sound, frozen) }

                val buttons: @Composable (Modifier) -> Unit = { m ->
                    Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
                        if (told) Told("모은 인형 ${record.kinds}/$KINDS · 한 판 최고 ${record.most}개")
                        val side = Modifier.height(if (low) 46.dp else 52.dp)
                        if (going && (low || wide)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Key("이어 하기", GOLD, GOLD_LOW, 19, Modifier.weight(1.4f).height(56.dp), resume); Key("새로 하기", PANEL, STONE, 16, Modifier.weight(1f).height(56.dp), start) }
                        else if (going) { Key("이어 하기", GOLD, GOLD_LOW, 22, Modifier.fillMaxWidth().height(64.dp), resume); Key("새로 하기", PANEL, STONE, 16, side.fillMaxWidth(), start) }
                        else Key("게임 시작", GOLD, GOLD_LOW, 22, Modifier.fillMaxWidth().height(if (low) 56.dp else 64.dp), start)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Key("모은 인형", PANEL, STONE, 16, side.weight(1f)) { show("shelf") }; Key("놀이 방법", PANEL, STONE, 16, side.weight(1f)) { show("how") } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Key("설정", PANEL, STONE, 16, side.weight(1f)) { show("settings") }; Key("만든 이들", PANEL, STONE, 16, side.weight(1f)) { show("credits") } }
                    }
                }
                if (wide) Box(Modifier.offset(x = machine).size(across - machine, high), contentAlignment = Alignment.Center) {
                    buttons(Modifier.padding(horizontal = 16.dp).widthIn(max = 400.dp).clip(RoundedCornerShape(26.dp)).background(CAB).padding(18.dp))
                } else Box(Modifier.offset(left, front).size(machine, high - front), contentAlignment = Alignment.TopCenter) {
                    // Under the buttons, if there is room, the door the toys come out of, with one of those won in it.
                    val spare = high - front - need; val art = art()
                    if (spare > 96.dp) Canvas(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(minOf(machine * .42f, 190.dp), minOf(spare - 34.dp, 104.dp))) {
                        val round = CornerRadius(14.dp.toPx()); drawRoundRect(HOLE, cornerRadius = round); val best = record.have.indices.maxByOrNull { record.have[it] }?.takeIf { record.have[it] > 0 }
                        if (best != null) clipRect { toy(art, best, size.width / 2, size.height * .62f, size.height * .4f) }
                        drawRoundRect(Color.White.copy(alpha = .13f), size = Size(size.width, size.height * .45f), cornerRadius = round); drawRoundRect(CAB_LOW, cornerRadius = round, style = Stroke(4.dp.toPx()))
                    }
                    buttons(Modifier.padding(horizontal = 20.dp).padding(top = if (low) 2.dp else 8.dp).widthIn(max = 380.dp).fillMaxWidth())
                }
            }
            ads.Banner(Modifier)
        }
    }
}

private val STONE = Color(0xFFD9BFD2)

/**
 * The game's name on the machine's sign, `wide` across, with the bulbs around it: at first a light runs once around it while the letters come up one after the other, then every other bulb is lit, by turns.
 * `sign` draws the sign itself too (the credits), which on the title is part of the machine.
 */
@Composable
internal fun Name(wide: Dp, sound: Sounds?, frozen: Boolean, sign: Boolean = false) {
    val picture = ImageBitmap.imageResource(R.drawable.title); val s = wide / WIDTH
    // How far the light has run (past the last bulb, how often they have taken turns).
    var run by remember { mutableIntStateOf(if (frozen) BULBS.size + 1 else 0) }
    if (!frozen) LaunchedEffect(Unit) { delay(250); while (run < BULBS.size) { run++; delay(24) }; sound?.coin(); while (true) { run++; delay(520) } }
    Box(Modifier.size(wide, s * SIGN).clearAndSetSemantics { contentDescription = "인형 뽑기"; heading() }) {
        Canvas(Modifier.fillMaxSize()) {
            val u = s.toPx(); if (sign) rows(picture, 0, SIGN - 8, 0f, size.width, 0f, (SIGN - 8) * u)
            for ((i, b) in BULBS.withIndex()) if (if (run < BULBS.size) i > run else (i + run) and 1 == 0) {
                val at = Offset(b.first * u, b.second * u); drawCircle(Color(0xFFE8604F), 15f * u, at); drawCircle(Color(0xFFF6A184), 11.5f * u, at); drawCircle(Color.White.copy(alpha = .5f), 3f * u, at - Offset(4f * u, 4f * u))
            }
        }
        val letter = with(LocalDensity.current) { (s * 136).toSp() }
        Row(Modifier.align(Alignment.TopCenter).offset(y = s * 72).height(s * 206), verticalAlignment = Alignment.CenterVertically) {
            for ((i, c) in "인형 뽑기".withIndex()) if (c == ' ') Spacer(Modifier.width(s * 44)) else {
                val up = run > 6 + i * 5
                Text(c.toString(), Modifier.graphicsLayer { alpha = if (up) 1f else 0f }, fontSize = letter, lineHeight = letter, fontWeight = FontWeight.Black, color = if (i < 2) PLUM else Color(0xFFE83A93), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A line on the machine's little dark display. */
@Composable
private fun Told(text: String) = Box(Modifier.fillMaxWidth().heightIn(min = 34.dp).clip(RoundedCornerShape(10.dp)).background(HOLE).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GOLD, maxLines = 1)
}

/** One of the machine's buttons: it stands out of the front, and goes down while it is pressed. */
@Composable
private fun Key(text: String, face: Color, edge: Color, letters: Int, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState(); val density = LocalDensity.current
    BoxWithConstraints(
        modifier.clickable(touch, null, role = Role.Button, onClick = onClick).drawBehind {
            val out = 6.dp.toPx(); val down = if (pressed) out * .7f else 0f; val round = CornerRadius(size.height * .34f); val high = size.height - out
            drawRoundRect(CAB_LOW, Offset(-3.dp.toPx(), 2.dp.toPx()), Size(size.width + 6.dp.toPx(), size.height + 1.dp.toPx()), CornerRadius(size.height * .38f))
            drawRoundRect(edge, Offset(0f, out), Size(size.width, high), round); drawRoundRect(face, Offset(0f, down), Size(size.width, high), round)
            drawRoundRect(Color.White.copy(alpha = .55f), Offset(size.width * .08f, down + high * .1f), Size(size.width * .84f, high * .11f), CornerRadius(high * .055f))
        },
        contentAlignment = Alignment.Center,
    ) {
        // (The button keeps its size: letters set larger grow only as far as it has room for them.)
        val size = with(density) { minOf(letters.sp.toDp(), maxHeight * .46f, maxWidth / (text.length * .98f + .6f)).toSp() }
        Text(text, Modifier.graphicsLayer { translationY = (if (pressed) 4.2f else 0f).dp.toPx() }.padding(bottom = 5.dp), fontSize = size, lineHeight = size, fontWeight = FontWeight.Black, color = INK, maxLines = 1, softWrap = false)
    }
}
