package com.par9uet.jm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.Comic
import com.par9uet.jm.ui.components.ComicSkeleton
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.adaptiveComicGridCells
import com.par9uet.jm.store.LocalSettingManager
import org.koin.compose.getKoin
import com.par9uet.jm.ui.viewModel.UserViewModel
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
private fun UserHistoryComicSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top)
        ) {
            for (i in 0 until 18) {
                key(i) {
                    ComicSkeleton(
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun UserHistoryComicScreen(
    userViewModel: UserViewModel = koinActivityViewModel(),
    localSettingManager: LocalSettingManager = getKoin().get(),
    userManager: UserManager = getKoin().get(),
) {
    val history by userViewModel.historyList.state.collectAsState()
    val historyEditState by userViewModel.historyEditState.collectAsState()
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val userState by userManager.userState.collectAsState()
    val userId = userState.data?.id ?: 0
    val comicGridState = key(userId, localSetting.comicApiSource, localSetting.blockedTagList) {
        rememberLazyGridState()
    }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    LaunchedEffect(userId, localSetting.comicApiSource, localSetting.blockedTagList) {
        userViewModel.openHistoryComics(userId, localSetting.comicApiSource, localSetting.blockedTagList)
    }
    val selectedComics = remember(history.comics, historyEditState.selectedComicIds) {
        history.comics.filter { it.id in historyEditState.selectedComicIds }
    }

    CommonScaffold(
        title = "历史浏览"
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (historyEditState.editing) {
                HistoryEditBar(
                    selectedCount = historyEditState.selectedComicIds.size,
                    onClose = userViewModel::clearHistorySelection,
                    onDownload = { userViewModel.cacheHistoryComics(selectedComics) },
                    onDelete = { showDeleteConfirmDialog = true }
                )
            }
            history.error?.let { error ->
                Text(
                    text = error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    history.comics.isEmpty() && history.isLoading -> UserHistoryComicSkeleton()
                    history.comics.isEmpty() && history.error == null ->
                        Text("没有可显示的观看记录", Modifier.align(Alignment.Center))
                    else -> LazyVerticalGrid(
                        columns = adaptiveComicGridCells(localSetting.historyGridColumns),
                        state = comicGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(history.comics, key = { it.id }) { comic ->
                            Comic(
                                comic = comic,
                                editing = historyEditState.editing,
                                selected = comic.id in historyEditState.selectedComicIds,
                                onLongClick = {
                                    if (historyEditState.editing) userViewModel.toggleHistorySelected(comic.id)
                                    else userViewModel.enterHistoryEdit(comic.id)
                                },
                                onToggleSelected = { userViewModel.toggleHistorySelected(comic.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("删除历史记录") },
            text = { Text("确定删除 ${historyEditState.selectedComicIds.size} 条历史记录吗？") },
            confirmButton = {
                TextButton(onClick = {
                    userViewModel.deleteHistoryComics(selectedComics)
                    showDeleteConfirmDialog = false
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun HistoryEditBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "退出编辑")
            }
            Text(
                modifier = Modifier.weight(1f),
                text = "已选择 $selectedCount 项"
            )
            IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.Download, contentDescription = "缓存")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "删除")
            }
        }
    }
}
