package com.jeiel85.ppopgi.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What the machine asks to hear. The screen knows only this, so that it can be drawn where nothing can sound (the previews). */
interface Sounds {
    /** The motor: 0 is off, anything else is how high it hums (1 going sideways, lower going down, higher coming up). */
    fun motor(pitch: Float)
    /** The claw was let go: a coin is spent. */
    fun coin()
    /** The claw closes. */
    fun clack()
    /** It has a toy. */
    fun got()
    /** It closed on nothing. */
    fun missed()
    /** The toy slips out of it. */
    fun slipped()
    /** A toy falls down the chute. */
    fun won()
    /** The coins are spent. */
    fun end()
}

/** Small sounds made here instead of shipped as files. */
class Sound(context: Context) : Sounds {
    /** (Turned off, the motor stops humming at once.) */
    var on = true
        set(value) { field = value; if (!value) motor(0f) }
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val dir = context.cacheDir
    @Volatile private var hum: Int? = null
    @Volatile private var ting: Int? = null
    @Volatile private var snap: Int? = null
    @Volatile private var up: Int? = null
    @Volatile private var low: Int? = null
    @Volatile private var slide: Int? = null
    @Volatile private var tune: Int? = null
    @Volatile private var fall: Int? = null
    /** The motor's hum, while it is heard. */
    private var humming = 0

    init {
        // Making the waves takes a moment on a slow phone, so the game starts without waiting for them.
        thread(name = "sound", priority = Thread.MIN_PRIORITY) {
            /** A hiss that is the same every time: a number between -1 and 1 for each sample. */
            fun hiss(t: Double) = (sin((t * RATE).toInt() * 12.9898) * 43758.5453).let { it - Math.floor(it) } * 2 - 1
            /** A soft struck note. */
            fun note(t: Double, at: Double, pitch: Double, dies: Double) = if (t < at) 0.0 else (t - at).let { d -> (sin(2 * PI * pitch * d) + .3 * sin(4 * PI * pitch * d)) * exp(-dies * d) * (d / .004).coerceAtMost(1.0) }
            // The hum goes round and round: every part of it fits a whole number of times into its half second, and it does not die away at its end.
            hum = load("hum-v1", .5, fades = false) { t -> (sin(2 * PI * 96 * t) * .5 + sin(2 * PI * 192 * t) * .22 + sin(2 * PI * 288 * t) * .1) * (1 + .18 * sin(2 * PI * 8 * t)) * .5 }
            ting = load("ting-v1", .25) { t -> note(t, 0.0, 1760.0, 30.0) * .18 + note(t, .05, 2637.0, 26.0) * .15 }
            snap = load("snap-v1", .12) { t -> (hiss(t) * exp(-90 * t) * .35 + sin(2 * PI * 900 * t) * exp(-70 * t) * .22) * (t / .001).coerceAtMost(1.0) }
            up = load("up-v1", .4) { t -> note(t, 0.0, 659.25, 14.0) * .2 + note(t, .08, 987.77, 14.0) * .2 }
            low = load("low-v1", .3) { t -> note(t, 0.0, 196.0, 12.0) * .28 }
            slide = load("slide-v1", .4) { t -> sin(2 * PI * (520 * t - 600 * t * t)) * exp(-6 * t) * (t / .004).coerceAtMost(1.0) * .28 }
            tune = load("tune-v1", .95) { t -> (note(t, 0.0, 783.99, 9.0) + note(t, .09, 987.77, 9.0) + note(t, .18, 1174.66, 9.0) + note(t, .27, 1567.98, 6.0)) * .17 }
            fall = load("fall-v1", .95) { t -> (note(t, 0.0, 523.25, 6.0) + note(t, .17, 392.0, 6.0) + note(t, .34, 329.63, 5.0)) * .24 }
        }
    }

    override fun motor(pitch: Float) {
        val id = hum
        if (pitch <= 0f || !on || id == null) { if (humming != 0) { pool.stop(humming); humming = 0 }; return }
        if (humming == 0) humming = pool.play(id, .2f, .2f, 2, -1, pitch) else pool.setRate(humming, pitch)
    }
    override fun coin() = play(ting, .5f)
    override fun clack() = play(snap, .6f)
    override fun got() = play(up, .55f)
    override fun missed() = play(low, .5f)
    override fun slipped() = play(slide, .55f)
    override fun won() = play(tune, .6f)
    override fun end() = play(fall, .6f)
    fun release() = pool.release()

    private fun play(id: Int?, volume: Float) { if (on && id != null) pool.play(id, volume, volume, 1, 0, 1f) }

    private fun load(name: String, seconds: Double, fades: Boolean = true, wave: (Double) -> Double): Int? = try {
        val file = File(dir, "$name.wav"); val n = (RATE * seconds).toInt()
        // Written once and kept; a half-written file from a killed app never gets the final name.
        if (!file.exists()) {
            val part = File.createTempFile(name, ".part", dir)
            DataOutputStream(part.outputStream().buffered()).use { o ->
                fun le(v: Int, bytes: Int) = repeat(bytes) { o.write(v shr (8 * it)) }
                o.writeBytes("RIFF"); le(36 + n * 2, 4); o.writeBytes("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2); le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); o.writeBytes("data"); le(n * 2, 4)
                for (i in 0 until n) le((wave(i / RATE.toDouble()).coerceIn(-1.0, 1.0) * (if (fades) ((n - i) / 1500.0).coerceAtMost(1.0) else 1.0) * 32000).toInt(), 2)
            }
            if (!part.renameTo(file)) throw IOException("cannot rename $part")
        }
        pool.load(file.path, 1)
    } catch (e: IOException) { Log.w("Ppopgi", "no sound: $name could not be written", e); null }

    private companion object { const val RATE = 22050 }
}
