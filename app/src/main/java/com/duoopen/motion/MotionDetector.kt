package com.duoopen.motion

import android.os.SystemClock
import com.duoopen.settings.DuoConfig
import kotlin.math.abs
import kotlin.math.max

fun interface OnGestureListener {
    fun onGesture(gesture: MotionGesture)
}

/**
 * Detects deliberate wrist-rotation / tilt flick gestures from a rolling window of gyroscope samples.
 *
 * Uses a state machine (IDLE -> ARMED -> DETECTING -> COOLDOWN) with hysteresis, displacement integration,
 * peak velocity validation, and cooldown timers to filter out normal hand tremors, walking, and scrolling.
 */
class MotionDetector(
    private val onGestureListener: OnGestureListener,
) {

    private enum class State { IDLE, ARMED, DETECTING, COOLDOWN }

    private var state = State.IDLE

    // Telemetry state exposed for Debug HUD
    @Volatile var currentGyroX: Float = 0f; private set
    @Volatile var currentGyroY: Float = 0f; private set
    @Volatile var currentGyroZ: Float = 0f; private set
    @Volatile var currentDominantAxis: MotionAxis = MotionAxis.Y; private set
    @Volatile var currentGestureStateName: String = "IDLE"; private set
    @Volatile var lastPeakVelocity: Float = 0f; private set
    @Volatile var lastDisplacement: Float = 0f; private set
    @Volatile var lastGestureStrength: Float = 0f; private set
    @Volatile var lastGestureDirection: Float = 0f; private set

    private var gestureStartTimeMs = 0L
    private var lastSampleTimeNanos = 0L
    private var cooldownEndTimeMs = 0L

    private var accumulatedDispX = 0f
    private var accumulatedDispY = 0f
    private var accumulatedDispZ = 0f

    private var peakVelX = 0f
    private var peakVelY = 0f
    private var peakVelZ = 0f

    fun processSample(sample: MotionSample, config: DuoConfig) {
        if (!config.motionEnabled) {
            state = State.IDLE
            currentGestureStateName = "DISABLED"
            return
        }

        val nowMs = SystemClock.uptimeMillis()
        currentGyroX = sample.gx
        currentGyroY = sample.gy
        currentGyroZ = sample.gz

        if (state == State.COOLDOWN) {
            if (nowMs >= cooldownEndTimeMs) {
                state = State.IDLE
            } else {
                currentGestureStateName = "COOLDOWN"
                return
            }
        }

        val dt = if (lastSampleTimeNanos == 0L) 0.008f
        else ((sample.timestampNanos - lastSampleTimeNanos) / 1e9f).coerceIn(0.001f, 0.05f)
        lastSampleTimeNanos = sample.timestampNanos

        val absX = abs(sample.gx)
        val absY = abs(sample.gy)
        val absZ = abs(sample.gz)

        val maxVel = max(absX, max(absY, absZ))
        val domAxis = when {
            absY >= absX && absY >= absZ -> MotionAxis.Y
            absX >= absY && absX >= absZ -> MotionAxis.X
            else -> MotionAxis.Z
        }
        currentDominantAxis = domAxis

        val sensitivity = config.triggerSensitivity.coerceIn(0.5f, 3.0f)
        val activationThresh = BASE_ACTIVATION_VELOCITY / sensitivity
        val releaseThresh = BASE_RELEASE_VELOCITY / sensitivity
        val minDisplacement = BASE_MIN_DISPLACEMENT / sensitivity

        when (state) {
            State.IDLE -> {
                currentGestureStateName = "IDLE"
                if (maxVel >= activationThresh) {
                    state = State.ARMED
                    gestureStartTimeMs = nowMs
                    accumulatedDispX = sample.gx * dt
                    accumulatedDispY = sample.gy * dt
                    accumulatedDispZ = sample.gz * dt
                    peakVelX = sample.gx
                    peakVelY = sample.gy
                    peakVelZ = sample.gz
                }
            }

            State.ARMED, State.DETECTING -> {
                state = State.DETECTING
                currentGestureStateName = "DETECTING"

                accumulatedDispX += sample.gx * dt
                accumulatedDispY += sample.gy * dt
                accumulatedDispZ += sample.gz * dt

                if (abs(sample.gx) > abs(peakVelX)) peakVelX = sample.gx
                if (abs(sample.gy) > abs(peakVelY)) peakVelY = sample.gy
                if (abs(sample.gz) > abs(peakVelZ)) peakVelZ = sample.gz

                val durationMs = nowMs - gestureStartTimeMs

                if (maxVel < releaseThresh || durationMs >= MAX_GESTURE_DURATION_MS) {
                    // Motion burst ended; evaluate gesture validity
                    val (disp, peakVel) = when (domAxis) {
                        MotionAxis.X -> accumulatedDispX to peakVelX
                        MotionAxis.Y -> accumulatedDispY to peakVelY
                        MotionAxis.Z -> accumulatedDispZ to peakVelZ
                    }
                    val absDisp = abs(disp)
                    val absPeakVel = abs(peakVel)

                    if (absDisp >= minDisplacement && durationMs >= MIN_GESTURE_DURATION_MS) {
                        // Confirmed valid gesture!
                        val rawDir = if (disp >= 0f) 1.0f else -1.0f
                        val direction = if (config.inverted) -rawDir else rawDir

                        // Derive strength from peak velocity and displacement
                        val normVel = (absPeakVel / 200.0f).coerceIn(0f, 1f)
                        val normDisp = (absDisp / 25.0f).coerceIn(0f, 1f)
                        val strength = ((normVel * 0.6f + normDisp * 0.4f) * config.intensity).coerceIn(0.1f, 1.0f)

                        lastPeakVelocity = absPeakVel
                        lastDisplacement = absDisp
                        lastGestureStrength = strength
                        lastGestureDirection = direction

                        val gesture = MotionGesture(
                            direction = direction,
                            strength = strength,
                            angularDisplacementDegrees = absDisp,
                            peakVelocityDegreesPerSecond = absPeakVel,
                            durationMs = durationMs,
                            dominantAxis = domAxis,
                        )
                        onGestureListener.onGesture(gesture)

                        state = State.COOLDOWN
                        cooldownEndTimeMs = nowMs + config.cooldownMs
                        currentGestureStateName = "COOLDOWN"
                    } else {
                        // Movement too weak or brief: return to IDLE
                        state = State.IDLE
                        currentGestureStateName = "IDLE"
                    }
                }
            }

            State.COOLDOWN -> {
                currentGestureStateName = "COOLDOWN"
            }
        }
    }

    fun reset() {
        state = State.IDLE
        currentGestureStateName = "IDLE"
        lastSampleTimeNanos = 0L
    }

    companion object {
        private const val BASE_ACTIVATION_VELOCITY = 85.0f // deg/s
        private const val BASE_RELEASE_VELOCITY = 22.0f   // deg/s
        private const val BASE_MIN_DISPLACEMENT = 7.0f      // deg
        private const val MIN_GESTURE_DURATION_MS = 50L
        private const val MAX_GESTURE_DURATION_MS = 450L
    }
}
