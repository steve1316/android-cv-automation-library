package com.steve1316.automation_library.utils

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import com.steve1316.automation_library.data.SharedData
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Remembers on disk that a run is in progress. A run that ends normally clears it, so one left behind means the app was killed in the middle of that run.
 */
object UnfinishedRun {
    private val TAG: String = "${SharedData.loggerTag}UnfinishedRun"

    /** File in the app's internal storage that holds the process id of the run in progress. */
    private const val FILE_NAME = "run_in_progress"

    /**
     * Marks a run as in progress.
     *
     * @param context The application's context.
     */
    fun begin(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).writeText(Process.myPid().toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to mark the run as in progress: ${e.message}")
        }
    }

    /**
     * Marks the run as ended.
     *
     * @param context The application's context.
     */
    fun end(context: Context) {
        File(context.filesDir, FILE_NAME).delete()
    }

    /**
     * Explains why the last run was cut off.
     *
     * @param context The application's context.
     * @return What Android recorded about the kill, or null when the last run ended normally.
     */
    fun describe(context: Context): String? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val unknown = "The last run was cut off because the app was killed. Android kept no reason for it"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return unknown
        return try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val exit = manager.getHistoricalProcessExitReasons(context.packageName, file.readText().trim().toInt(), 1).firstOrNull() ?: return unknown
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(exit.timestamp))
            val detail = exit.description?.let { " ($it)" } ?: ""
            "The last run was cut off at $time because ${causeOf(exit.reason)}$detail"
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read why the last run was cut off: ${e.message}")
            unknown
        }
    }

    /**
     * Puts one of Android's exit reasons into words.
     *
     * @param reason One of the `ApplicationExitInfo.REASON_` values.
     * @return The cause, worded to follow "because".
     */
    internal fun causeOf(reason: Int): String =
        when (reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> "Android killed the app for low memory"
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "the app crashed"
            ApplicationExitInfo.REASON_ANR -> "the app stopped responding"
            ApplicationExitInfo.REASON_SIGNALED -> "the system killed the app"
            ApplicationExitInfo.REASON_USER_REQUESTED -> "the app was force stopped, swiped away or updated"
            else -> "the app was killed, reason code $reason"
        }
}
