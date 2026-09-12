package com.duoopen.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import com.duoopen.effect.DuoAnimationState
import com.duoopen.fold.DuoShader
import com.duoopen.settings.DuoConfig
import com.duoopen.settings.DuoSettings
import kotlin.math.ceil

/**
 * Full-screen accessibility overlay view rendering the screen snapshot through the Duo motion glass shader.
 */
class FoldOverlayView(
    context: Context,
    snapshot: Bitmap,
    private val renderScale: Float = 2f,
) : ViewGroup(context) {

    private val fold = FoldView(context, snapshot, renderScale)
    private val flat = FlatView(context, snapshot)

    var animState: DuoAnimationState
        get() = fold.animState
        set(value) {
            fold.animState = value
            val useFold = value.progress >= DuoShader.FLAT_EPSILON && value.active
            fold.visibility = if (useFold) VISIBLE else INVISIBLE
            flat.visibility = if (useFold) INVISIBLE else VISIBLE
        }

    var config: DuoConfig
        get() = fold.config
        set(value) {
            fold.config = value
        }

    init {
        setBackgroundColor(Color.BLACK)
        addView(flat)
        addView(fold)
        fold.pivotX = 0f
        fold.pivotY = 0f
        fold.scaleX = renderScale
        fold.scaleY = renderScale
        fold.setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        flat.measure(exactly(w), exactly(h))
        fold.measure(exactly(ceil(w / renderScale).toInt()), exactly(ceil(h / renderScale).toInt()))
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        flat.layout(0, 0, r - l, b - t)
        fold.layout(0, 0, fold.measuredWidth, fold.measuredHeight)
    }

    private fun exactly(px: Int) = MeasureSpec.makeMeasureSpec(px, MeasureSpec.EXACTLY)

    /** Snapshot drawn 1:1 — pixel-identical to live screen. */
    private class FlatView(context: Context, private val snapshot: Bitmap) : View(context) {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val shader = BitmapShader(snapshot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        private val matrix = Matrix()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            matrix.setScale(w / snapshot.width.toFloat(), h / snapshot.height.toFloat())
            shader.setLocalMatrix(matrix)
            paint.shader = shader
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    /** Snapshot through Duo motion shader. */
    private class FoldView(
        context: Context,
        private val snapshot: Bitmap,
        renderScale: Float,
    ) : View(context) {
        private val shader: RuntimeShader? = DuoShader.create(context)
        private val pxPerMm = DuoShader.pxPerMm(context) / renderScale
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val image = BitmapShader(snapshot, Shader.TileMode.DECAL, Shader.TileMode.DECAL)
        private val matrix = Matrix()

        var config: DuoConfig = DuoSettings.config.value

        var animState = DuoAnimationState()
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            matrix.setScale(w / snapshot.width.toFloat(), h / snapshot.height.toFloat())
            image.setLocalMatrix(matrix)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 1f || h <= 1f) return
            canvas.drawColor(Color.BLACK)
            val foldShader = shader
            if (foldShader == null || animState.progress < DuoShader.FLAT_EPSILON) {
                paint.shader = image
            } else {
                DuoShader.setUniforms(foldShader, w, h, animState, config, pxPerMm)
                foldShader.setInputShader("content", image)
                paint.shader = foldShader
            }
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}
