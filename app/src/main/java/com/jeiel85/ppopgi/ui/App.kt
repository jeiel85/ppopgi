package com.jeiel85.ppopgi.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.jeiel85.ppopgi.core.Best
import com.jeiel85.ppopgi.core.Machine
import com.jeiel85.ppopgi.shop.Ads
import com.jeiel85.ppopgi.shop.Shop

/** The screens of the game: the studio's mark, the title with its menu, and the machine. */
enum class Screen { Logo, Title, Play }

/** A little shake in the hand: a tick (the claw comes down on something), a good one (a toy won), a bad one (a toy slipped). */
enum class Shake { Tick, Good, Bad }
private fun View.shake(s: Shake) = performHapticFeedback(when (s) {
    Shake.Tick -> HapticFeedbackConstants.CLOCK_TICK
    Shake.Good -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    Shake.Bad -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
})

/** What is kept, as a screen shows it: plain numbers, so that a screen is drawn again when they change (the record itself is not something Compose watches). `have` is how many of each kind of toy were ever won. */
data class Record(val most: Int, val runs: Int, val have: List<Int>) {
    val kinds get() = have.count { it > 0 }
    val any get() = runs > 0 || kinds > 0
}

/** What the player set: sound, and the shakes in the hand. `keep` writes a setting down under its name. */
class Taste(sound: Boolean, feel: Boolean, private val keep: (String, Boolean) -> Unit) {
    var sound by mutableStateOf(sound); private set
    var feel by mutableStateOf(feel); private set
    fun sound(on: Boolean) { sound = on; keep("sound", on) }
    fun feel(on: Boolean) { feel = on; keep("feel", on) }
}

/**
 * The whole game: the studio's mark when it is opened, then the title, which is the front of the machine with the menu for its buttons. From there a run is started (one goes in through the glass), or the shelf, how to play,
 * the settings and the credits are opened; from the machine back to the title (a run that is not over is kept, and can be gone on with).
 * `first` is the screen to begin on and `at` the machine to begin with (tools/play.py asks for both). `page` is for drawing the title with a page open ("shelf", "how", "settings", "credits").
 * `tell`, if given, is told which screen is up: "screen title -", "screen title settings", "screen play -".
 */
@Composable
fun App(best: Best, sound: Sounds, taste: Taste, shop: Shop, ads: Ads, save: () -> Unit, buy: () -> Unit, version: String, awake: Boolean = true, first: Screen = Screen.Logo,
        at: Machine? = null, page: String = "", frozen: Boolean = false, tell: ((String) -> Unit)? = null) {
    var screen by rememberSaveable { mutableStateOf(first) }
    var open by rememberSaveable { mutableStateOf(page) }
    val pit = remember { if (at != null) Pit(at) else Pit() }
    // (Counted up when what is kept is wiped: it is not something Compose watches.)
    var wiped by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    val feel = remember(view) { { s: Shake -> if (taste.feel) view.shake(s) } }

    if (tell != null) LaunchedEffect(screen, open) { tell("screen ${screen.name.lowercase()} ${if (screen == Screen.Title && open != "") open else "-"}") }

    Box(Modifier.fillMaxSize()) {
        // (Behind the title that comes and goes the machine is still there, until the title covers it.)
        AnimatedVisibility(screen == Screen.Play, enter = fadeIn(tween(1)), exit = fadeOut(tween(60, 400))) {
            Arcade(pit, best, sound, taste.sound, setSound = { taste.sound(!taste.sound) }, save = save, on = screen == Screen.Play, awake = awake, frozen = frozen, ads = ads, feel = feel, leave = { screen = Screen.Title }, tell = tell)
        }
        val glass = TransformOrigin(.5f, .42f)
        AnimatedVisibility(screen == Screen.Title, enter = scaleIn(tween(400), 2.2f, glass) + fadeIn(tween(300)), exit = scaleOut(tween(420), 2.2f, glass) + fadeOut(tween(420))) {
            Box(Modifier.fillMaxSize()) {
                val record = remember(wiped) { Record(best.most, best.runs, best.kept.toList()) }
                // (Under an open page the title is not there for a screen reader: only the page is read and touched.)
                Box(if (open != "") Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) {
                    Title(record, pit.under, sound, ads, frozen, start = { if (pit.game.begun) pit.renew(); screen = Screen.Play }, resume = { screen = Screen.Play }, show = { open = it })
                }
                // (The page that is going away is still drawn while it goes.)
                var last by remember { mutableStateOf(open) }
                if (open != "") last = open
                BackHandler(open != "") { open = "" }
                AnimatedVisibility(open != "", enter = scaleIn(tween(260), .82f) + fadeIn(tween(200)), exit = scaleOut(tween(200), .82f) + fadeOut(tween(180))) {
                    when (last) {
                        "shelf" -> Shelf(record) { open = "" }
                        "how" -> How(frozen) { open = "" }
                        // (A run under way holds toys that were on the shelf: wiped, it goes too.)
                        "settings" -> Settings(taste, shop, record, pit.under, version, buy, wipe = { best.wipe(); if (pit.game.begun) pit.renew(); save(); wiped++ }) { open = "" }
                        else -> Credits(version) { open = "" }
                    }
                }
            }
        }
        AnimatedVisibility(screen == Screen.Logo, enter = fadeIn(), exit = fadeOut(tween(360))) { Logo({ if (screen == Screen.Logo) screen = Screen.Title }, frozen) }
    }
}
