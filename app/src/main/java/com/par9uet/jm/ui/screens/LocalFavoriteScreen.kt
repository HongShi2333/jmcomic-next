package com.par9uet.jm.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.database.model.LocalFavoriteComic
import com.par9uet.jm.database.model.LocalFavoriteFolder
import com.par9uet.jm.store.LocalFavoriteManager
import com.par9uet.jm.store.ToastManager
import com.par9uet.jm.store.toComic
import com.par9uet.jm.ui.components.Comic as ComicCard
import com.par9uet.jm.ui.components.CreateFolderDialog
import com.par9uet.jm.ui.components.adaptiveComicGridCells
import kotlinx.coroutines.launch
import org.koin.compose.getKoin

/**
 * 本地收藏夹浏览页：按收藏夹筛选、新建/重命名/删除收藏夹、移出收藏。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LocalFavoriteScreen(
    localFavoriteManager: LocalFavoriteManager = getKoin().get(),
) {
    val mainNavController = LocalMainNavController.current
    val scope = rememberCoroutineScope()
    val toastManager: ToastManager = getKoin().get()

    val folders by localFavoriteManager.folders.collectAsState(initial = emptyList())
    val folderCountsFlow = remember { localFavoriteManager.folderCounts() }
    val folderCounts by folderCountsFlow.collectAsState(initial = emptyMap())
    val allComics by localFavoriteManager.allComics.collectAsState(initial = emptyList())

    var selectedFolderId by rememberSaveable { mutableStateOf(LocalFavoriteManager.ALL_FOLDER_ID) }
    val comicsFlow = remember(selectedFolderId) {
        localFavoriteManager.comicsInFolder(selectedFolderId)
    }
    val comics by comicsFlow.collectAsState(initial = emptyList())

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var manageFolder by remember { mutableStateOf<LocalFavoriteFolder?>(null) }
    var pendingRemove by remember { mutableStateOf<LocalFavoriteComic?>(null) }

    LaunchedEffect(Unit) {
        localFavoriteManager.ensureDefaultFolder()
    }

    // 收藏夹被删除后回到「全部」
    LaunchedEffect(folders, selectedFolderId) {
        if (selectedFolderId != LocalFavoriteManager.ALL_FOLDER_ID &&
            folders.none { it.id == selectedFolderId }
        ) {
            selectedFolderId = LocalFavoriteManager.ALL_FOLDER_ID
        }
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name ->
                showCreateFolderDialog = false
                scope.launch {
                    val id = localFavoriteManager.createFolder(name)
                    if (id > 0) selectedFolderId = id
                }
            },
        )
    }

    manageFolder?.let { folder ->
        FolderManageDialog(
            folder = folder,
            onDismiss = { manageFolder = null },
            onRename = { name ->
                scope.launch {
                    localFavoriteManager.renameFolder(folder.id, name)
                    manageFolder = null
                }
            },
            onDelete = {
                scope.launch {
                    localFavoriteManager.deleteFolder(folder.id)
                    manageFolder = null
                    toastManager.showAsync("\u5df2\u5220\u9664\u6536\u85cf\u5939")
                }
            },
        )
    }

    pendingRemove?.let { item ->
        val folderName = folders.firstOrNull { it.id == selectedFolderId }?.name
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("\u79fb\u51fa\u6536\u85cf") },
            text = {
                Text(
                    if (folderName != null) "\u5c06\u300c${item.name}\u300d\u4ece\u300c$folderName\u300d\u79fb\u51fa\uff1f"
                    else "\u5c06\u300c${item.name}\u300d\u4ece\u6240\u6709\u6536\u85cf\u5939\u79fb\u51fa\uff1f"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = item
                    val folderId = selectedFolderId
                    pendingRemove = null
                    scope.launch {
                        localFavoriteManager.removeFromFolder(target.comicId, folderId)
                        toastManager.showAsync("\u5df2\u79fb\u51fa\u6536\u85cf")
                    }
                }) {
                    Text("\u79fb\u51fa", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) { Text("\u53d6\u6d88") }
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { mainNavController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "\u8fd4\u56de",
                        )
                    }
                },
                title = {
                    Text(
                        text = "\u672c\u5730\u6536\u85cf",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    IconButton(onClick = { showCreateFolderDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "\u65b0\u5efa\u6536\u85cf\u5939")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FolderChip(
                    label = "\u5168\u90e8",
                    count = allComics.size,
                    selected = selectedFolderId == LocalFavoriteManager.ALL_FOLDER_ID,
                    onClick = { selectedFolderId = LocalFavoriteManager.ALL_FOLDER_ID },
                )
                folders.forEach { folder ->
                    FolderChip(
                        label = folder.name,
                        count = folderCounts[folder.id] ?: 0,
                        selected = selectedFolderId == folder.id,
                        onClick = { selectedFolderId = folder.id },
                        onLongClick = { manageFolder = folder },
                    )
                }
            }

            if (comics.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "\u8fd8\u6ca1\u6709\u672c\u5730\u6536\u85cf",
                        modifier = Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = adaptiveComicGridCells(),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(comics, key = { it.comicId }) { item ->
                        ComicCard(
                            comic = item.toComic(),
                            onLongClick = { pendingRemove = item },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FolderManageDialog(
    folder: LocalFavoriteFolder,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("\u5220\u9664\u6536\u85cf\u5939") },
            text = { Text("\u5220\u9664\u300c${folder.name}\u300d\u540e\uff0c\u5176\u4e2d\u7684\u672c\u5730\u6536\u85cf\u4e5f\u4f1a\u88ab\u79fb\u9664\u3002") },
            confirmButton = {
                TextButton(onClick = onDelete) {
                    Text("\u5220\u9664", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("\u53d6\u6d88") }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\u7ba1\u7406\u6536\u85cf\u5939") },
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
                onClick = { if (name.isNotBlank()) onRename(name) },
                enabled = name.isNotBlank(),
            ) { Text("\u4fdd\u5b58") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("\u5220\u9664", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("\u53d6\u6d88") }
            }
        },
    )
}
