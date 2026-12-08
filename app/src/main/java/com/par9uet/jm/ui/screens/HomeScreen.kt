package com.par9uet.jm.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.ui.components.Comic
import com.par9uet.jm.ui.components.ComicCoverPreloadEffect
import com.par9uet.jm.ui.components.ComicPaginationBar
import com.par9uet.jm.ui.components.HomeCategorySortDialog
import com.par9uet.jm.ui.components.rememberComicListPagination
import com.par9uet.jm.ui.components.ScrollToTopButton
import com.par9uet.jm.ui.components.adaptiveComicGridCells
import com.par9uet.jm.ui.viewModel.ComicViewModel
import com.par9uet.jm.ui.viewModel.UserViewModel
import com.par9uet.jm.repository.organizeHomeCategories
import com.par9uet.jm.repository.calculateReadingPreferenceWeights
import com.par9uet.jm.data.models.recommendationTags
import com.par9uet.jm.ui.pagingSource.COMIC_DISPLAY_PAGE_SIZE
import com.par9uet.jm.utils.filterBlockedTags
import coil.ImageLoader
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinActivityViewModel
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import com.par9uet.jm.ui.theme.revealComicPage

private const val TEXT_DISCOVER = "\u53d1\u73b0\u6f2b\u753b"
private const val TEXT_FEATURED = "\u7cbe\u9009\u63a8\u8350"
private const val TEXT_SEARCH_HINT = "\u641c\u7d22\u4f5c\u54c1\u3001\u4f5c\u8005\u6216 tag"
private const val TEXT_WEEKLY = "\u6bcf\u5468"
private const val TEXT_DOWNLOAD = "\u4e0b\u8f7d"
private const val TEXT_SIGN = "\u7b7e\u5230"
private const val TEXT_EXTRACT = "\u63d0\u53d6"

