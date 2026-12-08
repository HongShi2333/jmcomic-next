package com.par9uet.jm.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.par9uet.jm.data.models.User
import com.par9uet.jm.store.RemoteSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.viewModel.UserViewModel
import com.par9uet.jm.ui.components.SettingsMenuGroup
import com.par9uet.jm.ui.components.SettingsMenuRow
import com.par9uet.jm.ui.components.SettingsPageHeading
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
private fun DataItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UserHeader(
    user: User,
    imgHost: String
) {
    val progress = if (user.nextLevelExp > 0) {
        (user.currentLevelExp.toFloat() / user.nextLevelExp.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val avatarModel = if (user.avatar.startsWith("http://", ignoreCase = true) ||
                    user.avatar.startsWith("https://", ignoreCase = true)
                ) {
                    user.avatar
                } else if (user.avatar.isNotBlank()) {
                    "$imgHost/media/users/${user.avatar}"
                } else {
                    null
                }
                AsyncImage(
                    model = avatarModel,
                    contentDescription = "${user.username}的头像",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = user.username,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Lv.${user.level} ${user.levelName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DataItem(
                    label = "经验",
                    value = "${user.currentLevelExp}/${user.nextLevelExp}",
                    modifier = Modifier.weight(1f)
                )
                DataItem(
                    label = "金币",
                    value = "${user.jCoin}",
                    modifier = Modifier.weight(1f)
                )
                DataItem(
                    label = "收藏",
                    value = "${user.currentCollectCount}/${user.maxCollectCount}",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LoginHeader(onLogin: () -> Unit) {
    SettingsMenuGroup {
        SettingsMenuRow(Icons.Default.Person, "登录账号", onClick = onLogin)
    }
}

@Composable
fun UserScreen(
    userManager: UserManager = getKoin().get(),
    remoteSettingManager: RemoteSettingManager = getKoin().get(),
    userViewModel: UserViewModel = koinActivityViewModel()
) {
    val coroutineScope = rememberCoroutineScope()
    val userState by userManager.userState.collectAsState()
    val isLogin by userManager.isLoginState.collectAsState(false)
    val remoteSetting by remoteSettingManager.remoteSettingState.collectAsState()
    val mainNavController = LocalMainNavController.current
    var confirmLogout by remember { mutableStateOf(false) }

    fun checkLoginThenDo(onDo: () -> Unit) {
        if (!isLogin) {
            mainNavController.navigate("login")
            return
        }
        onDo()
    }

    PullToRefreshBox(
        isRefreshing = userState.isLoading,
        state = rememberPullToRefreshState(),
        onRefresh = {
            val user = userState.data
            if (isLogin && user != null) {
                coroutineScope.launch {
                    userManager.autoLogin(user.username, user.password)
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SettingsPageHeading("个人中心", Modifier.padding(top = 12.dp))
            val user = userState.data
            if (isLogin && user != null) {
                UserHeader(
                    user = user,
                    imgHost = remoteSetting.imgHost
                )
            } else {
                LoginHeader {
                    mainNavController.navigate("login")
                }
            }

            SettingsMenuGroup("阅读与收藏") {
                SettingsMenuRow(Icons.Default.Bookmarks, "收藏与连载",
                    onClick = { checkLoginThenDo { mainNavController.navigate("userCollectComic") } })
                SettingsMenuRow(Icons.Default.History, "观看历史",
                    onClick = { checkLoginThenDo { mainNavController.navigate("userHistoryComic") } })
                SettingsMenuRow(Icons.Default.Download, "下载中心", onClick = { mainNavController.navigate("download") })
            }
            SettingsMenuGroup("账户") {
                SettingsMenuRow(Icons.Default.CalendarMonth, "签到",
                    onClick = { checkLoginThenDo { mainNavController.navigate("sign") } })
                SettingsMenuRow(Icons.Default.Tune, "阅读偏好",
                    onClick = { checkLoginThenDo { mainNavController.navigate("readingPreference") } })
                SettingsMenuRow(Icons.AutoMirrored.Filled.Comment, "我的评论",
                    onClick = { checkLoginThenDo { mainNavController.navigate("userHistoryComment") } })
            }
            SettingsMenuGroup("应用") {
                SettingsMenuRow(Icons.Default.Settings, "设置",
                    onClick = { mainNavController.navigate("appLocalSetting") })
                SettingsMenuRow(Icons.Default.Tune, "标签排除", onClick = { mainNavController.navigate("blockedTags") })
                if (isLogin) {
                    SettingsMenuRow(Icons.AutoMirrored.Filled.Logout, "退出登录", destructive = true,
                        onClick = { confirmLogout = true })
                }
            }
        }
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("退出当前账号？") },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; userViewModel.logout() }) { Text("退出登录") }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("取消") } },
        )
    }
}
