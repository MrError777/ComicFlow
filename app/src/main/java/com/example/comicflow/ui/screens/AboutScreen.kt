package com.example.comicflow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("about_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Brand Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.tertiary
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoStories,
                                        contentDescription = stringResource(R.string.app_name),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    .testTag("about_version_badge")
                                            )
                                        }
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "Offline-First",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "A high-craft native Android comic, manga, and manhwa reader built with Kotlin and Jetpack Compose. Designed for zero-latency reading, non-destructive eye comfort, smart archive indexing, and batch image conversion — 100% locally on your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    val info = "ComicFlow v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})\n" +
                                        "Package: ${BuildConfig.APPLICATION_ID}\n" +
                                        "Build Type: ${BuildConfig.BUILD_TYPE}"
                                    clipboardManager.setText(AnnotatedString(info))
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Build details copied to clipboard")
                                    }
                                },
                                modifier = Modifier.testTag("about_copy_info_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("Copy Build Info")
                            }
                        }
                    }
                }

                // Release 0.1 Highlights
                item {
                    AboutSectionCard(
                        icon = Icons.Default.NewReleases,
                        title = "Release v${BuildConfig.VERSION_NAME} Highlights"
                    ) {
                        HighlightRow(
                            title = "Adaptive Multi-Mode Reader",
                            detail = "Horizontal Paged (LTR & RTL Manga), Vertical Webtoon continuous scroll, Double-Page Spread, and Smart Spread auto-detection."
                        )
                        HorizontalDivider()
                        HighlightRow(
                            title = "Dark-Room Eye Comfort Pipeline",
                            detail = "Real-time ColorMatrix & AGSL warm tint, sepia, contrast, soft-dark mode, and smart white-panel dimming for late-night reading."
                        )
                        HorizontalDivider()
                        HighlightRow(
                            title = "Smart Archive & Bundle Analyzer",
                            detail = "Inspect multi-chapter ZIP/CBZ packs, split or reorder chapters, extract CBZ/CBR/CB7/CBT/7Z/TAR archives, and read safely without zip-slip vulnerabilities."
                        )
                        HorizontalDivider()
                        HighlightRow(
                            title = "Image Processing Studio",
                            detail = "Convert between WebP, JPEG, PNG, AVIF, and HEIF, decode legacy TGA artwork, and upscale pages with Lanczos-3, Bicubic, or Manga Edge-Enhance."
                        )
                    }
                }

                // Supported Formats
                item {
                    AboutSectionCard(
                        icon = Icons.Default.FolderOpen,
                        title = "Supported Archives & Image Codecs"
                    ) {
                        Text("Archive Containers", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("CBZ", "ZIP", "CBR", "RAR", "CB7", "7Z", "CBT", "TAR").forEach { fmt ->
                                AssistChip(onClick = {}, label = { Text(fmt) })
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Image Formats", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("WebP", "JPEG", "PNG", "AVIF", "HEIF/HEIC", "GIF", "BMP", "TGA").forEach { fmt ->
                                AssistChip(onClick = {}, label = { Text(fmt) })
                            }
                        }
                    }
                }

                // Privacy & SAF
                item {
                    AboutSectionCard(
                        icon = Icons.Default.Lock,
                        title = "Privacy & Storage Ownership"
                    ) {
                        Text(
                            text = "ComicFlow runs completely offline. No analytics SDKs, no account wall, and no cloud uploads. Archives opened via the Android Storage Access Framework (SAF) can either be referenced in-place without duplication or copied into your managed app library.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Technology Stack
                item {
                    AboutSectionCard(
                        icon = Icons.Default.Tune,
                        title = "Open-Source Stack"
                    ) {
                        HighlightRow("UI & Design", "Kotlin, Jetpack Compose, Material Design 3, Navigation Compose")
                        HorizontalDivider()
                        HighlightRow("Persistence", "AndroidX Room (SQLite), Jetpack DataStore Preferences, DocumentFile SAF")
                        HorizontalDivider()
                        HighlightRow("Archives & Media", "Apache Commons Compress, XZ for Java, Junrar, Coil Compose, ExifInterface")
                        HorizontalDivider()
                        HighlightRow("Distribution", "Signed Android APK & GitHub Pages documentation via GitHub Actions")
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun HighlightRow(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
