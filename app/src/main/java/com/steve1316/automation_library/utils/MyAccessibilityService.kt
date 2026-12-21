package com.steve1316.automation_library.utils

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.steve1316.automation_library.R
import com.steve1316.automation_library.data.SharedData
import java.io.FileNotFoundException

/**
 * Contains the Accessibility service that will allow the app to programmatically perform gestures on the screen.
 *
 * AccessibilityService by itself has a native bug when force-stopped: https://stackoverflow.com/questions/67410929/accessibility-service-does-not-restart-when-manually-re-enabled-after-app-force
 */
@SuppressLint("AccessibilityPolicy")
class MyAccessibilityService : AccessibilityService() {
    private var appName: String = ""

    // The service is its own context, so this is usable before onServiceConnected() runs, e.g. in onDestroy() after an early stop.
    private val myContext: Context get() = this

    /** The width and height of each template image tapped so far, keyed by image name. */
    private val templateSizes = mutableMapOf<String, Pair<Int, Int>>()

    /** Packages of the enabled keyboards, read once. A keyboard opening over the game never pauses the run. */
    private val inputMethodPackages: Set<String> by lazy {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).enabledInputMethodList.map { it.packageName }.toSet()
    }

    companion object {
        private const val tag: String = "${SharedData.loggerTag}MyAccessibilityService"

        // Other classes need this static reference to this service as calling dispatchGesture() would not work.
        @SuppressLint("StaticFieldLeak")
        private lateinit var instance: MyAccessibilityService

        var enableTextToPaste: Boolean = false
        var textToPaste: String = ""

        /**
         * Flag to control whether gestures are allowed to be dispatched.
         * This prevents infinite input sending when the bot is interrupted.
         */
        @Volatile
        var isGestureAllowed: Boolean = true

        /**
         * Reads the app in front right now: the window focused at this moment, falling back to the app recorded from window changes when that
         * window is System UI, a keyboard, or unreadable.
         *
         * @return The app in front, or null when unknown.
         */
        fun currentForeground(): String? {
            if (!::instance.isInitialized) return FocusWatch.foregroundPackage
            val rules = FocusRules(gamePackages = BotHold.gamePackages, ownPackage = instance.packageName, inputMethodPackages = instance.inputMethodPackages)
            return FocusWatch.currentForeground(instance.activeWindowPackage(), FocusWatch.foregroundPackage, rules)
        }

        /**
         * Returns a static reference to this class.
         *
         * @return Static reference to MyAccessibilityService.
         */
        fun getInstance(): MyAccessibilityService {
            if (!::instance.isInitialized) {
                throw IllegalStateException("Accessibility Service not initialized. Disable and re-enable the Accessibility Service.")
            }
            if (!BotService.isRunning) {
                throw IllegalStateException("Accessibility Service is not running. Enable the Accessibility Service.")
            }
            return instance
        }

        /**
         * Disable gestures to prevent them from being dispatched. Called when interrupting the bot thread.
         */
        fun disableGestures() {
            isGestureAllowed = false
            // Force memory visibility by reading the value back.
            val verify = isGestureAllowed
            Log.d(tag, "Gestures have been disabled. Verification: $verify")
            Log.d(tag, "Thread: ${Thread.currentThread().name}, Interrupted: ${Thread.currentThread().isInterrupted}")
        }

        /**
         * Re-enable gestures. Called when starting the bot.
         */
        fun enableGestures() {
            isGestureAllowed = true
            Log.d(tag, "Gestures have been enabled.")
        }

        /**
         * Closes the notification shade so the screen behind it, usually the game, is visible again. Does nothing if the service is not connected.
         *
         * @param context Used for the broadcast fallback before Android 12.
         */
        fun dismissNotificationShade(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (::instance.isInitialized) instance.performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            } else {
                @Suppress("DEPRECATION")
                context.sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
            }
        }

        /**
         * Check if the current thread has been interrupted and throw InterruptedException if so.
         * This ensures gestures stop immediately when the thread is interrupted.
         */
        fun checkInterruption() {
            if (Thread.currentThread().isInterrupted) {
                Log.d(tag, "Thread interrupt detected. Throwing InterruptedException.")
                throw InterruptedException("Thread was interrupted.")
            }
        }

        /**
         * Check if this service is alive and running.
         *
         * @param context The application context.
         * @return True if the service is alive.
         */
        fun checkStatus(context: Context): Boolean {
            val manager = context.getSystemService(ACTIVITY_SERVICE) as ActivityManager
            for (serviceInfo in manager.getRunningServices(Integer.MAX_VALUE)) {
                if (serviceInfo.service.className.contains("MyAccessibilityService")) {
                    return true
                }
            }
            return false
        }
    }

    override fun onServiceConnected() {
        instance = this
        appName = myContext.getString(R.string.app_name)

        Log.d(tag, "Accessibility Service for $appName is now running.")
        AndroidComponents.showCustomToast(myContext, "Accessibility Service for $appName is now running.", 1000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Track the app in front, and pause an opted-in run when the game leaves the screen.
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) onWindowStateChanged(event)

        if (enableTextToPaste &&
            event?.source != null &&
            textToPaste != "" &&
            (
                event.source?.className.toString().contains(EditText::class.java.simpleName) ||
                    event.source?.className.toString().contains("android.widget.EditText")
            )
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Log.d(tag, "Copying the text $textToPaste to paste into the EditText android component.")

                // Create the argument object to get ready to paste the text.
                val arguments = Bundle()
                arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToPaste)

                if (event.source?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments) ?: false) {
                    Log.d(tag, "Successfully pasted the text $textToPaste")
                } else {
                    Log.e(tag, "Failed to paste the text $textToPaste")
                }
            } else {
                Log.d(tag, "[LEGACY] Copying the text $textToPaste to paste into the EditText android component.")
                event.source?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)

                val clipboard = myContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Text to Paste", textToPaste)
                clipboard.setPrimaryClip(clip)

                Log.d(tag, "[LEGACY] Clipboard contents to paste: ${clipboard.primaryClip}")

                if (event.source?.performAction(AccessibilityNodeInfo.ACTION_PASTE) ?: false) {
                    Log.d(tag, "[LEGACY] Successfully pasted the text $textToPaste")
                } else {
                    Log.e(tag, "[LEGACY] Failed to paste the text $textToPaste")
                }
            }

            // Now reset the text to paste to prevent looping on onAccessibilityEvent().
            textToPaste = ""
        }

        return
    }

    /**
     * Passes a window change on to `FocusWatch`, which tracks the app in front and pauses an opted-in run when the game leaves the screen.
     *
     * @param event The `TYPE_WINDOW_STATE_CHANGED` event.
     */
    private fun onWindowStateChanged(event: AccessibilityEvent) {
        val change = WindowChange(event.packageName?.toString(), event.className?.toString(), activeWindowPackage())
        Log.d(tag, "Window change: $change")
        FocusWatch.onWindowChange(change, packageName, inputMethodPackages)
    }

    /**
     * Reads the package of the window that has input focus. The active window can point at a popup that already closed, such as the Play Games
     * sign-in banner, so an unreadable one falls back to the topmost app window on screen.
     *
     * @return The package name, or null when it cannot be read.
     */
    private fun activeWindowPackage(): String? =
        try {
            rootInActiveWindow?.packageName?.toString()
                ?: windows
                    .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                    .maxByOrNull { it.layer }
                    ?.root
                    ?.packageName
                    ?.toString()
        } catch (_: Exception) {
            null
        }

    override fun onInterrupt() {
        return
    }

    override fun onDestroy() {
        super.onDestroy()

        Log.d(tag, "Accessibility Service for $appName is now stopped.")
        AndroidComponents.showCustomToast(myContext, "Accessibility Service for $appName is now stopped.", 1000)
    }

    /**
     * This receiver will wait the specified seconds to account for ping or loading.
     * Uses Thread.sleep() which properly throws InterruptedException when the thread is interrupted.
     */
    private fun Double.wait() {
        Thread.sleep((this@wait * 1000).toLong())
    }

    /**
     * Randomizes the tap location to be within the dimensions of the specified image.
     *
     * @param x The original x location for the tap gesture.
     * @param y The original y location for the tap gesture.
     * @param imageName The name of the image to acquire its dimensions for tap location randomization. Defaults to null which will then default to a region of 25x25.
     * @return Pair of integers that represent the newly randomized tap location.
     */
    private fun randomizeTapLocation(x: Double, y: Double, imageName: String? = null): Pair<Int, Int> {
        if (imageName == null) {
            return Pair(x.toInt(), y.toInt())
        }

        // A template's size never changes, so it is read once. Repeated taps on the same image skip the asset read.
        val dimensions: Pair<Int, Int> =
            templateSizes.getOrPut(imageName) {
                try {
                    val newImageSubFolder =
                        if (SharedData.templateSubfolderPathName.last() != '/') {
                            "${SharedData.templateSubfolderPathName}/"
                        } else {
                            SharedData.templateSubfolderPathName
                        }

                    // Only the bounds are decoded, which skips the pixel buffer.
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    myContext.assets?.open("$newImageSubFolder$imageName.${SharedData.templateImageExt}").use { inputStream ->
                        BitmapFactory.decodeStream(inputStream, null, options)
                    }
                    Pair(options.outWidth, options.outHeight)
                } catch (e: FileNotFoundException) {
                    Log.e(tag, "Cannot find the image asset file: $e")
                    Log.e(tag, "Using a region of 25x25 as a fallback in order to proceed with tap location randomization.")
                    Pair(25, 25)
                }
            }

        val width = dimensions.first
        val height = dimensions.second

        // Randomize the tapping location.
        val x0: Int = (x - (width / 2)).toInt()
        val x1: Int = (x + (width / 2)).toInt()
        val y0: Int = (y - (height / 2)).toInt()
        val y1: Int = (y + (height / 2)).toInt()

        var newX: Int
        var newY: Int

        while (true) {
            // Start acquiring randomized coordinates at least 25% and at most 75% of the width and height until a valid set of coordinates has been acquired.
            val newWidth: Int = ((width * 0.25).toInt()..(width * 0.75).toInt()).random()
            val newHeight: Int = ((height * 0.25).toInt()..(height * 0.75).toInt()).random()

            newX = x0 + newWidth
            newY = y0 + newHeight

            // If the new coordinates are within the bounds of the template image, break out of the loop.
            if (newX > x0 || newX < x1 || newY > y0 || newY < y1) {
                break
            }
        }

        return Pair(newX, newY)
    }

    /**
     * Sends one tap or long press at a randomized point within the image. A tap holds for a short random time like a finger, not an instant.
     *
     * @param x The x coordinate of the point.
     * @param y The y coordinate of the point.
     * @param imageName The file name of the image, used to randomize the point within its dimensions. Null taps the exact point.
     * @param longPress Whether to long press.
     * @param pressDuration How long to hold a long press in seconds.
     * @returns True if the gesture was dispatched.
     */
    private fun dispatchTap(x: Double, y: Double, imageName: String?, longPress: Boolean, pressDuration: Double): Boolean {
        val (newX, newY) = randomizeTapLocation(x, y, imageName)
        val imageNameString: String = imageName ?: "NULL"
        val durationMs = if (longPress) (pressDuration * 1000).toLong() else TapTiming.pressMs()
        Log.d(tag, "${if (longPress) "Long pressing" else "Tapping"} $newX, $newY for image: $imageNameString for $durationMs ms")

        val tapPath = Path().apply { moveTo(newX.toFloat(), newY.toFloat()) }
        val stroke =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                GestureDescription.StrokeDescription(tapPath, 0, durationMs, false)
            } else {
                GestureDescription.StrokeDescription(tapPath, 0, durationMs)
            }
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    /**
     * Creates a tap gesture on the specified point on the screen.
     *
     * @param x The x coordinate of the point.
     * @param y The y coordinate of the point.
     * @param imageName The file name of the image to tap in order to extract its dimensions to perform tap randomization calculations. Defaults to null.
     * @param longPress Whether or not to long press. Defaults to false.
     * @param pressDuration How long to hold the press in seconds. Only used when longPress is true. Defaults to 1.0 seconds.
     * @param taps How many taps to execute. Defaults to a single tap.
     * @return True if the tap gesture was executed successfully. False otherwise.
     */
    fun tap(x: Double, y: Double, imageName: String? = null, longPress: Boolean = false, pressDuration: Double = 1.0, taps: Int = 1): Boolean {
        // Check if gestures are allowed and thread is not interrupted.
        Log.d(tag, "isGestureAllowed=$isGestureAllowed, threadInterrupted=${Thread.currentThread().isInterrupted}")
        if (!isGestureAllowed) {
            Log.w(tag, "Gestures disabled. Skipping tap at ($x, $y). isGestureAllowed=false")
            Log.w(tag, "Thread: ${Thread.currentThread().name}, Interrupted: ${Thread.currentThread().isInterrupted}")
            return false
        }

        // Hold for the open tray, and on an opted-in run abort the step here when a pause is pending.
        BotHold.checkpoint()

        // Check if thread is interrupted.
        if (Thread.currentThread().isInterrupted) {
            Log.w(tag, "Thread interrupted detected. Skipping tap.")
            throw InterruptedException("Thread was interrupted.")
        }

        val dispatchResult = dispatchTap(x, y, imageName, longPress, pressDuration)
        val longPressMs = (pressDuration * 1000).toLong()

        for (extraTap in 1 until taps) {
            // A finger lifts and lands again a moment later at a slightly different spot, so each extra tap waits a random gap and picks a new point.
            // A long press waits for its full duration instead, since a new gesture would cut it short.
            Thread.sleep(if (longPress) longPressMs else TapTiming.gapMs())

            // Check interruption and a pending pause before each additional tap.
            checkInterruption()
            BotHold.checkpoint()
            if (!isGestureAllowed) {
                Log.d(tag, "Gestures disabled during tap loop. Stopping.")
                break
            }

            dispatchTap(x, y, imageName, longPress, pressDuration)
        }

        // Wait for the last gesture to complete. For long press, wait for the full duration.
        Thread.sleep(if (longPress) longPressMs else TapTiming.SETTLE_MS)

        return dispatchResult
    }

    /**
     * Creates a scroll gesture either scrolling up or down the screen depending on the given action.
     *
     * @param scrollDown The scrolling action, either up or down the screen. Defaults to true which is scrolling down.
     * @param duration How long the scroll should take. Defaults to 500L.
     * @return True if the scroll gesture was executed successfully. False otherwise.
     */
    fun scroll(scrollDown: Boolean = true, duration: Long = 500L): Boolean {
        // Check if gestures are allowed and thread is not interrupted.
        if (!isGestureAllowed) {
            Log.w(tag, "Gestures disabled. Skipping scroll. isGestureAllowed=false")
            return false
        }

        // Hold for the open tray, and on an opted-in run abort the step here when a pause is pending.
        BotHold.checkpoint()

        if (Thread.currentThread().isInterrupted) {
            Log.w(tag, "Thread interrupted detected. Skipping scroll.")
            throw InterruptedException("Thread was interrupted.")
        }

        val scrollPath = Path()

        // Get certain portions of the screen's dimensions.
        val displayMetrics = Resources.getSystem().displayMetrics

        // Set different scroll paths for different screen sizes.
        val top: Float
        val middle: Float
        val bottom: Float
        when (displayMetrics.widthPixels) {
            1600 -> {
                top = (displayMetrics.heightPixels * 0.60).toFloat()
                middle = (displayMetrics.widthPixels * 0.20).toFloat()
                bottom = (displayMetrics.heightPixels * 0.40).toFloat()
            }
            2650 -> {
                top = (displayMetrics.heightPixels * 0.60).toFloat()
                middle = (displayMetrics.widthPixels * 0.20).toFloat()
                bottom = (displayMetrics.heightPixels * 0.40).toFloat()
            }
            else -> {
                top = (displayMetrics.heightPixels * 0.75).toFloat()
                middle = (displayMetrics.widthPixels / 2).toFloat()
                bottom = (displayMetrics.heightPixels * 0.25).toFloat()
            }
        }

        if (scrollDown) {
            // Create a Path to scroll the screen down starting from the top and swiping to the bottom.
            scrollPath.apply {
                moveTo(middle, top)
                lineTo(middle, bottom)
            }
        } else {
            // Create a Path to scroll the screen up starting from the bottom and swiping to the top.
            scrollPath.apply {
                moveTo(middle, bottom)
                lineTo(middle, top)
            }
        }

        val gesture =
            GestureDescription.Builder().apply {
                addStroke(GestureDescription.StrokeDescription(scrollPath, 0, duration))
            }.build()

        val dispatchResult = dispatchGesture(gesture, null, null)
        (duration.toDouble() / 1000).wait()

        if (!dispatchResult) {
            Log.e(tag, "Failed to dispatch scroll gesture.")
        } else {
            val direction: String =
                if (scrollDown) {
                    "down"
                } else {
                    "up"
                }
            Log.d(tag, "Scrolling $direction.")
        }

        return dispatchResult
    }

    /**
     * Creates a swipe gesture from the old coordinates to the new coordinates on the screen.
     *
     * @param oldX The x coordinate of the old position.
     * @param oldY The y coordinate of the old position.
     * @param newX The x coordinate of the new position.
     * @param newY The y coordinate of the new position.
     * @param duration How long the swipe should take. Defaults to 500L.
     * @return True if the swipe gesture was executed successfully. False otherwise.
     */
    fun swipe(oldX: Float, oldY: Float, newX: Float, newY: Float, duration: Long = 500L): Boolean {
        // Check if gestures are allowed and thread is not interrupted.
        if (!isGestureAllowed) {
            Log.w(tag, "Gestures disabled. Skipping swipe. isGestureAllowed=false")
            return false
        }

        // Hold for the open tray, and on an opted-in run abort the step here when a pause is pending.
        BotHold.checkpoint()

        if (Thread.currentThread().isInterrupted) {
            Log.w(tag, "Thread interrupted detected. Skipping swipe.")
            throw InterruptedException("Thread was interrupted.")
        }

        // Set up the Path by swiping from the old position coordinates to the new position coordinates.
        val swipePath =
            Path().apply {
                moveTo(oldX, oldY)
                lineTo(newX, newY)
            }

        val gesture =
            GestureDescription.Builder().apply {
                addStroke(GestureDescription.StrokeDescription(swipePath, 0, duration))
            }.build()

        val dispatchResult = dispatchGesture(gesture, null, null)

        // Wait for the stroke gesture to actually complete.
        (duration.toDouble() / 1000).wait()

        return dispatchResult
    }
}
