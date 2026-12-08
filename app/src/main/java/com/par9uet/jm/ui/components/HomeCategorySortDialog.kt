package com.par9uet.jm.ui.components

import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.utils.orderHomeCategories

@Composable
fun HomeCategorySortDialog(
    categories: List<HomeComicSwiperItem>,
    order: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftOrder by rememberSaveable { mutableStateOf(order) }
    val ordered = remember(categories, draftOrder) { orderHomeCategories(categories, draftOrder) }
    val listState = rememberLazyListState()
    val reorder = rememberLazyListReorder(listState, onMove = { from, to ->
        val ids = orderHomeCategories(categories, draftOrder).map { it.id }
        val fromIndex = ids.indexOf(from)
        val toIndex = ids.indexOf(to)
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
            false
        } else {
            draftOrder = ids.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            true
        }
    })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("首页分类排序") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("长按右侧三横条拖动排序，保存后记住排列。")
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(ordered, key = { it.id }) { category ->
                        val dragging = reorder.draggedKey == category.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(placementSpec = if (dragging) null else spring())
                                .then(with(reorder) { Modifier.draggedRow(category.id) }),
                            shape = MaterialTheme.shapes.medium,
                            color = if (dragging) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            shadowElevation = if (dragging) 8.dp else 0.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val title = category.title
                                Text(
                                    text = title,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                LazyListReorderHandle(reorder, category.id, title)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draftOrder) }) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { draftOrder = emptyList() }) { Text("恢复默认") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
