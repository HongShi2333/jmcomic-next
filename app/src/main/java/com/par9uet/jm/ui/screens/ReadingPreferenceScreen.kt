package com.par9uet.jm.ui.screens

import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.MAX_RECOMMENDATION_TAG_COUNT
import com.par9uet.jm.data.models.recommendationTags
import com.par9uet.jm.repository.calculateReadingPreferenceWeights
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.LazyListReorderHandle
import com.par9uet.jm.ui.components.PageFindBar
import com.par9uet.jm.ui.components.rememberLazyListReorder
import com.par9uet.jm.ui.viewModel.UserViewModel
import kotlin.math.roundToInt
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinActivityViewModel

private const val TAB_PREFERENCE = 0
private const val TAB_ROLES = 1
private const val TAB_FEEDBACK = 2

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReadingPreferenceScreen(
    initialTab: Int = TAB_PREFERENCE,
    userManager: UserManager = getKoin().get(),
    localSettingManager: LocalSettingManager = getKoin().get(),
    userViewModel: UserViewModel = koinActivityViewModel(),
) {
    val isLogin by userManager.isLoginState.collectAsState(false)
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val favoriteTagCounts by userViewModel.collectTagCounts.collectAsState()
    val feedback by userViewModel.recommendationFeedback.collectAsState()
    val preference by userViewModel.readingPreference.collectAsState()
    val statsLoading by userViewModel.collectStatsLoading.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeSearchIndex by rememberSaveable { mutableIntStateOf(0) }
    var expandedUncommon by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(isLogin, localSetting.comicApiSource) {
        if (isLogin) userViewModel.refreshCollectTagCounts(maxPages = 100)
    }

    val preferenceWeights = remember(favoriteTagCounts, feedback, preference) {
        calculateReadingPreferenceWeights(
            favoriteTagCounts = favoriteTagCounts,
            feedback = feedback,
            preference = preference,
        )
    }
    CommonScaffold(
        title = "阅读偏好",
        titleContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when (selectedTab) {
                        TAB_ROLES -> "角色排名"
                        TAB_FEEDBACK -> "阅读偏好反馈"
                        else -> "阅读偏好"
                    },
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (isLogin && selectedTab == TAB_PREFERENCE) {
                    IconButton(
                        onClick = {
                            val showSearch = !searchVisible
                            searchVisible = showSearch
                            if (!showSearch) {
                                searchQuery = ""
                                activeSearchIndex = 0
                            }
                        },
                    ) {
                        Icon(
                            if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchVisible) "关闭搜索" else "搜索标签",
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "阅读偏好设置")
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == TAB_PREFERENCE,
                    onClick = { selectedTab = TAB_PREFERENCE },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    label = { Text("阅读偏好") },
                )
                NavigationBarItem(
                    selected = selectedTab == TAB_ROLES,
                    onClick = { selectedTab = TAB_ROLES },
                    icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null) },
                    label = { Text("角色排名") },
                )
                NavigationBarItem(
                    selected = selectedTab == TAB_FEEDBACK,
                    onClick = { selectedTab = TAB_FEEDBACK },
                    icon = { Icon(Icons.Rounded.ThumbUp, contentDescription = null) },
                    label = { Text("偏好反馈") },
                )
            }
        },
    ) {
        when {
            !isLogin -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("登录后可查看阅读偏好")
            }
            selectedTab == TAB_PREFERENCE -> {
                val tags = preference.orderedTags.filterNot { tag ->
                    preference.excludedTags.any { it.equals(tag, ignoreCase = true) }
                }
                val searchMatches = if (searchQuery.isBlank()) {
                    emptyList()
                } else {
                    tags.filter { it.contains(searchQuery.trim(), ignoreCase = true) }
                }
                val safeSearchIndex = if (searchMatches.isEmpty()) 0
                else activeSearchIndex.coerceIn(searchMatches.indices)
                Column(Modifier.fillMaxSize()) {
                    if (searchVisible) {
                        PageFindBar(
                            label = "查找标签",
                            query = searchQuery,
                            onQueryChange = {
                                searchQuery = it
                                activeSearchIndex = 0
                            },
                            matchCount = searchMatches.size,
                            activeMatch = if (searchMatches.isEmpty()) 0 else safeSearchIndex + 1,
                            onPrevious = {
                                if (searchMatches.isNotEmpty()) {
                                    activeSearchIndex =
                                        (safeSearchIndex - 1 + searchMatches.size) % searchMatches.size
                                }
                            },
                            onNext = {
                                if (searchMatches.isNotEmpty()) {
                                    activeSearchIndex = (safeSearchIndex + 1) % searchMatches.size
                                }
                            },
                        )
                    }
                    ReadingPreferenceEditor(
                        modifier = Modifier.weight(1f),
                        tags = tags,
                        weights = preferenceWeights,
                        favoriteTagCounts = favoriteTagCounts,
                        displayTagCount = preference.displayTagCount,
                        featuredSummary = when {
                            !localSetting.preferenceRecommendEnabled -> "首页个性化推荐已关闭，可在右上角设置中开启。"
                            preference.recommendationTagCount == 0 -> "从随机推荐中获取漫画。"
                            else -> preference.recommendationTags().joinToString(" · ")
                                .ifEmpty { "收藏统计完成后，优先使用你排在前面的标签。" }
                        },
                        loading = statsLoading,
                        searchQuery = searchQuery,
                        searchMatches = searchMatches.toSet(),
                        activeSearchTag = searchMatches.getOrNull(safeSearchIndex),
                        expandedUncommon = expandedUncommon,
                        onExpandedUncommonChange = { expandedUncommon = it },
                        onRecount = { confirmReset = true },
                        onMove = userViewModel::updateReadingPreferenceOrder,
                        onRemove = userViewModel::removeReadingPreferenceTag,
                    )
                }
            }
            selectedTab == TAB_ROLES -> ReadingPreferenceRoleRanking(userViewModel)
            else -> RecommendationFeedbackPane(userViewModel = userViewModel, userManager = userManager)
        }
    }

    if (showSettings && isLogin) {
        ReadingPreferenceSettingsDialog(
            recommendationEnabled = localSetting.preferenceRecommendEnabled,
            recommendationTagCount = preference.recommendationTagCount,
            displayTagCount = preference.displayTagCount,
            onRecommendationEnabledChange = localSettingManager::updatePreferenceRecommendEnabled,
            onRecommendationTagCountChange = userViewModel::updateRecommendationTagCount,
            onDisplayTagCountChange = userViewModel::updateReadingPreferenceTagDisplayCount,
            onDismiss = { showSettings = false },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("重新统计阅读偏好？") },
            text = { Text("将清除当前标签排序和排除项，再根据全部收藏重新统计。赞踩记录不会删除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    searchQuery = ""
                    activeSearchIndex = 0
                    expandedUncommon = false
                    userViewModel.resetReadingPreferenceAndRefresh(maxPages = 100)
                }) { Text("重新统计") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ReadingPreferenceSettingsDialog(
    recommendationEnabled: Boolean,
    recommendationTagCount: Int,
    displayTagCount: Int,
    onRecommendationEnabledChange: (Boolean) -> Unit,
    onRecommendationTagCountChange: (Int) -> Unit,
    onDisplayTagCountChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var recommendationCount by remember(recommendationTagCount) { mutableIntStateOf(recommendationTagCount) }
    var chartCount by remember(displayTagCount) { mutableIntStateOf(displayTagCount) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
        title = { Text("阅读偏好设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "首页个性化推荐",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = recommendationEnabled,
                        onCheckedChange = onRecommendationEnabledChange,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("参与推荐的标签数", style = MaterialTheme.typography.titleSmall)
                        Slider(
                            value = recommendationCount.toFloat(),
                            onValueChange = { recommendationCount = it.roundToInt() },
                            valueRange = 0f..MAX_RECOMMENDATION_TAG_COUNT.toFloat(),
                            steps = MAX_RECOMMENDATION_TAG_COUNT - 1,
                            onValueChangeFinished = { onRecommendationTagCountChange(recommendationCount) },
                        )
                        Text(
                            if (recommendationCount == 0) "0 · 随机推荐"
                            else "$recommendationCount · 取你排在最前面的标签",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("图表和常用列表显示 $chartCount 个标签", style = MaterialTheme.typography.titleSmall)
                        Slider(
                            value = chartCount.toFloat(),
                            onValueChange = { chartCount = (it / 5f).roundToInt() * 5 },
                            valueRange = 5f..100f,
                            steps = 18,
                            onValueChangeFinished = { onDisplayTagCountChange(chartCount) },
                        )
                    }
                }
                Text("更改标签后，下拉刷新首页即可更新精选推荐。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadingPreferenceEditor(
    modifier: Modifier = Modifier,
    tags: List<String>,
    weights: Map<String, Float>,
    favoriteTagCounts: Map<String, Int>,
    displayTagCount: Int,
    featuredSummary: String,
    loading: Boolean,
    searchQuery: String,
    searchMatches: Set<String>,
    activeSearchTag: String?,
    expandedUncommon: Boolean,
    onExpandedUncommonChange: (Boolean) -> Unit,
    onRecount: () -> Unit,
    onMove: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
) {
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    val draftTags = dragOrder ?: tags
    val commonTagLimit = displayTagCount.coerceIn(5, 100)
    val listState = rememberLazyListState()
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.error,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f),
        MaterialTheme.colorScheme.error.copy(alpha = 0.58f),
    )

    val commonSet = remember(tags, favoriteTagCounts, weights, commonTagLimit) {
        val favoriteTop = favoriteTagCounts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { candidate -> tags.any { it.equals(candidate, ignoreCase = true) } }
            .take(commonTagLimit)
        val fillFromWeights = tags.sortedByDescending { tag ->
            weights.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.value ?: 0f
        }
        (favoriteTop + fillFromWeights).distinctBy(String::lowercase).take(commonTagLimit).toSet()
    }
    val commonKeys = remember(commonSet) { commonSet.map(String::lowercase).toSet() }
    val commonTags = draftTags.filter { it.lowercase() in commonKeys }
    val uncommonTags = draftTags.filterNot { it.lowercase() in commonKeys }
    val positions = remember(draftTags) { draftTags.withIndex().associate { it.value to it.index } }
    val chartTags = remember(tags, commonKeys) { tags.filter { it.lowercase() in commonKeys } }
    val chartColors = remember(chartTags, palette) {
        chartTags.mapIndexed { index, tag -> tag to palette[index % palette.size] }.toMap()
    }
    val chartHasData = weights.values.any { it > 0f }
    val reorder = rememberLazyListReorder(
        listState,
        onMove = { from, to ->
            val current = dragOrder ?: tags
            val movingCommonTag = from.lowercase() in commonKeys
            val sectionIndices = current.indices.filter { (current[it].lowercase() in commonKeys) == movingCommonTag }
            val sectionTags = sectionIndices.map(current::get).toMutableList()
            val fromIndex = sectionTags.indexOf(from)
            val toIndex = sectionTags.indexOf(to)
            if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
                false
            } else {
                sectionTags.add(toIndex, sectionTags.removeAt(fromIndex))
                dragOrder = current.toMutableList().apply {
                    sectionIndices.forEachIndexed { index, position -> this[position] = sectionTags[index] }
                }
                true
            }
        },
        onDrop = {
            val order = dragOrder
            dragOrder = null
            if (order != null) {
                val existingTags = tags.toSet()
                val reorderedTags = order.filter { it in existingTags }
                val reorderedSet = reorderedTags.toSet()
                val combined = reorderedTags + tags.filterNot { it in reorderedSet }
                if (combined != tags) onMove(combined)
            }
        },
    )
    val searchTargetIndex by rememberUpdatedState(
        activeSearchTag?.let { tag ->
            val commonIndex = commonTags.indexOf(tag)
            if (commonIndex >= 0) 2 + commonIndex
            else uncommonTags.indexOf(tag).takeIf { it >= 0 }?.let { 3 + commonTags.size + it }
        },
    )
    LaunchedEffect(activeSearchTag, searchQuery) {
        searchTargetIndex?.let { listState.animateScrollToItem(it) }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "preference_header") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Column {
                            Text("精选推荐", style = MaterialTheme.typography.titleMedium)
                            Text(featuredSummary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("偏好标签占比", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "根据收藏和赞踩统计。长按右侧三横线拖动排序。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (chartHasData) {
                            ReadingPreferencePieChart(
                                tags = chartTags,
                                weights = weights,
                                colors = palette,
                            )
                        } else {
                            Text(
                                if (loading) "正在统计收藏标签…" else "暂无可统计的偏好标签",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                        FilledTonalButton(
                            onClick = onRecount,
                            enabled = !loading,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                            }
                            Spacer(Modifier.size(8.dp))
                            Text("重新统计")
                        }
                    }
                }
            }
        }

        if (searchQuery.isNotBlank() && searchMatches.isEmpty()) {
            item(key = "search_empty") {
                Text("没有匹配的标签", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "common_header") {
            Text(
                if (searchQuery.isBlank()) "常用标签 · 前 ${commonTags.size}" else "常用标签",
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        items(commonTags, key = { it }, contentType = { "common_tag" }) { tag ->
            val dragging = reorder.draggedKey == tag
            PreferenceTagRow(
                modifier = Modifier
                    .animateItem(placementSpec = if (dragging) null else spring())
                    .then(with(reorder) { Modifier.draggedRow(tag) }),
                tag = tag,
                index = positions.getValue(tag),
                weight = tagWeight(tag, weights),
                color = chartColors[tag] ?: MaterialTheme.colorScheme.outline,
                dragging = dragging,
                searchQuery = searchQuery,
                isSearchMatch = tag in searchMatches,
                isActiveSearchMatch = activeSearchTag == tag,
                onRemove = { onRemove(tag) },
                handle = { LazyListReorderHandle(reorder, tag, tag) },
            )
        }
        if (uncommonTags.isNotEmpty()) {
            val showUncommon = expandedUncommon || searchQuery.isNotBlank()
            item(key = "uncommon_header") {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable {
                        onExpandedUncommonChange(!showUncommon)
                    },
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("不常用标签（${uncommonTags.size}）", fontWeight = FontWeight.SemiBold)
                        Icon(
                            if (showUncommon) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showUncommon) "收起不常用标签" else "展开不常用标签",
                        )
                    }
                }
            }
            if (showUncommon) {
                items(uncommonTags, key = { it }, contentType = { "uncommon_tag" }) { tag ->
                    val dragging = reorder.draggedKey == tag
                    PreferenceTagRow(
                        modifier = Modifier
                            .animateItem(placementSpec = if (dragging) null else spring())
                            .then(with(reorder) { Modifier.draggedRow(tag) }),
                        tag = tag,
                        index = positions.getValue(tag),
                        weight = tagWeight(tag, weights),
                        color = chartColors[tag] ?: MaterialTheme.colorScheme.outline,
                        dragging = dragging,
                        searchQuery = searchQuery,
                        isSearchMatch = tag in searchMatches,
                        isActiveSearchMatch = activeSearchTag == tag,
                        onRemove = { onRemove(tag) },
                        handle = { LazyListReorderHandle(reorder, tag, tag) },
                    )
                }
            }
        }
        item(key = "preference_footer") { Spacer(Modifier.height(16.dp)) }
    }
}

private fun tagWeight(tag: String, weights: Map<String, Float>): Float =
    weights.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.value ?: 0f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PreferenceTagRow(
    modifier: Modifier = Modifier,
    tag: String,
    index: Int,
    weight: Float,
    color: Color,
    dragging: Boolean,
    searchQuery: String,
    isSearchMatch: Boolean,
    isActiveSearchMatch: Boolean,
    onRemove: () -> Unit,
    handle: @Composable () -> Unit,
) {
    val activeHighlight = MaterialTheme.colorScheme.primary
    val activeHighlightText = MaterialTheme.colorScheme.onPrimary
    val matchHighlight = MaterialTheme.colorScheme.secondary
    val matchHighlightText = MaterialTheme.colorScheme.onSecondary
    val highlightQuery = searchQuery.trim()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier),
        shape = MaterialTheme.shapes.medium,
        color = when {
            dragging || isActiveSearchMatch -> MaterialTheme.colorScheme.primaryContainer
            isSearchMatch -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            handle()
            Surface(Modifier.size(10.dp), shape = RoundedCornerShape(50), color = color) {}
            Text(
                buildAnnotatedString {
                    append("${index + 1}. ")
                    val matchStart = if (highlightQuery.isBlank()) -1
                    else tag.indexOf(highlightQuery, ignoreCase = true)
                    if (matchStart < 0) {
                        append(tag)
                    } else {
                        val matchEnd = matchStart + highlightQuery.length.coerceAtMost(tag.length - matchStart)
                        append(tag.substring(0, matchStart))
                        withStyle(
                            SpanStyle(
                                background = if (isActiveSearchMatch) {
                                    activeHighlight
                                } else {
                                    matchHighlight
                                },
                                color = if (isActiveSearchMatch) {
                                    activeHighlightText
                                } else {
                                    matchHighlightText
                                },
                            )
                        ) {
                            append(tag.substring(matchStart, matchEnd))
                        }
                        append(tag.substring(matchEnd))
                    }
                },
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${(weight * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "删除标签 $tag")
            }
        }
    }
}
