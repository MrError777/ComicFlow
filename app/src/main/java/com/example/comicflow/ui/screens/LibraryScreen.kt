package com.example.comicflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.comicflow.core.model.LibraryFilter
import com.example.comicflow.core.model.LibraryLayoutMode
import com.example.comicflow.core.model.LibrarySortOrder
import com.example.comicflow.ui.components.EmptyStatePanel
import com.example.comicflow.ui.components.SeriesCoverArt
import com.example.comicflow.ui.library.LibraryUiState
import com.example.comicflow.ui.library.SeriesWithStats

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onCollectionSelect: (Long?) -> Unit,
    onCreateCollection: (String) -> Unit,
    onSortChange: (LibrarySortOrder) -> Unit,
    onToggleLayout: () -> Unit,
    onOpenSeries: (Long) -> Unit,
    onImportFiles: () -> Unit,
    onImportImages: () -> Unit,
    onImportFolder: () -> Unit,
    onAnalyzeBundle: () -> Unit,
    onLoadSampleComic: () -> Unit,
    onSaveSampleComicToDevice: () -> Unit,
    onRescanFolders: () -> Unit,
    onCreateSeries: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showNewSeriesDialog by remember { mutableStateOf(false) }
    var showNewCollectionDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            Box {
                FloatingActionButton(
                    onClick = { showImportMenu = true },
                    modifier = Modifier.testTag("library_import_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Import comics or create series")
                }
                DropdownMenu(
                    expanded = showImportMenu,
                    onDismissRequest = { showImportMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Android File Picker (Archives & Files)") },
                        leadingIcon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onImportFiles()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Android Photo Picker (Comic Images)") },
                        leadingIcon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onImportImages()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Analyze ZIP Chapter Bundle") },
                        leadingIcon = { Icon(Icons.Default.FolderZip, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onAnalyzeBundle()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Pick Folder (SAF Tree)") },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onImportFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Load Built-in Sample Comic") },
                        leadingIcon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onLoadSampleComic()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Save Sample CBZ to Device") },
                        leadingIcon = { Icon(Icons.Default.FolderZip, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            onSaveSampleComicToDevice()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Create Empty Series") },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        onClick = {
                            showImportMenu = false
                            showNewSeriesDialog = true
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            // Search & Toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search series or author...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_search_input")
                )

                if (uiState.watchedFolders.isNotEmpty()) {
                    IconButton(onClick = onRescanFolders) {
                        Icon(Icons.Default.Refresh, contentDescription = "Re-scan watched folders")
                    }
                }

                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("library_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort library")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        LibrarySortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (order == uiState.sortOrder) "• ${order.label}" else order.label,
                                        fontWeight = if (order == uiState.sortOrder) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSortChange(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleLayout,
                    modifier = Modifier.testTag("library_layout_toggle")
                ) {
                    Icon(
                        imageVector = if (uiState.layoutMode == LibraryLayoutMode.GRID)
                            Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = "Toggle grid or list layout"
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Filters + Collections Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { filter ->
                    FilterChip(
                        selected = uiState.activeFilter == filter && uiState.activeCollectionId == null,
                        onClick = {
                            onCollectionSelect(null)
                            onFilterChange(filter)
                        },
                        label = { Text(filter.label) }
                    )
                }
                items(uiState.collections, key = { "col_${it.id}" }) { col ->
                    FilterChip(
                        selected = uiState.activeCollectionId == col.id,
                        onClick = {
                            onCollectionSelect(if (uiState.activeCollectionId == col.id) null else col.id)
                        },
                        label = { Text(col.name) }
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { showNewCollectionDialog = true },
                        label = { Text("+ Collection") }
                    )
                }
            }

            if (uiState.isImporting) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(10.dp))

            if (uiState.filteredSeries.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Default.LibraryBooks,
                    title = if (uiState.allSeriesStats.isEmpty()) "Library is empty" else "No matching comics",
                    subtitle = if (uiState.allSeriesStats.isEmpty()) {
                        "Tap + to import CBZ, CBR, ZIP, 7Z, TAR/TAR.GZ archives, folders, or ZIP bundles."
                    } else {
                        "Try adjusting your search or active filter."
                    },
                    action = if (uiState.allSeriesStats.isEmpty()) {
                        {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(onClick = onLoadSampleComic) {
                                    Text("Load Sample Comic")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    androidx.compose.material3.OutlinedButton(onClick = onImportFiles) {
                                        Text("File Picker")
                                    }
                                    androidx.compose.material3.OutlinedButton(onClick = onImportImages) {
                                        Text("Photo Picker")
                                    }
                                }
                            }
                        }
                    } else null
                )
            } else if (uiState.layoutMode == LibraryLayoutMode.GRID) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = when {
                        maxWidth >= 900.dp -> 5
                        maxWidth >= 600.dp -> 4
                        else -> 2
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(bottom = 90.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(uiState.filteredSeries, key = { it.series.id }) { item ->
                            LibraryGridCard(item = item, onClick = { onOpenSeries(item.series.id) })
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 90.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.filteredSeries, key = { it.series.id }) { item ->
                        LibraryListCard(item = item, onClick = { onOpenSeries(item.series.id) })
                    }
                }
            }
        }
    }

    if (showNewSeriesDialog) {
        NewSeriesDialog(
            onDismiss = { showNewSeriesDialog = false },
            onCreate = { title, author ->
                onCreateSeries(title, author)
                showNewSeriesDialog = false
            }
        )
    }

    if (showNewCollectionDialog) {
        NewCollectionDialog(
            onDismiss = { showNewCollectionDialog = false },
            onCreate = { name ->
                onCreateCollection(name)
                showNewCollectionDialog = false
            }
        )
    }
}

@Composable
private fun LibraryGridCard(item: SeriesWithStats, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.testTag("series_card_${item.series.id}")
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth()) {
                SeriesCoverArt(
                    coverPath = item.series.coverPath,
                    title = item.series.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.68f)
                )
                if (item.unreadChapters > 0) {
                    Badge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        containerColor = MaterialTheme.colorScheme.primary
                    ) {
                        Text("${item.unreadChapters}", color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                if (item.series.isFavorite) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = "Favourite",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.series.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.volumeCount} vol • ${item.chapterCount} ch",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LibraryListCard(item: SeriesWithStats, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("series_list_card_${item.series.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SeriesCoverArt(
                coverPath = item.series.coverPath,
                title = item.series.title,
                modifier = Modifier
                    .width(60.dp)
                    .aspectRatio(0.68f)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.series.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.series.isFavorite) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = "Favourite",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = "${item.volumeCount} volumes • ${item.chapterCount} chapters • ${item.unreadChapters} unread",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NewSeriesDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Series") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Series Title") }, singleLine = true)
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title, author) }, enabled = title.isNotBlank()) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun NewCollectionDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Collection") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Collection Name") }, singleLine = true)
        },
        confirmButton = {
            Button(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
