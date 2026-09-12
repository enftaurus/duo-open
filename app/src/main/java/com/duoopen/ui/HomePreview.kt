package com.duoopen.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duoopen.effect.DuoAnimationState
import com.duoopen.motion.MotionDetector
import com.duoopen.settings.DuoConfig
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val Glass = Color.White.copy(alpha = 0.14f)
private val GlassEdge = Color.White.copy(alpha = 0.22f)
private val Dim = Color.White.copy(alpha = 0.72f)
private val HudBg = Color.Black.copy(alpha = 0.75f)

/**
 * Preview surface containing lockscreen clock, motion readout tile, optional telemetry Debug HUD, and visual effect layer.
 */
@Composable
fun HomePreview(
    image: ImageBitmap?,
    animState: DuoAnimationState,
    config: DuoConfig,
    motionDetector: MotionDetector?,
    wallpaperActive: Boolean,
    onSetWallpaper: () -> Unit,
    onTune: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(Color(0xFF0D0A1C))) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.35f to Color.Transparent,
                        0.75f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.45f),
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Clock()

            Spacer(Modifier.height(16.dp))

            MotionReadout(animState, motionDetector)

            if (config.debugHudEnabled && motionDetector != null) {
                Spacer(Modifier.height(12.dp))
                DebugHud(animState, motionDetector)
            }

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onSetWallpaper,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF14121F),
                    ),
                ) {
                    Text(if (wallpaperActive) "Wallpaper active ✓" else "Set live wallpaper")
                }
                FilledTonalButton(
                    onClick = onTune,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Glass,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Tune")
                }
            }
        }
    }
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(15_000)
        }
    }
    Text(
        now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
        color = Dim,
        fontSize = 16.sp,
    )
    Text(
        now.format(DateTimeFormatter.ofPattern("H:mm")),
        color = Color.White,
        fontSize = 88.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-2).sp,
    )
}

@Composable
private fun MotionReadout(animState: DuoAnimationState, motionDetector: MotionDetector?) {
    val hint = when {
        animState.active -> "Motion gesture active — playing Duo glass animation"
        motionDetector == null -> "Initializing motion sensors…"
        else -> "Perform a small wrist flick / tilt gesture to trigger Duo Open"
    }

    Box(
        Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Glass)
            .border(1.dp, GlassEdge, RoundedCornerShape(24.dp))
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "DUO MOTION",
                color = Dim,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 3.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (animState.active) "%.0f%%".format(animState.progress * 100f) else "READY",
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(hint, color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DebugHud(animState: DuoAnimationState, detector: MotionDetector) {
    var frameCount by remember { mutableIntStateOf(0) }
    var lastFpsCalcTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var currentFps by remember { mutableIntStateOf(60) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            frameCount++
            val now = System.currentTimeMillis()
            val dt = now - lastFpsCalcTime
            if (dt >= 1000) {
                currentFps = (frameCount * 1000 / dt.toInt()).coerceIn(1, 120)
                frameCount = 0
                lastFpsCalcTime = now
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(HudBg)
            .border(1.dp, Color.Green.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "DEBUG TELEMETRY METRICS",
                color = Color.Green,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                "Gyro Vel: X=%+6.1f Y=%+6.1f Z=%+6.1f deg/s".format(detector.currentGyroX, detector.currentGyroY, detector.currentGyroZ),
                color = Color.White,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                "State: %-9s Axis: %-2s PeakVel: %5.1f°/s Disp: %4.1f°".format(
                    detector.currentGestureStateName, detector.currentDominantAxis.name, detector.lastPeakVelocity, detector.lastDisplacement
                ),
                color = Color.White,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                "Anim Progress: %4.2f Dir: %+2.0f Str: %4.2f Active: %-5b FPS: %d".format(
                    animState.progress, animState.direction, animState.strength, animState.active, currentFps
                ),
                color = Color.Yellow,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
