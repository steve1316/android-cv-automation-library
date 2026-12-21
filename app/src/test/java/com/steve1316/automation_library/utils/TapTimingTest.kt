package com.steve1316.automation_library.utils

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Unit tests for the random press and gap of `TapTiming`. */
class TapTimingTest {
    private val samples = 2000

    @Test
    fun pressStaysWithinItsRange() {
        val random = Random(1)
        val presses = List(samples) { TapTiming.pressMs(random) }
        assertTrue(presses.all { it in 40L..90L })
        assertTrue(presses.min() == 40L && presses.max() == 90L)
    }

    @Test
    fun gapStaysWithinItsRange() {
        val random = Random(2)
        val gaps = List(samples) { TapTiming.gapMs(random) }
        assertTrue(gaps.all { it in 180L..380L })
        assertTrue(gaps.min() == 180L && gaps.max() == 380L)
    }

    @Test
    fun nextGestureNeverCutsOffAPress() {
        // A new gesture cancels one still in progress, so the press must have ended with room to spare.
        assertTrue(TapTiming.GAP_MIN_MS >= TapTiming.PRESS_MAX_MS + 50)
        assertTrue(TapTiming.SETTLE_MS >= TapTiming.PRESS_MAX_MS + 50)
    }
}
