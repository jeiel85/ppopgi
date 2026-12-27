package com.jeiel85.ppopgi

import com.jeiel85.ppopgi.core.Phase
import com.jeiel85.ppopgi.core.Run
import java.io.File
import org.junit.Test

/** Writes what a few grabs look like, for tools to draw. Only when PEEK names a file. */
class Peek {
    @Test fun peek() {
        val path = System.getenv("PEEK") ?: return; val out = StringBuilder(); val run = Run((System.getenv("SEED") ?: "3").toInt()); var n = 0
        fun frame() { val c = run.claw; out.append("F ${run.phase} ${c.open} ${run.load} ${run.holds} ${run.strain} ${run.made}\n"); for (t in run.pile.toys) out.append("T ${t.kind.ordinal} ${t.x} ${t.y} ${t.r} ${if (t.held) 1 else 0}\n"); for (r in c.rods) out.append("R ${r.ax} ${r.ay} ${r.bx} ${r.by}\n") }
        while (run.phase == Phase.POUR) run.step()
        for (x in floatArrayOf(6f, 4.2f, 8.3f)) {
            run.point(x); repeat(140) { run.step() }; run.let(); var t = 0
            while (run.phase != Phase.AIM && run.phase != Phase.LOST && run.phase != Phase.CLEARED) { if (t % 34 == 0 && n < 60) { frame(); n++ }; run.step(); t++ }
        }
        File(path).writeText(out.toString())
    }
}
