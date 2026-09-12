package com.duoopen.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import com.duoopen.effect.DuoAnimationController
import com.duoopen.effect.DuoAnimationState
import com.duoopen.fold.DuoShader
import com.duoopen.motion.MotionDetector
import com.duoopen.motion.MotionGesture
import com.duoopen.motion.MotionSource
import com.duoopen.settings.DuoSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/**
 * System-wide accessibility overlay service driving the Duo Motion visual effect.
 *
 * Pipeline A: Screenshot acquisition on service start or display changes, producing a HardwareBuffer.
 * Pipeline B: Sensor motion detection -> gesture recognition -> Choreographer animation trajectory.
 * The screenshot texture is reused for all motion animation frames (no re-capturing per frame or sensor event).
 */
class FoldOverlayService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = MainScope()

    lateinit var motionSource: MotionSource
        private set
    lateinit var motionDetector: MotionDetector
        private set
    lateinit var animController: DuoAnimationController
        private set

    private lateinit var displayManager: DisplayManager
    private var windowManager: WindowManager? = null

    private var overlayView: FoldOverlayView? = null
    private var currentBitmap: Bitmap? = null
    private var isCapturing = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                requestSnapshot()
            }
        }
    }

    private val demoReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = playDemo()
    }
    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        if (!receiverRegistered) {
            registerReceiver(demoReceiver, IntentFilter(ACTION_DEMO), RECEIVER_EXPORTED)
            receiverRegistered = true
        }

        displayManager = getSystemService(DisplayManager::class.java)
        displayManager.registerDisplayListener(displayListener, handler)

        animController = DuoAnimationController { state ->
            onAnimationStep(state)
        }

        motionDetector = MotionDetector { gesture ->
            // Sensor callback fires on the sensor thread; post to main thread so that
            // Choreographer.getInstance(), takeScreenshot(), and addView() all work.
            handler.post { onMotionGesture(gesture) }
        }

        motionSource = MotionSource(this).apply {
            setListener { sample ->
                // Sensor events are delivered on the main thread (via handler passed to start()).
                motionDetector.processSample(sample, DuoSettings.config.value)
            }
            start(handler)  // Deliver sensor events directly on the main looper.
        }

        Log.i(TAG, "Connected. Motion source gyro available: ${motionSource.isAvailable()}")
        requestSnapshot()
    }

    override fun onDestroy() {
        instance = null
        if (receiverRegistered) {
            unregisterReceiver(demoReceiver)
            receiverRegistered = false
        }
        motionSource.stop()
        motionDetector.reset()
        animController.cancel()
        displayManager.unregisterDisplayListener(displayListener)
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    private fun defaultDisplay(): Display? = displayManager.getDisplay(Display.DEFAULT_DISPLAY)

    private fun onMotionGesture(gesture: MotionGesture) {
        val config = DuoSettings.config.value
        if (!config.motionEnabled) return
        Log.i(TAG, "Gesture detected: strength=%.2f dir=%.1f disp=%.1f peakVel=%.1f".format(
            gesture.strength, gesture.direction, gesture.angularDisplacementDegrees, gesture.peakVelocityDegreesPerSecond
        ))

        val bmp = currentBitmap
        if (bmp == null || bmp.isRecycled) {
            // No valid bitmap yet — wait for snapshot before triggering animation
            // so that onAnimationStep has a bitmap to create the overlay with.
            if (!isCapturing) {
                requestSnapshot {
                    animController.trigger(gesture, config.animationDurationMs)
                }
            }
            // If already capturing, drop this gesture — the in-flight snapshot will
            // be ready for the next gesture (avoids invisible animation with no bitmap).
        } else {
            // Bitmap is valid; trigger immediately regardless of any background refresh.
            animController.trigger(gesture, config.animationDurationMs)
        }
    }

    private fun onAnimationStep(state: DuoAnimationState) {
        val view = overlayView
        if (state.active && state.progress >= DuoShader.FLAT_EPSILON) {
            if (view == null) {
                val bmp = currentBitmap
                if (bmp != null && !bmp.isRecycled) {
                    showOverlay(bmp, state)
                }
            } else {
                view.animState = state
            }
        } else if (!state.active && view != null) {
            dismissOverlay()
        }
    }

    private fun requestSnapshot(onComplete: (() -> Unit)? = null) {
        if (isCapturing) return
        isCapturing = true
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                isCapturing = false
                val buffer = result.hardwareBuffer
                val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                buffer.close()

                if (bitmap != null) {
                    currentBitmap?.recycle()
                    currentBitmap = bitmap
                    overlayView?.let { view ->
                        // Recreate view with fresh texture if currently displayed
                        dismissOverlay()
                    }
                }
                onComplete?.invoke()
            }

            override fun onFailure(errorCode: Int) {
                isCapturing = false
                Log.w(TAG, "Screenshot failed: $errorCode")
                onComplete?.invoke()
            }
        })
    }

    private fun showOverlay(bitmap: Bitmap, initialCompletedState: DuoAnimationState) {
        val display = defaultDisplay() ?: return
        val wm = windowManager ?: createDisplayContext(display)
            .createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
            .getSystemService(WindowManager::class.java)
            .also { windowManager = it }

        val view = FoldOverlayView(this, bitmap).apply {
            config = DuoSettings.config.value
            animState = initialCompletedState
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "DuoOpenMotionOverlay"
        }

        try {
            wm.addView(view, params)
            overlayView = view
            OverlayState.setRunning(true)
        } catch (e: Exception) {
            Log.e(TAG, "addView failed", e)
        }
    }

    private fun dismissOverlay() {
        val view = overlayView ?: return
        overlayView = null
        try {
            windowManager?.removeViewImmediate(view)
        } catch (e: Exception) {
            Log.w(TAG, "removeViewImmediate failed", e)
        }
        OverlayState.setRunning(false)
    }

    private fun removeOverlay() {
        dismissOverlay()
        currentBitmap?.recycle()
        currentBitmap = null
    }

    /** Plays a demo / test animation. */
    fun playDemo(strength: Float = 0.85f, direction: Float = 1.0f) {
        if (currentBitmap == null && !isCapturing) {
            requestSnapshot {
                animController.triggerSimulated(strength, direction, DuoSettings.config.value.animationDurationMs)
            }
        } else {
            animController.triggerSimulated(strength, direction, DuoSettings.config.value.animationDurationMs)
        }
    }

    companion object {
        private const val TAG = "DuoOverlayService"
        const val ACTION_DEMO = "com.duoopen.DEMO"

        @Volatile
        var instance: FoldOverlayService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val self = ComponentName(context, FoldOverlayService::class.java)
            return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.let { s -> ComponentName(s.packageName, s.name) } == self }
        }
    }
}
