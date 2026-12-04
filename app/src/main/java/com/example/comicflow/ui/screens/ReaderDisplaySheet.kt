package com.example.comicflow.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.comicflow.core.model.BuiltInDisplayPresets
import com.example.comicflow.core.model.DisplayFilterConfig
import com.example.comicflow.core.model.TintOption
import com.example.comicflow.data.local.DisplayPresetEntity
import com.example.comicflow.imaging.DisplayFilterEngine
import com.example.comicflow.ui.components.BeforeAfterSplitComparison
import com.example.comicflow.ui.components.LabeledSliderRow

@Composable
fun ReaderDisplayControlsContent(
    config: DisplayFilterConfig,
    presets: List<DisplayPresetEntity>,
    currentPageBitmap: Bitmap?,
    onConfigChange: (DisplayFilterConfig) -> Unit,
    onApplyPreset: (DisplayFilterConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onAssignToSeries: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showSmartWhitePreview by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Eye Comfort & Dark Room", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { onApplyPreset(BuiltInDisplayPresets.ORIGINAL) }) {
                Text("Reset")
            }
        }

        // Presets Strip
        val allPresets = remember(presets) {
            if (presets.isNotEmpty()) presets.map { it.toConfig() } else BuiltInDisplayPresets.all
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(allPresets, key = { it.presetId }) { preset ->
                FilterChip(
                    selected = config.presetId == preset.presetId,
                    onClick = { onApplyPreset(preset) },
                    label = { Text(preset.presetName) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("Save Preset")
            }
            OutlinedButton(
                onClick = onAssignToSeries,
                modifier = Modifier.weight(1f)
            ) {
                Text("Apply to Series")
            }
        }

        HorizontalDivider()

        // Smart White-Panel Dimming Card
        Surface(
            tonalElevation = 2.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart White-Panel Dimming", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Targets bright paper regions while preserving line art & speech-bubble text. Note: results vary by artwork style.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.smartWhiteDimmingEnabled,
                        onCheckedChange = {
                            onConfigChange(config.copy(presetId = "custom", presetName = "Custom", smartWhiteDimmingEnabled = it))
                        },
                        modifier = Modifier.testTag("smart_white_dimming_switch")
                    )
                }

                if (config.smartWhiteDimmingEnabled) {
                    Spacer(Modifier.height(6.dp))
                    LabeledSliderRow(
                        label = "White Threshold",
                        value = config.smartWhiteThreshold,
                        valueRange = 0.60f..0.96f,
                        formattedValue = "${(config.smartWhiteThreshold * 100).toInt()}%",
                        onValueChange = {
                            onConfigChange(config.copy(presetId = "custom", presetName = "Custom", smartWhiteThreshold = it))
                        }
                    )
                    LabeledSliderRow(
                        label = "Dimming Intensity",
                        value = config.smartWhiteIntensity,
                        valueRange = 0.0f..0.85f,
                        formattedValue = "${(config.smartWhiteIntensity * 100).toInt()}%",
                        onValueChange = {
                            onConfigChange(config.copy(presetId = "custom", presetName = "Custom", smartWhiteIntensity = it))
                        }
                    )
                    if (currentPageBitmap != null) {
                        TextButton(onClick = { showSmartWhitePreview = !showSmartWhitePreview }) {
                            Text(if (showSmartWhitePreview) "Hide Before/After Preview" else "Show Before/After Preview")
                        }
                        if (showSmartWhitePreview) {
                            val smallSrc = remember(currentPageBitmap) {
                                val targetW = 360
                                val targetH = (targetW.toFloat() * currentPageBitmap.height / currentPageBitmap.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                                Bitmap.createScaledBitmap(currentPageBitmap, targetW, targetH, true)
                            }
                            val filtered = remember(smallSrc, config) {
                                DisplayFilterEngine.applyPreviewSoftwareFilter(smallSrc, config)
                            }
                            BeforeAfterSplitComparison(
                                beforeBitmap = smallSrc,
                                afterBitmap = filtered,
                                beforeLabel = "Original",
                                afterLabel = "Filtered"
                            )
                        }
                    }
                }
            }
        }

        // Core 9 Display Sliders
        LabeledSliderRow(
            label = "Brightness",
            value = config.brightness,
            valueRange = -0.45f..0.45f,
            formattedValue = "%+.0f%%".format(config.brightness * 100),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", brightness = it)) }
        )
        LabeledSliderRow(
            label = "Exposure",
            value = config.exposure,
            valueRange = -1.0f..1.0f,
            formattedValue = "%+.2f EV".format(config.exposure),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", exposure = it)) }
        )
        LabeledSliderRow(
            label = "Lightness",
            value = config.lightness,
            valueRange = -0.35f..0.35f,
            formattedValue = "%+.0f%%".format(config.lightness * 100),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", lightness = it)) }
        )
        LabeledSliderRow(
            label = "Gamma",
            value = config.gamma,
            valueRange = 0.55f..2.10f,
            formattedValue = "%.2f".format(config.gamma),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", gamma = it)) }
        )
        LabeledSliderRow(
            label = "Contrast",
            value = config.contrast,
            valueRange = 0.60f..1.75f,
            formattedValue = "%.2fx".format(config.contrast),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", contrast = it)) }
        )
        LabeledSliderRow(
            label = "Saturation",
            value = config.saturation,
            valueRange = 0.0f..1.60f,
            formattedValue = "${(config.saturation * 100).toInt()}%",
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", saturation = it)) }
        )
        LabeledSliderRow(
            label = "Warmth / Colour Temperature",
            value = config.warmth,
            valueRange = -0.8f..1.0f,
            formattedValue = "%+.0f%%".format(config.warmth * 100),
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", warmth = it)) }
        )
        LabeledSliderRow(
            label = "White-Point Intensity",
            value = config.whitePointIntensity,
            valueRange = 0.45f..1.0f,
            formattedValue = "${(config.whitePointIntensity * 100).toInt()}%",
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", whitePointIntensity = it)) }
        )
        LabeledSliderRow(
            label = "Black Dimming Overlay",
            value = config.blackOverlayOpacity,
            valueRange = 0.0f..0.75f,
            formattedValue = "${(config.blackOverlayOpacity * 100).toInt()}%",
            onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", blackOverlayOpacity = it)) }
        )

        // Custom Colour Tints
        Text("Custom Colour Tint", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TintOption.entries.forEach { option ->
                val selected = config.tintColorHex == option.argb && (option == TintOption.NONE && config.tintOpacity == 0f || option != TintOption.NONE && config.tintOpacity > 0f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (option == TintOption.NONE) MaterialTheme.colorScheme.surfaceVariant else Color(option.argb))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable {
                                onConfigChange(
                                    config.copy(
                                        presetId = "custom",
                                        presetName = "Custom",
                                        tintColorHex = option.argb,
                                        tintOpacity = if (option == TintOption.NONE) 0f else config.tintOpacity.coerceAtLeast(0.14f)
                                    )
                                )
                            }
                    )
                    Text(option.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (config.tintColorHex != 0L && config.tintOpacity > 0f) {
            LabeledSliderRow(
                label = "Tint Opacity",
                value = config.tintOpacity,
                valueRange = 0.0f..0.45f,
                formattedValue = "${(config.tintOpacity * 100).toInt()}%",
                onValueChange = { onConfigChange(config.copy(presetId = "custom", presetName = "Custom", tintOpacity = it)) }
            )
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Display Preset") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Preset Name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = { onSaveCustomPreset(name); showSaveDialog = false }, enabled = name.isNotBlank()) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } }
        )
    }
}