@Composable
fun HomeScreen(
    comicViewModel: ComicViewModel = koinActivityViewModel(),
    userViewModel: UserViewModel = koinActivityViewModel(),
    userManager: UserManager = getKoin().get(),
    localSettingManager: LocalSettingManager = getKoin().get()
) {
    val mainNavController = LocalMainNavController.current
    val homeComicState by comicViewModel.homeComicState.collectAsState()
    val isLogin by userManager.isLoginState.collectAsState(false)
    val userState by userManager.userState.collectAsState()
    val currentUserId = userState.data?.id ?: 0
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val liveFavoriteTagCounts by userViewModel.collectTagCounts.collectAsState()
    val favoriteTagStatsLoading by userViewModel.collectStatsLoading.collectAsState()
    val recommendationFeedback by userViewModel.recommendationFeedback.collectAsState()
    val readingPreference by userViewModel.readingPreference.collectAsState()
    val readingPreferenceOwner by userViewModel.readingPreferenceOwner.collectAsState()
    val favoriteTagCounts = remember(
        liveFavoriteTagCounts,
        favoriteTagStatsLoading,
        readingPreference.favoriteTagCounts,
    ) {
        if (favoriteTagStatsLoading || liveFavoriteTagCounts.isEmpty()) {
            readingPreference.favoriteTagCounts.ifEmpty { liveFavoriteTagCounts }
        } else {
            liveFavoriteTagCounts
        }
    }
    val context = LocalContext.current
    val imageLoader: ImageLoader = getKoin().get()
    val onSearch = { mainNavController.navigate("comicSearch") }
    val onDownload = { mainNavController.navigate("download") }
    val onRecommend = { mainNavController.navigate("comicRecommend") }
    val onExtract = { mainNavController.navigate("extractCode") }
    val onSign = {
        if (isLogin) {
            mainNavController.navigate("sign")
        } else {
            mainNavController.navigate("login")
        }
    }

    val preferenceReady = isLogin && currentUserId > 0 && readingPreferenceOwner == currentUserId
    val recommendationTags = remember(readingPreference, preferenceReady) {
        if (preferenceReady) readingPreference.recommendationTags() else emptyList()
    }
    val randomRecommendations = preferenceReady && readingPreference.recommendationTagCount == 0
    val dislikedComicIds = remember(recommendationFeedback) {
        recommendationFeedback.filterValues { it.vote < 0 }.keys
    }
    val recommendationTagWeights = remember(
        favoriteTagCounts,
        recommendationFeedback,
        readingPreference,
    ) {
        calculateReadingPreferenceWeights(
            favoriteTagCounts = favoriteTagCounts,
            feedback = recommendationFeedback,
            preference = readingPreference,
        )
    }
    LaunchedEffect(
        localSetting.comicApiSource,
        localSetting.api,
        localSetting.preferenceRecommendEnabled,
        currentUserId,
        isLogin,
        recommendationTags,
        randomRecommendations,
    ) {
        comicViewModel.getHomeComic(
            forceRefresh = false,
            userId = if (isLogin) currentUserId else 0,
            recommendationTags = recommendationTags,
            recommendationTagWeights = recommendationTagWeights,
            randomRecommendations = randomRecommendations,
            dislikedComicIds = dislikedComicIds,
        )
    }

    LaunchedEffect(
        currentUserId,
        localSetting.comicApiSource,
        localSetting.preferenceRecommendEnabled,
    ) {
        if (currentUserId > 0) {
            // Finish the single/bounded homepage recommendation batch before the
            // full favorite-tag recount starts its own background API traffic.
            comicViewModel.homeComicState.first { state ->
                !state.isLoading && state.list.none { it.isLoading }
            }
            userViewModel.preloadFavorites(
                context, imageLoader,
                homeReady = comicViewModel.homeComicState.map { state ->
                    !state.isLoading && state.list.none { it.isLoading }
                },
                refreshCollectStats = true,
                collectStatsMaxPages = 100,
                enrichCollectStatsPages = false,
            )
        }
    }

    val waitingForPreferences = !preferenceReady ||
        (!randomRecommendations && recommendationTags.isEmpty() &&
            favoriteTagStatsLoading)
    val categories = remember(
        homeComicState.list,
        localSetting.homeCategoryOrder,
        localSetting.preferenceRecommendEnabled,
        isLogin,
        waitingForPreferences,
    ) {
        organizeHomeCategories(
            categories = homeComicState.list,
            savedOrder = localSetting.homeCategoryOrder,
            personalizedEnabled = localSetting.preferenceRecommendEnabled,
            loggedIn = isLogin,
            waitingForPreferences = waitingForPreferences,
        )
    }
    var selectedCategoryId by rememberSaveable(
        localSetting.comicApiSource,
        localSetting.api,
    ) { mutableStateOf<String?>(null) }
    var showCategorySort by rememberSaveable(
        localSetting.comicApiSource,
        localSetting.api,
    ) { mutableStateOf(false) }
    val selectedTabIndex = categories.indexOfFirst { it.id == selectedCategoryId }
        .coerceAtLeast(0)
    val currentPageData = categories.getOrNull(selectedTabIndex)
    val showingGeneralRecommendations = currentPageData?.id == "personalized_featured" &&
        currentPageData.list.isNotEmpty() &&
        homeComicState.list.none { it.id == "personalized_featured" && it.list.isNotEmpty() }
    val refreshHome = {
        comicViewModel.getHomeComic(
            forceRefresh = true,
            recommendationTags = recommendationTags,
            recommendationTagWeights = recommendationTagWeights,
            userId = if (isLogin) currentUserId else 0,
            randomRecommendations = randomRecommendations,
            dislikedComicIds = dislikedComicIds,
        )
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val onTabClick: (index: Int) -> Unit = {
        selectedCategoryId = categories
            .getOrNull(it.coerceIn(0, (categories.size - 1).coerceAtLeast(0)))
            ?.id
    }

    if (showCategorySort) {
        HomeCategorySortDialog(
            categories = homeComicState.list,
            order = localSetting.homeCategoryOrder,
            onSave = { order ->
                selectedCategoryId = currentPageData?.id
                localSettingManager.updateHomeCategoryOrder(order)
                showCategorySort = false
            },
            onDismiss = { showCategorySort = false },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val allExcludedTags = remember(localSetting.blockedTagList, localSetting.homeExcludedTags) {
            (localSetting.blockedTagList + localSetting.homeExcludedTags).distinct()
        }
        val comicList = remember(currentPageData, allExcludedTags) {
            (currentPageData?.list ?: listOf()).filterBlockedTags(allExcludedTags)
        }
        val chipsScrollState = rememberScrollState()
        val pagination = rememberComicListPagination(
            comicList.size,
            selectedTabIndex to allExcludedTags,
        )
        val pageComics = comicList.drop(pagination.firstIndex).take(pagination.limit)
        val nextPageComics = remember(comicList, pagination.state.page, pagination.state.hasNext) {
            if (pagination.state.hasNext) {
                comicList.drop(pagination.firstIndex + pagination.limit).take(COMIC_DISPLAY_PAGE_SIZE)
            } else {
                emptyList()
            }
        }
        ComicCoverPreloadEffect(nextPageComics, enabled = !homeComicState.isLoading)
        PullToRefreshBox(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            isRefreshing = homeComicState.isLoading,
            onRefresh = refreshHome,
        ) {
            LazyVerticalGrid(
                modifier = Modifier
                    .fillMaxSize()
                    .revealComicPage(
                        selectedTabIndex to pagination.state.page,
                        ready = pageComics.isNotEmpty(),
                    )
                    .pointerInput(selectedTabIndex, categories.map { it.id }) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val chipsScrollAtDown = chipsScrollState.value
                            var totalX = 0f
                            var totalY = 0f
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) break
                                totalX += change.position.x - change.previousPosition.x
                                totalY += change.position.y - change.previousPosition.y
                            } while (event.changes.any { it.pressed })

                            // 如果分类标签行发生了滚动，说明用户在滑动标签，不触发切换
                            val chipsScrolled = abs(chipsScrollState.value - chipsScrollAtDown) >= 2
                            if (!chipsScrolled &&
                                abs(totalX) > 72.dp.toPx() &&
                                abs(totalX) > abs(totalY) * 1.2f
                            ) {
                                if (totalX < 0) {
                                    onTabClick(selectedTabIndex + 1)
                                } else {
                                    onTabClick(selectedTabIndex - 1)
                                }
                            }
                        }
                },
                state = gridState,
                columns = adaptiveComicGridCells(localSetting.homeGridColumns),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeHeader(
                            categoryTitle = currentPageData?.title.orEmpty(),
                            onSearch = onSearch,
                            onDownload = onDownload,
                            onRecommend = onRecommend,
                            onExtract = onExtract,
                            onSign = onSign
                        )
                        HomeCategoryChips(
                            categories = categories,
                            selectedIndex = selectedTabIndex,
                            onSelect = onTabClick,
                            scrollState = chipsScrollState,
                            onSort = { showCategorySort = true },
                        )
                    }
                }
                if (showingGeneralRecommendations && comicList.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            if (currentPageData.isLoading) "正在加载个性化推荐 · 先看通用推荐"
                            else "通用推荐 · 下拉刷新可重新获取个性化推荐",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                items(items = pageComics, key = { it.id }) {
                    Comic(it)
                }
                if (comicList.isEmpty() && (currentPageData?.isLoading == true || homeComicState.isLoading)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = when {
                                    currentPageData?.isLoading != true -> "正在加载首页…"
                                    randomRecommendations -> "正在加载随机推荐…"
                                    else -> "正在根据阅读偏好加载精选推荐…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (comicList.isEmpty() && !homeComicState.isLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Text(
                                text = when {
                                    currentPageData?.list?.isNotEmpty() == true && allExcludedTags.isNotEmpty() ->
                                        "当前分类的漫画均被标签排除过滤"
                                    homeComicState.isError -> "首页暂时加载失败"
                                    currentPageData?.id == "personalized_featured" &&
                                        preferenceReady && !randomRecommendations && recommendationTags.isEmpty() ->
                                        "暂无偏好标签，可先收藏漫画或在阅读偏好中选择随机推荐"
                                    currentPageData?.id == "personalized_featured" &&
                                        localSetting.preferenceRecommendEnabled &&
                                        isLogin -> "暂未获取到精选推荐，可下拉刷新重试"
                                    else -> "暂无漫画"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (currentPageData?.list?.isNotEmpty() == true && allExcludedTags.isNotEmpty()) {
                                Text(
                                    text = "可在 设置 → 标签排除 中调整",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            } else if (homeComicState.isError || currentPageData?.id == "personalized_featured") {
                                FilledTonalButton(onClick = refreshHome) { Text("重试") }
                            }
                        }
                    }
                }
            }
            ScrollToTopButton(
                gridState = gridState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
        if (pagination.state.enabled) {
            ComicPaginationBar(
                state = pagination.state,
                onPageChange = { page ->
                    pagination.onPageChange(page)
                    scope.launch { gridState.scrollToItem(0) }
                },
            )
        }
    }
}

