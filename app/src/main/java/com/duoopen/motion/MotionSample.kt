package com.duoopen.motion

/**
 * Raw sensor sample from gyroscope / rotation vector.
 *
 * @param gx Angular velocity around X axis in deg/s (or rad/s converted).
 * @param gy Angular velocity around Y axis in deg/s.
 * @param gz Angular velocity around Z axis in deg/s.
 * @param timestampNanos Hardware sensor timestamp in nanoseconds.
 */
data class MotionSample(
    val gx: Float,
    val gy: Float,
    val gz: Float,
    val timestampNanos: Long,
)
