package com.example.comicflow.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.comicflow.AppContainer
import com.example.comicflow.core.model.ReaderBackground
import com.example.comicflow.core.model.ReaderPagePair
import com.example.comicflow.core.model.ReadingDirection
import com.example.comicflow.core.model.ReadingMode
import com.example.comicflow.core.model.ScaleMode
import com.example.comicflow.core.model.TapAction
import com.example.comicflow.imaging.DisplayFilterEngine
import com.example.comicflow.ui.reader.DecodedPageState
import com.example.comicflow.ui.reader.ReaderUiState
import com.example.comicflow.ui.reader.ReaderViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    container: AppContainer,
    chapterId: Long,
    onBack: () -> Unit
) {
    val vm: ReaderViewModel = viewModel(
        key = "reader_$chapterId",
        factory = ReaderViewModel.factory(container, chapterId)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    DisposableEffect(state.preferences.keepScreenOn) {
        view.keepScreenOn = state.preferences.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    var showHud by remember { mutableStateOf(true) }
    var showDisplaySheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val bgColor = Color(state.preferences.readerBackground.colorValue)
    val gpuEffect = remember(state.displayFilter, state.preferences.useGpuShader) {
        DisplayFilterEngine.buildGpuRenderEffect(state.displayFilter, state.preferences.useGpuShader)
    }
    val colorFilter = remember(state.displayFilter, gpuEffect) {
        if (gpuEffect != null) null else DisplayFilterEngine.buildComposeColorFilter(state.displayFilter)
    }

    fun jumpToPage(targetPage: Int) {
        vm.onPageSelected(targetPage)
    }

    fun stepPage(delta: Int) {
        val total = state.pages.size
        if (total == 0) return
        val next = (state.currentPageIndex + delta).coerceIn(0, total - 1)
        vm.onPageSelected(next)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (state.preferences.volumeKeyNavigation && keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_VOLUME_DOWN -> {
                            stepPage(1); true
                        }
                        KeyEvent.KEYCODE_VOLUME_UP -> {
                            stepPage(-1); true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        when {
            state.isLoadingChapter -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            state.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.BrokenImage, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.errorMessage ?: "Failed to load comic",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Back to Series") }
                }
            }
            state.pages.isNotEmpty() -> {
                val marginDp = state.preferences.pageMarginDp.dp
                when (state.effectiveReadingMode) {
                    ReadingMode.HORIZONTAL_PAGED, ReadingMode.DOUBLE_PAGE_SPREAD -> {
                        val pairs = state.pagePairs.ifEmpty {
                            state.pages.indices.map { ReaderPagePair(it, null, false) }
                        }
                        val currentPairIdx = pairs.indexOfFirst {
                            it.primaryIndex == state.currentPageIndex || it.secondaryIndex == state.currentPageIndex
                        }.coerceAtLeast(0)

                        val pagerState = rememberPagerState(
                            initialPage = currentPairIdx,
                            pageCount = { pairs.size }
                        )
                        LaunchedEffect(currentPairIdx) {
                            if (pagerState.currentPage != currentPairIdx) {
                                pagerState.scrollToPage(currentPairIdx)
                            }
                        }
                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.currentPage }.collect { pairIdx ->
                                val pair = pairs.getOrNull(pairIdx)
                                if (pair != null && pair.primaryIndex != state.currentPageIndex && pair.secondaryIndex != state.currentPageIndex) {
                                    vm.onPageSelected(pair.primaryIndex)
                                }
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = state.effectiveDirection == ReadingDirection.RTL,
                            modifier = Modifier.fillMaxSize()
                        ) { pairIdx ->
                            val pair = pairs[pairIdx]
                            LaunchedEffect(pair) {
                                vm.requestPageDecode(pair.primaryIndex)
                                pair.secondaryIndex?.let { vm.requestPageDecode(it) }
                            }
                            ZoomableReaderSlot(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(marginDp),
                                onTapZone = { zone ->
                                    when (zone) {
                                        TapZone.CENTER -> showHud = !showHud
                                        TapZone.LEFT -> handleTapAction(
                                            action = state.preferences.leftTapAction,
                                            isRtl = state.effectiveDirection == ReadingDirection.RTL,
                                            onPrev = {
                                                val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                                scope.launch { pagerState.animateScrollToPage(prev) }
                                            },
                                            onNext = {
                                                val next = (pagerState.currentPage + 1).coerceAtMost(pairs.lastIndex)
                                                scope.launch { pagerState.animateScrollToPage(next) }
                                            },
                                            onToggleHud = { showHud = !showHud }
                                        )
                                        TapZone.RIGHT -> handleTapAction(
                                            action = state.preferences.rightTapAction,
                                            isRtl = state.effectiveDirection == ReadingDirection.RTL,
                                            onPrev = {
                                                val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                                scope.launch { pagerState.animateScrollToPage(prev) }
                                            },
                                            onNext = {
                                                val next = (pagerState.currentPage + 1).coerceAtMost(pairs.lastIndex)
                                                scope.launch { pagerState.animateScrollToPage(next) }
                                            },
                                            onToggleHud = { showHud = !showHud }
                                        )
                                    }
                                }
                            ) {
                                if (pair.secondaryIndex != null) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        ReaderPageImage(
                                            state = state.decodedPages[pair.primaryIndex],
                                            scaleMode = ScaleMode.FIT_SCREEN,
                                            gpuEffect = gpuEffect,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        )
                                        ReaderPageImage(
                                            state = state.decodedPages[pair.secondaryIndex],
                                            scaleMode = ScaleMode.FIT_SCREEN,
                                            gpuEffect = gpuEffect,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        )
                                    }
                                } else {
                                    ReaderPageImage(
                                        state = state.decodedPages[pair.primaryIndex],
                                        scaleMode = state.effectiveScaleMode,
                                        gpuEffect = gpuEffect,
                                        colorFilter = colorFilter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    ReadingMode.VERTICAL_SCROLL, ReadingMode.WEBTOON -> {
                        val isWebtoon = state.effectiveReadingMode == ReadingMode.WEBTOON
                        val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPageIndex)

                        LaunchedEffect(state.currentPageIndex) {
                            if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != state.currentPageIndex) {
                                listState.scrollToItem(state.currentPageIndex)
                            }
                        }
                        LaunchedEffect(listState) {
                            snapshotFlow { listState.firstVisibleItemIndex }.collect { idx ->
                                if (idx != state.currentPageIndex) {
                                    vm.onPageSelected(idx)
                                }
                            }
                        }

                        ZoomableReaderSlot(
                            modifier = Modifier.fillMaxSize(),
                            onTapZone = { zone ->
                                when (zone) {
                                    TapZone.CENTER -> showHud = !showHud
                                    TapZone.LEFT -> stepPage(-1)
                                    TapZone.RIGHT -> stepPage(1)
                                }
                            }
                        ) {
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(if (isWebtoon) 0.dp else 10.dp),
                                contentPadding = PaddingValues(horizontal = if (isWebtoon) 0.dp else marginDp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(state.pages, key = { idx, _ -> idx }) { idx, _ ->
                                    LaunchedEffect(idx) { vm.requestPageDecode(idx) }
                                    val dec = state.decodedPages[idx]
                                    val aspect = state.pageAspectRatios[idx] ?: 0.7f
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(aspect.coerceIn(0.18f, 3.0f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ReaderPageImage(
                                            state = dec,
                                            scaleMode = ScaleMode.FIT_WIDTH,
                                            gpuEffect = gpuEffect,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top HUD Overlay
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close reader", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.series?.title ?: "Comic",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.chapter?.title.orEmpty()} • ${state.effectiveDirection.shortLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { vm.toggleBookmark() },
                        modifier = Modifier.testTag("reader_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (state.isCurrentPageBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Bookmark page",
                            tint = if (state.isCurrentPageBookmarked) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { showBookmarksDialog = true }) {
                        Icon(Icons.Default.MenuBook, contentDescription = "View bookmarks", tint = Color.White)
                    }
                    IconButton(
                        onClick = { showDisplaySheet = true },
                        modifier = Modifier.testTag("reader_display_button")
                    ) {
                        Icon(Icons.Default.Contrast, contentDescription = "Eye comfort & display controls", tint = Color.White)
                    }
                    IconButton(
                        onClick = { showModeSheet = true },
                        modifier = Modifier.testTag("reader_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Reading mode & settings", tint = Color.White)
                    }
                }
            }
        }

        // Bottom Navigation & Thumbnail Scrubber HUD
        AnimatedVisibility(
            visible = showHud && state.pages.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Thumbnail Strip
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(state.pages, key = { idx, _ -> "thumb_$idx" }) { idx, _ ->
                            val dec = state.decodedPages[idx]
                            val isSelected = idx == state.currentPageIndex
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 50.dp)
                                    .border(
                                        width = if (isSelected) 2.dp else 0.5.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.35f),
                                        shape = MaterialTheme.shapes.extraSmall
                                    )
                                    .clickable { jumpToPage(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = dec?.bitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Fast Slider + Prev/Next Chapter
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { state.previousChapter?.let { vm.loadChapter(it.id) } },
                            enabled = state.previousChapter != null
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous chapter", tint = if (state.previousChapter != null) Color.White else Color.Gray)
                        }

                        val maxIdx = (state.pages.size - 1).coerceAtLeast(1)
                        Slider(
                            value = state.currentPageIndex.toFloat().coerceIn(0f, maxIdx.toFloat()),
                            onValueChange = { jumpToPage(it.roundToInt()) },
                            valueRange = 0f..maxIdx.toFloat(),
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(
                            onClick = { state.nextChapter?.let { vm.loadChapter(it.id) } },
                            enabled = state.nextChapter != null
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next chapter", tint = if (state.nextChapter != null) Color.White else Color.Gray)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showJumpDialog = true }) {
                            Text(
                                text = "Page ${state.currentPageIndex + 1} / ${state.pages.size}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val nextDir = if (state.effectiveDirection == ReadingDirection.RTL) ReadingDirection.LTR else ReadingDirection.RTL
                                vm.setReadingDirection(nextDir)
                            }) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(state.effectiveDirection.shortLabel, color = Color.White)
                            }
                            if (state.effectiveReadingMode == ReadingMode.DOUBLE_PAGE_SPREAD) {
                                TextButton(onClick = { vm.toggleManualSpreadOverride(state.currentPageIndex) }) {
                                    Icon(Icons.Default.ViewCarousel, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Fix Spread", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisplaySheet) {
        ModalBottomSheet(onDismissRequest = { showDisplaySheet = false }) {
            ReaderDisplayControlsContent(
                config = state.displayFilter,
                presets = state.presets,
                currentPageBitmap = state.decodedPages[state.currentPageIndex]?.bitmap,
                onConfigChange = vm::updateDisplayFilter,
                onApplyPreset = vm::applyDisplayPreset,
                onSaveCustomPreset = vm::saveCustomPreset,
                onAssignToSeries = vm::assignCurrentPresetToSeries
            )
        }
    }

    if (showModeSheet) {
        ModalBottomSheet(onDismissRequest = { showModeSheet = false }) {
            ReaderModeSettingsSheet(
                state = state,
                onSelectMode = vm::setReadingMode,
                onSelectDirection = vm::setReadingDirection,
                onSelectScale = vm::setScaleMode,
                onSelectBackground = vm::setReaderBackground,
                onToggleAutoCrop = vm::setAutoCrop,
                onToggleSmartSpread = vm::toggleSmartSpread
            )
        }
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Chapter Bookmarks") },
            text = {
                if (state.bookmarks.isEmpty()) {
                    Text("No bookmarks yet. Tap the bookmark icon in the reader bar to save a page.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.bookmarks.forEach { bm ->
                            OutlinedButton(
                                onClick = {
                                    jumpToPage(bm.pageIndex)
                                    showBookmarksDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Page ${bm.pageIndex + 1}")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") } }
        )
    }

    if (showJumpDialog) {
        var pageInput by remember { mutableStateOf((state.currentPageIndex + 1).toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Page (1–${state.pages.size})") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { c -> c.isDigit() } },
                    singleLine = true,
                    label = { Text("Page Number") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = (pageInput.toIntOrNull() ?: 1) - 1
                    jumpToPage(target)
                    showJumpDialog = false
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") } }
        )
    }
}

private enum class TapZone { LEFT, CENTER, RIGHT }

private fun handleTapAction(
    action: TapAction,
    isRtl: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleHud: () -> Unit
) {
    when (action) {
        TapAction.PREV_PAGE -> if (isRtl) onNext() else onPrev()
        TapAction.TOGGLE_CONTROLS -> onToggleHud()
        TapAction.NEXT_PAGE -> if (isRtl) onPrev() else onNext()
        TapAction.NONE -> Unit
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ZoomableReaderSlot(
    modifier: Modifier = Modifier,
    onTapZone: (TapZone) -> Unit,
    content: @Composable () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4.5f)
        scale = nextScale
        offset = if (nextScale > 1.01f) offset + panChange else Offset.Zero
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                    onTap = { tapOffset ->
                        val ratio = tapOffset.x / size.width.toFloat().coerceAtLeast(1f)
                        when {
                            ratio < 0.28f -> onTapZone(TapZone.LEFT)
                            ratio > 0.72f -> onTapZone(TapZone.RIGHT)
                            else -> onTapZone(TapZone.CENTER)
                        }
                    }
                )
            }
            .then(
                if (scale > 1.02f) {
                    Modifier.transformable(state = transformState)
                } else {
                    Modifier.transformable(state = transformState, canPan = { false })
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    ) {
        content()
    }
}

@Composable
private fun ReaderPageImage(
    state: DecodedPageState?,
    scaleMode: ScaleMode,
    gpuEffect: ComposeRenderEffect?,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            state == null || state.isLoading -> {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            state.errorMessage != null -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Default.BrokenImage, contentDescription = null, tint = Color.Gray)
                    Spacer(Modifier.height(6.dp))
                    Text(state.errorMessage, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
            state.bitmap != null -> {
                val contentScale = when (scaleMode) {
                    ScaleMode.FIT_SCREEN -> ContentScale.Fit
                    ScaleMode.FIT_WIDTH -> ContentScale.FillWidth
                    ScaleMode.FIT_HEIGHT -> ContentScale.FillHeight
                    ScaleMode.ORIGINAL -> ContentScale.None
                }
                Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = "Comic page ${state.pageIndex + 1}",
                    contentScale = contentScale,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (gpuEffect != null) Modifier.graphicsLayer { renderEffect = gpuEffect }
                            else Modifier
                        )
                )
            }
        }
    }
}

@Composable
private fun ReaderModeSettingsSheet(
    state: ReaderUiState,
    onSelectMode: (ReadingMode) -> Unit,
    onSelectDirection: (ReadingDirection) -> Unit,
    onSelectScale: (ScaleMode) -> Unit,
    onSelectBackground: (ReaderBackground) -> Unit,
    onToggleAutoCrop: (Boolean) -> Unit,
    onToggleSmartSpread: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Reader Configuration", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

        Text("Reading Mode", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReadingMode.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { mode ->
                        FilterChip(
                            selected = state.effectiveReadingMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Text("Reading Direction", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReadingDirection.entries.forEach { dir ->
                FilterChip(
                    selected = state.effectiveDirection == dir,
                    onClick = { onSelectDirection(dir) },
                    label = { Text(dir.shortLabel) }
                )
            }
        }

        Text("Image Presentation", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScaleMode.entries.forEach { sc ->
                FilterChip(
                    selected = state.effectiveScaleMode == sc,
                    onClick = { onSelectScale(sc) },
                    label = { Text(sc.label.substringAfter(" ")) }
                )
            }
        }

        Text("Canvas Background", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReaderBackground.entries.forEach { bg ->
                FilterChip(
                    selected = state.preferences.readerBackground == bg,
                    onClick = { onSelectBackground(bg) },
                    label = { Text(bg.label.substringBefore(" ")) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Auto-Crop White Margins", style = MaterialTheme.typography.bodyMedium)
                Text("Trims blank outer borders non-destructively", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.preferences.autoCropMargins, onCheckedChange = onToggleAutoCrop)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Smart Two-Page Spread Detection", style = MaterialTheme.typography.bodyMedium)
                Text("Keeps wide spreads solo & pairs portrait pages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.preferences.smartSpreadDetection, onCheckedChange = onToggleSmartSpread)
        }
        Spacer(Modifier.height(12.dp))
    }
}
