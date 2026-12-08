package com.par9uet.jm.ui.viewModel

import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.UserHistoryComicListResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryListLoaderTest {
    @Test
    fun loadsOneCloudBatchEvenWhenTotalIsLarger() = runBlocking {
        var calls = 0
        val category = UserHistoryComicListResponse.ListItem.Category(null, null)
        val item = UserHistoryComicListResponse.ListItem("42", "", null, "Comic", "", category, category)
        val loader = HistoryListLoader(this) {
            calls++
            NetWorkResult.Success(UserHistoryComicListResponse(listOf(item), total = 100))
        }
        loader.open(HistoryListQuery(1, "builtin", emptyList()))
        val state = withTimeout(2_000) { loader.state.first { !it.isLoading } }
        assertEquals(listOf(42), state.comics.map { it.id })
        assertEquals(1, calls)
    }
}
