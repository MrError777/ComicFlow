package com.example.comicflow.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.comicflow.AppContainer
import com.example.comicflow.ui.components.BundleProposalDialog
import com.example.comicflow.ui.library.LibraryViewModel
import com.example.comicflow.ui.screens.AboutScreen
import com.example.comicflow.ui.screens.HomeScreen
import com.example.comicflow.ui.screens.LibraryScreen
import com.example.comicflow.ui.screens.ReaderScreen
import com.example.comicflow.ui.screens.SeriesDetailScreen
import com.example.comicflow.ui.screens.SettingsScreen
import com.example.comicflow.ui.screens.ToolsScreen
import com.example.comicflow.ui.settings.SettingsViewModel
import com.example.comicflow.ui.tools.ToolsViewModel

object ComicFlowRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val TOOLS = "tools"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val SERIES_DETAIL = "series/{seriesId}"
    const val READER = "reader/{chapterId}"

    fun seriesDetail(seriesId: Long) = "series/$seriesId"
    fun reader(chapterId: Long) = "reader/$chapterId"
}

private data class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topTabs = listOf(
    TopTab(ComicFlowRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    TopTab(ComicFlowRoutes.LIBRARY, "Library", Icons.Filled.LibraryBooks, Icons.Outlined.LibraryBooks),
    TopTab(ComicFlowRoutes.TOOLS, "Tools", Icons.Filled.Build, Icons.Outlined.Build),
    TopTab(ComicFlowRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun ComicFlowAppShell(container: AppContainer) {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val toolsViewModel: ToolsViewModel = viewModel(factory = ToolsViewModel.factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(libraryState.statusBanner) {
        val msg = libraryState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            libraryViewModel.clearBanner()
        }
    }

    val multiArchiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryViewModel.importDocuments(uris, settingsState.preferences.copyImportedToLibrary)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryViewModel.importDocuments(uris, settingsState.preferences.copyImportedToLibrary)
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            libraryViewModel.importWatchedFolder(uri, settingsState.preferences.copyImportedToLibrary)
        }
    }

    val bundleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            libraryViewModel.analyzeZipBundle(uri)
        }
    }

    val saveSampleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.comicbook+zip")
    ) { uri ->
        if (uri != null) {
            libraryViewModel.exportSampleComicToUri(uri)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in topTabs.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ComicFlowRoutes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ComicFlowRoutes.HOME) {
                        HomeScreen(
                            uiState = libraryState,
                            onOpenChapter = { chId -> navController.navigate(ComicFlowRoutes.reader(chId)) },
                            onOpenSeries = { sId -> navController.navigate(ComicFlowRoutes.seriesDetail(sId)) },
                            onImportArchives = { multiArchiveLauncher.launch(arrayOf("*/*")) },
                            onAnalyzeBundle = { bundleLauncher.launch(arrayOf("application/zip", "application/x-cbz", "*/*")) },
                            onLoadSampleComic = {
                                libraryViewModel.loadSampleComic { chId ->
                                    navController.navigate(ComicFlowRoutes.reader(chId))
                                }
                            }
                        )
                    }

                    composable(ComicFlowRoutes.LIBRARY) {
                        LibraryScreen(
                            uiState = libraryState,
                            onSearchChange = libraryViewModel::setSearchQuery,
                            onFilterChange = libraryViewModel::setFilter,
                            onCollectionSelect = libraryViewModel::setCollectionFilter,
                            onCreateCollection = libraryViewModel::createCollection,
                            onSortChange = libraryViewModel::setSortOrder,
                            onToggleLayout = libraryViewModel::toggleLayoutMode,
                            onOpenSeries = { sId -> navController.navigate(ComicFlowRoutes.seriesDetail(sId)) },
                            onImportFiles = { multiArchiveLauncher.launch(arrayOf("*/*")) },
                            onImportImages = {
                                imagePickerLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            onImportFolder = { folderLauncher.launch(null) },
                            onAnalyzeBundle = { bundleLauncher.launch(arrayOf("application/zip", "application/x-cbz", "*/*")) },
                            onLoadSampleComic = {
                                libraryViewModel.loadSampleComic()
                            },
                            onSaveSampleComicToDevice = {
                                saveSampleLauncher.launch("ComicFlow_Sample_Issue_01.cbz")
                            },
                            onRescanFolders = {
                                libraryViewModel.rescanWatchedFolders(settingsState.preferences.copyImportedToLibrary)
                            },
                            onCreateSeries = libraryViewModel::createSeries
                        )
                    }

                    composable(ComicFlowRoutes.TOOLS) {
                        ToolsScreen(
                            container = container,
                            toolsViewModel = toolsViewModel,
                            onAnalyzeZipBundle = { uri -> libraryViewModel.analyzeZipBundle(uri) }
                        )
                    }

                    composable(ComicFlowRoutes.SETTINGS) {
                        SettingsScreen(
                            settingsViewModel = settingsViewModel,
                            onOpenAbout = { navController.navigate(ComicFlowRoutes.ABOUT) }
                        )
                    }

                    composable(ComicFlowRoutes.ABOUT) {
                        AboutScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = ComicFlowRoutes.SERIES_DETAIL,
                        arguments = listOf(navArgument("seriesId") { type = NavType.LongType })
                    ) { entry ->
                        val sId = entry.arguments?.getLong("seriesId") ?: 0L
                        SeriesDetailScreen(
                            seriesId = sId,
                            libraryViewModel = libraryViewModel,
                            libraryState = libraryState,
                            onBack = { navController.popBackStack() },
                            onOpenChapter = { chId -> navController.navigate(ComicFlowRoutes.reader(chId)) }
                        )
                    }

                    composable(
                        route = ComicFlowRoutes.READER,
                        arguments = listOf(navArgument("chapterId") { type = NavType.LongType })
                    ) { entry ->
                        val chId = entry.arguments?.getLong("chapterId") ?: 0L
                        ReaderScreen(
                            container = container,
                            chapterId = chId,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    libraryState.pendingBundleProposal?.let { proposal ->
        BundleProposalDialog(
            proposal = proposal,
            copyDefault = settingsState.preferences.copyImportedToLibrary,
            onUpdateProposal = libraryViewModel::updatePendingProposal,
            onDismiss = libraryViewModel::dismissPendingProposal,
            onConfirmImport = libraryViewModel::confirmImportBundle
        )
    }
}
