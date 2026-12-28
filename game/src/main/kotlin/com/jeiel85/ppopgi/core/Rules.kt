package com.jeiel85.ppopgi.core

import kotlin.math.pow
import kotlin.math.roundToInt

/** Every number that decides how the machine feels. The glass is 10 wide inside; the floor is at 0; the chute is on the left behind a wall. */
object Rules {
    const val STEP = 1f / 120
    const val WIDTH = 10f
    /** Where the trolley runs, and how long the rope is when it is up. */
    const val RAIL = 12f
    const val ROPE = 1.5f
    const val CHUTE = 2.55f
    const val WALL = 5.3f

    const val FALL = 26f
    const val TURNS = 6
    /** How much of the sideways slip between two things is stopped. */
    const val RUB = .32f
    const val BOUNCE = .10f

    /** The trolley: how fast, how quickly it gets there; by itself, loaded, it goes home so fast. */
    const val DASH = 9f
    const val PULL = 34f
    const val HOME = 2.9f
    const val DOWN = 9f
    const val UP = 5.2f
    const val CLOSING = 1.9f
    const val SLIDE = 1.4f
    /** How large the claw is at first. */
    const val CLAW = .90f
    const val SWING = .9f

    /** What the claw can hold at first (in weights: a middling toy weighs 1), and how long it takes to grow tired. */
    const val GRIP = 1.5f
    const val TIRED = 5f

    const val GRABS = 5
    /** The box is filled until the toys in it cover so much. */
    const val FULL = 25f
    const val MORE = 4.5f
    const val SLOTS = 6
    const val OFFERS = 3
    /** Tickets for each step of a part that is taken out (the cheapest costs 3). */
    const val BACK = 2

    /** What has to be made in a round. */
    fun target(round: Int): Int { val raw = 50.0 * 1.62.pow(round - 1); val step = if (raw < 200) 5 else if (raw < 2000) 10 else 100; return (raw / step).roundToInt() * step }
    fun boss(round: Int) = round % 3 == 0
    const val TICKETS = 3
    /** What a run brings for the runs to come. */
    fun coins(round: Int, out: Int, till: Int) = ((round * 5 + out) * (1 + .2f * till)).toInt()
}

enum class Family { SEA, WOOD, KITCHEN, NIGHT }
/** The toys: how large, what they are worth. */
enum class Kind(val family: Family, val r: Float, val worth: Int) {
    SHRIMP(Family.SEA, .40f, 5), CHICK(Family.WOOD, .42f, 5), BEAN(Family.KITCHEN, .38f, 5), BAT(Family.NIGHT, .42f, 5),
    OCTOPUS(Family.SEA, .58f, 10), TOAD(Family.WOOD, .56f, 10), DUMPLING(Family.KITCHEN, .54f, 10), GHOST(Family.NIGHT, .58f, 10),
    PUFFER(Family.SEA, .76f, 20), BEAR(Family.WOOD, .80f, 20), POTATO(Family.KITCHEN, .74f, 20), PUMPKIN(Family.NIGHT, .78f, 20),
    WHALE(Family.SEA, 1.08f, 45), BOAR(Family.WOOD, 1.02f, 45), POT(Family.KITCHEN, 1.0f, 45), YETI(Family.NIGHT, 1.10f, 45);
    /** 0 small, 1 middling, 2 large, 3 huge. */
    val size get() = ordinal / 4
    val weight get() = (r / .57f).pow(2)
    val area get() = r * r * 3.1416f
}

/** What is built into the machine in one run. */
enum class Part(val most: Int, val price: Int) {
    WIDE(3, 4), MOTOR(3, 4), COOLER(3, 3), COIN(2, 6), LOW(2, 4), HOPPER(3, 3), SPRING(2, 4), MAGNET(2, 5),
    SEA(3, 4), WOOD(3, 4), KITCHEN(3, 4), NIGHT(3, 4), TWINS(3, 4), TINY(3, 3), BIG(3, 4), EMPTY(3, 3), LAST(2, 5), FIRST(3, 3), GILD(3, 4), TRIO(2, 6);
    /** Whether it changes how the machine moves, not how it counts. */
    val works get() = ordinal <= MAGNET.ordinal
}
/** What the owner does to the machine in every third round. */
enum class Trick { NONE, HEAVY, SMALL, SLIPPERY, FEWER, WINDY }
