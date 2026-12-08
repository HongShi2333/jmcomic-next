package com.par9uet.jm.ui.viewModel

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.UserHistoryComicListResponse
import com.par9uet.jm.utils.filterBlockedTags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class HistoryListQuery(val userId: Int, val apiSource: String, val blockedTags: List<String>)

internal data class HistoryListState(
    val comics: List<Comic> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

internal class HistoryListLoader(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> NetWorkResult<UserHistoryComicListResponse>,
) {
    private val _state = MutableStateFlow(HistoryListState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null
    private var query: HistoryListQuery? = null

    fun open(query: HistoryListQuery) {
        clear()
        if (query.userId <= 0) return
        this.query = query
        _state.value = HistoryListState(isLoading = true)
        loadJob = scope.launch {
            val result = try {
                when (val response = fetch()) {
                    is NetWorkResult.Error -> HistoryListState(error = response.message)
                    is NetWorkResult.Success -> HistoryListState(
                        comics = response.data.toComicList().distinctBy { it.id }
                            .filterBlockedTags(query.blockedTags),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                HistoryListState(error = "观看历史加载失败")
            }
            ensureActive()
            _state.value = result
        }
    }

    fun reload() {
        query?.let(::open)
    }

    fun clear() {
        loadJob?.cancel()
        query = null
        _state.value = HistoryListState()
    }
}