@Composable
private fun HomeHeader(
    categoryTitle: String,
    onSearch: () -> Unit,
    onDownload: () -> Unit,
    onRecommend: () -> Unit,
    onExtract: () -> Unit,
    onSign: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = TEXT_DISCOVER,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = categoryTitle.ifBlank { TEXT_FEATURED },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(MaterialTheme.shapes.large)
                        .clickable(onClick = onSearch),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            modifier = Modifier.weight(1f),
                            text = TEXT_SEARCH_HINT,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeQuickAction(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Star,
                label = TEXT_WEEKLY,
                onClick = onRecommend
            )
            HomeQuickAction(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Password,
                label = TEXT_EXTRACT,
                onClick = onExtract
            )
            HomeQuickAction(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Download,
                label = TEXT_DOWNLOAD,
                onClick = onDownload
            )
            HomeQuickAction(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.CalendarMonth,
                label = TEXT_SIGN,
                onClick = onSign
            )
        }
    }
}

/**
 * 首页分类按钮区。
 * 使用 Row + horizontalScroll，每个子组件用 pointerInput 手动检测点击。
 * 不使用 clickable（本地坐标位移为零导致误判 tap）。
 */
@Composable
private fun HomeCategoryChips(
    categories: List<HomeComicSwiperItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    scrollState: ScrollState,
    onSort: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEachIndexed { index, category ->
                key(category.id) {
                    CategoryChipItem(
                        title = category.title,
                        selected = selectedIndex == index,
                        isLoading = category.isLoading,
                        scrollState = scrollState,
                        onClick = { onSelect(index) },
                    )
                }
            }
        }
        if (categories.size > 1) {
            IconButton(onClick = onSort) {
                Icon(Icons.Default.SwapVert, contentDescription = "分类排序")
            }
        }
    }
}

@Composable
private fun CategoryChipItem(
    title: String,
    selected: Boolean,
    isLoading: Boolean,
    scrollState: ScrollState,
    onClick: () -> Unit
) {
    val currentOnClick by rememberUpdatedState(onClick)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val labelColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val scrollAtDown = scrollState.value
                do {
                    val event = awaitPointerEvent()
                } while (event.changes.any { it.pressed })
                val scrollDelta = abs(scrollState.value - scrollAtDown)
                if (scrollDelta < 2) {
                    currentOnClick()
                }
            }
        },
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = labelColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                )
            }
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun HomeQuickAction(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(46.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
