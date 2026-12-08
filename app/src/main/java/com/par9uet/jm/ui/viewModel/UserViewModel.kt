package com.par9uet.jm.ui.viewModel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import coil.ImageLoader
import com.par9uet.jm.cache.preloadComicCovers
import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.data.models.CollectComicOrderFilter
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.RecommendationFeedback
import com.par9uet.jm.data.models.MAX_RECOMMENDATION_TAG_COUNT
import com.par9uet.jm.data.models.ReadingPreferenceProfile
import com.par9uet.jm.data.models.SignInData
import com.par9uet.jm.data.models.TagFilterLogic
import com.par9uet.jm.data.models.TrackingComicPage
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.UserRepository
import com.par9uet.jm.repository.FavoriteWarmupSession
import com.par9uet.jm.retrofit.model.LoginResponse
import com.par9uet.jm.retrofit.model.ComicDetailResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.SignInDataResponse
import com.par9uet.jm.retrofit.model.SignInResponse
import com.par9uet.jm.retrofit.model.UserCollectComicListResponse
import com.par9uet.jm.store.DownloadManager
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.ToastManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.storage.RecommendationFeedbackStorage
import com.par9uet.jm.storage.ReadingPreferenceStorage
import com.par9uet.jm.ui.models.CommonUIState
import com.par9uet.jm.ui.pagingSource.ComicPageController
import com.par9uet.jm.ui.pagingSource.CollectComicPagingSource
import com.par9uet.jm.ui.pagingSource.HistoryCommentPagingSource
import com.par9uet.jm.ui.pagingSource.TrackingComicPagingSource
import com.par9uet.jm.utils.filterBlockedTags
import com.par9uet.jm.utils.log
import com.par9uet.jm.utils.logError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectComicLocalFilter(
    val searchText: String = "",
    val selectedTags: Set<String> = emptySet(),
    val selectedRoles: Set<String> = emptySet(),
    val selectedAuthors: Set<String> = emptySet(),
    val selectedTypes: Set<String> = emptySet(),
    val tagLogic: TagFilterLogic = TagFilterLogic.AND
)

data class CollectEditState(
    val editing: Boolean = false,
    val selectedComicIds: Set<Int> = emptySet()
)

data class HistoryEditState(
    val editing: Boolean = false,
    val selectedComicIds: Set<Int> = emptySet()
)

private data class CollectPagerKey(
    val order: CollectComicOrderFilter,
    val blockedTagList: List<String>,
    val filter: CollectComicLocalFilter,
    val folderId: Int,
    val preloadVersion: Int,
    val apiSource: String,
    val userId: Int = 0,
)

private data class TrackingPagerKey(
    val blockedTagList: List<String>,
    val filter: CollectComicLocalFilter,
    val apiSource: String,
    val userId: Int,
)

