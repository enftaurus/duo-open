package com.duoopen.motion

/**
 * Event generated when a deliberate rotational wrist flick gesture is recognized.
 *
 * @param direction Normalized gesture direction (-1.0f or +1.0f).
 * @param strength Derived gesture strength (0.0f..1.0f).
 * @param angularDisplacementDegrees Total accumulated angular displacement during the gesture.
 * @param peakVelocityDegreesPerSecond Maximum angular velocity recorded during the gesture.
 * @param durationMs Duration of the gesture movement in milliseconds.
 * @param dominantAxis Dominant axis of rotation (X, Y, or Z).
 */
data class MotionGesture(
    val direction: Float,
    val strength: Float,
    val angularDisplacementDegrees: Float,
    val peakVelocityDegreesPerSecond: Float,
    val durationMs: Long,
    val dominantAxis: MotionAxis,
)
