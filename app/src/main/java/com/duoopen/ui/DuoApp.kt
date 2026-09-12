package com.duoopen.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.duoopen.effect.DuoAnimationController
import com.duoopen.effect.DuoAnimationState
import com.duoopen.fold.DuoShader
import com.duoopen.motion.MotionDetector
import com.duoopen.motion.MotionSource
import com.duoopen.overlay.FoldOverlayService
import com.duoopen.overlay.OverlayState
import com.duoopen.settings.DuoSettings
import com.duoopen.wallpaper.DuoWallpaperService
import com.duoopen.wallpaper.WallpaperImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DuoApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by DuoSettings.config.collectAsStateWithLifecycle()

    var animState by remember { mutableStateOf(DuoAnimationState()) }
    val animController = remember { DuoAnimationController { state -> animState = state } }

    var isManualProgress by remember { mutableStateOf(false) }
    var manualProgress by remember { mutableFloatStateOf(0f) }

    val motionDetector = remember {
        MotionDetector { gesture ->
            if (!isManualProgress) {
                animController.trigger(gesture, config.animationDurationMs)
            }
        }
    }

    val motionSource = remember {
        MotionSource(context.applicationContext).apply {
            setListener { sample ->
                motionDetector.processSample(sample, config)
            }
        }
    }

    DisposableEffect(motionSource) {
        motionSource.start()
        onDispose {
            motionSource.stop()
            motionDetector.reset()
            animController.cancel()
        }
    }

    val shader = remember { DuoShader.create(context) }
    val pxPerMm = remember(context) { DuoShader.pxPerMm(context) }
    val image by produceState<ImageBitmap?>(null, config.imageVersion) {
        value = withContext(Dispatchers.IO) {
            WallpaperImage.load(context.applicationContext, config.imageVersion).asImageBitmap()
        }
    }

    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val wallpaperActive = remember(resumeTick) { isWallpaperActive(context) }
    val overlayEnabled = remember(resumeTick) { FoldOverlayService.isEnabled(context) }
    val overlayRunning by OverlayState.running.collectAsStateWithLifecycle()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { WallpaperImage.import(context.applicationContext, uri) }.isSuccess
                }
                if (!ok) Toast.makeText(context, "Couldn't load that image", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val setWallpaper = { openWallpaperPicker(context) }

    var showSheet by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HomePreview(
            image = image,
            animState = animState,
            config = config,
            motionDetector = motionDetector,
            wallpaperActive = wallpaperActive,
            onSetWallpaper = setWallpaper,
            onTune = { showSheet = true },
            modifier = if (shader != null && !overlayRunning) {
                Modifier.foldEffect(shader, { animState }, config, pxPerMm)
            } else {
                Modifier
            },
        )

        if (showSheet) {
            ControlSheet(
                config = config,
                sensorAvailable = motionSource.isAvailable(),
                overlayEnabled = overlayEnabled,
                isManualProgress = isManualProgress,
                manualProgress = manualProgress,
                onManualProgressChange = { p ->
                    manualProgress = p
                    isManualProgress = p > 0.001f
                    if (isManualProgress) {
                        animController.setManualProgress(p)
                    } else {
                        animController.cancel()
                    }
                },
                onTestGesture = { strength, direction ->
                    isManualProgress = false
                    manualProgress = 0f
                    animController.triggerSimulated(strength, direction, config.animationDurationMs)
                },
                onPickImage = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onDefaultImage = { WallpaperImage.reset(context.applicationContext) },
                onSetWallpaper = setWallpaper,
                onEnableOverlay = { openAccessibilitySettings(context) },
                onDismiss = { showSheet = false },
            )
        }
    }
}

private fun wallpaperComponent(context: Context) =
    ComponentName(context, DuoWallpaperService::class.java)

private fun isWallpaperActive(context: Context): Boolean =
    WallpaperManager.getInstance(context).wallpaperInfo?.component == wallpaperComponent(context)

private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(intent) }.isFailure) {
        Toast.makeText(context, "Couldn't open Accessibility settings", Toast.LENGTH_SHORT).show()
    }
}

private fun openWallpaperPicker(context: Context) {
    val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, wallpaperComponent(context))
    val chooser = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
    for (intent in listOf(direct, chooser)) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    Toast.makeText(context, "No live wallpaper picker found", Toast.LENGTH_SHORT).show()
}
