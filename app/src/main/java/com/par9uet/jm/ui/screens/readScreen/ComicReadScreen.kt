package com.par9uet.jm.ui.screens.readScreen

import android.app.Activity
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.par9uet.jm.data.models.ComicChapter
import com.par9uet.jm.data.models.ComicPicImageState
import com.par9uet.jm.data.models.ReaderPageItem
import com.par9uet.jm.data.models.READER_BACKGROUND_THEME
import com.par9uet.jm.data.models.READER_BACKGROUND_WHITE
import com.par9uet.jm.data.models.READ_MODE_HORIZONTAL
import com.par9uet.jm.data.models.READ_MODE_RTL
import com.par9uet.jm.data.models.READ_MODE_VERTICAL
import com.par9uet.jm.data.models.READ_MODE_WEBTOON
import com.par9uet.jm.store.DownloadManager
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.ReadHistoryManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.adaptiveDialogMaxHeight
import com.par9uet.jm.ui.screens.LocalMainNavController
import com.par9uet.jm.ui.viewModel.ComicReadViewModel
import com.par9uet.jm.utils.VolumeKeyPageTurnDispatcher
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.getKoin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicReadScreen(
    comicId: Int,
    localOnly: Boolean = false,
    comicReadViewModel: ComicReadViewModel = koinViewModel(),
    localSettingManager: LocalSettingManager = getKoin().get(),
    readHistoryManager: ReadHistoryManager = getKoin().get(),
    downloadManager: DownloadManager = getKoin().get(),
    userManager: UserManager = getKoin().get(),
) {
    val context = LocalContext.current
    val mainNavController = LocalMainNavController.current
    val isShowToolbar by comicReadViewModel.isShowToolBar
    // 连续阅读：已拼接到当前页面流里的章节，向前读完会继续追加下一章。
    var loadedChapterIds by remember(comicId) { mutableStateOf(listOf(comicId)) }
    var chapterPagesById by remember(comicId) {
        mutableStateOf<Map<Int, List<ComicPicImageState>>>(emptyMap())
    }
    var loadingChapterIds by remember(comicId) { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingRestoreIndex by remember(comicId) { mutableIntStateOf(-1) }
    var lastReaderPages by remember(comicId) { mutableStateOf<List<ReaderPageItem>>(emptyList()) }
    var currentIndexState by comicReadViewModel.currentIndexState
    val localSetting by localSettingManager.localSettingState.collectAsState()
    var brightnessOverride by rememberSaveable { mutableIntStateOf(0) }
    val systemDark = isSystemInDarkTheme()
    val brightnessPercent = readerBrightnessPercent(
        localSetting.readerBrightnessEnabled, systemDark,
        localSetting.readerLightBrightnessPercent, localSetting.readerDarkBrightnessPercent,
        brightnessOverride,
    )
    val dimmingAlpha = readerDimmingAlpha(
        localSetting.readerBrightnessEnabled,
        systemDark,
        localSetting.readerLightBrightnessPercent,
        localSetting.readerDarkBrightnessPercent,
        brightnessOverride,
    )
    val isLogin by userManager.isLoginState.collectAsState(false)
    val comicPicState by comicReadViewModel.comicPicState.collectAsState()
    val comicDetailState by comicReadViewModel.comicDetailState.collectAsState()
    val localChapterList by comicReadViewModel.localChapterList.collectAsState()
    val readHistory by readHistoryManager.readHistoryState.collectAsState()
    val comic = comicDetailState.data
    val loading = comicPicState.isLoading
    val readMode = localSetting.readMode
    val isContinuous = readMode == READ_MODE_WEBTOON || readMode == READ_MODE_HORIZONTAL
    val zoomState = rememberReaderZoomState()
    var targetIndex by remember { mutableIntStateOf(0) }
    // 每次主动跳页都递增，保证“拖回同一页”也能触发阅读器滚动。
    var targetRequestId by remember { mutableIntStateOf(0) }
    var activeDialog by remember { mutableStateOf<ReadPanelDialog?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showReadingMode by rememberSaveable { mutableStateOf(false) }
    var showBrightness by remember { mutableStateOf(false) }
    var autoHideSuppressUntil by remember { mutableLongStateOf(0L) }
    var selectedCacheChapterIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var loadedComicId by comicReadViewModel.loadedComicId
    val readHistoryComicId by comicReadViewModel.readHistoryComicId

    val readerBackgroundColor = when (localSetting.readerBackground) {
        READER_BACKGROUND_WHITE -> Color.White
        READER_BACKGROUND_THEME -> MaterialTheme.colorScheme.background
        else -> Color.Black
    }
    val readerContentColor = when (localSetting.readerBackground) {
        READER_BACKGROUND_WHITE -> Color.Black
        READER_BACKGROUND_THEME -> MaterialTheme.colorScheme.onBackground
        else -> Color.White
    }

    val readChapterIds = remember(
        readHistory,
        readHistoryComicId,
        localSetting.chapterReadingMemoryEnabled,
    ) {
        if (localSetting.chapterReadingMemoryEnabled && readHistoryComicId > 0) {
            readHistoryManager.readChapterIds(readHistoryComicId, readHistory)
        } else {
            emptySet()
        }
    }
    val readableChapters = if (localOnly) {
        localChapterList
    } else {
        comic?.comicChapterList.orEmpty()
    }
    val chapterIndex = remember(readableChapters, comicId) {
        readableChapters.indexOfFirst { it.id == comicId }
    }
    val currentChapter = readableChapters.getOrNull(chapterIndex)
    val chapterOrder = remember(readableChapters) {
        readableChapters.mapIndexed { index, chapter -> chapter.id to index }.toMap()
    }
    fun chapterLabelOf(id: Int): String {
        val position = chapterOrder[id] ?: return ""
        return readableChapters[position].name.ifBlank { "第 ${position + 1} 话" }
    }
    val chapterLabel = chapterLabelOf(comicId)

    val shunt = localSetting.shunt
    fun requestChapterPages(id: Int) {
        if (id == comicId) return
        if (chapterPagesById.containsKey(id) || id in loadingChapterIds) return
        loadingChapterIds = loadingChapterIds + id
        comicReadViewModel.loadChapterPicList(id, shunt) { loaded ->
            chapterPagesById = chapterPagesById + (id to loaded)
            loadingChapterIds = loadingChapterIds - id
        }
    }

    fun appendChapter(id: Int) {
        if (loadedChapterIds.contains(id)) return
        requestChapterPages(id)
        loadedChapterIds = loadedChapterIds + id
    }

    fun prependChapter(id: Int) {
        if (loadedChapterIds.contains(id)) return
        requestChapterPages(id)
        loadedChapterIds = listOf(id) + loadedChapterIds
    }

    val currentChapterPages = comicPicState.data.orEmpty()
    val orderedChapterIds = loadedChapterIds
    val readerPages = remember(
        orderedChapterIds,
        chapterPagesById,
        currentChapterPages,
        chapterOrder,
        readableChapters,
    ) {
        buildList {
            var lastRenderedId: Int? = null
            var lastRenderedLabel: String? = null
            orderedChapterIds.forEach { id ->
                val pages = if (id == comicId) {
                    currentChapterPages
                } else {
                    chapterPagesById[id].orEmpty()
                }
                if (pages.isEmpty()) return@forEach
                val label = chapterLabelOf(id)
                if (lastRenderedId != null) {
                    add(
                        ReaderPageItem.ChapterGap(
                            finishedChapterId = lastRenderedId,
                            finishedLabel = lastRenderedLabel.orEmpty(),
                            nextChapterId = id,
                            nextLabel = label,
                        )
                    )
                }
                pages.forEachIndexed { index, page ->
                    add(
                        ReaderPageItem.Image(
                            state = page,
                            chapterId = id,
                            pageIndexInChapter = index,
                            chapterPageCount = pages.size,
                            chapterName = label,
                        )
                    )
                }
                lastRenderedId = id
                lastRenderedLabel = label
            }
        }
    }
    val pageCount = readerPages.size
    val focusedItem = readerPages.getOrNull(currentIndexState)
    val focusedChapterId = (focusedItem as? ReaderPageItem.Image)?.chapterId
        ?: (focusedItem as? ReaderPageItem.ChapterGap)?.finishedChapterId
        ?: comicId
    val focusedChapterPosition = chapterOrder[focusedChapterId] ?: chapterIndex
    val focusedPageCount = readerPages
        .filterIsInstance<ReaderPageItem.Image>()
        .count { it.chapterId == focusedChapterId }
    val focusedPageIndex = when (focusedItem) {
        is ReaderPageItem.Image -> focusedItem.pageIndexInChapter
        else -> (focusedPageCount - 1).coerceAtLeast(0)
    }
    val focusedPageLabel = if (focusedPageCount <= 0) {
        "0 / 0"
    } else {
        "${focusedPageIndex + 1} / $focusedPageCount"
    }

    // 读到已加载内容的末尾时继续追加下一章；回到最顶端时把上一章接进来。
    LaunchedEffect(
        readableChapters,
        focusedChapterId,
        currentIndexState,
        loadedChapterIds,
        localOnly,
        shunt,
    ) {
        if (localOnly || readableChapters.isEmpty()) return@LaunchedEffect
        val focusPosition = chapterOrder[focusedChapterId] ?: return@LaunchedEffect
        if (loadedChapterIds.lastOrNull() == focusedChapterId) {
            readableChapters.getOrNull(focusPosition + 1)?.let { appendChapter(it.id) }
        }
        val firstLoadedId = loadedChapterIds.firstOrNull() ?: return@LaunchedEffect
        val firstLoadedPosition = chapterOrder[firstLoadedId] ?: focusPosition
        // 上一章先只加载页面数据，等真正划到顶端再插入，避免中途插入造成跳动。
        readableChapters.getOrNull(firstLoadedPosition - 1)?.let { requestChapterPages(it.id) }
        if (firstLoadedId == focusedChapterId) {
            val firstPageIndex = readerPages.indexOfFirst {
                it is ReaderPageItem.Image && it.chapterId == focusedChapterId
            }
            if (firstPageIndex >= 0 && currentIndexState == firstPageIndex) {
                readableChapters.getOrNull(firstLoadedPosition - 1)?.let {
                    prependChapter(it.id)
                }
            }
        }
    }

    // 读到最后一页或看到章节过渡页时，补记该章为已读完。
    var savedFinishedChapterIds by remember(comicId) { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(currentIndexState, readerPages, readHistoryComicId) {
        if (!localSetting.comicReadingMemoryEnabled) return@LaunchedEffect
        val focused = readerPages.getOrNull(currentIndexState)
        val finishedChapterId = when {
            focused is ReaderPageItem.ChapterGap -> focused.finishedChapterId
            focused is ReaderPageItem.Image &&
                focused.pageIndexInChapter == focused.chapterPageCount - 1 -> focused.chapterId
            else -> return@LaunchedEffect
        }
        if (finishedChapterId in savedFinishedChapterIds) return@LaunchedEffect
        val finishedPageCount = readerPages
            .filterIsInstance<ReaderPageItem.Image>()
            .count { it.chapterId == finishedChapterId }
        if (finishedPageCount <= 0) return@LaunchedEffect
        savedFinishedChapterIds = savedFinishedChapterIds + finishedChapterId
        // 必须写到当前系列/分组的历史条目上，否则已读状态不会出现在章节列表里。
        val historyKey = readHistoryComicId.takeIf { it > 0 }
            ?: readHistoryManager.historyKeyForChapter(finishedChapterId)
        readHistoryManager.saveReadProgress(
            historyKey,
            finishedChapterId,
            finishedPageCount - 1,
            finishedPageCount,
        )
    }

    // 恢复进度；页面列表变化时用当前页做锚点，保持阅读位置不跳动。
    LaunchedEffect(readerPages, pendingRestoreIndex) {
        if (pendingRestoreIndex >= 0) {
            val target = readerPages.indexOfFirst {
                it is ReaderPageItem.Image &&
                    it.chapterId == comicId &&
                    it.pageIndexInChapter == pendingRestoreIndex
            }
            if (target >= 0) {
                pendingRestoreIndex = -1
                lastReaderPages = readerPages
                currentIndexState = target
                targetIndex = target
                targetRequestId++
            }
            return@LaunchedEffect
        }
        val old = lastReaderPages
        lastReaderPages = readerPages
        if (old.isEmpty() || old === readerPages) return@LaunchedEffect
        val currentPage = old.getOrNull(currentIndexState) ?: return@LaunchedEffect
        val newIndex = readerPages.indexOfFirst { it.samePageAs(currentPage) }
        if (newIndex >= 0 && newIndex != currentIndexState) {
            currentIndexState = newIndex
            targetIndex = newIndex
            targetRequestId++
        }
    }

    fun navigateToChapter(chapter: ComicChapter?) {
        if (chapter == null) return
        val targetRoute = if (localOnly) {
            "localComicRead/${chapter.id}"
        } else {
            "comicRead/${chapter.id}"
        }
        val currentRoute = if (localOnly) "localComicRead/$comicId" else "comicRead/$comicId"
        mainNavController.navigate(targetRoute) {
            popUpTo(currentRoute) {
                inclusive = true
            }
        }
    }

    // 阅读器侧可能长期持有旧回调，这里通过 State 读取最新的页面流。
    val readerPagesState = rememberUpdatedState(readerPages)
    fun updateIndexFromReader(index: Int) {
        val count = readerPagesState.value.size
        if (count <= 0) return
        val target = index.coerceIn(0, count - 1)
        if (!isContinuous && target != currentIndexState) {
            zoomState.reset()
        }
        currentIndexState = target
    }

    // 拖动进度条或跳页会触发程序化滚动，此时不要自动隐藏工具栏。
    fun suppressReaderAutoHide() {
        autoHideSuppressUntil = SystemClock.uptimeMillis() + 600L
    }

    fun readerAutoHideAllowed(): Boolean = SystemClock.uptimeMillis() >= autoHideSuppressUntil

    // 拖动进度条时只更新滚动目标，解码交给阅读器自身的可见页回调。
    fun scrubToIndex(index: Int) {
        val count = readerPagesState.value.size
        if (count <= 0) return

        val target = index.coerceIn(0, count - 1)
        if (target == currentIndexState) return
        if (!isContinuous) {
            zoomState.reset()
        }
        suppressReaderAutoHide()
        currentIndexState = target
        targetIndex = target
        targetRequestId++
    }

    fun jumpToIndex(index: Int) {
        val pages = readerPagesState.value
        if (pages.isEmpty()) return

        val target = index.coerceIn(0, pages.lastIndex)
        zoomState.reset()
        suppressReaderAutoHide()
        currentIndexState = target
        targetIndex = target
        targetRequestId++
        comicReadViewModel.decodeReaderPage(pages, target, context)
        comicReadViewModel.showToolBar()
    }

    // 若目标章节已经合并进当前页面流，直接滚动过去，不再跳转页面。
    fun jumpToChapter(chapter: ComicChapter?): Boolean {
        if (chapter == null) return false
        val index = readerPagesState.value.indexOfFirst { item ->
            item is ReaderPageItem.Image && item.chapterId == chapter.id
        }
        if (index < 0) return false
        jumpToIndex(index)
        return true
    }

    // 底部滑块按“当前章节内页码”工作，这里换算成合并流里的全局索引。
    fun chapterPageToGlobal(localPage: Int): Int? {
        val pages = readerPagesState.value
        val focused = pages.getOrNull(currentIndexState)
        val focusId = (focused as? ReaderPageItem.Image)?.chapterId
            ?: (focused as? ReaderPageItem.ChapterGap)?.finishedChapterId
            ?: comicId
        val start = pages.indexOfFirst { it is ReaderPageItem.Image && it.chapterId == focusId }
        return if (start >= 0) (start + localPage).coerceIn(0, pages.lastIndex) else null
    }

    val volumePageTurnHandler = rememberUpdatedState<(Boolean) -> Unit> { isVolumeUp ->
        val currentIndex = comicReadViewModel.currentIndexState.intValue
        jumpToIndex(if (isVolumeUp) currentIndex - 1 else currentIndex + 1)
    }
    DisposableEffect(comicId, localOnly, localSetting.volumeKeyPageTurningEnabled) {
        if (!localSetting.volumeKeyPageTurningEnabled) {
            onDispose { }
        } else {
            val unregister = VolumeKeyPageTurnDispatcher.register { isVolumeUp ->
                volumePageTurnHandler.value(isVolumeUp)
            }
            onDispose { unregister() }
        }
    }

    LaunchedEffect(comicId) {
        val readingMemoryEnabled = localSetting.comicReadingMemoryEnabled
        val onSuccess: (Int) -> Unit = { savedIndex ->
            if (loadedComicId != comicId || !readingMemoryEnabled) {
                // Read the ViewModel state directly: composition can still hold
                // the old zero page count in the frame where data arrives.
                val restoredIndex = savedIndex.coerceIn(0, maxOf(0, comicReadViewModel.size - 1))
                pendingRestoreIndex = restoredIndex
                loadedComicId = comicId
            }
            zoomState.reset()
        }
        if (localOnly) {
            comicReadViewModel.clearComicDetail()
            comicReadViewModel.getLocalComicPicList(
                comicId = comicId,
                context = context,
                restoreReadingMemory = readingMemoryEnabled,
                onSuccess = onSuccess,
            )
        } else {
            comicReadViewModel.loadRemoteComicChapter(
                comicId = comicId,
                shunt = localSettingManager.localSettingState.value.shunt,
                restoreReadingMemory = readingMemoryEnabled,
                onSuccess = onSuccess,
            )
        }
    }

    // 切换阅读模式时保持当前页，并还原缩放
    LaunchedEffect(readMode) {
        zoomState.reset()
        if (pageCount > 0) {
            targetIndex = currentIndexState.coerceIn(0, pageCount - 1)
            targetRequestId++
        }
    }

    // 退出阅读时按当前实际所在章节保存进度。
    val latestPageIndex by rememberUpdatedState(currentIndexState)
    val latestReadingMemoryEnabled by rememberUpdatedState(localSetting.comicReadingMemoryEnabled)
    val latestReadHistoryComicId by rememberUpdatedState(readHistoryComicId)
    DisposableEffect(comicId) {
        onDispose {
            // 停在过渡页时，把进度记到上一张实际图片所属的章节。
            val pages = readerPagesState.value
            val item = pages.getOrNull(latestPageIndex) as? ReaderPageItem.Image
                ?: pages
                    .take(latestPageIndex)
                    .lastOrNull { it is ReaderPageItem.Image } as? ReaderPageItem.Image
            if (latestReadingMemoryEnabled && item != null && item.chapterPageCount > 0) {
                val historyKey = latestReadHistoryComicId.takeIf { it > 0 }
                    ?: readHistoryManager.historyKeyForChapter(item.chapterId)
                readHistoryManager.saveReadProgress(
                    historyKey,
                    item.chapterId,
                    item.pageIndexInChapter,
                    item.chapterPageCount
                )
            }
        }
    }

    val view = LocalView.current
    val controller = remember(view) {
        val window = (context as? Activity)?.window
        if (window == null) {
            null
        } else {
            WindowInsetsControllerCompat(window, view).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
    LaunchedEffect(isShowToolbar) {
        if (isShowToolbar) {
            // 阅读器顶/底栏始终是深色，系统栏图标需要保持浅色。
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    val darkSystemBarIcons = MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(Unit) {
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            controller?.isAppearanceLightStatusBars = darkSystemBarIcons
            controller?.isAppearanceLightNavigationBars = darkSystemBarIcons
        }
    }

    val initialIndex = if (pageCount > 0) currentIndexState.coerceIn(0, pageCount - 1) else 0
    val readerTitle = if (localOnly) {
        "本地阅读"
    } else {
        comic?.name.orEmpty().ifBlank { "阅读" }
    }
    val visibleChapter = readableChapters.getOrNull(focusedChapterPosition) ?: currentChapter
    val visiblePreviousChapter = if (focusedChapterPosition > 0) {
        readableChapters[focusedChapterPosition - 1]
    } else {
        null
    }
    val visibleNextChapter = if (focusedChapterPosition >= 0) {
        readableChapters.getOrNull(focusedChapterPosition + 1)
    } else {
        null
    }
    val visibleChapterLabel = visibleChapter?.name.orEmpty().ifBlank { chapterLabel }
    val subtitle = if (localOnly) {
        visibleChapterLabel.ifBlank { "本地缓存" }
    } else {
        visibleChapterLabel
    }
    val doubleTapZoomEnabled = localSetting.readerDoubleTapZoomEnabled

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBackgroundColor)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = readerContentColor.copy(alpha = 0.7f),
            )
        } else if (pageCount <= 0) {
            Text(
                text = comicPicState.errorMsg.orEmpty().ifBlank { "暂无可阅读图片" },
                color = readerContentColor.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
            )
        } else if (pendingRestoreIndex >= 0) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = readerContentColor.copy(alpha = 0.7f),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        if (dimmingAlpha > 0f) {
                            drawRect(Color.Black.copy(alpha = dimmingAlpha))
                        }
                    }
            ) {
                when (readMode) {
                    READ_MODE_WEBTOON -> ComicContinuousRead(
                        pages = readerPages,
                        horizontal = false,
                        initialIndex = initialIndex,
                        targetIndex = targetIndex,
                        targetRequestId = targetRequestId,
                        zoomState = zoomState,
                        comicReadViewModel = comicReadViewModel,
                        doubleTapZoomEnabled = doubleTapZoomEnabled,
                        shouldAutoHide = ::readerAutoHideAllowed,
                        onIndexChange = ::updateIndexFromReader,
                    )

                    READ_MODE_HORIZONTAL -> ComicContinuousRead(
                        pages = readerPages,
                        horizontal = true,
                        initialIndex = initialIndex,
                        targetIndex = targetIndex,
                        targetRequestId = targetRequestId,
                        zoomState = zoomState,
                        comicReadViewModel = comicReadViewModel,
                        doubleTapZoomEnabled = false,
                        shouldAutoHide = ::readerAutoHideAllowed,
                        onIndexChange = ::updateIndexFromReader,
                    )

                    READ_MODE_VERTICAL -> ComicPageRead(
                        pages = readerPages,
                        initialIndex = initialIndex,
                        targetIndex = targetIndex,
                        targetRequestId = targetRequestId,
                        direction = ReaderPageDirection.Vertical,
                        zoomState = zoomState,
                        comicReadViewModel = comicReadViewModel,
                        doubleTapZoomEnabled = doubleTapZoomEnabled,
                        shouldAutoHide = ::readerAutoHideAllowed,
                        onIndexChange = ::updateIndexFromReader,
                    )

                    READ_MODE_RTL -> ComicPageRead(
                        pages = readerPages,
                        initialIndex = initialIndex,
                        targetIndex = targetIndex,
                        targetRequestId = targetRequestId,
                        direction = ReaderPageDirection.RightToLeft,
                        zoomState = zoomState,
                        comicReadViewModel = comicReadViewModel,
                        doubleTapZoomEnabled = doubleTapZoomEnabled,
                        shouldAutoHide = ::readerAutoHideAllowed,
                        onIndexChange = ::updateIndexFromReader,
                    )

                    else -> ComicPageRead(
                        pages = readerPages,
                        initialIndex = initialIndex,
                        targetIndex = targetIndex,
                        targetRequestId = targetRequestId,
                        direction = ReaderPageDirection.LeftToRight,
                        zoomState = zoomState,
                        comicReadViewModel = comicReadViewModel,
                        doubleTapZoomEnabled = doubleTapZoomEnabled,
                        shouldAutoHide = ::readerAutoHideAllowed,
                        onIndexChange = ::updateIndexFromReader,
                    )
                }
            }
            if (isShowToolbar && localSetting.readerShowTapZones) {
                ReaderTapZoneHints(rightToLeft = readMode == READ_MODE_RTL)
            }
            AnimatedVisibility(
                modifier = Modifier.fillMaxSize(),
                visible = showBrightness,
                enter = slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(durationMillis = 260)
                ) + fadeIn(animationSpec = tween(durationMillis = 160)),
                exit = slideOutHorizontally(
                    targetOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(durationMillis = 220)
                ) + fadeOut(animationSpec = tween(durationMillis = 160))
            ) {
                ReaderBrightnessOverlay(
                    percent = brightnessPercent,
                    onPercentChange = { brightnessOverride = it.coerceIn(1, 100) },
                    onDismiss = { showBrightness = false },
                )
            }
            if (!isShowToolbar && localSetting.readerShowPageNumber) {
                ReaderPageIndicator(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    currentIndex = focusedPageIndex,
                    pageCount = focusedPageCount,
                )
            }
            AnimatedVisibility(
                modifier = Modifier.align(Alignment.TopCenter),
                visible = isShowToolbar,
                enter = slideInVertically(
                    initialOffsetY = { fullHeight -> -fullHeight },
                    animationSpec = tween(durationMillis = 250)
                ) + fadeIn(),
                exit = slideOutVertically(
                    targetOffsetY = { fullHeight -> -fullHeight },
                    animationSpec = tween(durationMillis = 250)
                ) + fadeOut()
            ) {
                ReaderTopBar(
                    title = readerTitle,
                    subtitle = subtitle,
                    isCollected = comic?.isCollect == true,
                    canCollect = !localOnly && comic != null,
                    canComment = !localOnly,
                    canDownload = !localOnly && comic != null,
                    onBack = { mainNavController.popBackStack() },
                    onToggleCollect = {
                        if (!isLogin) {
                            mainNavController.navigate("login")
                        } else {
                            comic?.let { currentComic ->
                                if (currentComic.isCollect) {
                                    comicReadViewModel.unCollect(currentComic.id)
                                } else {
                                    comicReadViewModel.collect(currentComic.id)
                                }
                            }
                        }
                    },
                    onComment = {
                        if (!isLogin) {
                            mainNavController.navigate("login")
                        } else {
                            mainNavController.navigate("comment/$comicId")
                        }
                    },
                    onDownload = {
                        comic?.let { currentComic ->
                            if (currentComic.comicChapterList.isEmpty()) {
                                downloadManager.downloadComic(currentComic)
                            } else {
                                selectedCacheChapterIds =
                                    currentComic.comicChapterList.map { it.id }.toSet()
                                activeDialog = ReadPanelDialog.Cache
                            }
                        }
                    },
                    onChapterList = {
                        if (readableChapters.isNotEmpty()) {
                            activeDialog = ReadPanelDialog.Chapter
                        }
                    },
                )
            }
            AnimatedVisibility(
                modifier = Modifier.align(Alignment.BottomCenter),
                visible = isShowToolbar,
                enter = slideInVertically(
                    initialOffsetY = { fullHeight -> fullHeight },
                    animationSpec = tween(durationMillis = 250)
                ) + fadeIn(),
                exit = slideOutVertically(
                    targetOffsetY = { fullHeight -> fullHeight },
                    animationSpec = tween(durationMillis = 250)
                ) + fadeOut()
            ) {
                ReaderBottomBar(
                    currentIndex = focusedPageIndex,
                    pageCount = focusedPageCount,
                    pageLabel = focusedPageLabel,
                    positionKey = focusedChapterId,
                    readingMode = readMode,
                    previousChapterEnabled = visiblePreviousChapter != null,
                    nextChapterEnabled = visibleNextChapter != null,
                    zoomed = zoomState.isZoomed,
                    onPreviousChapter = {
                        if (!jumpToChapter(visiblePreviousChapter)) {
                            navigateToChapter(visiblePreviousChapter)
                        }
                    },
                    onNextChapter = {
                        if (!jumpToChapter(visibleNextChapter)) {
                            navigateToChapter(visibleNextChapter)
                        }
                    },
                    onPageSelected = { local ->
                        chapterPageToGlobal(local)?.let { jumpToIndex(it) }
                    },
                    onPageScrubbing = { local ->
                        chapterPageToGlobal(local)?.let { scrubToIndex(it) }
                    },
                    onOpenChapters = {
                        if (readableChapters.isNotEmpty()) {
                            activeDialog = ReadPanelDialog.Chapter
                        }
                    },
                    onOpenReadingMode = { showReadingMode = true },
                    onOpenBrightness = { showBrightness = !showBrightness },
                    onOpenSettings = {
                        showBrightness = false
                        showSettings = true
                    },
                    onResetZoom = { zoomState.reset() },
                )
            }
        }
        if (loading || pageCount <= 0) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(24.dp),
                color = ReaderBarColor,
                contentColor = ReaderBarContentColor,
            ) {
                IconButton(onClick = { mainNavController.popBackStack() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "退出阅读",
                    )
                }
            }
        }
    }

    if (showReadingMode) {
        ReaderModeSheet(
            readMode = readMode,
            onApply = localSettingManager::updateReadMode,
            onDismiss = { showReadingMode = false },
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            readMode = readMode,
            readerBackground = localSetting.readerBackground,
            brightnessPercent = brightnessPercent,
            brightnessOverridden = brightnessOverride > 0,
            showTapZones = localSetting.readerShowTapZones,
            doubleTapZoomEnabled = localSetting.readerDoubleTapZoomEnabled,
            showPageNumber = localSetting.readerShowPageNumber,
            volumeKeyPageTurningEnabled = localSetting.volumeKeyPageTurningEnabled,
            onReadModeChange = localSettingManager::updateReadMode,
            onBackgroundChange = localSettingManager::updateReaderBackground,
            onBrightnessChange = { brightnessOverride = it.coerceIn(1, 100) },
            onRestoreBrightness = { brightnessOverride = 0 },
            onShowTapZonesChange = localSettingManager::updateReaderShowTapZones,
            onDoubleTapZoomChange = localSettingManager::updateReaderDoubleTapZoomEnabled,
            onShowPageNumberChange = localSettingManager::updateReaderShowPageNumber,
            onVolumeKeyPageTurningChange = localSettingManager::updateVolumeKeyPageTurningEnabled,
            onDismiss = { showSettings = false },
        )
    }

    when (activeDialog) {
        ReadPanelDialog.Cache -> {
            val currentComic = comic
            if (currentComic != null) {
                ChapterCachePickerDialog(
                    chapters = currentComic.comicChapterList,
                    selectedChapterIds = selectedCacheChapterIds,
                    onSelectedChange = { selectedCacheChapterIds = it },
                    onDismiss = { activeDialog = null },
                    onConfirm = {
                        val selectedChapters = currentComic.comicChapterList
                            .filter { it.id in selectedCacheChapterIds }
                        downloadManager.downloadChapters(currentComic, selectedChapters)
                        activeDialog = null
                        selectedCacheChapterIds = emptySet()
                    }
                )
            }
        }

        ReadPanelDialog.Chapter -> {
            if (readableChapters.isNotEmpty()) {
                ChapterPickerDialog(
                    title = "章节列表",
                    chapters = readableChapters,
                    currentChapterId = comicId,
                    readChapterIds = readChapterIds,
                    onDismiss = { activeDialog = null },
                    onSelect = { chapter ->
                        activeDialog = null
                        navigateToChapter(chapter)
                    }
                )
            }
        }

        null -> Unit
    }
}

