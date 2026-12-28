package com.jeiel85.ppopgi

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.jeiel85.ppopgi.core.Part
import com.jeiel85.ppopgi.core.Phase
import com.jeiel85.ppopgi.core.Rules
import com.jeiel85.ppopgi.core.grab
import com.jeiel85.ppopgi.view.Bare
import com.jeiel85.ppopgi.view.Game
import com.jeiel85.ppopgi.view.Over
import java.util.zip.Deflater
import kotlin.math.abs
import kotlin.random.Random

private val SIZE = (System.getenv("SIZE") ?: "540x1200").split("x").map { it.toInt() }
private val WIDE = SIZE[0]
private val TALL = SIZE[1]

/**
 * No words: the game in a window. "film <folder> <seed> <from> <until> <every> [round]": the game plays itself without a window,
 * and what is seen between two moments (in seconds) is saved every so many seconds, 540x1200 each (or as large as SIZE=1080x1920 in the environment says). With a round, the moments count from its beginning.
 * "monkey <seed> <minutes>": everything is pressed at random, to see whether something breaks (Monkey.kt).
 * "pages <folder>": every screen once, as after some runs.
 */
fun main(args: Array<String>) {
    val config = Lwjgl3ApplicationConfiguration(); config.setTitle("인형 뽑기")
    if (args.isEmpty()) { config.setWindowedMode(486, 1080); config.setForegroundFPS(60); Lwjgl3Application(Game(Bare("desktop", false)), config); return }
    config.setInitialVisible(false); config.setWindowedMode(270, 600); config.disableAudio(true)
    if (args[0] == "monkey") monkey(args[1].toInt(), args[2].toFloat(), "2;4820;7;9;99999;2,1,0,1,0;14,11,9,12,8,6,7,5,3,2,4,0,1,0,1,0;1,0,0,0,2,0,0,0,0,1,0,0,0,0,0,0", WIDE, TALL, config) else if (args[0] == "pages") pages(args[1], config) else film(args[1], args[2].toInt(), args[3].toFloat(), args[4].toFloat(), args[5].toFloat(), args.getOrNull(6)?.toInt() ?: 1, config)
}
/** The hand that plays: it looks at some places, goes to the best, lets go, and hurries a little on the way home. */
private class Hand(val game: Game, seed: Int) {
    private val rng = Random(seed); private var to = Float.NaN; private var held = 0f
    fun step(dt: Float) {
        val b = game.booth ?: return; val r = b.run
        if (game.over == Over.SHOP) { held += dt; if (held > 1.6f) { held = 0f; val p = Part.entries.firstOrNull { r[it] < it.most && game.ui.tap("달기 ${com.jeiel85.ppopgi.view.Words.name(it)}") && r[it] > 0 && rng.nextInt(3) == 0 }; if (p == null || rng.nextBoolean()) game.ui.tap("다음 판") }; return }
        if (game.over != Over.NONE || r.phase != Phase.AIM) { if (r.phase == Phase.CARRY && r.claw.rope < 5f) r.point(1.4f) else r.forget(); held = 0f; return }
        if (to.isNaN()) { var top = -1f; repeat(10) { val a = 3f + rng.nextFloat() * 6f; val c = r.copy(); val was = c.score; grab(c, a); val w = c.score - was + .1f; if (w > top) { top = w; to = a } } }
        r.point(to); held += dt; if (held > .9f && abs(r.claw.x - to) < .06f && abs(r.claw.turn) < .3f) { b.let(); to = Float.NaN; held = 0f }
    }
    /** Plays on unseen until a round begins. */
    fun reach(round: Int) { val r = game.booth!!.run; while (r.round < round && !r.lost) { when (r.phase) { Phase.POUR -> r.step(); Phase.CLEARED -> { r.gain(6); r.offers().forEach { r.buy(it) }; r.next() }; Phase.LOST -> break; else -> { var top = -1f; var x = 6f; repeat(12) { val a = 3f + rng.nextFloat() * 6f; val c = r.copy(); val was = c.score; grab(c, a); val w = c.score - was + .1f; if (w > top) { top = w; x = a } }; grab(r, x) } }; if (r.lost && r.round < round) { r.revive() } }; r.events.clear(); game.booth!!.hello() }
}
private fun shoot(buffer: FrameBuffer, path: String) { buffer.begin(); val p = Pixmap.createFromFrameBuffer(0, 0, WIDE, TALL); buffer.end(); PixmapIO.writePNG(FileHandle(path), p, Deflater.BEST_SPEED, true); p.dispose() }

private fun film(out: String, seed: Int, from: Float, until: Float, every: Float, round: Int, config: Lwjgl3ApplicationConfiguration) {
    val game = Game(Bare()).also { it.seed = seed; it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            game.start(); game.booth!!.taught = round > 1; val hand = Hand(game, seed); hand.reach(round); val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; var next = from; var t = 0f; val run = game.booth!!.run
            while (t < until) { hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); if (t >= next) { next += every; shoot(buffer, "$out/%03d.png".format(n++)) }; t += 1f / 60 }
            println("$n pictures, round ${run.round}, ${run.made} of ${run.target}, score ${run.score}, ${run.phase}, out ${run.out}"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}

private fun pages(out: String, config: Lwjgl3ApplicationConfiguration) {
    val host = Bare("0.3.0").also { it.write("save", "2;4820;7;9;214;2,1,0,1,0;14,11,9,12,8,6,7,5,3,2,4,0,1,0,1,0;1,0,0,0,2,0,0,0,0,1,0,0,0,0,0,0"); it.write("goals", "1;1,1,1,1,1,0,1,0,0" + ",0".repeat(21) + ";5,7,8;64,0,2") }
    val game = Game(host).also { it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL; it.seed = 11 }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; val hand = Hand(game, 3)
            fun wait(s: Float, play: Boolean = false) { var t = 0f; while (t < s) { if (play) hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); t += 1f / 60 } }
            fun shot(name: String, after: Float = 1f) { wait(after); shoot(buffer, "$out/%02d-$name.png".format(n++)) }
            shot("logo", .7f); wait(2.4f); shot("title")
            for (o in listOf(Over.GEAR, Over.GOALS, Over.BOOK, Over.SETTINGS, Over.HOW, Over.CREDITS, Over.WIPE)) { game.show(o); shot(o.name.lowercase(), .3f) }
            game.show(Over.NONE); wait(.1f); game.ui.tap("게임 시작"); wait(6f, true); game.show(Over.PAUSE); shot("pause", .3f); game.show(Over.NONE)
            val run = game.booth!!.run; hand.reach(4); var t = 0f; while (game.over != Over.SHOP && !run.lost && t < 90f) { wait(.25f, true); t += .25f }; shot("shop", 3f); Part.entries.firstOrNull { run[it] > 0 }?.let { game.ui.tap("부품 ${com.jeiel85.ppopgi.view.Words.name(it)}") }; shot("part", .3f)
            while (!run.lost) { if (run.phase == Phase.CLEARED) run.next(); if (run.phase == Phase.AIM) grab(run, Rules.CHUTE + 1.2f) else run.step() }; game.booth!!.hello(); run.events += com.jeiel85.ppopgi.core.Event.Lost(); game.show(Over.NONE); wait(2.4f); shot("lost", .8f); game.ui.tap("끝내기"); shot("result", 1.6f); println("$n pages"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}
