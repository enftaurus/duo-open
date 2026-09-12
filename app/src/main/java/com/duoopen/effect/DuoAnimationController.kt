package com.duoopen.effect

import android.view.Choreographer
import com.duoopen.motion.MotionGesture
import kotlin.math.sin

/**
 * Trajectory controller for self-contained Duo visual animations.
 *
 * Runs an attack-peak-release easing curve over time (typically 500-900ms) upon gesture trigger.
 * Driven by Choreographer vsync frames and completely independent of device orientation.
 */
class DuoAnimationController(
    private val onFrame: (state: DuoAnimationState) -> Unit,
) : Choreographer.FrameCallback {

    @Volatile
    var currentState: DuoAnimationState = DuoAnimationState()
        private set

    private var animStartTimeNanos = 0L
    private var durationNanos = 700_000_000L // default 700ms in nanos
    private var direction = 1.0f
    private var strength = 1.0f
    private var isScheduled = false
    private var isManualMode = false

    /** Starts a visual animation trajectory from a detected gesture. */
    fun trigger(gesture: MotionGesture, durationMs: Long = 700L) {
        triggerSimulated(
            strength = gesture.strength,
            direction = gesture.direction,
            durationMs = durationMs,
        )
    }

    /** Triggers a visual animation with specified parameters (useful for simulation/tests). */
    fun triggerSimulated(strength: Float, direction: Float, durationMs: Long = 700L) {
        isManualMode = false
        this.strength = strength.coerceIn(0.1f, 1.0f)
        this.direction = if (direction >= 0f) 1.0f else -1.0f
        this.durationNanos = (durationMs.coerceIn(300L, 2000L) * 1_000_000L)
        this.animStartTimeNanos = 0L // will set on first frame callback

        if (!isScheduled) {
            isScheduled = true
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** Directly sets manual progress for shader debugging/simulation slider. */
    fun setManualProgress(progress: Float, direction: Float = 1.0f, strength: Float = 1.0f) {
        cancel()
        isManualMode = true
        val p = progress.coerceIn(0.0f, 1.0f)
        val active = p > 0.001f
        currentState = DuoAnimationState(
            progress = p,
            direction = if (direction >= 0f) 1.0f else -1.0f,
            strength = strength.coerceIn(0.1f, 1.0f),
            active = active,
        )
        onFrame(currentState)
    }

    fun cancel() {
        if (isScheduled) {
            isScheduled = false
            Choreographer.getInstance().removeFrameCallback(this)
        }
        animStartTimeNanos = 0L
        if (!isManualMode) {
            currentState = DuoAnimationState(progress = 0f, active = false)
            onFrame(currentState)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        isScheduled = false
        if (isManualMode) return

        if (animStartTimeNanos == 0L) {
            animStartTimeNanos = frameTimeNanos
        }

        val elapsedNanos = frameTimeNanos - animStartTimeNanos
        val rawNormalized = (elapsedNanos.toDouble() / durationNanos.toDouble()).coerceIn(0.0, 1.0)

        // Smooth attack-peak-release curve using sin(PI * t^0.75)
        // Attack reaches peak at ~35-40% of duration, followed by smooth release
        val curvedProgress = sin(Math.PI * Math.pow(rawNormalized, 0.75)).toFloat().coerceIn(0f, 1f)

        val active = rawNormalized < 1.0 && curvedProgress > 0.001f

        currentState = DuoAnimationState(
            progress = curvedProgress,
            direction = direction,
            strength = strength,
            active = active,
        )

        onFrame(currentState)

        if (active) {
            isScheduled = true
            Choreographer.getInstance().postFrameCallback(this)
        } else {
            animStartTimeNanos = 0L
            currentState = DuoAnimationState(progress = 0f, active = false)
            onFrame(currentState)
        }
    }
}