private fun ReaderPageItem.samePageAs(other: ReaderPageItem): Boolean = when {
    this is ReaderPageItem.Image && other is ReaderPageItem.Image ->
        chapterId == other.chapterId && pageIndexInChapter == other.pageIndexInChapter

    this is ReaderPageItem.ChapterGap && other is ReaderPageItem.ChapterGap ->
        finishedChapterId == other.finishedChapterId && nextChapterId == other.nextChapterId

    else -> false
}

private enum class ReadPanelDialog {
    Cache,
    Chapter
}

@Composable
private fun ChapterCachePickerDialog(
    chapters: List<ComicChapter>,
    selectedChapterIds: Set<Int>,
    onSelectedChange: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val allChapterIds = remember(chapters) { chapters.map { it.id }.toSet() }
    val allSelected = chapters.isNotEmpty() && selectedChapterIds.containsAll(allChapterIds)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "选择缓存章节") },
        text = {
            if (chapters.isEmpty()) {
                Text(text = "暂无可选章节")
            } else {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectedChange(if (allSelected) emptySet() else allChapterIds)
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allSelected,
                            onCheckedChange = { checked ->
                                onSelectedChange(if (checked) allChapterIds else emptySet())
                            }
                        )
                        Text(text = if (allSelected) "取消全选" else "全选")
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = adaptiveDialogMaxHeight())) {
                        itemsIndexed(chapters) { index, chapter ->
                            val selected = chapter.id in selectedChapterIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectedChange(
                                            if (selected) {
                                                selectedChapterIds - chapter.id
                                            } else {
                                                selectedChapterIds + chapter.id
                                            }
                                        )
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { checked ->
                                        onSelectedChange(
                                            if (checked) {
                                                selectedChapterIds + chapter.id
                                            } else {
                                                selectedChapterIds - chapter.id
                                            }
                                        )
                                    }
                                )
                                Text(
                                    text = chapter.name.ifBlank { "第 ${index + 1} 章" },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = selectedChapterIds.isNotEmpty()
            ) {
                Text(text = "开始缓存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}

@Composable
private fun ChapterPickerDialog(
    title: String,
    chapters: List<ComicChapter>,
    currentChapterId: Int?,
    readChapterIds: Set<Int>,
    onDismiss: () -> Unit,
    onSelect: (ComicChapter) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = remember(chapters, currentChapterId) {
        chapters.indexOfFirst { it.id == currentChapterId }
    }
    LaunchedEffect(currentIndex, chapters.size) {
        if (currentIndex >= 0) {
            listState.scrollToItem(currentIndex)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            if (chapters.isEmpty()) {
                Text(text = "暂无可选章节")
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = adaptiveDialogMaxHeight())
                ) {
                    itemsIndexed(chapters) { index, chapter ->
                        val selected = chapter.id == currentChapterId
                        val read = chapter.id in readChapterIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(chapter) }
                                .padding(vertical = 4.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else if (read) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else if (read) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            tonalElevation = if (selected) 3.dp else 0.dp
                        ) {
                            Text(
                                text = chapter.name.ifBlank { "第 ${index + 1} 章" },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}
