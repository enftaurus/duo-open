package com.duoopen.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Configuration for Motion-Gesture Triggered Duo visual effect.
 *
 * @param motionEnabled Whether motion gesture detection is enabled.
 * @param triggerSensitivity Multiplier on activation threshold (higher = easier to trigger).
 * @param intensity Visual effect strength multiplier.
 * @param animationDurationMs Total duration of attack-peak-release animation trajectory.
 * @param inverted Whether gesture visual direction is inverted.
 * @param cooldownMs Minimum wait time between consecutive gesture triggers.
 * @param debugHudEnabled Whether developer telemetry overlay HUD is displayed.
 * @param blurSpread Radius of frosted glass blur per unit of visual depth.
 * @param darkening Edge and scatter light absorption factor.
 * @param eyeDistanceMm Viewer perspective distance from display plane in mm.
 * @param imageVersion Version timestamp for custom wallpaper image.
 */
data class DuoConfig(
    val motionEnabled: Boolean = true,
    val triggerSensitivity: Float = 1.0f,
    val intensity: Float = 1.0f,
    val animationDurationMs: Long = 700L,
    val inverted: Boolean = false,
    val cooldownMs: Long = 500L,
    val debugHudEnabled: Boolean = false,
    val blurSpread: Float = 0.12f,
    val darkening: Float = 0.015f,
    val eyeDistanceMm: Float = 450f,
    val imageVersion: Long = 0L,
)

object DuoSettings {
    private const val PREFS = "duo_open"

    private lateinit var prefs: SharedPreferences
    private val _config = MutableStateFlow(DuoConfig())
    val config: StateFlow<DuoConfig> = _config.asStateFlow()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = DuoConfig()
        _config.value = DuoConfig(
            motionEnabled = prefs.getBoolean("motionEnabled", d.motionEnabled),
            triggerSensitivity = prefs.getFloat("triggerSensitivity", d.triggerSensitivity),
            intensity = prefs.getFloat("intensity", d.intensity),
            animationDurationMs = prefs.getLong("animationDurationMs", d.animationDurationMs),
            inverted = prefs.getBoolean("inverted", d.inverted),
            cooldownMs = prefs.getLong("cooldownMs", d.cooldownMs),
            debugHudEnabled = prefs.getBoolean("debugHudEnabled", d.debugHudEnabled),
            blurSpread = prefs.getFloat("blurSpread", d.blurSpread),
            darkening = prefs.getFloat("darkening", d.darkening),
            eyeDistanceMm = prefs.getFloat("eyeDistanceMm", d.eyeDistanceMm),
            imageVersion = prefs.getLong("imageVersion", d.imageVersion),
        )
    }

    fun update(transform: (DuoConfig) -> DuoConfig) {
        val next = transform(_config.value)
        if (next == _config.value) return
        _config.value = next
        prefs.edit {
            putBoolean("motionEnabled", next.motionEnabled)
            putFloat("triggerSensitivity", next.triggerSensitivity)
            putFloat("intensity", next.intensity)
            putLong("animationDurationMs", next.animationDurationMs)
            putBoolean("inverted", next.inverted)
            putLong("cooldownMs", next.cooldownMs)
            putBoolean("debugHudEnabled", next.debugHudEnabled)
            putFloat("blurSpread", next.blurSpread)
            putFloat("darkening", next.darkening)
            putFloat("eyeDistanceMm", next.eyeDistanceMm)
            putLong("imageVersion", next.imageVersion)
        }
    }

    /** Restores tuning defaults while retaining image version. */
    fun resetTuning() = update {
        DuoConfig(
            imageVersion = it.imageVersion,
        )
    }
}
