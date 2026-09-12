package com.duoopen.fold

import android.content.Context
import android.graphics.RuntimeShader
import android.util.Log
import com.duoopen.R
import com.duoopen.effect.DuoAnimationState
import com.duoopen.settings.DuoConfig

/** Shared AGSL shader helper for Duo Motion Glass visual transformation. */
object DuoShader {
    const val FLAT_EPSILON = 0.005f
    private const val TAG = "DuoShader"
    private const val REFERENCE_PX_PER_MM = 6f

    @Volatile
    private var source: String? = null

    fun create(context: Context): RuntimeShader? {
        val src = source ?: context.resources.openRawResource(R.raw.duo_unfold)
            .bufferedReader().use { it.readText() }
            .also { source = it }
        return try {
            RuntimeShader(src)
        } catch (e: Exception) {
            Log.e(TAG, "AGSL compile failed: ${e.message}", e)
            null
        }
    }

    fun pxPerMm(context: Context): Float {
        val xdpi = context.resources.displayMetrics.xdpi
        return if (xdpi.isFinite() && xdpi > 0f) xdpi / 25.4f else REFERENCE_PX_PER_MM
    }

    fun setUniforms(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        animState: DuoAnimationState,
        config: DuoConfig,
        pxPerMm: Float,
    ) {
        shader.setFloatUniform("resolution", width, height)
        shader.setFloatUniform("progress", animState.progress)
        shader.setFloatUniform("direction", animState.direction)
        shader.setFloatUniform("strength", animState.strength)
        shader.setFloatUniform("eyeDistancePx", config.eyeDistanceMm * pxPerMm)
        shader.setFloatUniform("blurSpread", config.blurSpread)
        shader.setFloatUniform("darkening", config.darkening * REFERENCE_PX_PER_MM / pxPerMm)
        shader.setFloatUniform("effectStrength", config.intensity)
    }
}
