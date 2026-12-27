package com.jeiel85.ppopgi.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** One toy: a ball as far as the machine is concerned. */
class Toy(val kind: Kind, var x: Float, var y: Float, val gold: Boolean, val r: Float = kind.r) {
    var px = x; var py = y; var turn = 0f; var spin = 0f
    val weight get() = kind.weight * if (gold) 1.25f else 1f
    /** Touched by the claw in this step; carried by it. */
    var held = false
    var touch = false
    val vx get() = (x - px) / Rules.STEP
    val vy get() = (y - py) / Rules.STEP
    fun copy() = Toy(kind, x, y, gold, r).also { it.px = px; it.py = py; it.turn = turn; it.spin = spin; it.held = held; it.touch = touch }
}

/** A thin rod with round ends that nothing can move: the wall and the fingers of the claw. (vx, vy) at each end, for what rubs against it. */
class Rod(var ax: Float = 0f, var ay: Float = 0f, var bx: Float = 0f, var by: Float = 0f, val r: Float = .11f) {
    var oax = ax; var oay = ay; var obx = bx; var oby = by
    fun move(x0: Float, y0: Float, x1: Float, y1: Float) { oax = ax; oay = ay; obx = bx; oby = by; ax = x0; ay = y0; bx = x1; by = y1 }
    fun copy() = Rod(ax, ay, bx, by, r).also { it.oax = oax; it.oay = oay; it.obx = obx; it.oby = oby }
}

/**
 * Toys in a glass box, pushed apart again and again until none is inside another (position based, as in a rope of a game).
 * What the claw's rods press against is told back, so that the claw can stop.
 */
class Pile(val toys: ArrayList<Toy> = ArrayList()) {
    var wall = Rules.WALL
    /** While toys rain in, none gets over the wall. */
    var shut = false
    /** How far, at most, something was still inside a rod after the last step, and how hard the rods were pressed on each side. */
    var press = 0f; private set
    val squeeze = FloatArray(4)
    fun copy() = Pile(ArrayList(toys.map { it.copy() })).also { it.wall = wall; it.shut = shut; it.press = press }

