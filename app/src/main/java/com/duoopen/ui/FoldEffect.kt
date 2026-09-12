package com.duoopen.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.duoopen.effect.DuoAnimationState
import com.duoopen.fold.DuoShader
import com.duoopen.settings.DuoConfig

/**
 * Applies the Duo motion glass effect to this layout subtree.
 * [animState] is read inside the layer block, so frame updates only re-run the layer.
 */
fun Modifier.foldEffect(
    shader: RuntimeShader,
    animState: () -> DuoAnimationState,
    config: DuoConfig,
    pxPerMm: Float,
): Modifier = graphicsLayer {
    val state = animState()
    val w = size.width
    val h = size.height
    if (state.progress < DuoShader.FLAT_EPSILON || w <= 1f || h <= 1f) {
        renderEffect = null
        return@graphicsLayer
    }
    DuoShader.setUniforms(shader, w, h, state, config, pxPerMm)
    renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    clip = true
}
