package com.example.comicflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.comicflow.ui.components.EmptyStatePanel
import com.example.comicflow.ui.components.SeriesCoverArt
import com.example.comicflow.ui.library.ContinueReadingItem
import com.example.comicflow.ui.library.LibraryUiState
import com.example.comicflow.ui.library.SeriesWithStats

@Composable
fun HomeScreen(
    uiState: LibraryUiState,
    onOpenChapter: (Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    onImportArchives: () -> Unit,
    onAnalyzeBundle: () -> Unit,
    onLoadSampleComic: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Header & Quick Stats
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ComicFlow",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.allSeriesStats.size} series • ${uiState.bookmarksCount} bookmarks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onAnalyzeBundle,
                        modifier = Modifier.testTag("home_bundle_button")
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bundle")
                    }
                    Button(
                        onClick = onImportArchives,
                        modifier = Modifier.testTag("home_import_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }
        }

        if (uiState.allSeriesStats.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    title = "Your offline comic sanctuary is ready",
                    subtitle = "Import CBZ, CBR, ZIP, 7Z, TAR/TAR.GZ archives, image folders, or load the built-in 5-page sample comic to test reading & filters immediately.",
                    action = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onLoadSampleComic,
                                modifier = Modifier.testTag("load_sample_comic_button")
                            ) {
                                Text("Load & Read Sample Comic")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onImportArchives) {
                                    Text("Android File Picker")
                                }
                                OutlinedButton(onClick = onAnalyzeBundle) {
                                    Text("ZIP Bundle")
                                }
                            }
                        }
                    }
                )
            }
            return@LazyColumn
        }

        // Reading Progress Summary Strip
        item {
            val totalCh = uiState.allSeriesStats.sumOf { it.chapterCount }
            val completedCh = uiState.allSeriesStats.sumOf { it.completedChapters }
            val unreadCh = uiState.allSeriesStats.sumOf { it.unreadChapters }
            Surface(
                tonalElevation = 2.dp,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatColumn("Chapters", totalCh.toString())
                    StatColumn("Completed", completedCh.toString())
                    StatColumn("Unread", unreadCh.toString())
                    StatColumn("Bookmarks", uiState.bookmarksCount.toString())
                }
            }
        }

        // Continue Reading
        if (uiState.continueReading.isNotEmpty()) {
            item {
                SectionHeader("Continue Reading")
                Spacer(Modifier.height(10.dp))
                val hero = uiState.continueReading.first()
                ContinueHeroCard(hero, onClick = { onOpenChapter(hero.chapter.id) })
                if (uiState.continueReading.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(uiState.continueReading.drop(1), key = { it.chapter.id }) { item ->
                            CompactContinueCard(item = item, onClick = { onOpenChapter(item.chapter.id) })
                        }
                    }
                }
            }
        }

        // Favourites
        if (uiState.favourites.isNotEmpty()) {
            item {
                SectionHeader("Favourite Series", icon = Icons.Default.Favorite)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(uiState.favourites, key = { it.series.id }) { item ->
                        HorizontalSeriesCard(item = item, onClick = { onOpenSeries(item.series.id) })
                    }
                }
            }
        }

        // Recently Opened
        if (uiState.recentlyOpened.isNotEmpty()) {
            item {
                SectionHeader("Recently Opened")
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(uiState.recentlyOpened, key = { it.series.id }) { item ->
                        HorizontalSeriesCard(item = item, onClick = { onOpenSeries(item.series.id) })
                    }
                }
            }
        }

        // Recently Added
        item {
            SectionHeader("Recently Added")
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(uiState.recentlyAdded, key = { it.series.id }) { item ->
                    HorizontalSeriesCard(item = item, onClick = { onOpenSeries(item.series.id) })
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ContinueHeroCard(item: ContinueReadingItem, onClick: () -> Unit) {
    val total = item.chapter.pageCount.coerceAtLeast(1)
    val current = (item.chapter.lastReadPage + 1).coerceAtMost(total)
    val progress = (current.toFloat() / total).coerceIn(0f, 1f)

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("continue_reading_hero_card")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeriesCoverArt(
                coverPath = item.series.coverPath,
                title = item.series.title,
                modifier = Modifier
                    .width(74.dp)
                    .aspectRatio(0.68f)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.series.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.chapter.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Page $current / $total",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Resume reading",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Resume",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactContinueCard(item: ContinueReadingItem, onClick: () -> Unit) {
    val total = item.chapter.pageCount.coerceAtLeast(1)
    val current = (item.chapter.lastReadPage + 1).coerceAtMost(total)
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.width(140.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            SeriesCoverArt(
                coverPath = item.series.coverPath,
                title = item.series.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
            )
            Spacer(Modifier.height(6.dp))
            Text(item.series.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${item.chapter.title} • $current/$total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HorizontalSeriesCard(item: SeriesWithStats, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onClick)
    ) {
        SeriesCoverArt(
            coverPath = item.series.coverPath,
            title = item.series.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.series.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.chapterCount} ch • ${item.unreadChapters} unread",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