class UserViewModel(
    private val userManager: UserManager,
    private val userRepository: UserRepository,
    private val toastManager: ToastManager,
    private val localSettingManager: LocalSettingManager,
    private val comicRepository: ComicRepository,
    private val downloadManager: DownloadManager,
    private val recommendationFeedbackStorage: RecommendationFeedbackStorage,
    private val readingPreferenceStorage: ReadingPreferenceStorage,
) : ViewModel() {
    private val _recommendationFeedback = MutableStateFlow<Map<Int, RecommendationFeedback>>(emptyMap())
    val recommendationFeedback = _recommendationFeedback.asStateFlow()
    private val _readingPreference = MutableStateFlow(ReadingPreferenceProfile())
    val readingPreference = _readingPreference.asStateFlow()
    private val _readingPreferenceOwner = MutableStateFlow(0)
    val readingPreferenceOwner = _readingPreferenceOwner.asStateFlow()

    init {
        viewModelScope.launch {
            userManager.userState
                .map { it.data?.id ?: 0 }
                .distinctUntilChanged()
                .collect { userId ->
                    _recommendationFeedback.value = recommendationFeedbackStorage.get(userId)
                    _readingPreference.value = readingPreferenceStorage.get(userId)
                    _readingPreferenceOwner.value = userId
                }
        }
    }

    fun moveReadingPreferenceTag(fromIndex: Int, toIndex: Int) {
        val current = _readingPreference.value
        if (fromIndex !in current.orderedTags.indices || toIndex !in current.orderedTags.indices) return
        if (fromIndex == toIndex) return
        val reordered = current.orderedTags.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        updateReadingPreference(current.copy(orderedTags = reordered))
    }

    fun updateReadingPreferenceOrder(tags: List<String>) {
        updateReadingPreference(_readingPreference.value.copy(orderedTags = tags))
    }

    fun updateReadingPreferenceTagDisplayCount(count: Int) {
        updateReadingPreference(
            _readingPreference.value.copy(displayTagCount = count.coerceIn(5, 100))
        )
    }

    fun updateRecommendationTagCount(count: Int) {
        updateReadingPreference(_readingPreference.value.copy(recommendationTagCount = count))
    }

    fun removeReadingPreferenceTag(tag: String) {
        val current = _readingPreference.value
        updateReadingPreference(
            current.copy(
                orderedTags = current.orderedTags.filterNot { it.equals(tag, ignoreCase = true) },
                excludedTags = current.excludedTags + tag,
            )
        )
    }

    private fun updateReadingPreference(profile: ReadingPreferenceProfile) {
        val userId = userManager.userState.value.data?.id ?: return
        val normalized = profile.copy(
            orderedTags = profile.orderedTags.map(String::trim).filter(String::isNotBlank).distinct(),
            excludedTags = profile.excludedTags.map(String::trim).filter(String::isNotBlank).toSet(),
            displayTagCount = profile.displayTagCount.coerceIn(5, 100),
            recommendationTagCount = profile.recommendationTagCount.coerceIn(0, MAX_RECOMMENDATION_TAG_COUNT),
            favoriteTagCounts = profile.favoriteTagCounts
                .mapNotNull { (tag, count) ->
                    tag.trim().takeIf { it.isNotBlank() && count > 0 }?.let { it to count }
                }
                .toMap(),
        )
        _readingPreference.value = normalized
        readingPreferenceStorage.set(userId, normalized)
    }

    private fun reconcileReadingPreference(
        discoveredTagCounts: Map<String, Int>,
        persistCompleteStats: Boolean = false,
    ) {
        val current = _readingPreference.value
        val normalizedCounts = discoveredTagCounts
            .mapNotNull { (tag, count) ->
                tag.trim().takeIf { it.isNotBlank() && count > 0 }?.let { it to count }
            }
            .toMap()
        val normalizedDiscovered = discoveredTagCounts.entries
            .sortedByDescending { it.value }
            .map { it.key.trim() }
            .filter(String::isNotBlank)
            .distinctBy(String::lowercase)
            .filterNot { discovered -> current.excludedTags.any { it.equals(discovered, ignoreCase = true) } }
        val nextOrder = buildList<String> {
            current.orderedTags.forEach { saved ->
                if (
                    current.excludedTags.none { it.equals(saved, ignoreCase = true) } &&
                    none { it.equals(saved, ignoreCase = true) }
                ) add(saved)
            }
            normalizedDiscovered.forEach { discovered ->
                if (none { it.equals(discovered, ignoreCase = true) }) add(discovered)
            }
        }
        val favoriteCountsToPersist = if (persistCompleteStats) {
            normalizedCounts
        } else {
            current.favoriteTagCounts
        }
        val statsInitialized = current.favoriteTagStatsInitialized || persistCompleteStats
        if (nextOrder != current.orderedTags ||
            favoriteCountsToPersist != current.favoriteTagCounts ||
            statsInitialized != current.favoriteTagStatsInitialized
        ) {
            updateReadingPreference(
                current.copy(
                    orderedTags = nextOrder,
                    favoriteTagCounts = favoriteCountsToPersist,
                    favoriteTagStatsInitialized = statsInitialized,
                )
            )
        }
    }

    fun setRecommendationFeedback(comic: Comic, vote: Int) {
        val setting = localSettingManager.localSettingState.value
        if (
            userManager.userState.value.data?.id?.let { it > 0 } != true ||
            !setting.preferenceRecommendEnabled ||
            !setting.recommendationFeedbackEnabled
        ) return

        val userId = userManager.userState.value.data?.id ?: return
        val currentVote = _recommendationFeedback.value[comic.id]?.vote ?: 0
        val nextVote = if (currentVote == vote) 0 else vote.coerceIn(-1, 1)
        _recommendationFeedback.value = recommendationFeedbackStorage.set(
            userId = userId,
            comicId = comic.id,
            vote = nextVote,
            tags = comic.tagList,
            roles = comic.roleList,
            comicName = comic.name,
            coverUrl = comic.coverUrl,
        )
        syncFeedbackTagsToReadingPreference(_recommendationFeedback.value)
    }

    private fun syncFeedbackTagsToReadingPreference(feedback: Map<Int, RecommendationFeedback>) {
        val current = _readingPreference.value
        val excluded = current.excludedTags
        val existingTags = current.orderedTags.toSet()
        val voteScores = mutableMapOf<String, Int>()
        feedback.values.forEach { item ->
            item.tags.forEach { rawTag ->
                val tag = rawTag.trim()
                if (
                    tag.isNotBlank() &&
                    excluded.none { it.equals(tag, ignoreCase = true) }
                ) {
                    voteScores[tag] = (voteScores[tag] ?: 0) + item.vote
                }
            }
        }
        val newTags = voteScores.keys
            .filterNot { tag -> existingTags.any { it.equals(tag, ignoreCase = true) } }
            .sortedWith(
                compareByDescending<String> { voteScores[it] ?: 0 }
                    .thenBy(String::lowercase)
            )
        if (newTags.isNotEmpty()) {
            updateReadingPreference(current.copy(orderedTags = current.orderedTags + newTags))
        }
    }

    private val _loginState = MutableStateFlow(CommonUIState(data = null))
    val loginState = _loginState.asStateFlow()
    fun login(username: String, password: String) {
        viewModelScope.launch {
            _loginState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = userRepository.login(username, password)) {
                is NetWorkResult.Error -> {
                    _loginState.update {
                        it.copy(
                            isError = true,
                            errorMsg = data.message
                        )
                    }
                }

                is NetWorkResult.Success<LoginResponse> -> {
                    userManager.updateUser(
                        data.data.toUser(
                            password = password
                        )
                    )
                }
            }
            _loginState.update {
                it.copy(
                    isLoading = false
                )
            }
        }
    }

    fun logout() {
        historyList.clear()
        favoriteWarmup?.close()
        favoriteWarmup = null
        favoriteWarmupKey = null
        favoritePreloadJob?.cancel()
        favoritePreloadJob = null
        favoritePreloadCompleted = false
        _preloadedFavoritePage.value = null
        _favoritePreloadVersion.update { it + 1 }
        viewModelScope.launch {
            userManager.clearUser()
        }
    }

    private val _collectComicOrder = MutableStateFlow(CollectComicOrderFilter.COLLECT_TIME)
    val collectComicOrder = _collectComicOrder.asStateFlow()
    private val _collectComicFilter = MutableStateFlow(CollectComicLocalFilter())
    val collectComicFilter = _collectComicFilter.asStateFlow()
    private val _trackingComicFilter = MutableStateFlow(CollectComicLocalFilter())
    val trackingComicFilter = _trackingComicFilter.asStateFlow()
    private val _collectTagCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val collectTagCounts = _collectTagCounts.asStateFlow()
    private val _trackingTagCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val trackingTagCounts = _trackingTagCounts.asStateFlow()
    private val _trackingRoleCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val trackingRoleCounts = _trackingRoleCounts.asStateFlow()
    private val _trackingAuthorCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val trackingAuthorCounts = _trackingAuthorCounts.asStateFlow()
    private val _trackingTypeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val trackingTypeCounts = _trackingTypeCounts.asStateFlow()
    private val _trackingFilterStatsLoading = MutableStateFlow(false)
    val trackingFilterStatsLoading = _trackingFilterStatsLoading.asStateFlow()
    private var trackingFilterStatsJob: Job? = null
    private var trackingFilterStatsKey = ""
    private var trackingFilterStatsUpdatedAt = 0L
    private val _collectStatsLoading = MutableStateFlow(false)
    val collectStatsLoading = _collectStatsLoading.asStateFlow()
    private val _collectRoleCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val collectRoleCounts = _collectRoleCounts.asStateFlow()
    private val _collectAuthorCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val collectAuthorCounts = _collectAuthorCounts.asStateFlow()
    private val _collectTypeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val collectTypeCounts = _collectTypeCounts.asStateFlow()
    private val _selectedFolderId = MutableStateFlow(0)
    val selectedFolderId = _selectedFolderId.asStateFlow()
    private val _folderList = MutableStateFlow<Map<String, String>>(emptyMap())
    val folderList = _folderList.asStateFlow()
    private val _collectEditState = MutableStateFlow(CollectEditState())
    val collectEditState = _collectEditState.asStateFlow()
    private var collectTagCountJob: Job? = null
    private var collectTagCountKey = ""
    private var collectFilterStatsRequested = false
    private var favoritePreloadJob: Job? = null
    private var favoritePreloadCompleted = false
    private val _preloadedFavoritePage = MutableStateFlow<UserCollectComicListResponse?>(null)
    private val _favoritePreloadVersion = MutableStateFlow(0)
    private var favoriteWarmup: FavoriteWarmupSession? = null
    private var favoriteWarmupKey: Pair<Int, String>? = null
    private val favoriteForeground = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            userManager.userState
                .map { it.data?.id ?: 0 }
                .distinctUntilChanged()
                .collect {
                    invalidateCollectFilterStats()
                }
        }
    }

    private fun favoriteSession(userId: Int, source: String): FavoriteWarmupSession {
        val key = userId to source
        if (favoriteWarmupKey != key || favoriteWarmup == null) {
            favoritePreloadJob?.cancel()
            favoriteWarmup?.close()
            favoritePreloadCompleted = false
            _preloadedFavoritePage.value = null
            favoriteForeground.value = false
            favoriteWarmupKey = key
            favoriteWarmup = FavoriteWarmupSession(viewModelScope) { page ->
                userRepository.getBackgroundCollectComicList(page, CollectComicOrderFilter.COLLECT_TIME, 0)
            }
        }
        return checkNotNull(favoriteWarmup)
    }

    val collectPagination = ComicPageController()
    val trackingPagination = ComicPageController()

    @OptIn(ExperimentalCoroutinesApi::class)
    val collectComicPager = collectPagination.pagingFlow(
        filters = combine(
            _collectComicOrder,
            localSettingManager.localSettingState,
            _collectComicFilter,
            _selectedFolderId,
            _favoritePreloadVersion,
        ) { order, localSetting, filter, folderId, preloadVersion ->
            CollectPagerKey(order, localSetting.blockedTagList, filter, folderId, preloadVersion, localSetting.comicApiSource)
        }.combine(userManager.userState.map { it.data?.id ?: 0 }.distinctUntilChanged()) { key, id ->
            key.copy(userId = id)
        },
    ) { key ->
        CollectComicPagingSource(
            userRepository,
            key.order,
            key.blockedTagList,
            key.filter.searchText,
            key.filter.selectedTags,
            key.filter.selectedRoles,
            key.filter.selectedAuthors,
            key.filter.selectedTypes,
            key.folderId,
            key.filter.tagLogic,
            _preloadedFavoritePage.value.takeIf {
                key.order == CollectComicOrderFilter.COLLECT_TIME &&
                    key.folderId == 0 &&
                    key.filter.searchText.isBlank() &&
                    key.filter.selectedTags.isEmpty() &&
                    key.filter.selectedRoles.isEmpty() &&
                    key.filter.selectedAuthors.isEmpty() &&
                    key.filter.selectedTypes.isEmpty()
            },
            warmPage = if (key.userId > 0 && key.order == CollectComicOrderFilter.COLLECT_TIME && key.folderId == 0) {
                favoriteSession(key.userId, key.apiSource)::page
            } else null,
        )
    }.cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class)
    val trackingComicPager = trackingPagination.pagingFlow(
        filters = combine(
            localSettingManager.localSettingState,
            _trackingComicFilter,
            userManager.userState.map { it.data?.id ?: 0 }.distinctUntilChanged(),
        ) { localSetting, filter, userId ->
            TrackingPagerKey(
                blockedTagList = localSetting.blockedTagList,
                filter = filter,
                apiSource = localSetting.comicApiSource,
                userId = userId,
            )
        },
    ) { key ->
        TrackingComicPagingSource(
            userRepository = userRepository,
            comicRepository = comicRepository,
            blockedTagList = key.blockedTagList,
            searchText = key.filter.searchText,
            selectedTags = key.filter.selectedTags,
            selectedRoles = key.filter.selectedRoles,
            selectedAuthors = key.filter.selectedAuthors,
            selectedTypes = key.filter.selectedTypes,
            tagLogic = key.filter.tagLogic,
        )
    }.cachedIn(viewModelScope)

    fun refreshTrackingContent() {
        trackingPagination.refresh()
    }

    fun invalidateTrackingFilterStats() {
        trackingFilterStatsJob?.cancel()
        trackingFilterStatsJob = null
        trackingFilterStatsKey = ""
        trackingFilterStatsUpdatedAt = 0L
        _trackingFilterStatsLoading.value = false
        _trackingTagCounts.value = emptyMap()
        _trackingRoleCounts.value = emptyMap()
        _trackingAuthorCounts.value = emptyMap()
        _trackingTypeCounts.value = emptyMap()
    }

    fun updateTrackingSearchText(value: String) {
        _trackingComicFilter.update { it.copy(searchText = value) }
    }

    fun updateTrackingSelectedTags(tags: Set<String>) {
        _trackingComicFilter.update { it.copy(selectedTags = tags) }
    }

    fun updateTrackingSelectedRoles(roles: Set<String>) {
        _trackingComicFilter.update { it.copy(selectedRoles = roles) }
    }

    fun updateTrackingSelectedAuthors(authors: Set<String>) {
        _trackingComicFilter.update { it.copy(selectedAuthors = authors) }
    }

    fun updateTrackingSelectedTypes(types: Set<String>) {
        _trackingComicFilter.update { it.copy(selectedTypes = types) }
    }

    fun updateTrackingTagLogic(logic: TagFilterLogic) {
        _trackingComicFilter.update { it.copy(tagLogic = logic) }
    }

    fun refreshTrackingFilterStats(forceRefresh: Boolean = false) {
        val userId = userManager.userState.value.data?.id ?: return
        val source = localSettingManager.localSettingState.value.comicApiSource
        val blockedTags = localSettingManager.localSettingState.value.blockedTagList
        val requestKey = "$userId|$source"
        if (
            !forceRefresh &&
            trackingFilterStatsKey == requestKey &&
            System.currentTimeMillis() - trackingFilterStatsUpdatedAt < TRACKING_FILTER_STATS_TTL_MS
        ) {
            return
        }
        if (trackingFilterStatsJob?.isActive == true && trackingFilterStatsKey == requestKey) return
        trackingFilterStatsJob?.cancel()
        if (trackingFilterStatsKey != requestKey) {
            _trackingTagCounts.value = emptyMap()
            _trackingRoleCounts.value = emptyMap()
            _trackingAuthorCounts.value = emptyMap()
            _trackingTypeCounts.value = emptyMap()
            trackingFilterStatsUpdatedAt = 0L
        }
        trackingFilterStatsKey = requestKey
        _trackingFilterStatsLoading.value = true
        trackingFilterStatsJob = viewModelScope.launch(Dispatchers.IO) {
            val tagCounts = mutableMapOf<String, Int>()
            val roleCounts = mutableMapOf<String, Int>()
            val authorCounts = mutableMapOf<String, Int>()
            val typeCounts = mutableMapOf<String, Int>()

            suspend fun consume(page: TrackingComicPage) {
                coroutineScope {
                    page.list.chunked(TRACKING_DETAIL_STATS_CONCURRENCY).forEach { batch ->
                        batch.map { tracked ->
                            async {
                                when (val detail = comicRepository.getComicDetail(
                                    tracked.id,
                                    backgroundTraffic = true,
                                )) {
                                    is NetWorkResult.Success -> detail.data.toComic()
                                    is NetWorkResult.Error -> tracked
                                }
                            }
                        }.awaitAll().filterBlockedTags(blockedTags).forEach { comic ->
                            comic.tagList.forEach { tag ->
                                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
                            }
                            comic.roleList.forEach { role ->
                                roleCounts[role] = (roleCounts[role] ?: 0) + 1
                            }
                            comic.authorList.forEach { author ->
                                authorCounts[author] = (authorCounts[author] ?: 0) + 1
                            }
                            comic.typeList.forEach { type ->
                                typeCounts[type] = (typeCounts[type] ?: 0) + 1
                            }
                        }
                    }
                }
                _trackingTagCounts.value = tagCounts.toSortedMap()
                _trackingRoleCounts.value = roleCounts.toSortedMap()
                _trackingAuthorCounts.value = authorCounts.toSortedMap()
                _trackingTypeCounts.value = typeCounts.toSortedMap()
            }

            var scanSucceeded = true
            val firstPage = when (val result = userRepository.getBackgroundTrackingComicList(1)) {
                is NetWorkResult.Success -> result.data
                is NetWorkResult.Error -> {
                    scanSucceeded = false
                    logError("UserViewModel", "加载连载标签选项失败：${result.message}")
                    null
                }
            }
            if (firstPage != null) {
                consume(firstPage)
                val pageSize = firstPage.list.size
                val pageCount = if (pageSize == 0) {
                    1
                } else {
                    ((firstPage.total ?: pageSize) + pageSize - 1) / pageSize
                }.coerceIn(1, MAX_TRACKING_FILTER_STATS_PAGES)
                for (pageNumber in 2..pageCount) {
                    currentCoroutineContext().ensureActive()
                    when (val result = userRepository.getBackgroundTrackingComicList(pageNumber)) {
                        is NetWorkResult.Success -> consume(result.data)
                        is NetWorkResult.Error -> {
                            scanSucceeded = false
                            logError(
                                "UserViewModel",
                                "加载连载标签选项第${pageNumber}页失败：${result.message}",
                            )
                        }
                    }
                }
            }
            if (scanSucceeded) {
                trackingFilterStatsUpdatedAt = System.currentTimeMillis()
            } else {
                trackingFilterStatsKey = ""
            }
        }.also { job ->
            job.invokeOnCompletion {
                if (trackingFilterStatsJob === job) {
                    _trackingFilterStatsLoading.value = false
                    trackingFilterStatsJob = null
                }
            }
        }
    }

    fun toggleTrackingFromList(comicId: Int) {
        viewModelScope.launch {
            when (val result = userRepository.setComicTracking(comicId, tracking = false)) {
                is NetWorkResult.Success -> {
                    toastManager.showAsync(if (result.data) "已加入连载追踪" else "已取消连载追踪")
                    invalidateTrackingFilterStats()
                    trackingPagination.refresh()
                }
                is NetWorkResult.Error -> toastManager.showAsync(result.message)
            }
        }
    }

    /**
     * 与首页并行准备收藏首个展示页。后台与前台共享请求；封面及标签分阶段加载。
     */
    fun preloadFavorites(
        context: Context,
        imageLoader: ImageLoader,
        homeReady: Flow<Boolean> = flowOf(true),
        foreground: Boolean = false,
        refreshCollectStats: Boolean = false,
        collectStatsMaxPages: Int = 100,
        enrichCollectStatsPages: Boolean = true,
    ) {
        val userId = userManager.userState.value.data?.id ?: 0
        if (userId <= 0) return
        val session = favoriteSession(userId, localSettingManager.localSettingState.value.comicApiSource)
        if (foreground) favoriteForeground.value = true
        if (favoritePreloadCompleted || favoritePreloadJob?.isActive == true) return
        val appContext = context.applicationContext
        favoritePreloadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val pages = session.firstDisplayPage()
                currentCoroutineContext().ensureActive()
                val firstPage = pages.firstOrNull() ?: return@launch
                userManager.rememberFavoriteComicIds(
                    pages.flatMap { page ->
                        page.list.mapNotNull { item -> item.id.toIntOrNull() }
                    }
                )
                _folderList.value = firstPage.folder_list ?: emptyMap()
                _preloadedFavoritePage.value = firstPage
                // Publishing the warm cache must not restart an already visible favorites page.
                favoritePreloadCompleted = true
                val coverComics = pages.flatMap { it.list }.mapNotNull { item ->
                        item.id.trim().toIntOrNull()?.takeIf { it > 0 }?.let { id ->
                            Comic.create(id, item.name, emptyList(), item.image)
                        }
                }
                preloadComicCovers(appContext, imageLoader, coverComics, localSettingManager.localSettingState.value.coverCacheDurationHours)
                combine(homeReady, favoriteForeground) { ready, priority -> ready || priority }.first { it }
                if (localSettingManager.localSettingState.value.comicApiSource != COMIC_API_SOURCE_NETWORK) {
                    when (val taggedPage = userRepository.getBackgroundCollectComicList(1, CollectComicOrderFilter.COLLECT_TIME, 0, enrichTags = true)) {
                        is NetWorkResult.Success -> {
                            currentCoroutineContext().ensureActive()
                            _preloadedFavoritePage.value = taggedPage.data
                            invalidateCollectFilterStats()
                            if (collectFilterStatsRequested || refreshCollectStats) {
                                refreshCollectTagCounts(
                                    maxPages = collectStatsMaxPages,
                                    enrichRemainingPages = enrichCollectStatsPages,
                                )
                            }
                        }
                        is NetWorkResult.Error -> logError("UserViewModel", "预加载收藏标签失败：${taggedPage.message}")
                    }
                } else if (refreshCollectStats) {
                    refreshCollectTagCounts(
                        maxPages = collectStatsMaxPages,
                        enrichRemainingPages = enrichCollectStatsPages,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                logError("UserViewModel", "收藏预热失败：${error.message}")
            }
        }
    }

    fun changeCollectComicOrder(order: CollectComicOrderFilter) {
        _collectComicOrder.update {
            order
        }
        invalidateCollectFilterStats()
    }

    fun updateCollectSearchText(value: String) {
        _collectComicFilter.update { it.copy(searchText = value) }
    }

    fun updateCollectSelectedTags(tags: Set<String>) {
        _collectComicFilter.update { it.copy(selectedTags = tags) }
    }

    fun updateCollectSelectedRoles(roles: Set<String>) {
        _collectComicFilter.update { it.copy(selectedRoles = roles) }
    }

    fun updateCollectTagLogic(logic: TagFilterLogic) {
        _collectComicFilter.update { it.copy(tagLogic = logic) }
    }

    fun updateCollectSelectedAuthors(authors: Set<String>) {
        _collectComicFilter.update { it.copy(selectedAuthors = authors) }
    }

    fun updateCollectSelectedTypes(types: Set<String>) {
        _collectComicFilter.update { it.copy(selectedTypes = types) }
    }

    fun changeFolder(folderId: Int) {
        _selectedFolderId.update { folderId }
        invalidateCollectFilterStats()
    }

    fun enterCollectEdit(comicId: Int) {
        _collectEditState.update {
            it.copy(editing = true, selectedComicIds = it.selectedComicIds + comicId)
        }
    }

    fun toggleCollectSelected(comicId: Int) {
        _collectEditState.update {
            val selected = if (comicId in it.selectedComicIds) {
                it.selectedComicIds - comicId
            } else {
                it.selectedComicIds + comicId
            }
            it.copy(editing = selected.isNotEmpty(), selectedComicIds = selected)
        }
    }

    fun clearCollectSelection() {
        _collectEditState.update { CollectEditState() }
    }

    fun deleteCollectedComics(comics: List<Comic>) {
        if (comics.isEmpty()) return
        viewModelScope.launch {
            var success = 0
            var fail = 0
            comics.forEach { comic ->
                when (comicRepository.unCollectComic(comic.id)) {
                    is NetWorkResult.Error -> fail++
                    is NetWorkResult.Success -> {
                        userManager.setFavoriteComicStatus(comic.id, false)
                        success++
                    }
                }
            }
            toastManager.showAsync(
                if (fail == 0) "已取消收藏 $success 部漫画"
                else "成功 $success 部，失败 $fail 部"
            )
            clearCollectSelection()
        }
    }

    fun cacheCollectedComics(comics: List<Comic>) {
        if (comics.isEmpty()) return
        downloadManager.downloadComics(comics)
        clearCollectSelection()
    }

    fun moveCollectedToFolder(comics: List<Comic>, folderId: String) {
        if (comics.isEmpty()) return
        viewModelScope.launch {
            var success = 0
            var fail = 0
            comics.forEach { comic ->
                when (comicRepository.moveComicToFolder(comic.id, folderId)) {
                    is NetWorkResult.Error -> fail++
                    is NetWorkResult.Success -> success++
                }
            }
            toastManager.showAsync(
                if (fail == 0) "已移动 $success 部漫画"
                else "成功 $success 部，失败 $fail 部"
            )
            clearCollectSelection()
        }
    }

    fun refreshFolderList(backgroundTraffic: Boolean = false) {
        viewModelScope.launch {
            val order = _collectComicOrder.value
            val result = if (backgroundTraffic) {
                userRepository.getBackgroundCollectComicList(1, order, 0)
            } else {
                userRepository.getCollectComicList(1, order, 0)
            }
            when (val data = result) {
                is NetWorkResult.Error -> {
                    // 文件夹列表为可选功能，错误时忽略
                }

                is NetWorkResult.Success -> {
                    _folderList.value = data.data.folder_list ?: emptyMap()
                }
            }
        }
    }

    /** Drop startup and repository page caches before the PagingSource is recreated. */
    fun refreshCollectContent() {
        favoriteWarmup?.close()
        favoriteWarmup = null
        favoriteWarmupKey = null
        favoritePreloadJob?.cancel()
        favoritePreloadJob = null
        favoritePreloadCompleted = false
        _preloadedFavoritePage.value = null
        userRepository.invalidateCollectComicListCache()
        _favoritePreloadVersion.update { it + 1 }
        invalidateCollectFilterStats()
        // The rebuilt PagingSource uses the same background warm-up request;
        // request coalescing shares one fresh page for both folders and comics.
        refreshFolderList(backgroundTraffic = true)
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            when (val data = comicRepository.createFavoriteFolder(name)) {
                is NetWorkResult.Error -> toastManager.showAsync(data.message)
                is NetWorkResult.Success -> {
                    refreshFolderList()
                    toastManager.showAsync("创建成功")
                }
            }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            when (val data = comicRepository.deleteFavoriteFolder(folderId)) {
                is NetWorkResult.Error -> toastManager.showAsync(data.message)
                is NetWorkResult.Success -> {
                    _selectedFolderId.update { 0 }
                    refreshFolderList()
                    toastManager.showAsync("删除成功")
                }
            }
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        viewModelScope.launch {
            when (val data = comicRepository.renameFavoriteFolder(folderId, newName)) {
                is NetWorkResult.Error -> toastManager.showAsync(data.message)
                is NetWorkResult.Success -> {
                    refreshFolderList()
                    toastManager.showAsync("重命名成功")
                }
            }
        }
    }

    fun resetReadingPreferenceAndRefresh(maxPages: Int = 100) {
        val current = _readingPreference.value
        updateReadingPreference(ReadingPreferenceProfile(
            displayTagCount = current.displayTagCount,
            recommendationTagCount = current.recommendationTagCount,
        ))
        invalidateCollectFilterStats()
        refreshCollectTagCounts(maxPages = maxPages, forceRefresh = true)
    }

    fun refreshCollectTagCounts(
        maxPages: Int = 100,
        forceRefresh: Boolean = false,
        enrichRemainingPages: Boolean = true,
    ) {
        collectFilterStatsRequested = true
        val localSetting = localSettingManager.localSettingState.value
        val userId = userManager.userState.value.data?.id ?: return
        val blockedTagList = localSetting.blockedTagList
        val order = _collectComicOrder.value
        val folderId = _selectedFolderId.value
        val shouldEnrichTags = localSetting.comicApiSource != COMIC_API_SOURCE_NETWORK
        val shouldLoadNetworkFavoriteDetails = localSetting.comicApiSource == COMIC_API_SOURCE_NETWORK
        val requestKey = listOf(
            userId,
            order.value,
            folderId,
            maxPages,
            enrichRemainingPages,
            localSetting.comicApiSource,
            blockedTagList.joinToString("\u0001"),
        ).joinToString("|")
        if (!forceRefresh && collectTagCountKey == requestKey) return
        collectTagCountJob?.cancel()
        collectTagCountKey = requestKey
        _collectStatsLoading.value = true
        collectTagCountJob = viewModelScope.launch(Dispatchers.IO) {
            val tagCounts = mutableMapOf<String, Int>()
            val authorCounts = mutableMapOf<String, Int>()
            val roleCounts = mutableMapOf<String, Int>()
            val typeCounts = mutableMapOf<String, Int>()
            suspend fun consume(page: UserCollectComicListResponse, enrichNetworkDetails: Boolean) {
                userManager.rememberFavoriteComicIds(
                    page.list.mapNotNull { it.id.toIntOrNull() }
                )
                val favorites = page.toComicList().filterBlockedTags(blockedTagList)
                val comics = if (shouldLoadNetworkFavoriteDetails && enrichNetworkDetails) {
                    coroutineScope {
                        favorites.chunked(RECOMMENDATION_DETAIL_PAGE_CONCURRENCY).flatMap { batch ->
                            batch.map { favorite ->
                                async {
                                    if (favorite.tagList.isNotEmpty()) {
                                        favorite
                                    } else {
                                        when (val detail = comicRepository.getComicDetail(favorite.id, backgroundTraffic = true)) {
                                            is NetWorkResult.Success -> detail.data.toComic()
                                            is NetWorkResult.Error -> favorite
                                        }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                } else {
                    favorites
                }
                comics.forEach { comic ->
                    comic.tagList.forEach { tag -> tagCounts[tag] = (tagCounts[tag] ?: 0) + 1 }
                    comic.authorList.forEach { author -> authorCounts[author] = (authorCounts[author] ?: 0) + 1 }
                    comic.roleList.forEach { role -> roleCounts[role] = (roleCounts[role] ?: 0) + 1 }
                    comic.typeList.forEach { type -> typeCounts[type] = (typeCounts[type] ?: 0) + 1 }
                }
                _collectTagCounts.value = tagCounts.toSortedMap()
                _collectRoleCounts.value = roleCounts.toSortedMap()
                _collectAuthorCounts.value = authorCounts.toSortedMap()
                _collectTypeCounts.value = typeCounts.toSortedMap()
                reconcileReadingPreference(tagCounts)
            }

            val firstPage = if (
                order == CollectComicOrderFilter.COLLECT_TIME &&
                folderId == 0
            ) {
                _preloadedFavoritePage.value?.takeIf { page ->
                    !shouldEnrichTags || page.list.any { item ->
                        item.tags.orEmpty().isNotEmpty() || item.hidden_tags.orEmpty().isNotEmpty()
                    }
                }
            } else {
                null
            }
            val firstResult = firstPage?.let { NetWorkResult.Success(it) }
                ?: userRepository.getBackgroundCollectComicList(1, order, folderId, enrichTags = shouldEnrichTags)
            val firstData = when (firstResult) {
                is NetWorkResult.Error -> {
                    collectTagCountKey = ""
                    toastManager.showAsync(firstResult.message)
                    return@launch
                }
                is NetWorkResult.Success -> firstResult.data
            }
            consume(firstData, enrichNetworkDetails = true)

            val pageSize = firstData.list.size
            val total = maxOf(firstData.total, firstData.count)
            val pageCount = if (pageSize == 0 || total <= pageSize) {
                1
            } else {
                ((total + pageSize - 1) / pageSize)
            }.coerceIn(1, maxPages.coerceAtLeast(1))
            var scanSucceeded = true
            if (pageCount > 1) {
                val pageConcurrency = if (shouldEnrichTags) {
                    COLLECT_DETAIL_STATS_PAGE_CONCURRENCY
                } else {
                    COLLECT_STATS_PAGE_CONCURRENCY
                }
                coroutineScope {
                    (2..pageCount).chunked(pageConcurrency).forEach { pageNumbers ->
                        pageNumbers.map { page ->
                            async {
                                page to userRepository.getBackgroundCollectComicList(
                                    page,
                                    order,
                                    folderId,
                                    enrichTags = shouldEnrichTags &&
                                        (enrichRemainingPages || page == 1),
                                )
                            }
                        }.awaitAll().forEach { result ->
                            when (val pageResult = result.second) {
                                is NetWorkResult.Error -> {
                                    scanSucceeded = false
                                    logError("UserViewModel", "收藏筛选统计页失败：${pageResult.message}")
                                }
                                is NetWorkResult.Success -> consume(
                                    pageResult.data,
                                    enrichNetworkDetails = result.first <= RECOMMENDATION_DETAIL_MAX_PAGES,
                                )
                            }
                        }
                    }
                }
            }
            reconcileReadingPreference(tagCounts, persistCompleteStats = scanSucceeded)
        }.also { job ->
            job.invokeOnCompletion {
                if (collectTagCountJob === job) {
                    if (it != null) collectTagCountKey = ""
                    _collectStatsLoading.value = false
                    collectTagCountJob = null
                }
            }
        }
    }

    private fun invalidateCollectFilterStats() {
        collectTagCountJob?.cancel()
        collectTagCountKey = ""
        _collectStatsLoading.value = false
        _collectTagCounts.value = emptyMap()
        _collectRoleCounts.value = emptyMap()
        _collectAuthorCounts.value = emptyMap()
        _collectTypeCounts.value = emptyMap()
    }

    private companion object {
        const val TRACKING_DETAIL_STATS_CONCURRENCY = 2
        const val MAX_TRACKING_FILTER_STATS_PAGES = 100
        const val TRACKING_FILTER_STATS_TTL_MS = 60 * 1000L
        const val COLLECT_STATS_PAGE_CONCURRENCY = 4
        const val COLLECT_DETAIL_STATS_PAGE_CONCURRENCY = 1
        const val RECOMMENDATION_DETAIL_PAGE_CONCURRENCY = 2
        const val RECOMMENDATION_DETAIL_MAX_PAGES = 4
    }

    internal val historyList = HistoryListLoader(viewModelScope, userRepository::getHistoryComicList)

    fun openHistoryComics(userId: Int, apiSource: String, blockedTags: List<String>) {
        historyList.open(HistoryListQuery(userId, apiSource, blockedTags))
    }

    private val _historyEditState = MutableStateFlow(HistoryEditState())
    val historyEditState = _historyEditState.asStateFlow()

    fun enterHistoryEdit(comicId: Int) {
        _historyEditState.update {
            it.copy(editing = true, selectedComicIds = it.selectedComicIds + comicId)
        }
    }

    fun toggleHistorySelected(comicId: Int) {
        _historyEditState.update {
            val selected = if (comicId in it.selectedComicIds) {
                it.selectedComicIds - comicId
            } else {
                it.selectedComicIds + comicId
            }
            it.copy(editing = selected.isNotEmpty(), selectedComicIds = selected)
        }
    }

    fun clearHistorySelection() {
        _historyEditState.update { HistoryEditState() }
    }

    fun deleteHistoryComics(comics: List<Comic>) {
        if (comics.isEmpty()) return
        log("UserViewModel", "deleteHistoryComics: 开始删除 ${comics.size} 条历史记录, ids=${comics.map { it.id }}")
        viewModelScope.launch {
            var success = 0
            var fail = 0
            val errors = mutableListOf<String>()
            comics.forEach { comic ->
                log("UserViewModel", "deleteHistoryComics: 正在删除 comic.id=${comic.id}")
                when (val result = userRepository.deleteHistoryComic(comic.id)) {
                    is NetWorkResult.Error -> {
                        logError(
                            "UserViewModel",
                            "deleteHistoryComics: 删除 comic.id=${comic.id} 失败: ${result.message}"
                        )
                        errors += result.message
                        fail++
                    }
                    is NetWorkResult.Success -> success++
                }
            }
            log("UserViewModel", "deleteHistoryComics: 完成, 成功=$success, 失败=$fail")
            val message = when {
                fail == 0 -> "已删除 $success 条历史记录"
                success == 0 -> errors.firstOrNull() ?: "删除失败"
                else -> "成功 $success 条，失败 $fail 条：${errors.firstOrNull().orEmpty()}"
            }
            toastManager.showAsync(message)
            if (success > 0) {
                historyList.reload()
            }
            clearHistorySelection()
        }
    }

    fun cacheHistoryComics(comics: List<Comic>) {
        if (comics.isEmpty()) return
        downloadManager.downloadComics(comics)
        clearHistorySelection()
    }

    val historyCommentPager = Pager(
        config = PagingConfig(pageSize = 20, prefetchDistance = 6, initialLoadSize = 20),
        pagingSourceFactory = {
            HistoryCommentPagingSource(
                userRepository,
                userManager.userState.value.data?.id ?: 0
            )
        }
    ).flow.cachedIn(viewModelScope)

    private val _signInDataState = MutableStateFlow(
        CommonUIState<SignInData>(
            isLoading = true
        )
    )
    val signDataState = _signInDataState.asStateFlow()
    fun getSignInData() {
        viewModelScope.launch {
            _signInDataState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = userRepository.getSignData(userManager.userState.value.data?.id ?: 0)) {
                is NetWorkResult.Error -> {
                    _signInDataState.update {
                        it.copy(
                            isError = true,
                            errorMsg = data.message
                        )
                    }
                }

                is NetWorkResult.Success<SignInDataResponse> -> {
                    _signInDataState.update {
                        it.copy(
                            data = data.data.toSignData()
                        )
                    }
                }
            }
            _signInDataState.update {
                it.copy(
                    isLoading = false
                )
            }
        }
    }

    private val _signInState = MutableStateFlow(CommonUIState<String>())
    val signInState = _signInState.asStateFlow()
    fun signIn() {
        viewModelScope.launch {
            _signInState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = userRepository.signIn(
                userManager.userState.value.data?.id ?: 0,
                _signInDataState.value.data?.dailyId ?: 0
            )) {
                is NetWorkResult.Error -> {
                    _signInState.update {
                        it.copy(
                            isError = true,
                            errorMsg = data.message
                        )
                    }
                }

                is NetWorkResult.Success<SignInResponse> -> {
                    toastManager.showAsync(data.data.msg)
                    getSignInData()
                    _signInState.update {
                        it.copy(
                            data = data.data.msg
                        )
                    }
                }
            }
            _signInState.update {
                it.copy(
                    isLoading = false
                )
            }
        }
    }
}
