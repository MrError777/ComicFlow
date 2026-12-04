package com.example.comicflow.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.comicflow.core.model.ReadingDirection
import com.example.comicflow.data.local.ChapterEntity
import com.example.comicflow.data.local.DisplayPresetEntity
import com.example.comicflow.data.local.SeriesEntity
import com.example.comicflow.data.local.VolumeEntity
import com.example.comicflow.ui.components.SeriesCoverArt
import com.example.comicflow.ui.components.formatBytesHuman
import com.example.comicflow.ui.library.LibraryUiState
import com.example.comicflow.ui.library.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    seriesId: Long,
    libraryViewModel: LibraryViewModel,
    libraryState: LibraryUiState,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit
) {
    val series by libraryViewModel.observeSeries(seriesId).collectAsStateWithLifecycle(initialValue = null)
    val volumes by libraryViewModel.observeVolumes(seriesId).collectAsStateWithLifecycle(initialValue = emptyList())
    val chapters by libraryViewModel.observeChapters(seriesId).collectAsStateWithLifecycle(initialValue = emptyList())
    val presets by libraryViewModel.displayPresets.collectAsStateWithLifecycle()

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) libraryViewModel.updateCoverFromPicker(seriesId, uri)
    }

    var showEditSeries by remember { mutableStateOf(false) }
    var showDeleteSeriesDialog by remember { mutableStateOf(false) }
    var showNewVolumeDialog by remember { mutableStateOf(false) }
    var renameChapterTarget by remember { mutableStateOf<ChapterEntity?>(null) }
    var splitChapterTarget by remember { mutableStateOf<ChapterEntity?>(null) }
    var moveChapterTarget by remember { mutableStateOf<ChapterEntity?>(null) }
    var deleteChapterTarget by remember { mutableStateOf<ChapterEntity?>(null) }
    var mergeMode by remember { mutableStateOf(false) }
    var selectedForMerge by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMergeDialog by remember { mutableStateOf(false) }

    val currentSeries = series
    if (currentSeries == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Series") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("Series not found")
            }
        }
        return
    }

    val seriesStats = libraryState.allSeriesStats.firstOrNull { it.series.id == seriesId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentSeries.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("series_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { libraryViewModel.toggleFavorite(currentSeries) }) {
                        Icon(
                            imageVector = if (currentSeries.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Toggle favourite",
                            tint = if (currentSeries.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { showEditSeries = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit series metadata")
                    }
                    IconButton(onClick = { showDeleteSeriesDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove or delete series")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Metadata Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box {
                        SeriesCoverArt(
                            coverPath = currentSeries.coverPath,
                            title = currentSeries.title,
                            modifier = Modifier
                                .width(116.dp)
                                .aspectRatio(0.68f)
                        )
                        Surface(
                            onClick = {
                                coverPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "Change cover image",
                                modifier = Modifier.padding(6.dp).size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentSeries.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (currentSeries.author.isNotBlank()) {
                            Text(
                                text = currentSeries.author,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${volumes.size} volumes • ${chapters.size} chapters",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (currentSeries.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = currentSeries.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val resumeCh = seriesStats?.continueChapter ?: chapters.firstOrNull()
                        if (resumeCh != null) {
                            Button(
                                onClick = { onOpenChapter(resumeCh.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("series_read_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (resumeCh.lastReadPage > 0) "Continue Reading" else "Start Reading")
                            }
                        }
                    }
                }
            }

            // Collections Chips
            if (libraryState.collections.isNotEmpty()) {
                item {
                    val activeCols = seriesStats?.collectionIds.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        libraryState.collections.forEach { col ->
                            val inCol = col.id in activeCols
                            FilterChip(
                                selected = inCol,
                                onClick = { libraryViewModel.toggleSeriesCollection(seriesId, col.id, inCol) },
                                label = { Text(col.name) }
                            )
                        }
                    }
                }
            }

            // Organization Toolbar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { showNewVolumeDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Volume")
                    }
                    OutlinedButton(
                        onClick = {
                            if (mergeMode && selectedForMerge.size >= 2) {
                                showMergeDialog = true
                            } else {
                                mergeMode = !mergeMode
                                selectedForMerge = emptySet()
                            }
                        },
                        enabled = chapters.size >= 2
                    ) {
                        Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (mergeMode) "Merge (${selectedForMerge.size})" else "Merge Chapters"
                        )
                    }
                    if (mergeMode) {
                        TextButton(onClick = { mergeMode = false; selectedForMerge = emptySet() }) {
                            Text("Cancel")
                        }
                    }
                }
            }

            // Volumes & Chapters
            val chaptersByVol = chapters.groupBy { it.volumeId }
            val volumeList = if (volumes.isEmpty() && chapters.isNotEmpty()) {
                listOf(VolumeEntity(id = -1L, seriesId = seriesId, title = "Chapters", sortOrder = 0))
            } else volumes

            volumeList.forEach { volume ->
                val volChapters = if (volume.id == -1L) chapters else chaptersByVol[volume.id].orEmpty()
                item(key = "vol_${volume.id}") {
                    Text(
                        text = "${volume.title} (${volChapters.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                itemsIndexed(volChapters, key = { _, ch -> ch.id }) { idx, ch ->
                    ChapterRowCard(
                        chapter = ch,
                        mergeMode = mergeMode,
                        isSelectedForMerge = ch.id in selectedForMerge,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < volChapters.lastIndex,
                        onToggleMergeSelect = {
                            selectedForMerge = if (ch.id in selectedForMerge) {
                                selectedForMerge - ch.id
                            } else {
                                selectedForMerge + ch.id
                            }
                        },
                        onClick = { onOpenChapter(ch.id) },
                        onMoveUp = { libraryViewModel.moveChapterOrder(volChapters, idx, -1) },
                        onMoveDown = { libraryViewModel.moveChapterOrder(volChapters, idx, 1) },
                        onRename = { renameChapterTarget = ch },
                        onMoveVolume = { moveChapterTarget = ch },
                        onSplit = { splitChapterTarget = ch },
                        onRemove = { deleteChapterTarget = ch }
                    )
                }
            }
        }
    }

    if (showEditSeries) {
        EditSeriesDialog(
            series = currentSeries,
            presets = presets,
            onDismiss = { showEditSeries = false },
            onSave = { title, author, desc, dir, presetId ->
                libraryViewModel.updateSeriesDetails(currentSeries, title, author, desc, dir, presetId)
                showEditSeries = false
            }
        )
    }

    if (showDeleteSeriesDialog) {
        RemoveOrDeleteDialog(
            title = "Remove \"${currentSeries.title}\"?",
            description = "Choose whether to remove this series only from your ComicFlow library, or also permanently delete the underlying source files.",
            onDismiss = { showDeleteSeriesDialog = false },
            onRemoveLibraryOnly = {
                libraryViewModel.removeSeries(currentSeries, deletePhysicalFiles = false)
                showDeleteSeriesDialog = false
                onBack()
            },
            onDeletePhysical = {
                libraryViewModel.removeSeries(currentSeries, deletePhysicalFiles = true)
                showDeleteSeriesDialog = false
                onBack()
            }
        )
    }

    deleteChapterTarget?.let { target ->
        RemoveOrDeleteDialog(
            title = "Remove \"${target.title}\"?",
            description = "Remove only the library entry, or permanently delete the source file from storage?",
            onDismiss = { deleteChapterTarget = null },
            onRemoveLibraryOnly = {
                libraryViewModel.removeChapter(target, deletePhysicalFile = false)
                deleteChapterTarget = null
            },
            onDeletePhysical = {
                libraryViewModel.removeChapter(target, deletePhysicalFile = true)
                deleteChapterTarget = null
            }
        )
    }

    if (showNewVolumeDialog) {
        SingleInputDialog(
            title = "New Volume",
            label = "Volume Name",
            initialValue = "Volume %02d".format(volumes.size + 1),
            onDismiss = { showNewVolumeDialog = false },
            onConfirm = { name ->
                libraryViewModel.createVolume(seriesId, name)
                showNewVolumeDialog = false
            }
        )
    }

    renameChapterTarget?.let { ch ->
        SingleInputDialog(
            title = "Rename Chapter",
            label = "Chapter Title",
            initialValue = ch.title,
            onDismiss = { renameChapterTarget = null },
            onConfirm = { name ->
                libraryViewModel.renameChapter(ch, name)
                renameChapterTarget = null
            }
        )
    }

    splitChapterTarget?.let { ch ->
        SplitChapterDialog(
            chapter = ch,
            onDismiss = { splitChapterTarget = null },
            onConfirmSplit = { page ->
                libraryViewModel.splitChapter(ch, page)
                splitChapterTarget = null
            }
        )
    }

    moveChapterTarget?.let { ch ->
        MoveChapterDialog(
            volumes = volumes,
            currentVolumeId = ch.volumeId,
            onDismiss = { moveChapterTarget = null },
            onSelectVolume = { targetVolId ->
                libraryViewModel.moveChapter(ch, seriesId, targetVolId)
                moveChapterTarget = null
            }
        )
    }

    if (showMergeDialog) {
        val chosen = chapters.filter { it.id in selectedForMerge }
        SingleInputDialog(
            title = "Merge ${chosen.size} Chapters into CBZ",
            label = "Merged Chapter Title",
            initialValue = "${chosen.firstOrNull()?.title ?: "Chapter"} (Merged)",
            onDismiss = { showMergeDialog = false },
            onConfirm = { mergedTitle ->
                libraryViewModel.mergeChapters(chosen, mergedTitle)
                showMergeDialog = false
                mergeMode = false
                selectedForMerge = emptySet()
            }
        )
    }
}

@Composable
private fun ChapterRowCard(
    chapter: ChapterEntity,
    mergeMode: Boolean,
    isSelectedForMerge: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleMergeSelect: () -> Unit,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onMoveVolume: () -> Unit,
    onSplit: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val total = chapter.pageCount.coerceAtLeast(1)
    val progress = if (chapter.isCompleted) 1f else (chapter.lastReadPage.toFloat() / total).coerceIn(0f, 1f)

    Card(
        onClick = { if (mergeMode) onToggleMergeSelect() else onClick() },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chapter_card_${chapter.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mergeMode) {
                Checkbox(checked = isSelectedForMerge, onCheckedChange = { onToggleMergeSelect() })
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    if (chapter.isCompleted) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Completed", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    } else if (chapter.isBroken) {
                        Icon(Icons.Default.Warning, contentDescription = "Archive error", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                val pageLabel = if (chapter.pageCount > 0) "${chapter.lastReadPage + 1}/${chapter.pageCount} pages" else "Lazy index"
                Text(
                    text = "${chapter.sourceFormat} • $pageLabel • ${formatBytesHuman(chapter.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (chapter.pageCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (!mergeMode) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Chapter options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuExpanded = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move Up") },
                            leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                            enabled = canMoveUp,
                            onClick = { menuExpanded = false; onMoveUp() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move Down") },
                            leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                            enabled = canMoveDown,
                            onClick = { menuExpanded = false; onMoveDown() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to Volume") },
                            leadingIcon = { Icon(Icons.Default.DriveFileMove, contentDescription = null) },
                            onClick = { menuExpanded = false; onMoveVolume() }
                        )
                        DropdownMenuItem(
                            text = { Text("Split Chapter") },
                            leadingIcon = { Icon(Icons.Default.CallSplit, contentDescription = null) },
                            enabled = chapter.pageCount >= 2,
                            onClick = { menuExpanded = false; onSplit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Remove / Delete") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = { menuExpanded = false; onRemove() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSeriesDialog(
    series: SeriesEntity,
    presets: List<DisplayPresetEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?, String?) -> Unit
) {
    var title by remember { mutableStateOf(series.title) }
    var author by remember { mutableStateOf(series.author) }
    var desc by remember { mutableStateOf(series.description) }
    var dirOverride by remember { mutableStateOf(series.readingDirectionOverride) }
    var presetId by remember { mutableStateOf(series.displayPresetId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Series Metadata") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Synopsis / Notes") }, maxLines = 3)
                Text("Reading Direction Override", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = dirOverride == null, onClick = { dirOverride = null }, label = { Text("Global") })
                    ReadingDirection.entries.forEach { d ->
                        FilterChip(selected = dirOverride == d.name, onClick = { dirOverride = d.name }, label = { Text(d.shortLabel) })
                    }
                }
                if (presets.isNotEmpty()) {
                    Text("Display Preset Override", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = presetId == null, onClick = { presetId = null }, label = { Text("Global") })
                        presets.take(3).forEach { p ->
                            FilterChip(selected = presetId == p.id, onClick = { presetId = p.id }, label = { Text(p.name) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, author, desc, dirOverride, presetId) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RemoveOrDeleteDialog(
    title: String,
    description: String,
    onDismiss: () -> Unit,
    onRemoveLibraryOnly: () -> Unit,
    onDeletePhysical: () -> Unit
) {
    var confirmPhysical by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(description, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmPhysical, onCheckedChange = { confirmPhysical = it })
                    Text("Permanently delete source file(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (confirmPhysical) {
                Button(
                    onClick = onDeletePhysical,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Source Files")
                }
            } else {
                Button(onClick = onRemoveLibraryOnly) {
                    Text("Remove from Library")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SingleInputDialog(
    title: String,
    label: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true) },
        confirmButton = { Button(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SplitChapterDialog(
    chapter: ChapterEntity,
    onDismiss: () -> Unit,
    onConfirmSplit: (Int) -> Unit
) {
    var page by remember { mutableIntStateOf((chapter.pageCount / 2).coerceAtLeast(1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split \"${chapter.title}\"") },
        text = {
            Column {
                Text("Split non-destructively after page $page of ${chapter.pageCount}:")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { if (page > 1) page-- }) { Text("-1") }
                    Text("Page $page", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { if (page < chapter.pageCount - 1) page++ }) { Text("+1") }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirmSplit(page) }) { Text("Split") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MoveChapterDialog(
    volumes: List<VolumeEntity>,
    currentVolumeId: Long,
    onDismiss: () -> Unit,
    onSelectVolume: (Long) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move Chapter to Volume") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                volumes.forEach { vol ->
                    OutlinedButton(
                        onClick = { onSelectVolume(vol.id) },
                        enabled = vol.id != currentVolumeId,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(vol.title)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