    fun step(rods: List<Rod>, pullX: Float = 0f, pullY: Float = 0f, pull: Float = 0f) {
        val dt = Rules.STEP; press = 0f; squeeze.fill(0f)
        for (t in toys) {
            // (Being pushed out of one another must not make them fly: nothing goes up or sideways faster than this.)
            val vx = (t.x - t.px).coerceIn(-9f * dt, 9f * dt); val vy = (t.y - t.py).coerceIn(-22f * dt, (if (t.touch) 6f else 4.5f) * dt)
            t.px = t.x; t.py = t.y; t.x += vx * .996f; t.y += vy * .996f - Rules.FALL * dt * dt
            if (pull > 0f) { val dx = pullX - t.x; val dy = pullY - t.y; val d = sqrt(dx * dx + dy * dy); if (d in .3f..3.2f) { val k = pull * dt * dt / d * (1 - d / 3.2f); t.x += dx * k; t.y += dy * k } }
            t.touch = false
        }
        repeat(Rules.TURNS) { turn ->
            for (i in toys.indices) { val a = toys[i]
                for (j in i + 1 until toys.size) { val b = toys[j]; val dx = b.x - a.x; val sum = a.r + b.r; if (abs(dx) >= sum) continue; val dy = b.y - a.y; val d2 = dx * dx + dy * dy; if (d2 >= sum * sum) continue
                    val d = max(1e-4f, sqrt(d2)); val nx = dx / d; val ny = dy / d; val deep = sum - d; val wa = 1 / a.weight; val wb = 1 / b.weight; val k = deep / (wa + wb) * .92f
                    a.x -= nx * k * wa; a.y -= ny * k * wa; b.x += nx * k * wb; b.y += ny * k * wb
                    // What slips sideways is held back, by no more than the push allows.
                    val sx = (b.x - b.px) - (a.x - a.px); val sy = (b.y - b.py) - (a.y - a.py); val slip = sx * -ny + sy * nx; val hold = slip.coerceIn(-deep * Rules.RUB, deep * Rules.RUB) / (wa + wb) * .5f
                    a.x += -ny * hold * wa; a.y += nx * hold * wa; b.x -= -ny * hold * wb; b.y -= nx * hold * wb
                }
            }
            for ((n, rod) in rods.withIndex()) for (t in toys) rub(t, rod, n, turn == Rules.TURNS - 1)
            for (t in toys) edges(t)
        }
        // (Turning is only for the eye: a toy rolls the way it slides over what is under it.)
        for (t in toys) { val want = -(t.x - t.px) / dt / t.r * 57.3f * .7f; t.spin += (want - t.spin) * if (t.held) .02f else .10f; if (abs(t.spin) < 4f) t.spin = 0f; t.turn += t.spin * dt }
    }
    private fun rub(t: Toy, rod: Rod, n: Int, last: Boolean) {
        val ex = rod.bx - rod.ax; val ey = rod.by - rod.ay; val l2 = max(1e-5f, ex * ex + ey * ey); val u = (((t.x - rod.ax) * ex + (t.y - rod.ay) * ey) / l2).coerceIn(0f, 1f)
        val cx = rod.ax + ex * u; val cy = rod.ay + ey * u; val dx = t.x - cx; val dy = t.y - cy; val sum = t.r + rod.r; val d2 = dx * dx + dy * dy; if (d2 >= sum * sum) return
        val d = max(1e-4f, sqrt(d2)); val nx = dx / d; val ny = dy / d; val deep = sum - d; t.touch = true; if (last) press = max(press, deep); if (n < 4) squeeze[n] += deep * min(2f, t.weight)
        t.x += nx * deep; t.y += ny * deep
        val mx = (rod.ax - rod.oax) * (1 - u) + (rod.bx - rod.obx) * u; val my = (rod.ay - rod.oay) * (1 - u) + (rod.by - rod.oby) * u; val sx = (t.x - t.px) - mx; val sy = (t.y - t.py) - my; val slip = sx * -ny + sy * nx; val hold = slip.coerceIn(-deep * .8f, deep * .8f); t.x -= -ny * hold; t.y -= nx * hold
    }
    private fun edges(t: Toy) {
        if (t.x > Rules.WIDTH - t.r) t.x = Rules.WIDTH - t.r; if (t.x < t.r) t.x = t.r
        val inside = t.x < Rules.CHUTE && t.y < wall
        if (!inside && t.y < t.r) { val deep = t.r - t.y; t.y = t.r; val slip = t.x - t.px; t.x -= slip.coerceIn(-deep * .9f, deep * .9f) }
        if (shut && t.x < Rules.CHUTE + t.r + .12f) { t.x = Rules.CHUTE + t.r + .12f; return }
        // The wall of the chute, with a round top.
        val top = wall; val cy = min(t.y, top); val dx = t.x - Rules.CHUTE; val dy = t.y - cy; val sum = t.r + .12f; val d2 = dx * dx + dy * dy
        if (d2 < sum * sum) { val d = max(1e-4f, sqrt(d2)); if (dy <= 0f) t.x = Rules.CHUTE + (if (dx < 0) -sum else sum) else { t.x = Rules.CHUTE + dx / d * sum; t.y = cy + dy / d * sum } }
    }
    /** How high the pile stands at x: the top of the highest toy there. */
    fun top(x: Float): Float { var h = 0f; for (t in toys) { val dx = abs(t.x - x); if (dx < t.r) h = max(h, t.y + sqrt(t.r * t.r - dx * dx)) }; return h }
    val still get() = toys.all { abs(it.x - it.px) < .004f && abs(it.y - it.py) < .006f }
}
