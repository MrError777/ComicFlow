package com.example.comicflow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.ReadingDirection
import com.example.comicflow.core.model.ReadingMode
import com.example.comicflow.core.model.UpscaleMethod
import com.example.comicflow.data.preferences.AppThemeMode
import com.example.comicflow.ui.components.LabeledSliderRow
import com.example.comicflow.ui.components.formatBytesHuman
import com.example.comicflow.ui.settings.SettingsViewModel

@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    onOpenAbout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        state.statusMessage?.let { msg ->
            item {
                Surface(
                    tonalElevation = 2.dp,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = settingsViewModel::clearStatus) { Text("OK") }
                    }
                }
            }
        }

        // Appearance
        item {
            SettingsCard("Appearance") {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { settingsViewModel.setThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        }

        // Reading Preferences
        item {
            SettingsCard("Reading Defaults") {
                Text("Default Reading Mode", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ReadingMode.HORIZONTAL_PAGED, ReadingMode.WEBTOON, ReadingMode.DOUBLE_PAGE_SPREAD).forEach { m ->
                        FilterChip(
                            selected = prefs.defaultReadingMode == m,
                            onClick = { settingsViewModel.updateReading(readingMode = m) },
                            label = { Text(m.label.substringBefore(" ")) }
                        )
                    }
                }
                Text("Default Reading Direction", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadingDirection.entries.forEach { d ->
                        FilterChip(
                            selected = prefs.defaultReadingDirection == d,
                            onClick = { settingsViewModel.updateReading(readingDirection = d) },
                            label = { Text(d.shortLabel) }
                        )
                    }
                }
                SettingSwitchRow(
                    title = "Smart Spread Detection",
                    subtitle = "Automatically display wide double-page spreads together",
                    checked = prefs.smartSpreadDetection,
                    onCheckedChange = { settingsViewModel.updateReading(smartSpread = it) }
                )
                SettingSwitchRow(
                    title = "Auto-Crop White Margins",
                    subtitle = "Non-destructively trim white page borders",
                    checked = prefs.autoCropMargins,
                    onCheckedChange = { settingsViewModel.updateReading(autoCrop = it) }
                )
                SettingSwitchRow(
                    title = "Volume-Button Navigation",
                    subtitle = "Use hardware volume keys to turn pages",
                    checked = prefs.volumeKeyNavigation,
                    onCheckedChange = { settingsViewModel.updateReading(volumeKeyNav = it) }
                )
                SettingSwitchRow(
                    title = "Keep Screen On While Reading",
                    subtitle = "Prevent screen timeout during active reading",
                    checked = prefs.keepScreenOn,
                    onCheckedChange = { settingsViewModel.updateReading(keepScreenOn = it) }
                )
                LabeledSliderRow(
                    label = "Page Margins",
                    value = prefs.pageMarginDp.toFloat(),
                    valueRange = 0f..24f,
                    formattedValue = "${prefs.pageMarginDp} dp",
                    onValueChange = { settingsViewModel.updateReading(pageMarginDp = it.toInt()) }
                )
            }
        }

        // Image Processing & Library Defaults
        item {
            SettingsCard("Image Processing & Library") {
                Text("Default Conversion Output", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ImageFormat.WEBP, ImageFormat.JPEG, ImageFormat.PNG).forEach { fmt ->
                        FilterChip(
                            selected = prefs.defaultOutputFormat == fmt,
                            onClick = { settingsViewModel.updateProcessingAndLibrary(outputFormat = fmt) },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                Text("Default Upscaling Method", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(UpscaleMethod.LANCZOS3, UpscaleMethod.BICUBIC, UpscaleMethod.MANGA_SR).forEach { method ->
                        FilterChip(
                            selected = prefs.defaultUpscaleMethod == method,
                            onClick = { settingsViewModel.updateProcessingAndLibrary(upscaleMethod = method) },
                            label = { Text(method.label.substringBefore(" ")) }
                        )
                    }
                }
                SettingSwitchRow(
                    title = "Copy Imported Archives to App Library",
                    subtitle = "Off = reference directly via Android SAF URI without duplication",
                    checked = prefs.copyImportedToLibrary,
                    onCheckedChange = { settingsViewModel.updateProcessingAndLibrary(copyToLibrary = it) }
                )
                SettingSwitchRow(
                    title = "Preserve Original Files on Processing",
                    subtitle = "Always write converted/upscaled outputs as new files",
                    checked = prefs.preserveOriginalFiles,
                    onCheckedChange = { settingsViewModel.updateProcessingAndLibrary(preserveOriginals = it) }
                )
            }
        }

        // Performance & Storage Management
        item {
            SettingsCard("Performance & Storage") {
                SettingSwitchRow(
                    title = "GPU Shader Display Pipeline (AGSL)",
                    subtitle = "Hardware-accelerated non-destructive display & white-panel dimming",
                    checked = prefs.useGpuShader,
                    onCheckedChange = { settingsViewModel.updateProcessingAndLibrary(useGpuShader = it) }
                )
                LabeledSliderRow(
                    label = "Bitmap Memory Cache",
                    value = prefs.imageCacheSizeMb.toFloat(),
                    valueRange = 16f..192f,
                    formattedValue = "${prefs.imageCacheSizeMb} MB",
                    onValueChange = { settingsViewModel.updateProcessingAndLibrary(cacheSizeMb = it.toInt()) }
                )
                LabeledSliderRow(
                    label = "Preload Ahead Pages",
                    value = prefs.preloadPagesCount.toFloat(),
                    valueRange = 1f..5f,
                    formattedValue = "${prefs.preloadPagesCount} pages",
                    onValueChange = { settingsViewModel.updateProcessingAndLibrary(preloadPages = it.toInt()) }
                )

                HorizontalDivider()
                Text("Storage Usage", style = MaterialTheme.typography.titleSmall)
                val stats = state.storageStats
                Text(
                    text = "Managed Library: ${formatBytesHuman(stats.managedLibraryBytes)} • Covers: ${formatBytesHuman(stats.coversBytes)}\n" +
                        "Temp Archive/Page Cache: ${formatBytesHuman(stats.tempCacheBytes)} • Exports: ${formatBytesHuman(stats.exportsBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = settingsViewModel::clearTempCaches,
                        modifier = Modifier.weight(1f).testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text(" Clear Caches")
                    }
                    Button(
                        onClick = settingsViewModel::runHealthCheck,
                        modifier = Modifier.weight(1f).testTag("health_check_button")
                    ) {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null)
                        Text(" Health Check")
                    }
                }
            }
        }

        // Watched Folders
        if (state.watchedFolders.isNotEmpty()) {
            item {
                SettingsCard("Watched Folders") {
                    state.watchedFolders.forEach { folder ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(folder.displayName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { settingsViewModel.removeWatchedFolder(folder) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove watched folder")
                            }
                        }
                    }
                }
            }
        }

        // Runtime Format & Codec Capabilities Report
        item {
            SettingsCard("Runtime Codec Diagnostics") {
                state.codecReport.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.formatName, style = MaterialTheme.typography.titleSmall)
                            Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            imageVector = if (item.canDecode) Icons.Default.CheckCircle else Icons.Default.Info,
                            contentDescription = if (item.canDecode) "Supported" else "Unavailable",
                            tint = if (item.canDecode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                }
            }
        }

        // About ComicFlow
        item {
            Card(
                onClick = onOpenAbout,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_about_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "About ComicFlow",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Version ${com.example.BuildConfig.VERSION_NAME} • Supported formats, offline architecture & credits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open About page"
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
