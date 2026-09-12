package com.duoopen.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.duoopen.settings.DuoConfig
import com.duoopen.settings.DuoSettings
import kotlin.math.roundToInt

/**
 * Control and tuning sheet for Motion-Gesture Duo visual effect.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlSheet(
    config: DuoConfig,
    sensorAvailable: Boolean,
    overlayEnabled: Boolean,
    isManualProgress: Boolean,
    manualProgress: Float,
    onManualProgressChange: (Float) -> Unit,
    onTestGesture: (strength: Float, direction: Float) -> Unit,
    onPickImage: () -> Unit,
    onDefaultImage: () -> Unit,
    onSetWallpaper: () -> Unit,
    onEnableOverlay: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text("Full-screen motion overlay", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                if (overlayEnabled) {
                    "On — plays the Duo glass animation across the entire screen when a wrist gesture is detected."
                } else {
                    "Off — turn on “Duo Open full-screen fold” under Accessibility to enable system-wide overlay."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (overlayEnabled) {
                    Button(
                        onClick = { onTestGesture(0.85f, 1.0f) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Test now")
                    }
                    OutlinedButton(onClick = onEnableOverlay, modifier = Modifier.weight(1f)) {
                        Text("Accessibility")
                    }
                } else {
                    Button(onClick = onEnableOverlay, modifier = Modifier.fillMaxWidth()) {
                        Text("Turn on in Accessibility")
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text("Motion Gesture Settings", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                if (sensorAvailable) "Gyroscope sensor ready" else "Gyroscope sensor not available",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Motion Effect", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = config.motionEnabled,
                    onCheckedChange = { v -> DuoSettings.update { it.copy(motionEnabled = v) } },
                    enabled = sensorAvailable,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Direction Inverted", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = config.inverted,
                    onCheckedChange = { v -> DuoSettings.update { it.copy(inverted = v) } },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Debug HUD Telemetry", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = config.debugHudEnabled,
                    onCheckedChange = { v -> DuoSettings.update { it.copy(debugHudEnabled = v) } },
                )
            }

            Spacer(Modifier.height(8.dp))
            LabeledSlider(
                label = "Trigger Sensitivity",
                valueText = "%.2f×".format(config.triggerSensitivity),
                value = config.triggerSensitivity,
                onValueChange = { v -> DuoSettings.update { it.copy(triggerSensitivity = v) } },
                range = 0.5f..3.0f,
            )
            LabeledSlider(
                label = "Effect Strength",
                valueText = "%.2f×".format(config.intensity),
                value = config.intensity,
                onValueChange = { v -> DuoSettings.update { it.copy(intensity = v) } },
                range = 0.5f..3.0f,
            )
            LabeledSlider(
                label = "Animation Duration",
                valueText = "${config.animationDurationMs} ms",
                value = config.animationDurationMs.toFloat(),
                onValueChange = { v -> DuoSettings.update { it.copy(animationDurationMs = v.toLong()) } },
                range = 400f..1200f,
            )
            LabeledSlider(
                label = "Gesture Cooldown",
                valueText = "${config.cooldownMs} ms",
                value = config.cooldownMs.toFloat(),
                onValueChange = { v -> DuoSettings.update { it.copy(cooldownMs = v.toLong()) } },
                range = 200f..1000f,
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text("Simulate Animation", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onTestGesture(0.35f, 1.0f) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Test Weak")
                }
                Button(
                    onClick = { onTestGesture(0.70f, 1.0f) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Test Normal")
                }
                Button(
                    onClick = { onTestGesture(1.00f, 1.0f) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Test Strong")
                }
            }

            Spacer(Modifier.height(8.dp))
            LabeledSlider(
                label = "Manual Progress",
                valueText = "%.2f".format(manualProgress),
                value = manualProgress,
                onValueChange = onManualProgressChange,
                range = 0f..1f,
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            LabeledSlider(
                label = "Frost Spread",
                valueText = "%.2f".format(config.blurSpread),
                value = config.blurSpread,
                onValueChange = { v -> DuoSettings.update { it.copy(blurSpread = v) } },
                range = 0.02f..0.3f,
            )
            LabeledSlider(
                label = "Darkening",
                valueText = "%.3f".format(config.darkening),
                value = config.darkening,
                onValueChange = { v -> DuoSettings.update { it.copy(darkening = v) } },
                range = 0f..0.04f,
            )
            LabeledSlider(
                label = "Eye Distance",
                valueText = "${config.eyeDistanceMm.roundToInt()} mm",
                value = config.eyeDistanceMm,
                onValueChange = { v -> DuoSettings.update { it.copy(eyeDistanceMm = v) } },
                range = 200f..800f,
            )

            TextButton(onClick = DuoSettings::resetTuning) { Text("Reset Tuning") }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onPickImage, modifier = Modifier.weight(1f)) {
                    Text("Choose image")
                }
                OutlinedButton(onClick = onDefaultImage, modifier = Modifier.weight(1f)) {
                    Text("Default image")
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onSetWallpaper, modifier = Modifier.fillMaxWidth()) {
                Text("Set as live wallpaper")
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
