package com.par9uet.jm.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicRankPeriod
import com.par9uet.jm.data.models.ComicRankingFilter
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.data.models.WeekData
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.ComicTagFilter
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.WeekResponse
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.ui.models.CommonUIState
import com.par9uet.jm.ui.pagingSource.SearchComicFilter
import com.par9uet.jm.ui.pagingSource.ComicPageController
import com.par9uet.jm.ui.pagingSource.SearchComicPagingSource
import com.par9uet.jm.ui.pagingSource.ComicRankingPagingSource
import com.par9uet.jm.ui.pagingSource.WeekComicPagingSource
import com.par9uet.jm.ui.pagingSource.WeekFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.utils.logError

class ComicViewModel(
    private val comicRepository: ComicRepository,
    private val localSettingManager: LocalSettingManager,
    private val comicTagFilter: ComicTagFilter,
) : ViewModel() {
    data class HomeComicUIState(
        val isLoading: Boolean = true,
        val isError: Boolean = false,
        val list: List<HomeComicSwiperItem> = listOf(),
        val errorMsg: String? = null
    )

    private val _homeComicState = MutableStateFlow(HomeComicUIState())
    val homeComicState = _homeComicState.asStateFlow()
    private var homeJob: Job? = null
    private var recommendationJob: Job? = null
    private var homeSource: Pair<String, String>? = null
    private var recommendationUserId: Int? = null
    private var recommendationPage: Int? = null

    fun getHomeComic(
        forceRefresh: Boolean,
        userId: Int,
        recommendationTags: List<String>,
        recommendationTagWeights: Map<String, Float>,
        randomRecommendations: Boolean,
        dislikedComicIds: Set<Int>,
    ) {
        val setting = localSettingManager.localSettingState.value
        val source = setting.comicApiSource to setting.api
        val sourceChanged = homeSource != source
        if (sourceChanged) {
            homeSource = source
            _homeComicState.value = HomeComicUIState()
        }
        if (forceRefresh || sourceChanged) loadHomeCategories()

        val enabled = setting.preferenceRecommendEnabled && userId > 0
        val sameUser = recommendationUserId == userId
        val previous = if (enabled && sameUser && !sourceChanged) {
            _homeComicState.value.list.firstOrNull { it.id == FEATURED_ID }?.list.orEmpty()
        } else {
            emptyList()
        }
        if (forceRefresh || sourceChanged || !enabled || !sameUser) {
            recommendationJob?.cancel()
            recommendationUserId = null
            if (previous.isEmpty()) setFeatured(null)
        }
        // Preference restoration and the first favorite recount can finish
        // after Home. Start the first batch once the account's tags arrive.
        if (!enabled || recommendationUserId == userId ||
            (!randomRecommendations && recommendationTags.isEmpty())
        ) {
            if (forceRefresh && previous.isNotEmpty()) setFeatured(null)
            return
        }

        recommendationUserId = userId
        val page = if (randomRecommendations) 1 else choosePersonalizedRecommendationPage()
        setFeatured(featuredItem(previous, loading = true))
        recommendationJob = viewModelScope.launch {
            try {
                val results = if (randomRecommendations) {
                    comicRepository.getRandomHomeRecommendations()
                } else {
                    comicRepository.getPersonalizedHomeRecommendations(
                        tags = recommendationTags,
                        page = page,
                        tagWeights = recommendationTagWeights,
                    ) { partial ->
                        ensureActive()
                        val visible = partial.filterNot { it.id in dislikedComicIds }
                        if (visible.isNotEmpty()) setFeatured(featuredItem(visible, loading = true))
                    }
                }
                ensureActive()
                val visible = results.filterNot { it.id in dislikedComicIds }
                val latest = _homeComicState.value.list.firstOrNull { it.id == FEATURED_ID }?.list.orEmpty()
                setFeatured(featuredItem(visible.ifEmpty { latest }, loading = false))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                logError("ComicViewModel", "精选推荐加载失败：${error.javaClass.simpleName}")
                val partial = _homeComicState.value.list.firstOrNull { it.id == FEATURED_ID }?.list.orEmpty()
                setFeatured(featuredItem(partial, loading = false))
            }
        }
    }

    private fun loadHomeCategories() {
        homeJob?.cancel()
        _homeComicState.update { it.copy(isLoading = true, isError = false, errorMsg = null) }
        homeJob = viewModelScope.launch {
            val result = comicRepository.getHomeSwiperComicList { firstContent ->
                ensureActive()
                _homeComicState.update { state ->
                    val received = firstContent.filterNot { it.id == FEATURED_ID }
                    val categories = state.list.associateByTo(linkedMapOf()) { it.id }
                    received.forEach { categories[it.id] = it.toHomeComicSwiperItem() }
                    state.copy(list = categories.values.toList(), isLoading = false, isError = false)
                }
            }
            ensureActive()
            _homeComicState.update { state ->
                when (result) {
                    is NetWorkResult.Error -> state.copy(
                        isLoading = false,
                        isError = state.list.none { it.list.isNotEmpty() },
                        errorMsg = result.message,
                    )
                    is NetWorkResult.Success -> state.copy(
                        isLoading = false,
                        list = (
                            state.list.filter { it.id == FEATURED_ID } +
                                result.data.filter { it.id != FEATURED_ID && it.content.isNotEmpty() }
                                    .map { it.toHomeComicSwiperItem() } +
                                state.list.filter { it.id != FEATURED_ID }
                            ).distinctBy { it.id },
                    )
                }
            }
        }
    }

    private fun setFeatured(featured: HomeComicSwiperItem?) {
        _homeComicState.update { state ->
            val categories = state.list.filterNot { it.id == FEATURED_ID }
            state.copy(list = listOfNotNull(featured) + categories)
        }
    }

    private fun featuredItem(comics: List<Comic>, loading: Boolean) =
        HomeComicSwiperItem(FEATURED_ID, "精选推荐", comics, isLoading = loading)

    private fun choosePersonalizedRecommendationPage(): Int {
        val previous = recommendationPage
        // Consecutive refreshes request distinct pages. The repository can
        // fall back to page one for tags whose result sets are smaller.
        val next = (1..PERSONALIZED_RECOMMENDATION_PAGE_COUNT).filterNot { it == previous }.random()
        recommendationPage = next
        return next
    }

    private companion object {
        const val FEATURED_ID = "personalized_featured"
        const val PERSONALIZED_RECOMMENDATION_PAGE_COUNT = 5
    }

    private val _searchComicFilterState = MutableStateFlow(SearchComicFilter())
    val searchComicFilterState = _searchComicFilterState.asStateFlow()
    private val _searchComicIdState = MutableStateFlow<Int?>(null)
    val searchComicIdState = _searchComicIdState.asStateFlow()

    val searchPagination = ComicPageController()
    val searchComicPager = searchPagination.pagingFlow(
        filters = combine(_searchComicFilterState, localSettingManager.localSettingState) { filter, setting ->
            filter.copy(
                excludedTags = (filter.excludedTags + setting.blockedTagList).distinct(),
                    apiSource = "${setting.comicApiSource}|${setting.api}",
            )
        },
    ) { filter ->
        SearchComicPagingSource(
            comicRepository = comicRepository,
            filter = filter,
            onFindSingleComicId = { id -> _searchComicIdState.value = id },
            tagFilter = comicTagFilter,
            tagSource = filter.apiSource,
        )
    }.cachedIn(viewModelScope)

    fun changeSearchComicOrderFilter(order: ComicSearchOrderFilter) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(
                order = order
            )
        }
    }

    fun changeSearchComicContent(searchContent: String) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(
                searchContent = searchContent
            )
        }
    }

    fun changeSearchComicContent(
        searchContent: String,
        excludedTags: List<String>,
        mainTag: Int = 0,
    ) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(
                searchContent = searchContent,
                excludedTags = excludedTags,
                mainTag = mainTag,
            )
        }
    }

    fun consumeSearchComicId() {
        _searchComicIdState.update { null }
    }

    private val _comicRankingFilterState = MutableStateFlow<ComicRankingFilter?>(null)
    val comicRankingFilterState = _comicRankingFilterState.asStateFlow()

    val rankingPagination = ComicPageController()
    val comicRankingPager = rankingPagination.pagingFlow(
        filters = combine(
            _comicRankingFilterState.filterNotNull(),
            localSettingManager.localSettingState,
        ) { filter, setting -> Triple(filter, setting.blockedTagList.distinct(), setting.comicApiSource) },
    ) { (filter, blockedTags, _) ->
        ComicRankingPagingSource(comicRepository, filter, blockedTags)
    }.cachedIn(viewModelScope)

    fun setComicRankingFilter(
        tagName: String,
        category: ComicRankCategory?,
        period: ComicRankPeriod,
    ) {
        _comicRankingFilterState.value = ComicRankingFilter(
            tagName = tagName,
            category = category,
            period = period,
        )
    }

    private val _weekDataState = MutableStateFlow(CommonUIState<WeekData>())
    val weekDataState = _weekDataState.asStateFlow()
    fun getWeekData() {
        viewModelScope.launch {
            _weekDataState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = comicRepository.getWeekData()) {
                is NetWorkResult.Error -> {
                    _weekDataState.update {
                        it.copy(isError = true, errorMsg = data.message)
                    }
                }

                is NetWorkResult.Success<WeekResponse> -> {
                    val d = data.data.toWeekData()
                    _weekDataState.update {
                        it.copy(data = d)
                    }
                    if (d.categoryList.isNotEmpty()) {
                        _weekFilterState.update {
                            it.copy(categoryId = d.categoryList[0].first)
                        }
                    }
                    if (d.typeList.isNotEmpty()) {
                        _weekFilterState.update {
                            it.copy(typeId = d.typeList[0].first)
                        }
                    }
                }
            }
            _weekDataState.update {
                it.copy(isLoading = false)
            }
        }
    }

    private val _weekFilterState = MutableStateFlow(WeekFilter())
    val weekFilterState = _weekFilterState.asStateFlow()

    val weekPagination = ComicPageController()
    val weekComicPager = weekPagination.pagingFlow(
        filters = combine(_weekFilterState, localSettingManager.localSettingState) { filter, setting ->
            Triple(
                filter,
                (setting.blockedTagList + setting.homeExcludedTags).distinct(),
                "${setting.comicApiSource}|${setting.api}",
            )
        },
    ) { (filter, blockedTags, source) ->
        WeekComicPagingSource(
            comicRepository = comicRepository,
            filter = filter,
            blockedTagList = blockedTags,
            tagFilter = comicTagFilter,
            tagSource = source,
        )
    }.cachedIn(viewModelScope)

    fun changeWeekCategoryFilter(categoryId: String?) {
        _weekFilterState.update {
            it.copy(
                categoryId = categoryId
            )
        }
    }

    fun changeWeekTypeFilter(typeId: String?) {
        _weekFilterState.update {
            it.copy(
                typeId = typeId
            )
        }
    }
}
