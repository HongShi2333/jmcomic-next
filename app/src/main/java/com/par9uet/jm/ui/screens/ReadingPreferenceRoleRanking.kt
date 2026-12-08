package com.par9uet.jm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.par9uet.jm.repository.ReadingPreferenceRoleRank
import com.par9uet.jm.repository.rankReadingPreferenceRoles
import com.par9uet.jm.ui.viewModel.UserViewModel
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
fun ReadingPreferenceRoleRanking(
    userViewModel: UserViewModel = koinActivityViewModel(),
) {
    val favoriteRoles by userViewModel.collectRoleCounts.collectAsState()
    val feedback by userViewModel.recommendationFeedback.collectAsState()
    val isLoading by userViewModel.collectStatsLoading.collectAsState()
    val ranking = rankReadingPreferenceRoles(favoriteRoles, feedback)

    if (ranking.isEmpty() && isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    "按收藏与点赞的角色累计次数排序",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isLoading) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.height(3.dp).fillMaxWidth(),
                        strokeWidth = 2.dp,
                    )
                }
                if (ranking.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    RolePodium(ranking.take(3))
                }
            }
        }
        if (ranking.isEmpty()) {
            item {
                Box(
                    Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "收藏中暂未统计到角色信息",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            itemsIndexed(ranking.drop(3), key = { _, item -> item.role }) { index, item ->
                RoleRankRow(
                    rank = index + 4,
                    item = item,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun RolePodium(top: List<ReadingPreferenceRoleRank>) {
    val first = top.getOrNull(0)
    val second = top.getOrNull(1)
    val third = top.getOrNull(2)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        PodiumPlace(rank = 2, item = second, modifier = Modifier.weight(1f), height = 104.dp)
        PodiumPlace(rank = 1, item = first, modifier = Modifier.weight(1f), height = 132.dp)
        PodiumPlace(rank = 3, item = third, modifier = Modifier.weight(1f), height = 88.dp)
    }
}

@Composable
private fun PodiumPlace(
    rank: Int,
    item: ReadingPreferenceRoleRank?,
    modifier: Modifier,
    height: androidx.compose.ui.unit.Dp,
) {
    if (item == null) {
        Spacer(modifier.height(height))
        return
    }
    val color = when (rank) {
        1 -> MaterialTheme.colorScheme.primaryContainer
        2 -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    Surface(
        modifier = modifier.height(height),
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
        color = color,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                when (rank) { 1 -> "🥇"; 2 -> "🥈"; else -> "🥉" },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                item.role,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                "总计 ${item.totalCount}",
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                "收藏 ${item.favoriteCount} · 点赞 ${item.likedCount}",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RoleRankRow(
    rank: Int,
    item: ReadingPreferenceRoleRank,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(36.dp),
            )
            Text(
                item.role,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text("总计 ${item.totalCount}", style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(
                    "收藏 ${item.favoriteCount} · 点赞 ${item.likedCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
