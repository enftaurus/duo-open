package com.duoopen.effect

/**
 * State representing a frame of the Duo visual animation trajectory.
 *
 * @param progress Visual animation progress (0.0f..1.0f). 0 = flat/idle, 1 = peak effect.
 * @param direction Visual direction of effect distortion (-1.0f..+1.0f).
 * @param strength Gesture strength scaling factor (0.0f..1.0f).
 * @param active True if an animation trajectory is currently playing.
 */
data class DuoAnimationState(
    val progress: Float = 0f,
    val direction: Float = 1f,
    val strength: Float = 1f,
    val active: Boolean = false,
)
