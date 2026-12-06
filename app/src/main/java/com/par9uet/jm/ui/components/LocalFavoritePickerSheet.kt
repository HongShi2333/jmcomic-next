package com.par9uet.jm.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.store.LocalFavoriteManager
import kotlinx.coroutines.launch
import org.koin.compose.getKoin

/**
 * 收藏夹多选弹窗：同时展示在线收藏夹与本地收藏夹。
 * 在线收藏夹为单选（服务端仅支持一个收藏夹），本地收藏夹支持多选。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalFavoritePickerSheet(
    comic: Comic,
    onlineFolders: Map<String, String>,
    onlineCollected: Boolean,
    localFavoriteManager: LocalFavoriteManager = getKoin().get(),
    onCreateOnlineFolder: (String) -> Unit = {},
    onConfirm: (localFolderIds: Set<Long>, onlineFolderId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState()

    val folders by localFavoriteManager.folders.collectAsState(initial = emptyList())
    val folderCounts by remember { localFavoriteManager.folderCounts() }
        .collectAsState(initial = emptyMap())
    val allComics by localFavoriteManager.allComics.collectAsState(initial = emptyList())
    val currentFolderIdsFlow = remember(comic.id) { localFavoriteManager.folderIdsOf(comic.id) }
    val currentFolderIds by currentFolderIdsFlow.collectAsState(initial = null)

    var selectedFolderIds by remember(comic.id) { mutableStateOf<Set<Long>>(emptySet()) }
    var initialized by remember(comic.id) { mutableStateOf(false) }
    var selectedOnlineFolderId by remember(comic.id) {
        mutableStateOf<String?>(if (onlineCollected) "0" else null)
    }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateOnlineFolderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        localFavoriteManager.ensureDefaultFolder()
    }

    // 初次进入时用当前本地收藏状态初始化；未收藏时默认勾选第一个收藏夹。
    LaunchedEffect(currentFolderIds, folders) {
        if (initialized) return@LaunchedEffect
        val current = currentFolderIds ?: return@LaunchedEffect
        selectedFolderIds = when {
            current.isNotEmpty() -> current
            folders.isNotEmpty() -> setOf(folders.first().id)
            else -> return@LaunchedEffect
        }
        initialized = true
    }

    // 在线收藏夹：「0」（全部）排第一，其余按原序
    val orderedOnlineFolders = remember(onlineFolders) {
        linkedMapOf<String, String>().apply {
            put("0", onlineFolders["0"] ?: "\u5168\u90e8")
            onlineFolders.filterKeys { it != "0" }.forEach { (id, name) -> put(id, name) }
        }
    }

    fun confirm(localIds: Set<Long>, onlineId: String?) {
        onConfirm(localIds, onlineId)
        onDismiss()
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name ->
                showCreateFolderDialog = false
                scope.launch {
                    val newId = localFavoriteManager.createFolder(name)
                    if (newId > 0) {
                        selectedFolderIds = selectedFolderIds + newId
                    }
                }
            },
        )
    }

    if (showCreateOnlineFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateOnlineFolderDialog = false },
            onCreate = { name ->
                showCreateOnlineFolderDialog = false
                onCreateOnlineFolder(name)
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                shape = MaterialTheme.shapes.extraLarge,
            ) { Box(Modifier.width(32.dp).height(4.dp)) }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "\u9009\u62e9\u6536\u85cf\u5939",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "\u5173\u95ed",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            val allLocalSelected = folders.isNotEmpty() && folders.all { it.id in selectedFolderIds }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "online_header") {
                    FolderSectionHeader(
                        title = "\u5728\u7ebf\u6536\u85cf\u5939",
                        onAdd = { showCreateOnlineFolderDialog = true },
                    )
                }
                items(orderedOnlineFolders.entries.toList(), key = { "online_${it.key}" }) { entry ->
                    FavoriteFolderRow(
                        icon = if (entry.key == "0") Icons.Filled.Bookmarks else Icons.Rounded.Folder,
                        name = entry.value,
                        count = null,
                        checked = selectedOnlineFolderId == entry.key,
                        onCheckedChange = { checked ->
                            selectedOnlineFolderId = if (checked) entry.key else null
                        },
                    )
                }

                item(key = "local_header") {
                    FolderSectionHeader(
                        title = "\u672c\u5730\u6536\u85cf\u5939",
                        onAdd = { showCreateFolderDialog = true },
                    )
                }
                item(key = "local_all") {
                    FavoriteFolderRow(
                        icon = Icons.Filled.Bookmarks,
                        name = "\u5168\u90e8",
                        count = allComics.size,
                        checked = allLocalSelected,
                        onCheckedChange = {
                            selectedFolderIds = if (allLocalSelected) emptySet() else folders.map { it.id }.toSet()
                        },
                    )
                }
                items(folders, key = { "local_${it.id}" }) { folder ->
                    FavoriteFolderRow(
                        icon = Icons.Rounded.Folder,
                        name = folder.name,
                        count = folderCounts[folder.id] ?: 0,
                        checked = folder.id in selectedFolderIds,
                        onCheckedChange = { checked ->
                            selectedFolderIds = if (checked) {
                                selectedFolderIds + folder.id
                            } else {
                                selectedFolderIds - folder.id
                            }
                        },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onlineCollected || currentFolderIds?.isNotEmpty() == true) {
                    TextButton(onClick = { confirm(emptySet(), null) }) {
                        Text("\u53d6\u6d88\u6536\u85cf", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = { confirm(selectedFolderIds, selectedOnlineFolderId) },
                    enabled = initialized,
                ) {
                    Text("\u4fdd\u5b58")
                }
            }
        }
    }
}

@Composable
private fun FolderSectionHeader(
    title: String,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = onAdd, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "\u65b0\u5efa\u6536\u85cf\u5939",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun FavoriteFolderRow(
    icon: ImageVector,
    name: String,
    count: Int?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        shape = MaterialTheme.shapes.extraLarge,
        color = if (checked) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Checkbox(
                checked = checked,
                onCheckedChange = { onCheckedChange(it) },
            )
        }
    }
}

@Composable
fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\u65b0\u5efa\u6536\u85cf\u5939") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("\u6536\u85cf\u5939\u540d\u79f0") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name) },
                enabled = name.isNotBlank(),
            ) { Text("\u521b\u5efa") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("\u53d6\u6d88") }
        },
    )
}
