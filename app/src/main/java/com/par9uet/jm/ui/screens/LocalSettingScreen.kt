package com.par9uet.jm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.data.models.CACHE_INTEGRITY_CHECK_FULL
import com.par9uet.jm.data.models.CACHE_INTEGRITY_CHECK_OFF
import com.par9uet.jm.data.models.CACHE_INTEGRITY_CHECK_PARTIAL
import com.par9uet.jm.data.models.COVER_CACHE_MAX_DURATION_HOURS
import com.par9uet.jm.data.models.LauncherDisguise
import com.par9uet.jm.data.models.LocalSetting
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.SearchExclusionEditor
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.PageFindBar
import com.par9uet.jm.ui.components.SettingsMenuGroup
import com.par9uet.jm.ui.components.SettingsMenuHeading
import com.par9uet.jm.ui.components.SettingsMenuRow
import com.par9uet.jm.ui.components.SettingsPageHeading
import com.par9uet.jm.ui.components.settingsRowShape
import com.par9uet.jm.ui.components.SelectDialog
import com.par9uet.jm.ui.components.SelectOption
import org.koin.compose.getKoin
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import androidx.lifecycle.Observer
import com.par9uet.jm.worker.CACHE_MIGRATION_PROGRESS
import com.par9uet.jm.worker.CACHE_MIGRATION_STAGE
import com.par9uet.jm.worker.CACHE_MIGRATION_TARGET_URI
import com.par9uet.jm.worker.CACHE_MIGRATION_WORK_NAME
import com.par9uet.jm.cache.ensureDownloadTreeHiddenFromGallery
import com.par9uet.jm.worker.CacheMigrationWorker
import com.par9uet.jm.ui.screens.readScreen.ReaderBrightnessControls

private sealed class SettingType {
    object ComicApiSource : SettingType()
    object Api : SettingType()
    object Theme : SettingType()
    object LauncherDisguise : SettingType()
    object Shunt : SettingType()
    object PrefetchCount : SettingType()
    object ReadMode : SettingType()
    object ReadTapMode : SettingType()
    object NotificationManagement : SettingType()
    object AllGridColumns : SettingType()
    object CoverCacheDuration : SettingType()
    object ReadDecodeConcurrency : SettingType()
    object CacheIntegrityCheck : SettingType()
}

private const val NOTIFICATION_ON_WITH_NAME = "on_with_name"
private const val NOTIFICATION_ON_WITHOUT_NAME = "on_without_name"
private const val NOTIFICATION_OFF = "off"

private val themeTextMap = mapOf(
    "auto" to "\u8ddf\u968f\u7cfb\u7edf",
    "light" to "\u65e5\u95f4\u6a21\u5f0f",
    "dark" to "\u591c\u95f4\u6a21\u5f0f",
)

private val comicApiSourceTextMap = mapOf(
    COMIC_API_SOURCE_BUILTIN to "\u5185\u7f6e API",
    COMIC_API_SOURCE_NETWORK to "\u7f51\u7edc API",
    COMIC_API_SOURCE_MIXED to "\u6df7\u5408 API",
)

private fun gridColumnsText(columns: Int): String =
    if (columns == 0) "\u81ea\u9002\u5e94" else "$columns \u5217"

private fun coverCacheDurationText(hours: Int): String = when (hours.coerceIn(0, COVER_CACHE_MAX_DURATION_HOURS)) {
    0 -> "不缓存"
    24 -> "1 天"
    48 -> "2 天"
    72 -> "3 天"
    else -> "$hours 小时"
}

