package com.jeiel85.ppopgi.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.jeiel85.ppopgi.core.*
import java.util.IdentityHashMap
import kotlin.math.min

val INK = Color(0xFF3A2D4F)
val PANEL = Color(0xFFFFF9F2)
val PLUM = Color(0xFF7B55C7)
val RED = Color(0xFFE5486A)
val GOLD = Color(0xFFFFC93C)
val GOLD_LOW = Color(0xFFE39A1C)
private val ROOM = Color(0xFFCFC0F4)
private val ROOM_LOW = Color(0xFFB7A2EC)
private val GROUND = Color(0xFF8F78CF)
private val GROUND_LOW = Color(0xFF7A63BD)
private val CAB = Color(0xFFFF7E93)
private val CAB_LOW = Color(0xFFE25B76)
private val CAB_PALE = Color(0xFFFFA6B5)
private val BACK = Color(0xFFEAF6FF)
private val BACK_LOW = Color(0xFFCDE6F8)
private val STEEL = Color(0xFFC5CCD8)
private val STEEL_LOW = Color(0xFF7E8898)
private val HOLE = Color(0xFF3B2A55)

/** The names of the kinds of toy, and how big the ball of each is in its picture: its radius as a part of half the picture's side (tools/art.py prints these). */
val NAMES = listOf("곰", "토끼", "병아리", "돼지", "개구리", "판다", "펭귄", "여우", "고래", "문어", "고양이", "사자")
val BALL = floatArrayOf(0.955f, 0.725f, 0.776f, 0.968f, 0.872f, 0.965f, 0.918f, 0.934f, 0.720f, 0.894f, 0.968f, 0.964f)

/** The machine around its glass box, in the box's own measure: its posts to the sides, its head on top, how high the glass is, and its base below. */
const val POST = 5f
const val HEAD = 13f
const val GLASS = 96f
const val BASE = 38f

class Art(val toys: List<ImageBitmap>)
/** What moves besides the machine itself: the time in seconds, whether the button is down, and when the last toy was won. */
class Look(val time: Float, val pressed: Boolean, val wonAt: Float)

/** A number between 0 and 1 that is always the same for the same two numbers. */
fun chance(a: Int, b: Int): Float { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65536f }

/** Which way up each toy lies. The rules know a toy only as a ball; here it turns as it rolls. */
class Turns {
    private class Turn(var x: Float, var angle: Float)
    private val all = IdentityHashMap<Toy, Turn>()
    /** (A toy lies a little askew to begin with: the same way for the same toy in the same place.) */
    private fun of(t: Toy) = all.getOrPut(t) { Turn(t.x, (chance(t.kind, (t.x * 7).toInt()) - .5f) * 44f) }
    fun angle(t: Toy) = of(t).angle
    /** Each toy has turned as far as it has gone sideways since it was last looked at, unless the claw carried it. */
    fun follow(toys: List<Toy>) {
        for (t in toys) { val turn = of(t); if (!t.held) turn.angle += (t.x - turn.x) / t.r * 57.3f; turn.x = t.x }
        if (all.size > toys.size) all.keys.retainAll { it in toys }
    }
    fun clear() = all.clear()
}

/** How the machine lies in a space, from `top` (under what is written at the top) to `bottom`. */
class Lay(val size: Size, top: Float, bottom: Float) {
    /** One of the box's hundred parts on the screen. */
    val u = min(size.width * .96f / (WIDE + 2 * POST), (bottom - top) * .97f / (HEAD + GLASS + BASE))
    val left = (size.width - WIDE * u) / 2
    /** Where the floor of the box is. */
    val floor = top + ((bottom - top) - (HEAD + GLASS + BASE) * u) / 2 + (HEAD + GLASS) * u
    fun x(at: Float) = left + at * u
    fun y(high: Float) = floor - high * u
}

private fun DrawScope.picture(im: ImageBitmap, left: Float, top: Float, wide: Float, high: Float, alpha: Float = 1f) =
    drawImage(im, IntOffset.Zero, IntSize(im.width, im.height), IntOffset(left.toInt(), top.toInt()), IntSize(wide.toInt().coerceAtLeast(1), high.toInt().coerceAtLeast(1)), alpha = alpha)

/** A toy with its ball's middle at a place, so large that the ball is `r` across the screen's measure. */
private fun DrawScope.toy(art: Art, kind: Int, cx: Float, cy: Float, r: Float, turned: Float = 0f) {
    val half = r / BALL[kind]
    rotate(turned, Offset(cx, cy)) { picture(art.toys[kind], cx - half, cy - half, half * 2, half * 2) }
}

