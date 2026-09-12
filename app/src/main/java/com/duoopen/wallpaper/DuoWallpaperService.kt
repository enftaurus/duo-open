package com.duoopen.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import com.duoopen.effect.DuoAnimationController
import com.duoopen.effect.DuoAnimationState
import com.duoopen.fold.DuoShader
import com.duoopen.motion.MotionDetector
import com.duoopen.motion.MotionSource
import com.duoopen.overlay.OverlayState
import com.duoopen.settings.DuoConfig
import com.duoopen.settings.DuoSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Live wallpaper engine driving the Duo Motion visual effect.
 */
class DuoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = DuoEngine()

    private inner class DuoEngine : Engine() {
        private val scope = MainScope()
        private val context = this@DuoWallpaperService
        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

        private lateinit var motionSource: MotionSource
        private lateinit var motionDetector: MotionDetector
        private lateinit var animController: DuoAnimationController

        private val foldShader: RuntimeShader? = DuoShader.create(context)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        private var config: DuoConfig = DuoSettings.config.value
        private var animState = DuoAnimationState()
        private var bitmap: Bitmap? = null
        private var bitmapVersion = -1L
        private var imageShader: BitmapShader? = null
        private var pxPerMm = DuoShader.pxPerMm(context)

        private var surfaceReady = false
        private var width = 0f
        private var height = 0f

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(false)
            displayContext?.let { pxPerMm = DuoShader.pxPerMm(it) }

            animController = DuoAnimationController { state ->
                animState = state
                draw()
            }

            motionDetector = MotionDetector { gesture ->
                // Gesture fires on sensor thread; dispatch to main thread so that
                // Choreographer.getInstance() and draw() (lockHardwareCanvas) work correctly.
                mainHandler.post {
                    if (isVisible && surfaceReady && !OverlayState.running.value) {
                        animController.trigger(gesture, config.animationDurationMs)
                    }
                }
            }

            motionSource = MotionSource(context).apply {
                setListener { sample ->
                    // Sensor events delivered on main thread via mainHandler passed to start().
                    motionDetector.processSample(sample, config)
                }
                start(mainHandler)  // Deliver sensor events directly on the main looper.
            }

            scope.launch {
                DuoSettings.config.collect { c ->
                    config = c
                    if (c.imageVersion != bitmapVersion) loadImage(c.imageVersion)
                    draw()
                }
            }
            scope.launch { OverlayState.running.collect { draw() } }
        }

        override fun onDestroy() {
            motionSource.stop()
            motionDetector.reset()
            animController.cancel()
            scope.cancel()
            super.onDestroy()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                draw()
            } else {
                animController.cancel()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            surfaceReady = true
            width = w.toFloat()
            height = h.toFloat()
            displayContext?.let { pxPerMm = DuoShader.pxPerMm(it) }
            rebuildImageShader()
            draw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            animController.cancel()
            super.onSurfaceDestroyed(holder)
        }

        private fun loadImage(version: Long) {
            bitmapVersion = version
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { WallpaperImage.load(context, version) }
                if (version != bitmapVersion) return@launch
                bitmap = bmp
                rebuildImageShader()
                draw()
            }
        }

        private fun rebuildImageShader() {
            val bmp = bitmap ?: return
            if (width <= 0f || height <= 0f) return
            val (scale, dx, dy) = WallpaperImage.centerCrop(bmp.width, bmp.height, width, height)
            imageShader = BitmapShader(bmp, Shader.TileMode.DECAL, Shader.TileMode.DECAL).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(dx, dy)
                })
            }
        }

        private fun draw() {
            if (!surfaceReady) return
            val holder = surfaceHolder
            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (e: Exception) {
                Log.w(TAG, "lockHardwareCanvas failed", e)
                null
            } ?: return

            try {
                canvas.drawColor(Color.BLACK)
                val image = imageShader ?: return
                val shader = foldShader
                val state = if (!OverlayState.running.value) animState else DuoAnimationState()

                if (shader == null || state.progress < DuoShader.FLAT_EPSILON) {
                    paint.shader = image
                } else {
                    DuoShader.setUniforms(shader, width, height, state, config, pxPerMm)
                    shader.setInputShader("content", image)
                    paint.shader = shader
                }
                canvas.drawRect(0f, 0f, width, height, paint)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    private companion object {
        const val TAG = "DuoWallpaperService"
    }
}