@Composable
fun LocalSettingScreen(
    localSettingManager: LocalSettingManager = getKoin().get(),
    dohManager: DohManager = getKoin().get(),
    userManager: UserManager = getKoin().get(),
) {
    val mainNavController = LocalMainNavController.current
    val context = LocalContext.current
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val dohStatus by dohManager.status.collectAsState()
    val isLogin by userManager.isLoginState.collectAsState(false)
    var settingType by remember { mutableStateOf<SettingType>(SettingType.Api) }
    var isOpenSettingSelectDialog by remember { mutableStateOf(false) }
    var activeGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var showHomeExcludedTagsDialog by remember { mutableStateOf(false) }
    var showCachePathDialog by remember { mutableStateOf(false) }
    val workManager = remember(context) { WorkManager.getInstance(context) }
    var migrationWorkList by remember { mutableStateOf<List<WorkInfo>>(emptyList()) }
    DisposableEffect(workManager) {
        val liveData = workManager.getWorkInfosForUniqueWorkLiveData(CACHE_MIGRATION_WORK_NAME)
        val observer = Observer<List<WorkInfo>> { migrationWorkList = it.orEmpty() }
        liveData.observeForever(observer)
        onDispose { liveData.removeObserver(observer) }
    }
    val migrationWork = migrationWorkList.firstOrNull { !it.state.isFinished } ?: migrationWorkList.lastOrNull()
    val migrationActive = migrationWork?.state in setOf(
        WorkInfo.State.ENQUEUED,
        WorkInfo.State.RUNNING,
        WorkInfo.State.BLOCKED,
    )
    var hiddenMigrationWorkId by remember { mutableStateOf<java.util.UUID?>(null) }

    fun startCacheMigration(targetUri: String) {
        val request = OneTimeWorkRequestBuilder<CacheMigrationWorker>()
            .setInputData(workDataOf(CACHE_MIGRATION_TARGET_URI to targetUri))
            .build()
        hiddenMigrationWorkId = null
        workManager.enqueueUniqueWork(CACHE_MIGRATION_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    val cacheFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            val treeUri = uri.toString()
            ensureDownloadTreeHiddenFromGallery(context, treeUri)
            startCacheMigration(treeUri)
        }
    }

    fun openSetting(type: SettingType) {
        activeGroup = null
        settingType = type
        isOpenSettingSelectDialog = true
    }

    // 应用锁状态文本
    val appLockStatusText by remember(localSetting) {
        derivedStateOf {
            if (!localSetting.appLockEnabled) {
                "\u672a\u542f\u7528"
            } else {
                val methods = buildList {
                    if (localSetting.appLockPassword.isNotEmpty()) add("\u5bc6\u7801")
                    if (localSetting.appLockPattern.isNotEmpty()) add("\u56fe\u6848")
                }
                if (methods.isEmpty()) {
                    "\u5df2\u542f\u7528"
                } else {
                    "\u5df2\u542f\u7528 - ${methods.joinToString("+")}"
                }
            }
        }
    }

    val groups = listOf(
        SettingsGroup("外观与首页", listOf(
            SettingEntry("主题", Icons.Rounded.DarkMode, themeTextMap[localSetting.theme].orEmpty(), "深色 浅色 黑暗 夜间 日间 系统 外观") { openSetting(SettingType.Theme) },
            SettingEntry("调色板", Icons.Rounded.Palette, "动态取色、预设与自定义", "颜色 莫奈 Material You") { mainNavController.navigate("colorPalette") },
            SettingEntry("网格列数", Icons.Rounded.GridView, "首页、收藏、缓存、历史与搜索", "漫画列表 布局 自适应") { openSetting(SettingType.AllGridColumns) },
            SettingEntry("界面显示", Icons.Rounded.Image, "漫画编号、开屏动画", "作者 启动 骨架屏") { activeGroup = "display" },
            SettingEntry("首页推荐", Icons.Rounded.Recommend, if (localSetting.preferenceRecommendEnabled) "个性化已启用" else "个性化未启用", "赞 踩 收藏 精选 阅读偏好 喜欢 少推荐") { activeGroup = "recommend" },
            SettingEntry("首页标签排除", Icons.Rounded.Block, if (localSetting.homeExcludedTags.isEmpty()) "未设置" else "${localSetting.homeExcludedTags.size} 个标签", "屏蔽 过滤", availability = localSetting.comicApiSource != COMIC_API_SOURCE_NETWORK) { showHomeExcludedTagsDialog = true },
            SettingEntry("全局标签排除", Icons.Rounded.Block, "管理屏蔽标签和模板", "屏蔽 过滤 黑名单") { mainNavController.navigate("blockedTags") },
        )),
        SettingsGroup("阅读", listOf(
            SettingEntry("阅读记忆", Icons.Rounded.History, "漫画进度、已读章节", "断点 继续阅读 恢复 漫画阅读记忆 章节阅读记忆") { activeGroup = "memory" },
            SettingEntry("阅读模式", Icons.AutoMirrored.Rounded.MenuBook, readModeText(localSetting.readMode), "条漫 滚动 单页 双页") { openSetting(SettingType.ReadMode) },
            SettingEntry("翻页与手势", Icons.Rounded.Tune, "点击翻图、音量键、长按保存", "音量键翻页 双击 手势 长按阅读图片保存 点击翻页") { activeGroup = "gestures" },
            SettingEntry("阅读亮度", Icons.Rounded.DarkMode, if (localSetting.readerBrightnessEnabled) "已启用" else "未启用", "调光 日间 夜间 跟随系统") { activeGroup = "brightness" },
            SettingEntry("图片加载", Icons.Rounded.Memory, "预加载、内存优化与解码", "图片预加载 并发解码数 OOM 性能 清晰度") { activeGroup = "images" },
        )),
        SettingsGroup("网络", listOf(
            SettingEntry("数据源", Icons.Rounded.Source, comicApiSourceTextMap[localSetting.comicApiSource].orEmpty(), "内置 API 网络 混合") { openSetting(SettingType.ComicApiSource) },
            SettingEntry("API 地址", Icons.Rounded.Api, if (localSetting.comicApiSource == COMIC_API_SOURCE_BUILTIN) {
                if (localSetting.apiAutoRoutingEnabled) "自动分流" else "手动选择 · ${localSetting.apiManualSelectedDomains.size} 个地址"
            } else localSetting.api, "域名 服务器 分流 测速 延迟") {
                if (localSetting.comicApiSource == COMIC_API_SOURCE_BUILTIN) mainNavController.navigate("comicApiSetting") else openSetting(SettingType.Api)
            },
            SettingEntry("图片线路", Icons.Rounded.Image, "线路 ${localSetting.shunt}", "图源 分流 图片服务器", availability = localSetting.comicApiSource != COMIC_API_SOURCE_BUILTIN) { openSetting(SettingType.Shunt) },
            SettingEntry("DoH", Icons.Rounded.Dns, if (dohStatus.active) dohStatus.serverName else "未启用", "DNS 域名解析") { mainNavController.navigate("dohSetting") },
        )),
        SettingsGroup("账户与隐私", listOf(
            SettingEntry("应用锁", Icons.Rounded.Lock, appLockStatusText, "指纹 密码 生物识别 图案 安全") { mainNavController.navigate("appLockSetting") },
            SettingEntry("隐私模式", Icons.Rounded.Lock, "截屏保护与后台遮挡", "禁止截屏 截图", checked = localSetting.backgroundPrivacyEnabled, onCheckedChange = localSettingManager::updateBackgroundPrivacyEnabled),
            SettingEntry("图标伪装", Icons.Rounded.Image, LauncherDisguise.fromId(localSetting.launcherDisguise).label, "隐藏图标 启动器 伪装") { openSetting(SettingType.LauncherDisguise) },
            SettingEntry("自动签到", Icons.Rounded.EventAvailable, checked = localSetting.autoSignInEnabled, onCheckedChange = localSettingManager::updateAutoSignInEnabled),
        )),
        SettingsGroup("缓存与数据", listOf(
            SettingEntry("缓存路径", Icons.Rounded.Download, if (localSetting.downloadTreeUri.isBlank()) "默认路径" else "自定义路径", "下载目录 存储位置 迁移") {
                if (migrationActive) hiddenMigrationWorkId = null else showCachePathDialog = true
            },
            SettingEntry("缓存策略", Icons.Rounded.Download, "封面时长、完整性检查", "过期 图片 校验") { activeGroup = "cache" },
            SettingEntry("缓存清理", Icons.Rounded.CleaningServices, "管理已缓存的图片和漫画", "删除 空间 下载") { mainNavController.navigate("cacheCleanup") },
            SettingEntry("数据备份", Icons.Rounded.CloudSync, "备份与恢复", "导入 导出 阅读偏好") { mainNavController.navigate("backupRestore") },
            SettingEntry("通知管理", Icons.Rounded.Notifications, "下载和缓存迁移通知", "通知栏 消息 漫画名 缓存迁移进度通知") { activeGroup = "notifications" },
        )),
        SettingsGroup("工具与关于", listOf(
            SettingEntry("剪贴板自动检测", Icons.Rounded.ContentPaste, keywords = "剪切板 自动识别 JM 车号 编号", checked = localSetting.clipboardAutoDetectEnabled, onCheckedChange = localSettingManager::updateClipboardAutoDetectEnabled),
            SettingEntry("AI", Icons.Rounded.Psychology, "入口与人格面具", "显示AI 自定义 人格面具") { activeGroup = "ai" },
            SettingEntry("查看日志", Icons.Rounded.BugReport, "调试与错误信息", "报错 故障 日志") { mainNavController.navigate("logViewer") },
            SettingEntry("检查更新", Icons.Rounded.SystemUpdate, keywords = "升级 版本 Release GitHub") { mainNavController.navigate("checkUpdate") },
            SettingEntry("关于", Icons.Rounded.Info, "版本与仓库", "版本号 开源") { mainNavController.navigate("about") },
        )),
    )
    val entryPositions = buildMap {
        var position = 1 // Page title
        groups.forEach { group ->
            position++ // Heading
            group.entries.filter { it.availability }.forEach { entry -> put(entry.title, position++) }
        }
    }
    val listState = rememberLazyListState()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchIndex by rememberSaveable { mutableIntStateOf(0) }
    var searchJump by remember { mutableIntStateOf(0) }
    val keyboard = LocalSoftwareKeyboardController.current
    val results = if (searchOpen) findSettings(groups, searchQuery) else emptyList()
    val activeIndex = searchIndex.coerceIn(0, results.lastIndex.coerceAtLeast(0))
    val activeResult = results.getOrNull(activeIndex)
    val matchedTitles = results.mapTo(mutableSetOf()) { it.title }
    val compactTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    fun closeSearch() {
        keyboard?.hide()
        searchOpen = false
        searchQuery = ""
        searchIndex = 0
    }
    BackHandler(enabled = searchOpen && activeGroup == null && !isOpenSettingSelectDialog) { closeSearch() }
    LaunchedEffect(activeResult, searchQuery, searchJump) {
        activeResult?.let { result -> entryPositions[result.title]?.let { listState.scrollToItem(it) } }
    }
    CommonScaffold(
        title = "设置",
        titleContent = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (compactTitle || searchOpen) "设置" else "",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (searchOpen) IconButton(onClick = ::closeSearch) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭查找")
                }
            }
        },
        onNavigateBack = { if (searchOpen) closeSearch() else mainNavController.popBackStack() },
    ) {
        Column(Modifier.fillMaxSize()) {
            if (searchOpen) {
                PageFindBar(
                    label = "查找设置",
                    query = searchQuery,
                    onQueryChange = { searchQuery = it; searchIndex = 0 },
                    matchCount = results.size,
                    activeMatch = if (activeResult != null) activeIndex + 1 else 0,
                    onPrevious = { searchIndex = (activeIndex + results.size - 1) % results.size },
                    onNext = { searchIndex = (activeIndex + 1) % results.size },
                    onSubmit = { searchJump++ },
                )
                if (searchQuery.isNotBlank()) {
                    val path = activeResult?.let { listOfNotNull(it.group, it.title, it.child).joinToString(" › ") }
                    Text(
                        path ?: "没有匹配的设置",
                        Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Surface(
                    onClick = { searchOpen = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                        Text("搜索设置", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(key = "settings-title") { SettingsPageHeading("设置") }
                groups.forEach { group ->
                    item(key = "group:${group.name}") { SettingsMenuHeading(group.name) }
                    val visibleEntries = group.entries.filter { it.availability }
                    itemsIndexed(visibleEntries, key = { _, entry -> entry.title }) { index, entry ->
                        SettingsMenuRow(
                            icon = entry.icon,
                            title = entry.title,
                            subtitle = entry.subtitle,
                            highlighted = activeResult?.title == entry.title,
                            matched = entry.title in matchedTitles,
                            shape = settingsRowShape(index, visibleEntries.lastIndex),
                            checked = entry.checked,
                            onCheckedChange = entry.onCheckedChange,
                            onClick = entry.onClick?.let { action ->
                                { if (searchOpen) keyboard?.hide(); action() }
                            },
                        )
                    }
                }
            }
        }
        activeGroup?.let { group ->
            val title = when (group) {
                "display" -> "界面显示"
                "recommend" -> "首页推荐"
                "memory" -> "阅读记忆"
                "gestures" -> "翻页与手势"
                "brightness" -> "阅读亮度"
                "images" -> "图片加载"
                "cache" -> "缓存策略"
                "notifications" -> "通知管理"
                else -> "AI"
            }
            val highlightedChild = activeResult?.takeIf { it.title == title }?.child
            SettingsGroupDialog(title, onDismiss = { activeGroup = null }) {
                when (group) {
                    "display" -> {
                        SettingsMenuRow(Icons.Rounded.Image, "作者位置显示漫画编号", checked = localSetting.showComicIdAsSubtitle, onCheckedChange = localSettingManager::updateShowComicIdAsSubtitle)
                        SettingsMenuRow(Icons.Rounded.EventAvailable, "开屏加载动画", checked = localSetting.splashLoadingEnabled, onCheckedChange = localSettingManager::updateSplashLoadingEnabled)
                    }
                    "memory" -> {
                        SettingsMenuRow(Icons.AutoMirrored.Rounded.MenuBook, "漫画阅读进度", "重新打开漫画时继续上次阅读", highlighted = highlightedChild == "漫画阅读进度", checked = localSetting.comicReadingMemoryEnabled, onCheckedChange = localSettingManager::updateComicReadingMemoryEnabled)
                        SettingsMenuRow(Icons.Rounded.History, "已读章节状态", "在章节列表标记已经阅读的章节", highlighted = highlightedChild == "已读章节状态", checked = localSetting.chapterReadingMemoryEnabled, onCheckedChange = localSettingManager::updateChapterReadingMemoryEnabled)
                    }
                    "gestures" -> {
                        SettingsMenuRow(Icons.Rounded.Tune, "点击翻图", if (localSetting.readTapMode == "side") "左右两侧" else "默认区域", onClick = { openSetting(SettingType.ReadTapMode) })
                        SettingsMenuRow(Icons.AutoMirrored.Rounded.VolumeUp, "音量键翻页", checked = localSetting.volumeKeyPageTurningEnabled, onCheckedChange = localSettingManager::updateVolumeKeyPageTurningEnabled)
                        SettingsMenuRow(Icons.Rounded.Download, "长按图片保存", checked = localSetting.readerLongPressSaveEnabled, onCheckedChange = localSettingManager::updateReaderLongPressSaveEnabled)
                    }
                    "brightness" -> {
                        SettingsMenuRow(Icons.Rounded.DarkMode, "跟随系统调整阅读亮度", checked = localSetting.readerBrightnessEnabled, onCheckedChange = localSettingManager::updateReaderBrightnessEnabled)
                        if (localSetting.readerBrightnessEnabled) ReaderBrightnessControls(
                            light = localSetting.readerLightBrightnessPercent,
                            dark = localSetting.readerDarkBrightnessPercent,
                            onChange = localSettingManager::updateReaderBrightness,
                        )
                    }
                    "images" -> {
                        SettingsMenuRow(Icons.Rounded.Tune, "图片预加载", prefetchText(localSetting.prefetchCount), onClick = { openSetting(SettingType.PrefetchCount) })
                        SettingsMenuRow(Icons.Rounded.Memory, "图片内存优化", "限制并发解码，降低内存占用", checked = localSetting.readMemoryOptEnabled, onCheckedChange = localSettingManager::updateReadMemoryOptEnabled)
                        if (localSetting.readMemoryOptEnabled) SettingsMenuRow(Icons.Rounded.Memory, "并发解码数", "${localSetting.readDecodeConcurrency} 个任务", onClick = { openSetting(SettingType.ReadDecodeConcurrency) })
                    }
                    "recommend" -> {
                        SettingsMenuRow(Icons.Rounded.Recommend, "首页个性化推荐", "使用阅读偏好中的标签顺序", checked = localSetting.preferenceRecommendEnabled, onCheckedChange = { enabled ->
                            if (enabled && !isLogin) { activeGroup = null; mainNavController.navigate("login") }
                            else localSettingManager.updatePreferenceRecommendEnabled(enabled)
                        })
                        SettingsMenuRow(Icons.Filled.ThumbUp, "显示推荐赞踩", if (!isLogin) "登录后可开启" else if (!localSetting.preferenceRecommendEnabled) "开启个性化推荐后可用" else null,
                            checked = localSetting.preferenceRecommendEnabled && localSetting.recommendationFeedbackEnabled,
                            onCheckedChange = (localSettingManager::updateRecommendationFeedbackEnabled).takeIf { isLogin && localSetting.preferenceRecommendEnabled },
                        )
                        SettingsMenuRow(Icons.Rounded.Tune, "阅读偏好", "管理标签顺序和推荐用标签数", onClick = {
                            activeGroup = null
                            mainNavController.navigate(if (isLogin) "readingPreference" else "login")
                        })
                    }
                    "cache" -> {
                        SettingsMenuRow(Icons.Rounded.Image, "封面缓存时长", coverCacheDurationText(localSetting.coverCacheDurationHours), onClick = { openSetting(SettingType.CoverCacheDuration) })
                        SettingsMenuRow(Icons.Rounded.Download, "缓存完整性检查", cacheIntegrityCheckText(localSetting.cacheIntegrityCheckMode), onClick = { openSetting(SettingType.CacheIntegrityCheck) })
                    }
                    "notifications" -> {
                        SettingsMenuRow(Icons.Rounded.Notifications, "漫画缓存通知", notificationText(localSetting), onClick = { openSetting(SettingType.NotificationManagement) })
                        SettingsMenuRow(Icons.Rounded.CloudSync, "缓存迁移进度通知", checked = localSetting.showCacheMigrationNotification, onCheckedChange = localSettingManager::updateShowCacheMigrationNotification)
                    }
                    "ai" -> {
                        SettingsMenuRow(Icons.Rounded.Psychology, "显示 AI 入口", checked = localSetting.showAiEntry, onCheckedChange = localSettingManager::updateShowAiEntry)
                        SettingsMenuRow(Icons.Rounded.Psychology, "人格面具", "自定义 AI 角色", onClick = { activeGroup = null; mainNavController.navigate("personaManager") })
                    }
                }
            }
        }
        if (isOpenSettingSelectDialog) {
            SettingSelectDialogContent(
                settingType = settingType,
                localSetting = localSetting,
                localSettingManager = localSettingManager,
                onDismiss = { isOpenSettingSelectDialog = false }
            )
        }
        if (showHomeExcludedTagsDialog) {
            HomeExcludedTagsDialog(
                tags = localSetting.homeExcludedTags,
                templates = localSetting.blockedTagTemplateList,
                onConfirm = { tags ->
                    localSettingManager.updateHomeExcludedTags(tags)
                    showHomeExcludedTagsDialog = false
                },
                onDismiss = { showHomeExcludedTagsDialog = false },
                onOpenTemplateSettings = {
                    showHomeExcludedTagsDialog = false
                    mainNavController.navigate("blockedTags")
                }
            )
        }
        if (showCachePathDialog) {
            AlertDialog(
                onDismissRequest = { showCachePathDialog = false },
                title = { Text("\u7f13\u5b58\u8def\u5f84") },
                text = { Text("选择新位置后会迁移已有漫画缓存。迁移完成前继续使用原路径，可切换到后台并通过通知查看进度。") },
                confirmButton = {
                    TextButton(onClick = {
                        showCachePathDialog = false
                        cacheFolderLauncher.launch(null)
                    }) { Text("\u81ea\u5b9a\u4e49\u8def\u5f84") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showCachePathDialog = false
                        startCacheMigration("")
                    }) { Text("\u9ed8\u8ba4\u8def\u5f84") }
                }
            )
        }
        if (migrationActive && migrationWork?.id != hiddenMigrationWorkId) {
            val progress = migrationWork?.progress?.getInt(CACHE_MIGRATION_PROGRESS, 0) ?: 0
            val stage = migrationWork?.progress?.getString(CACHE_MIGRATION_STAGE) ?: "正在准备缓存迁移"
            AlertDialog(
                onDismissRequest = { hiddenMigrationWorkId = migrationWork?.id },
                title = { Text("正在迁移缓存") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stage)
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "$progress% · 迁移完成前请勿移除原目录授权",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { hiddenMigrationWorkId = migrationWork?.id }) {
                        Text("后台运行")
                    }
                },
            )
        }
    }
}

private data class SettingsGroup(val name: String, val entries: List<SettingEntry>)

private data class SettingEntry(
    val title: String,
    val icon: ImageVector,
    val subtitle: String? = null,
    val keywords: String = "",
    val availability: Boolean = true,
    val checked: Boolean? = null,
    val onCheckedChange: ((Boolean) -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
)

private data class SettingsSearchResult(val group: String, val title: String, val child: String? = null)

private val nestedSettingSearchLabels = mapOf(
    "界面显示" to listOf("作者位置显示漫画编号" to "作者 JM ID", "开屏加载动画" to "启动 骨架屏"),
    "首页推荐" to listOf("首页个性化推荐" to "精选 收藏 标签", "显示推荐赞踩" to "喜欢 少推荐 反馈", "阅读偏好" to "标签数量"),
    "阅读记忆" to listOf("漫画阅读进度" to "漫画阅读记忆 继续阅读 断点", "已读章节状态" to "章节阅读记忆 已读"),
    "翻页与手势" to listOf("点击翻图" to "点击翻页 双击", "音量键翻页" to "音量按键", "长按图片保存" to "长按阅读图片保存"),
    "阅读亮度" to listOf("跟随系统调整阅读亮度" to "调光 日间 夜间"),
    "图片加载" to listOf("图片预加载" to "提前加载", "图片内存优化" to "OOM 性能", "并发解码数" to "解码数量"),
    "缓存策略" to listOf("封面缓存时长" to "过期", "缓存完整性检查" to "校验"),
    "通知管理" to listOf("漫画缓存通知" to "漫画名 通知栏", "缓存迁移进度通知" to "进度"),
    "AI" to listOf("显示 AI 入口" to "显示AI", "人格面具" to "AI 角色"),
)

private fun findSettings(groups: List<SettingsGroup>, query: String): List<SettingsSearchResult> {
    val terms = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (terms.isEmpty()) return emptyList()
    return groups.flatMap { group ->
        group.entries.filter { it.availability }.flatMap { entry ->
            val path = listOf(group.name, entry.title)
            val children = nestedSettingSearchLabels[entry.title].orEmpty()
                .filter { (title, keywords) ->
                    val child = listOf(title, keywords)
                    terms.any { term -> child.any { it.contains(term, ignoreCase = true) } } &&
                        terms.all { term -> (path + child).any { it.contains(term, ignoreCase = true) } }
                }
            if (children.isNotEmpty() && !entry.title.equals(query.trim(), ignoreCase = true)) {
                children.map { (title, _) -> SettingsSearchResult(group.name, entry.title, title) }
            } else if (terms.all { term ->
                    (path + listOf(entry.keywords, entry.subtitle.orEmpty())).any { it.contains(term, ignoreCase = true) }
                }
            ) {
                listOf(SettingsSearchResult(group.name, entry.title))
            } else {
                emptyList()
            }
        }
    }
}

@Composable
private fun SettingsGroupDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { SettingsMenuGroup(content = content) }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

@Composable
private fun SettingSelectDialogContent(
    settingType: SettingType,
    localSetting: LocalSetting,
    localSettingManager: LocalSettingManager,
    onDismiss: () -> Unit
) {
    var pendingUnsupportedSource by remember { mutableStateOf<String?>(null) }
    // 网格列数使用滑块设置，不走选项列表
    if (settingType is SettingType.AllGridColumns) {
        AllGridColumnSliderDialog(
            homeColumns = localSetting.homeGridColumns,
            collectColumns = localSetting.collectGridColumns,
            downloadColumns = localSetting.downloadGridColumns,
            historyColumns = localSetting.historyGridColumns,
            searchColumns = localSetting.searchGridColumns,
            onConfirm = { home, collect, download, history, search ->
                localSettingManager.updateHomeGridColumns(home)
                localSettingManager.updateCollectGridColumns(collect)
                localSettingManager.updateDownloadGridColumns(download)
                localSettingManager.updateHistoryGridColumns(history)
                localSettingManager.updateSearchGridColumns(search)
                onDismiss()
            },
            onDismiss = onDismiss
        )
        return
    }
    if (settingType is SettingType.CoverCacheDuration) {
        CoverCacheDurationSliderDialog(
            initialHours = localSetting.coverCacheDurationHours,
            onConfirm = { localSettingManager.updateCoverCacheDurationHours(it) },
            onDismiss = onDismiss,
        )
        return
    }
    val apiSelectOptionList by remember(localSetting.apiList) {
        derivedStateOf { localSetting.apiList.map { SelectOption(it.removePrefix("https://"), it) } }
    }
    val comicApiSourceOptionList by remember(localSetting.comicApiSourceList) {
        derivedStateOf {
            localSetting.comicApiSourceList.map {
                SelectOption(comicApiSourceTextMap[it].orEmpty(), it)
            }
        }
    }
    val themeSelectOptionList by remember(localSetting.themeList) {
        derivedStateOf { localSetting.themeList.map { SelectOption(themeTextMap[it].orEmpty(), it) } }
    }
    val launcherDisguiseOptionList by remember {
        derivedStateOf { LauncherDisguise.entries.map { SelectOption(it.label, it.id) } }
    }
    val shuntOptionList by remember(localSetting.shuntList) {
        derivedStateOf { localSetting.shuntList.map { SelectOption("\u7ebf\u8def $it", it) } }
    }
    val prefetchCountOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("\u5173\u95ed", "0"),
                SelectOption("\u4e00\u5f20", "1"),
                SelectOption("\u4e24\u5f20", "2"),
                SelectOption("\u4e09\u5f20", "3"),
                SelectOption("\u56db\u5f20", "4"),
                SelectOption("\u4e94\u5f20", "5"),
                SelectOption("\u516d\u5f20", "6")
            )
        }
    }
    val readModeOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("\u6eda\u52a8", "scroll"),
                SelectOption("\u7ffb\u9875", "page"),
                SelectOption("\u70b9\u51fb", "tap")
            )
        }
    }
    val readTapModeOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("\u9ed8\u8ba4\u533a\u57df", "default"),
                SelectOption("\u5de6\u53f3\u4e24\u4fa7", "side")
            )
        }
    }
    val notificationOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("\u5f00\u542f\u5e76\u663e\u793a\u6f2b\u753b\u540d", NOTIFICATION_ON_WITH_NAME),
                SelectOption("\u5f00\u542f\u4f46\u4e0d\u663e\u793a\u6f2b\u753b\u540d", NOTIFICATION_ON_WITHOUT_NAME),
                SelectOption("\u5173\u95ed", NOTIFICATION_OFF)
            )
        }
    }
    val readDecodeConcurrencyOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("1", "1"),
                SelectOption("2\uff08\u63a8\u8350\uff09", "2"),
                SelectOption("3", "3"),
                SelectOption("4", "4")
            )
        }
    }
    val cacheIntegrityCheckOptionList by remember {
        derivedStateOf {
            listOf(
                SelectOption("关闭（默认）", CACHE_INTEGRITY_CHECK_OFF),
                SelectOption("部分检查（配置、封面）", CACHE_INTEGRITY_CHECK_PARTIAL),
                SelectOption("完全检查（配置、封面、全部图片）", CACHE_INTEGRITY_CHECK_FULL),
            )
        }
    }
    SelectDialog(
        title = settingTitle(settingType),
        value = settingValue(settingType, localSetting),
        selectOptionList = when (settingType) {
            is SettingType.ComicApiSource -> comicApiSourceOptionList
            is SettingType.Api -> apiSelectOptionList
            is SettingType.Theme -> themeSelectOptionList
            is SettingType.LauncherDisguise -> launcherDisguiseOptionList
            is SettingType.Shunt -> shuntOptionList
            is SettingType.PrefetchCount -> prefetchCountOptionList
            is SettingType.ReadMode -> readModeOptionList
            is SettingType.ReadTapMode -> readTapModeOptionList
            is SettingType.NotificationManagement -> notificationOptionList
            is SettingType.ReadDecodeConcurrency -> readDecodeConcurrencyOptionList
            is SettingType.CacheIntegrityCheck -> cacheIntegrityCheckOptionList
            is SettingType.AllGridColumns, is SettingType.CoverCacheDuration -> emptyList()
        },
        onSelect = {
            var shouldDismiss = true
            when (settingType) {
                is SettingType.ComicApiSource -> {
                    if (it == COMIC_API_SOURCE_NETWORK || it == COMIC_API_SOURCE_MIXED) {
                        pendingUnsupportedSource = it
                        shouldDismiss = false
                    } else {
                        localSettingManager.updateComicApiSource(it)
                    }
                }
                is SettingType.Api -> localSettingManager.updateApi(it)
                is SettingType.Theme -> localSettingManager.updateTheme(it)
                is SettingType.LauncherDisguise -> localSettingManager.updateLauncherDisguise(it)
                is SettingType.Shunt -> localSettingManager.updateShunt(it)
                is SettingType.PrefetchCount -> localSettingManager.updatePrefetchCount(it)
                is SettingType.ReadMode -> localSettingManager.updateReadMode(it)
                is SettingType.ReadTapMode -> localSettingManager.updateReadTapMode(it)
                is SettingType.NotificationManagement -> {
                    localSettingManager.updateNotificationSettings(
                        show = it != NOTIFICATION_OFF,
                        showName = it == NOTIFICATION_ON_WITH_NAME
                    )
                }
                is SettingType.ReadDecodeConcurrency -> localSettingManager.updateReadDecodeConcurrency(it.toIntOrNull() ?: 2)
                is SettingType.CacheIntegrityCheck -> localSettingManager.updateCacheIntegrityCheckMode(it)
                is SettingType.AllGridColumns, is SettingType.CoverCacheDuration -> Unit
            }
            if (shouldDismiss) onDismiss()
        },
        onDismissRequest = onDismiss
    )
    pendingUnsupportedSource?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingUnsupportedSource = null },
            title = { Text("\u7f51\u7edc API \u8b66\u544a") },
            text = {
                Text(
                    "\u7f51\u7edc API \u76ee\u524d\u5df2\u9000\u51fa\u652f\u6301\uff0c\u53ef\u80fd\u5bfc\u81f4\u8f6f\u4ef6\u4e0d\u7a33\u5b9a\u3001\u529f\u80fd\u65e0\u6cd5\u4f7f\u7528\u3002",
                    color = MaterialTheme.colorScheme.error
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    localSettingManager.updateComicApiSource(source)
                    pendingUnsupportedSource = null
                    onDismiss()
                }) { Text("\u786e\u5b9a") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnsupportedSource = null }) { Text("\u53d6\u6d88") }
            }
        )
    }
}

