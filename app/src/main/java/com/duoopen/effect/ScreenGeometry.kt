package com.duoopen.effect

/**
 * Geometric properties of a single display screen surface.
 */
data class ScreenGeometry(
    val widthPx: Float,
    val heightPx: Float,
    val centerX: Float = widthPx * 0.5f,
    val centerY: Float = heightPx * 0.5f,
    val aspectRatio: Float = if (heightPx > 0f) widthPx / heightPx else 1f,
)
