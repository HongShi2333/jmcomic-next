package com.par9uet.jm.ui.pagingSource

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.TagFilterLogic
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.UserRepository
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.utils.filterBlockedTags
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class TrackingComicPagingSource(
    private val userRepository: UserRepository,
    private val comicRepository: ComicRepository,
    private val blockedTagList: List<String>,
    private val searchText: String,
    private val selectedTags: Set<String>,
    private val selectedRoles: Set<String>,
    private val selectedAuthors: Set<String>,
    private val selectedTypes: Set<String>,
    private val tagLogic: TagFilterLogic,
) : ComicRemotePagingSource() {
    private val query = searchText.trim()
    private val selectedGroups = listOf(
        selectedTags to Comic::tagList,
        selectedRoles to Comic::roleList,
        selectedAuthors to Comic::authorList,
        selectedTypes to Comic::typeList,
    ).filter { it.first.isNotEmpty() }

    override val hasLocalFilters: Boolean
        get() = blockedTagList.isNotEmpty() || query.isNotBlank() || selectedGroups.isNotEmpty()

    override val supportsNetworkPreload: Boolean
        get() = false

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Comic> {
        val currentPage = params.key ?: 1
        return when (val result = userRepository.getTrackingComicList(currentPage)) {
            is NetWorkResult.Error -> LoadResult.Error(Exception(result.message))
            is NetWorkResult.Success -> {
                val trackedComics = result.data.list.map { it.copy(supportsTracking = true, isTracking = true) }
                val requiresDetails = query.isNotBlank() || selectedGroups.isNotEmpty()
                val comicsWithDetails = if (requiresDetails) {
                    coroutineScope {
                        trackedComics.chunked(2).flatMap { batch ->
                            batch.map { tracked ->
                                async {
                                    when (val detail = comicRepository.getComicDetail(
                                        tracked.id,
                                        backgroundTraffic = true,
                                    )) {
                                        is NetWorkResult.Success -> detail.data.toComic().copy(
                                            coverUrl = detail.data.image.orEmpty().ifBlank { tracked.coverUrl },
                                            supportsTracking = true,
                                            isTracking = true,
                                        )
                                        is NetWorkResult.Error -> tracked
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                } else {
                    trackedComics
                }
                val selectedGroupsLower = selectedGroups.map { (values, selector) ->
                    values.map { it.lowercase().trim() }.toSet() to selector
                }
                val comics = comicsWithDetails
                    .filterBlockedTags(blockedTagList)
                    .filter { comic ->
                        query.isBlank() || comic.name.contains(query, ignoreCase = true) ||
                            comic.authorList.any { it.contains(query, ignoreCase = true) } ||
                            comic.tagList.any { it.contains(query, ignoreCase = true) } ||
                            comic.roleList.any { it.contains(query, ignoreCase = true) } ||
                            comic.typeList.any { it.contains(query, ignoreCase = true) }
                    }
                    .filter { comic ->
                        if (selectedGroupsLower.isEmpty()) {
                            true
                        } else {
                            val selectedValues = selectedGroupsLower.flatMap { (selected, selector) ->
                                val comicValues = selector(comic).map { it.lowercase().trim() }.toSet()
                                selected.map { value -> value to comicValues }
                            }
                            when (tagLogic) {
                                TagFilterLogic.AND -> selectedValues.all { (value, values) -> value in values }
                                TagFilterLogic.OR -> selectedValues.any { (value, values) -> value in values }
                                TagFilterLogic.NOT -> selectedValues.none { (value, values) -> value in values }
                            }
                        }
                    }
                remotePage(
                    page = currentPage,
                    data = comics,
                    remoteCount = result.data.list.size,
                    total = result.data.total,
                )
            }
        }
    }
}
