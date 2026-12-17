package com.steve1316.automation_library.utils

/**
 * What asked for a run to stop. The log and the run report name it, so a press of a button is never confused with the app being killed.
 *
 * @property reason The sentence written to the log and the run report.
 */
enum class StopSource(val reason: String) {
    /** The floating overlay button was pressed during a run. */
    OVERLAY_BUTTON("You pressed the overlay button"),

    /** The floating overlay button was dismissed during a run. */
    OVERLAY_DISMISSED("You dismissed the overlay button"),

    /** The notification's Stop action was pressed. */
    NOTIFICATION("You pressed Stop in the notification"),

    /** The consuming app's own Stop button was pressed. */
    APP("You pressed Stop in the app"),

    /** A developer tool asked for the stop. */
    DEV_SERVER("The dev server asked for a stop"),

    /** The service was shut down and nothing above asked for it, such as Android's own control for ending the screen capture. */
    CAPTURE_ENDED("Screen capture ended without a Stop press"),
}
