package com.par9uet.jm.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import com.par9uet.jm.data.models.RecommendationFeedback
import com.par9uet.jm.network.ComicCoverUrlResolver
import com.par9uet.jm.store.RemoteSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.FallbackAsyncImage
import com.par9uet.jm.ui.viewModel.UserViewModel
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
fun RecommendationFeedbackPane(
    userViewModel: UserViewModel = koinActivityViewModel(),
    userManager: UserManager = getKoin().get(),
    remoteSettingManager: RemoteSettingManager = getKoin().get(),
) {
    val feedback by userViewModel.recommendationFeedback.collectAsState()
    val isLogin by userManager.isLoginState.collectAsState(false)
    val remoteSetting by remoteSettingManager.remoteSettingState.collectAsState()
    val mainNavController = LocalMainNavController.current
    val imageLoader: ImageLoader = getKoin().get()
    val liked = feedback.values.filter { it.vote > 0 }.sortedByDescending { it.updatedAt }
    val disliked = feedback.values.filter { it.vote < 0 }.sortedByDescending { it.updatedAt }

    if (!isLogin) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "登录后可查看推荐反馈记录",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FeedbackColumn(
                title = "点过赞",
                items = liked,
                positive = true,
                imageLoader = imageLoader,
                imageHost = remoteSetting.imgHost,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onComicClick = { mainNavController.navigate("comicDetail/$it") },
            )
            FeedbackColumn(
                title = "点过踩",
                items = disliked,
                positive = false,
                imageLoader = imageLoader,
                imageHost = remoteSetting.imgHost,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onComicClick = { mainNavController.navigate("comicDetail/$it") },
            )
        }
    }
}

@Composable
private fun FeedbackColumn(
    title: String,
    items: List<RecommendationFeedback>,
    positive: Boolean,
    imageLoader: ImageLoader,
    imageHost: String,
    modifier: Modifier,
    onComicClick: (Int) -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (positive) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbDown,
                    contentDescription = null,
                    tint = if (positive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${items.size} 部", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
            if (items.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("暂无记录", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.comicId }) { item ->
                        val coverUrls = ComicCoverUrlResolver.resolve(
                            comicId = item.comicId,
                            apiImage = item.coverUrl.orEmpty(),
                            configuredImageHost = imageHost,
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onComicClick(item.comicId) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.width(52.dp).height(74.dp).clip(RoundedCornerShape(8.dp))
                                ) {
                                    FallbackAsyncImage(
                                        coverUrls = coverUrls,
                                        imageLoader = imageLoader,
                                        contentDescription = item.comicName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.comicName?.takeIf(String::isNotBlank) ?: "漫画 #${item.comicId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        item.tags.take(2).joinToString(" · ").ifBlank { "#${item.comicId}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
