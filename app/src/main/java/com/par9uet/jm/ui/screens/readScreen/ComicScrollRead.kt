package com.par9uet.jm.ui.screens.readScreen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.par9uet.jm.data.models.ComicPicImageState
import com.par9uet.jm.data.models.ImageResultState
import com.par9uet.jm.data.models.ReaderPageItem
import com.par9uet.jm.ui.components.ComicPicImage
import com.par9uet.jm.ui.viewModel.ComicReadViewModel
import com.par9uet.jm.utils.log
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@OptIn(FlowPreview::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ComicContinuousRead(
    pages: List<ReaderPageItem>,
    horizontal: Boolean,
    initialIndex: Int,
    targetIndex: Int,
    targetRequestId: Int = 0,
    zoomState: ReaderZoomState,
    comicReadViewModel: ComicReadViewModel = koinViewModel(),
    doubleTapZoomEnabled: Boolean = true,
    shouldAutoHide: () -> Boolean = { true },
    onIndexChange: (Int) -> Unit,
) {
    val latestShouldAutoHide by rememberUpdatedState(shouldAutoHide)
    val latestPages by rememberUpdatedState(pages)
    val latestOnIndexChange by rememberUpdatedState(onIndexChange)
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex.coerceAtLeast(0)
    )

    LaunchedEffect(targetRequestId) {
        if (pages.isEmpty()) return@LaunchedEffect
        val target = targetIndex.coerceIn(0, pages.lastIndex)
        if (listState.firstVisibleItemIndex != target) {
            listState.scrollToItem(target)
        }
    }

    LaunchedEffect(listState) {
        launch {
            snapshotFlow { listState.isScrollInProgress }
                .filter { it }
                .collect {
                    if (latestShouldAutoHide()) {
                        comicReadViewModel.hideToolBar()
                    }
                }
        }
        launch {
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo
                    .takeIf { it.isNotEmpty() }
                    ?.let { it.first().index to it.last().index }
            }
                .filterNotNull()
                .distinctUntilChanged()
                .debounce(120)
                .collect { (first, last) ->
                    comicReadViewModel.decodeReaderVisibleRange(latestPages, first, last, context)
                }
        }
        launch {
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { visibleIndex ->
                    if (latestPages.isEmpty()) return@collect
                    val pageIndex = visibleIndex.coerceIn(0, latestPages.lastIndex)
                    log("visible page index = $pageIndex")
                    latestOnIndexChange(pageIndex)
                    comicReadViewModel.decodeReaderPage(latestPages, pageIndex, context)
                }
        }
    }

    fun jumpPage(delta: Int) {
        if (pages.isEmpty()) return
        val target = (listState.firstVisibleItemIndex + delta).coerceIn(0, pages.lastIndex)
        if (target == listState.firstVisibleItemIndex) return
        coroutineScope.launch {
            listState.animateScrollToItem(target)
        }
    }

    val scrollModifier = if (horizontal) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .readerZoomable(zoomState, enableVerticalPan = false) {
                listState.dispatchRawDelta(it)
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .readerTapZones(
                rightToLeft = false,
                onPrevious = { jumpPage(-1) },
                onNext = { jumpPage(1) },
                onMenu = { comicReadViewModel.triggerToolBar() },
                onDoubleTapCenter = if (!horizontal && doubleTapZoomEnabled) {
                    { centroid -> zoomState.toggleZoom(centroid) }
                } else {
                    null
                },
            )
    ) {
        if (horizontal) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(pages, key = { _, item -> item.listKey() }) { _, item ->
                    when (item) {
                        is ReaderPageItem.Image -> Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(item.state.aspectRatioOrFallback())
                        ) {
                            ComicPicImage(
                                comicPicImageState = item.state,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        is ReaderPageItem.ChapterGap -> ChapterTransitionPage(
                            finishedLabel = item.finishedLabel,
                            nextLabel = item.nextLabel,
                            modifier = Modifier
                                .fillParentMaxWidth(0.8f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                userScrollEnabled = !zoomState.isZoomed,
                modifier = scrollModifier,
            ) {
                itemsIndexed(pages, key = { _, item -> item.listKey() }) { _, item ->
                    when (item) {
                        is ReaderPageItem.Image -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(item.state.aspectRatioOrFallback())
                        ) {
                            ComicPicImage(
                                comicPicImageState = item.state,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        is ReaderPageItem.ChapterGap -> ChapterTransitionPage(
                            finishedLabel = item.finishedLabel,
                            nextLabel = item.nextLabel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillParentMaxHeight(0.6f),
                        )
                    }
                }
            }
        }
    }
}

private fun ReaderPageItem.listKey(): String = when (this) {
    is ReaderPageItem.Image -> "${chapterId}_${pageIndexInChapter}"
    is ReaderPageItem.ChapterGap -> "gap_${finishedChapterId}_${nextChapterId}"
}

private fun ComicPicImageState.aspectRatioOrFallback(): Float =
    when (val state = imageResultState) {
        is ImageResultState.Success -> state.decodeImageAspectRatio
        else -> aspectRatioHint ?: (9f / 16f)
    }
