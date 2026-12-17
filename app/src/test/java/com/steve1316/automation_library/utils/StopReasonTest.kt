package com.steve1316.automation_library.utils

import android.app.ApplicationExitInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the words the log uses to say why a run stopped. */
class StopReasonTest {
    @Test
    fun everyStopSourceHasItsOwnReason() {
        val reasons = StopSource.values().map { it.reason }
        assertEquals(reasons.size, reasons.toSet().size)
        // The log line adds the period itself.
        assertTrue(reasons.toString(), reasons.none { it.isBlank() || it.endsWith(".") })
    }

    @Test
    fun causeOfNamesTheCommonKills() {
        assertEquals("Android killed the app for low memory", UnfinishedRun.causeOf(ApplicationExitInfo.REASON_LOW_MEMORY))
        assertEquals("the app crashed", UnfinishedRun.causeOf(ApplicationExitInfo.REASON_CRASH_NATIVE))
        assertEquals("the app was force stopped, swiped away or updated", UnfinishedRun.causeOf(ApplicationExitInfo.REASON_USER_REQUESTED))
    }

    @Test
    fun causeOfKeepsTheCodeOfAnUnknownKill() {
        assertEquals("the app was killed, reason code 999", UnfinishedRun.causeOf(999))
    }
}
