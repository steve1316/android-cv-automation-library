package com.steve1316.automation_library.utils

import kotlin.random.Random

/** Random press lengths and gaps that make taps look like a finger rather than a burst of identical instant taps. */
object TapTiming {
    /** The shortest press of a tap, in milliseconds. */
    const val PRESS_MIN_MS = 40L

    /** The longest press of a tap, in milliseconds. */
    const val PRESS_MAX_MS = 90L

    /** The shortest time from the start of one tap to the start of the next, in milliseconds. It outlasts the longest press. */
    const val GAP_MIN_MS = 180L

    /** The longest time from the start of one tap to the start of the next, in milliseconds. */
    const val GAP_MAX_MS = 380L

    /** The wait after the last tap, in milliseconds. A swipe sent before the press ends would cancel the tap. */
    const val SETTLE_MS = 150L

    /**
     * Picks how long a tap holds the screen.
     *
     * @param random The source of randomness. Tests pass a seeded one.
     * @returns The press length in milliseconds, from `PRESS_MIN_MS` to `PRESS_MAX_MS`.
     */
    fun pressMs(random: Random = Random.Default): Long = (PRESS_MIN_MS..PRESS_MAX_MS).random(random)

    /**
     * Picks the time between the starts of two taps in a row.
     *
     * @param random The source of randomness. Tests pass a seeded one.
     * @returns The gap in milliseconds, from `GAP_MIN_MS` to `GAP_MAX_MS`.
     */
    fun gapMs(random: Random = Random.Default): Long = (GAP_MIN_MS..GAP_MAX_MS).random(random)
}