@Composable
private fun AllGridColumnSliderDialog(
    homeColumns: Int,
    collectColumns: Int,
    downloadColumns: Int,
    historyColumns: Int,
    searchColumns: Int,
    onConfirm: (Int, Int, Int, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var home by remember { mutableStateOf(homeColumns.toFloat()) }
    var collect by remember { mutableStateOf(collectColumns.toFloat()) }
    var download by remember { mutableStateOf(downloadColumns.toFloat()) }
    var history by remember { mutableStateOf(historyColumns.toFloat()) }
    var search by remember { mutableStateOf(searchColumns.toFloat()) }

    @Composable
    fun SliderRow(
        icon: ImageVector,
        label: String,
        value: Float,
        onChange: (Float) -> Unit,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    text = if (value <= 0f) "自适应" else "${value.toInt()} 列",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = value,
                onValueChange = { onChange(it.roundToInt().coerceIn(0, 6).toFloat()) },
                valueRange = 0f..6f,
                steps = 5,
            )
            InputChip(
                selected = value.toInt() == 0,
                onClick = { onChange(0f) },
                label = { Text("自适应") },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                (1..6).forEach { option ->
                    val selected = value.toInt() == option
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = { onChange(option.toFloat()) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(option.toString(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .widthIn(max = 560.dp),
        title = { Text("网格列数") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "拖动滑块设置各页面每行显示的漫画数量，0 = 自适应",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SliderRow(Icons.Rounded.Home, "首页", home) { home = it }
                SliderRow(Icons.Rounded.Bookmarks, "收藏夹", collect) { collect = it }
                SliderRow(Icons.Rounded.Download, "缓存", download) { download = it }
                SliderRow(Icons.Rounded.History, "历史记录", history) { history = it }
                SliderRow(Icons.Rounded.Search, "搜索", search) { search = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(home.toInt(), collect.toInt(), download.toInt(), history.toInt(), search.toInt()) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun CoverCacheDurationSliderDialog(
    initialHours: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var durationHours by remember(initialHours) {
        mutableStateOf(initialHours.coerceIn(0, COVER_CACHE_MAX_DURATION_HOURS).toFloat())
    }
    val selectedHours = durationHours.roundToInt().coerceIn(0, COVER_CACHE_MAX_DURATION_HOURS)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .widthIn(max = 560.dp),
        title = { Text("封面缓存时长") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "设置漫画封面重复使用的最长时长。选择不缓存时，每次展示都会重新请求封面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("当前设置", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = coverCacheDurationText(selectedHours),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = durationHours,
                    onValueChange = {
                        durationHours = it.roundToInt()
                            .coerceIn(0, COVER_CACHE_MAX_DURATION_HOURS)
                            .toFloat()
                    },
                    valueRange = 0f..COVER_CACHE_MAX_DURATION_HOURS.toFloat(),
                    steps = COVER_CACHE_MAX_DURATION_HOURS - 1,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("不缓存", style = MaterialTheme.typography.labelSmall)
                    Text("1 天", style = MaterialTheme.typography.labelSmall)
                    Text("2 天", style = MaterialTheme.typography.labelSmall)
                    Text("3 天", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedHours); onDismiss() }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeExcludedTagsDialog(
    tags: List<String>,
    templates: List<com.par9uet.jm.data.models.BlockedTagTemplate>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    onOpenTemplateSettings: () -> Unit,
) {
    var currentTags by remember { mutableStateOf(tags) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("首页标签排除") },
        text = {
            SearchExclusionEditor(
                excludedTags = currentTags,
                templates = templates,
                onAddTag = { tag ->
                    if (currentTags.none { it.equals(tag, ignoreCase = true) }) currentTags += tag.trim()
                },
                onRemoveTag = { tag -> currentTags = currentTags.filterNot { it.equals(tag, ignoreCase = true) } },
                onClearTags = { currentTags = emptyList() },
                onApplyTemplate = { template ->
                    template.tagList.forEach { tag ->
                        if (currentTags.none { it.equals(tag, ignoreCase = true) }) currentTags += tag
                    }
                },
                onOpenTemplateSettings = onOpenTemplateSettings,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(currentTags) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun prefetchText(value: Int): String {
    return when (value) {
        0 -> "\u5173\u95ed"
        1 -> "\u4e00\u5f20"
        2 -> "\u4e24\u5f20"
        3 -> "\u4e09\u5f20"
        else -> "$value \u5f20"
    }
}

private fun readModeText(value: String): String {
    return when (value) {
        "scroll" -> "\u6eda\u52a8"
        "page" -> "\u7ffb\u9875"
        "tap" -> "\u70b9\u51fb"
        else -> "\u6eda\u52a8"
    }
}

private fun cacheIntegrityCheckText(value: String): String = when (value) {
    CACHE_INTEGRITY_CHECK_FULL -> "完全检查"
    CACHE_INTEGRITY_CHECK_PARTIAL -> "部分检查"
    else -> "关闭"
}

private fun notificationText(localSetting: LocalSetting): String {
    return when {
        !localSetting.showComicCacheNotification -> "\u5173\u95ed"
        localSetting.showComicCacheNotificationName -> "\u5f00\u542f\u5e76\u663e\u793a\u6f2b\u753b\u540d"
        else -> "\u5f00\u542f\u4f46\u4e0d\u663e\u793a\u6f2b\u753b\u540d"
    }
}

private fun settingTitle(type: SettingType): String {
    return when (type) {
        is SettingType.ComicApiSource -> "\u6570\u636e\u6e90"
        is SettingType.Api -> "API"
        is SettingType.Theme -> "\u4e3b\u9898"
        is SettingType.LauncherDisguise -> "\u56fe\u6807\u4f2a\u88c5"
        is SettingType.Shunt -> "\u56fe\u7247\u7ebf\u8def"
        is SettingType.PrefetchCount -> "\u56fe\u7247\u9884\u52a0\u8f7d"
        is SettingType.ReadMode -> "\u9605\u8bfb\u6a21\u5f0f"
        is SettingType.ReadTapMode -> "\u70b9\u51fb\u7ffb\u56fe"
        is SettingType.NotificationManagement -> "\u901a\u77e5\u7ba1\u7406"
        is SettingType.AllGridColumns -> "\u7f51\u683c\u5217\u6570"
        is SettingType.CoverCacheDuration -> "封面缓存时长"
        is SettingType.ReadDecodeConcurrency -> "\u5e76\u53d1\u89e3\u7801\u6570"
        is SettingType.CacheIntegrityCheck -> "缓存检查"
    }
}

private fun settingValue(type: SettingType, localSetting: LocalSetting): String {
    return when (type) {
        is SettingType.ComicApiSource -> localSetting.comicApiSource
        is SettingType.Api -> localSetting.api
        is SettingType.Theme -> localSetting.theme
        is SettingType.LauncherDisguise -> LauncherDisguise.fromId(localSetting.launcherDisguise).id
        is SettingType.Shunt -> localSetting.shunt
        is SettingType.PrefetchCount -> "${localSetting.prefetchCount}"
        is SettingType.ReadMode -> localSetting.readMode
        is SettingType.ReadTapMode -> localSetting.readTapMode
        is SettingType.NotificationManagement -> when {
            !localSetting.showComicCacheNotification -> NOTIFICATION_OFF
            localSetting.showComicCacheNotificationName -> NOTIFICATION_ON_WITH_NAME
            else -> NOTIFICATION_ON_WITHOUT_NAME
        }
        is SettingType.AllGridColumns -> ""
        is SettingType.CoverCacheDuration -> ""
        is SettingType.ReadDecodeConcurrency -> "${localSetting.readDecodeConcurrency}"
        is SettingType.CacheIntegrityCheck -> localSetting.cacheIntegrityCheckMode
    }
}