/** The machine in its room: the cabinet, the glass box with the toys, the chute's wall and the claw on its rail, and below it the door the toys come out of and the button. */
fun DrawScope.machine(art: Art, m: Machine, turns: Turns, look: Look, top: Float, bottom: Float) {
    val lay = Lay(size, top, bottom); val u = lay.u; val w = size.width; val h = size.height
    val l = lay.x(-POST); val r = lay.x(WIDE + POST); val head = lay.y(GLASS + HEAD); val foot = lay.y(-BASE)
    // The room: a wall with pale dots, and the ground the machine stands on.
    val ground = min(foot - u * 4f, h)
    drawRect(Brush.verticalGradient(listOf(ROOM, ROOM_LOW), 0f, ground), size = Size(w, ground))
    val apart = u * 17f; var row = 0; var dy = apart * .4f
    while (dy < ground) { var dx = if (row and 1 == 0) apart * .5f else 0f; while (dx < w + apart) { drawCircle(Color.White.copy(alpha = .1f), u * 2.1f, Offset(dx, dy)); dx += apart }; dy += apart * .8f; row++ }
    drawRect(Brush.verticalGradient(listOf(GROUND, GROUND_LOW), ground, h), Offset(0f, ground), Size(w, (h - ground).coerceAtLeast(0f)))
    drawOval(Color(0x33000000), Offset(l - u * 4f, foot - u * 2.2f), Size(r - l + u * 8f, u * 4.4f))

    // The cabinet, and the lamps on its head: every other one is lit, and they take turns.
    drawRoundRect(CAB_LOW, Offset(l, head), Size(r - l, foot - head), CornerRadius(u * 5f))
    drawRoundRect(CAB, Offset(l + u * .9f, head + u * .9f), Size(r - l - u * 1.8f, foot - head - u * 2.6f), CornerRadius(u * 4.2f))
    drawRoundRect(Color(0xFFFFF3C4), Offset(lay.x(1f), lay.y(GLASS + HEAD - 2.6f)), Size(98f * u, (HEAD - 5f) * u), CornerRadius(u * 3f))
    val turn = (look.time * 2f).toInt()
    for (n in 0 until 11) { val lit = (n + turn) and 1 == 0; val c = Offset(lay.x(7f + n * 8.6f), lay.y(GLASS + HEAD / 2 + .1f)); drawCircle(if (lit) GOLD else Color(0xFFF3C98B), u * 2.2f, c); if (lit) drawCircle(Color.White.copy(alpha = .75f), u * .9f, Offset(c.x - u * .5f, c.y - u * .6f)) }

    val gl = lay.x(0f); val gt = lay.y(GLASS); val gw = WIDE * u; val gh = GLASS * u
    drawRect(Brush.verticalGradient(listOf(BACK, BACK_LOW), gt, gt + gh), Offset(gl, gt), Size(gw, gh))
    clipRect(gl, gt, gl + gw, gt + gh) {
        for (n in 0 until 5) drawRect(Color.White.copy(alpha = .22f), Offset(lay.x(5f + n * 20f), gt), Size(9f * u, gh))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x2A3B5B8C)), lay.y(16f), lay.y(0f)), Offset(gl, lay.y(16f)), Size(gw, 16f * u))
        // The chute: a hole in the floor, left of its wall.
        drawOval(HOLE, Offset(lay.x(1.5f), lay.y(3.4f)), Size((CHUTE - THICK - 3f) * u, 6.8f * u))
        // The rail the claw hangs from, its carriage and its cable.
        drawRect(STEEL_LOW, Offset(gl, lay.y(93f)), Size(gw, 3f * u)); drawRect(STEEL, Offset(gl, lay.y(93f)), Size(gw, 1.1f * u))
        val cx = lay.x(m.x)
        drawLine(STEEL_LOW, Offset(cx, lay.y(89f)), Offset(cx, lay.y(m.y + PALM + 5f)), u * .9f)

        for (t in m.toys) toy(art, t.kind, lay.x(t.x), lay.y(t.y), t.r * u, turns.angle(t))

        drawRoundRect(Color.White.copy(alpha = .7f), Offset(lay.x(CHUTE - THICK), lay.y(WALL + THICK)), Size(2 * THICK * u, (WALL + THICK) * u + u), CornerRadius(THICK * u))
        drawRoundRect(Color(0xFF6C9CCB), Offset(lay.x(CHUTE - THICK), lay.y(WALL + THICK)), Size(2 * THICK * u, (WALL + THICK) * u + u), CornerRadius(THICK * u), style = Stroke(u * .45f))

        // The claw: two arms from its hub, their tips where the rules have them; closing brings them in.
        drawRoundRect(STEEL_LOW, Offset(cx - 6.5f * u, lay.y(96f)), Size(13f * u, 7f * u), CornerRadius(u * 1.4f)); drawRoundRect(STEEL, Offset(cx - 5.4f * u, lay.y(95f)), Size(10.8f * u, 2f * u), CornerRadius(u))
        val open = SPREAD * (1f - .34f * m.grip)
        for (side in -1..1 step 2) {
            val arm = Path()
            arm.moveTo(cx + side * 2.2f * u, lay.y(m.y + PALM + 2.6f))
            arm.lineTo(cx + side * (open + .8f - .8f * m.grip) * u, lay.y(m.y + PALM * .6f))
            arm.lineTo(cx + side * open * u, lay.y(m.y + .4f))
            arm.lineTo(cx + side * (open - 2.3f) * u, lay.y(m.y - .5f))
            drawPath(arm, STEEL_LOW, style = Stroke(u * 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(arm, STEEL, style = Stroke(u * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawRoundRect(STEEL_LOW, Offset(cx - HAND * u, lay.y(m.y + PALM + 1.5f)), Size(2 * HAND * u, 1.5f * u), CornerRadius(u * .7f))
        drawRoundRect(RED, Offset(cx - 3.6f * u, lay.y(m.y + PALM + 6.2f)), Size(7.2f * u, 5.4f * u), CornerRadius(u * 1.6f)); drawCircle(Color.White.copy(alpha = .5f), u * .9f, Offset(cx - 1.4f * u, lay.y(m.y + PALM + 4.6f)))

        // The glass: light lies across it.
        for ((from, wide, alpha) in listOf(Triple(.6f, .13f, .1f), Triple(.78f, .05f, .08f))) {
            val sheen = Path(); sheen.moveTo(gl + gw * from, gt); sheen.lineTo(gl + gw * (from + wide), gt); sheen.lineTo(gl + gw * (from + wide - .34f), gt + gh); sheen.lineTo(gl + gw * (from - .34f), gt + gh); sheen.close()
            drawPath(sheen, Color.White.copy(alpha = alpha))
        }
    }
    drawRect(CAB_LOW, Offset(gl, gt), Size(gw, gh), style = Stroke(u * .9f))

    // Below the glass: the board with the button (it goes down while it is held), an arrow for the way the claw goes, and the slot for the coins.
    drawRoundRect(CAB_PALE, Offset(lay.x(0f), lay.y(-2.5f)), Size(gw, 13f * u), CornerRadius(u * 2.4f))
    val bx = lay.x(80f); val by = lay.y(-9f); val down = if (look.pressed) .35f else 1.5f
    drawOval(CAB_LOW, Offset(bx - 7.6f * u, by - 3.9f * u), Size(15.2f * u, 8.4f * u))
    drawOval(GOLD_LOW, Offset(bx - 6.2f * u, by - 3.1f * u), Size(12.4f * u, 6.6f * u)); drawOval(GOLD, Offset(bx - 6.2f * u, by - (3.1f + down) * u), Size(12.4f * u, 6.6f * u))
    drawOval(Color.White.copy(alpha = .45f), Offset(bx - 3.9f * u, by - (2.6f + down) * u), Size(4.6f * u, 1.8f * u))
    val arrow = Path(); arrow.moveTo(lay.x(57f), lay.y(-7.6f)); arrow.lineTo(lay.x(64f), lay.y(-7.6f)); arrow.lineTo(lay.x(64f), lay.y(-5.9f)); arrow.lineTo(lay.x(68f), lay.y(-9f)); arrow.lineTo(lay.x(64f), lay.y(-12.1f)); arrow.lineTo(lay.x(64f), lay.y(-10.4f)); arrow.lineTo(lay.x(57f), lay.y(-10.4f)); arrow.close()
    drawPath(arrow, Color.White.copy(alpha = .75f))
    drawRoundRect(STEEL, Offset(lay.x(37f), lay.y(-4.6f)), Size(9f * u, 8.8f * u), CornerRadius(u * 1.6f)); drawRoundRect(HOLE, Offset(lay.x(40.9f), lay.y(-6f)), Size(1.2f * u, 6f * u), CornerRadius(u * .6f))
    for (n in 0 until 3) drawRoundRect(CAB_LOW, Offset(lay.x(62f), lay.y(-22f - n * 4.4f)), Size(32f * u, 1.7f * u), CornerRadius(u * .85f))

    // The door the toys come out of, under the chute; the last one won lies in it.
    val dl = lay.x(1f); val dt = lay.y(-18f); val dw = 23f * u; val dh = 17f * u
    drawRoundRect(HOLE, Offset(dl, dt), Size(dw, dh), CornerRadius(u * 2.6f))
    if (m.last >= 0) clipRect(dl, dt, dl + dw, dt + dh) {
        val age = look.time - look.wonAt; val grown = if (age in 0f..(.3f)) .55f + .45f * age / .3f else 1f
        toy(art, m.last, dl + dw / 2, dt + dh * .56f + (1f - grown) * dh * .5f, 6.6f * u * grown * (FIT / SIZE[m.last]).coerceIn(.85f, 1.1f))
    }
    drawRoundRect(Color.White.copy(alpha = .13f), Offset(dl, dt), Size(dw, dh * .5f), CornerRadius(u * 2.6f))
    drawRoundRect(CAB_LOW, Offset(dl, dt), Size(dw, dh), CornerRadius(u * 2.6f), style = Stroke(u * .9f))
}
