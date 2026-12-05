package com.par9uet.jm.ui.screens.readScreen

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.par9uet.jm.R
import com.par9uet.jm.data.models.READER_BACKGROUND_LIST
import com.par9uet.jm.data.models.READER_BACKGROUND_THEME
import com.par9uet.jm.data.models.READER_BACKGROUND_WHITE
import com.par9uet.jm.data.models.READ_MODE_HORIZONTAL
import com.par9uet.jm.data.models.READ_MODE_LIST
import com.par9uet.jm.data.models.READ_MODE_LTR
import com.par9uet.jm.data.models.READ_MODE_RTL
import com.par9uet.jm.data.models.READ_MODE_VERTICAL
import com.par9uet.jm.data.models.READ_MODE_WEBTOON
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val ReaderBarColor = Color.Black.copy(alpha = 0.82f)
internal val ReaderBarContentColor = Color.White

internal fun readerModeLabel(mode: String): String = when (mode) {
    READ_MODE_LTR -> "从左到右"
    READ_MODE_RTL -> "从右到左"
    READ_MODE_VERTICAL -> "竖向翻页"
    READ_MODE_HORIZONTAL -> "连续横向"
    else -> "连续竖向"
}

private fun readerModeDescription(mode: String): String = when (mode) {
    READ_MODE_LTR -> "左右滑动翻页，适合日漫以外作品"
    READ_MODE_RTL -> "日漫习惯，从右向左翻页"
    READ_MODE_VERTICAL -> "上下滑动整页翻页"
    READ_MODE_HORIZONTAL -> "横向连续滚动，不自动分页"
    else -> "Webtoon 式纵向连续滚动"
}

private fun readerModeGridLabel(mode: String): String = when (mode) {
    READ_MODE_LTR -> "单页式（从左到右）"
    READ_MODE_RTL -> "单页式（从右到左）"
    READ_MODE_VERTICAL -> "单页式（从上到下）"
    READ_MODE_HORIZONTAL -> "条漫（横向）"
    else -> "条漫"
}

// Mihon 仓库 icons/custom-material-symbols 中的阅读模式图标（Apache-2.0）。
@DrawableRes
private fun readerModeIconRes(mode: String): Int = when (mode) {
    READ_MODE_LTR -> R.drawable.ic_reader_ltr
    READ_MODE_RTL -> R.drawable.ic_reader_rtl
    READ_MODE_VERTICAL -> R.drawable.ic_reader_vertical
    else -> R.drawable.ic_reader_webtoon
}

private fun readerModeIconRotation(mode: String): Float =
    if (mode == READ_MODE_HORIZONTAL) 90f else 0f

internal fun readerBackgroundLabel(background: String): String = when (background) {
    READER_BACKGROUND_WHITE -> "白色"
    READER_BACKGROUND_THEME -> "跟随主题"
    else -> "黑色"
}

@Composable
internal fun ReaderTopBar(
    title: String,
    subtitle: String,
    isCollected: Boolean,
    canCollect: Boolean,
    canComment: Boolean,
    canDownload: Boolean,
    onBack: () -> Unit,
    onToggleCollect: () -> Unit,
    onComment: () -> Unit,
    onDownload: () -> Unit,
    onChapterList: () -> Unit,
) {
    Surface(color = ReaderBarColor, contentColor = ReaderBarContentColor) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReaderBarIcon(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "退出阅读",
                onClick = onBack,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            ) {
                Text(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                        color = ReaderBarContentColor.copy(alpha = 0.7f),
                    )
                }
            }
            ReaderBarIcon(
                icon = if (isCollected) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                contentDescription = "收藏",
                enabled = canCollect,
                onClick = onToggleCollect,
            )
            if (canComment) {
                ReaderBarIcon(
                    icon = Icons.AutoMirrored.Outlined.Message,
                    contentDescription = "评论",
                    onClick = onComment,
                )
            }
            if (canDownload) {
                ReaderBarIcon(
                    icon = Icons.Default.Download,
                    contentDescription = "缓存",
                    onClick = onDownload,
                )
            }
            ReaderBarIcon(
                icon = Icons.Default.Menu,
                contentDescription = "章节列表",
                onClick = onChapterList,
            )
        }
    }
}

@Composable
private fun ReaderBarIcon(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(
        modifier = Modifier.size(42.dp),
        enabled = enabled,
        onClick = onClick,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
            tint = if (enabled) ReaderBarContentColor else ReaderBarContentColor.copy(alpha = 0.35f),
        )
    }
}

@Composable
internal fun ReaderBottomBar(
    currentIndex: Int,
    pageCount: Int,
    pageLabel: String,
    positionKey: Any,
    readingMode: String,
    previousChapterEnabled: Boolean,
    nextChapterEnabled: Boolean,
    zoomed: Boolean,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPageSelected: (Int) -> Unit,
    onPageScrubbing: (Int) -> Unit,
    onOpenChapters: () -> Unit,
    onOpenReadingMode: () -> Unit,
    onOpenBrightness: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetZoom: () -> Unit,
) {
    val lastIndex = (pageCount - 1).coerceAtLeast(0)
    val safeIndex = currentIndex.coerceIn(0, lastIndex)
    val hapticFeedback = LocalHapticFeedback.current
    // 切换章节时重置滑块，避免沿用上一章的拖动位置。
    var sliderValue by remember(positionKey) { mutableFloatStateOf(safeIndex.toFloat()) }
    var scrubbing by remember(positionKey) { mutableStateOf(false) }
    var lastHapticPage by remember(positionKey) { mutableIntStateOf(safeIndex) }
    // 拖动过程中不要被外部页码回写打断，松手后才重新对齐。
    LaunchedEffect(positionKey, safeIndex, pageCount) {
        if (!scrubbing) sliderValue = safeIndex.toFloat()
    }


    Surface(color = ReaderBarColor, contentColor = ReaderBarContentColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderBarIcon(
                    icon = Icons.AutoMirrored.Filled.NavigateBefore,
                    contentDescription = "上一章",
                    enabled = previousChapterEnabled,
                    onClick = onPreviousChapter,
                )
                Slider(
                    modifier = Modifier.weight(1f),
                    value = sliderValue,
                    onValueChange = { value ->
                        scrubbing = true
                        sliderValue = value
                        val page = value.roundToInt().coerceIn(0, lastIndex)
                        if (page != lastHapticPage) {
                            lastHapticPage = page
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if (page != currentIndex) onPageScrubbing(page)
                    },
                    onValueChangeFinished = {
                        val page = sliderValue.roundToInt().coerceIn(0, lastIndex)
                        scrubbing = false
                        sliderValue = page.toFloat()
                        onPageSelected(page)
                    },
                    valueRange = 0f..lastIndex.toFloat().coerceAtLeast(1f),
                    enabled = pageCount > 1,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                    ),
                )
                Text(
                    text = pageLabel,
                    modifier = Modifier.width(64.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                ReaderBarIcon(
                    icon = Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = "下一章",
                    enabled = nextChapterEnabled,
                    onClick = onNextChapter,
                )
            }
            if (zoomed) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(onClick = onResetZoom) {
                        Text("还原页面", color = ReaderBarContentColor, fontSize = 12.sp)
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            ) {
                ReaderQuickAction(
                    icon = Icons.Default.Menu,
                    label = "章节",
                    onClick = onOpenChapters,
                )
                ReaderQuickAction(
                    iconRes = readerModeIconRes(readingMode),
                    iconRotation = readerModeIconRotation(readingMode),
                    label = readerModeLabel(readingMode),
                    onClick = onOpenReadingMode,
                )
                ReaderQuickAction(
                    icon = Icons.Rounded.Brightness6,
                    label = "亮度",
                    onClick = onOpenBrightness,
                )
                ReaderQuickAction(
                    icon = Icons.Rounded.Tune,
                    label = "设置",
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun RowScope.ReaderQuickAction(
    icon: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    iconRotation: Float = 0f,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                modifier = Modifier
                    .size(21.dp)
                    .rotate(iconRotation),
                tint = ReaderBarContentColor,
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(21.dp),
                tint = ReaderBarContentColor,
            )
        }
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 10.sp,
            color = ReaderBarContentColor.copy(alpha = 0.85f),
        )
    }
}

@Composable
internal fun ReaderPageIndicator(
    modifier: Modifier = Modifier,
    currentIndex: Int,
    pageCount: Int,
) {
    if (pageCount <= 0) return
    val label = "${currentIndex.coerceIn(0, pageCount - 1) + 1} / $pageCount"
    val strokeWidth = with(LocalDensity.current) { 3.dp.toPx() }
    val textStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // 下层描边，保证任何背景上都能看清页码。
        Text(
            text = label,
            style = textStyle.copy(
                color = Color.Black,
                drawStyle = Stroke(
                    width = strokeWidth,
                    join = StrokeJoin.Round,
                    cap = StrokeCap.Round,
                ),
            ),
        )
        Text(
            text = label,
            style = textStyle,
            color = Color.White,
        )
    }
}

/** 阅读模式选择面板：独立于设置面板，选择后点击“应用”生效。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderModeSheet(
    readMode: String,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingMode by remember(readMode) { mutableStateOf(readMode) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "阅读模式",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            READ_MODE_LIST.chunked(2).forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowModes.forEach { mode ->
                        ReaderModeOption(
                            modifier = Modifier.weight(1f),
                            label = readerModeGridLabel(mode),
                            iconRes = readerModeIconRes(mode),
                            iconRotation = readerModeIconRotation(mode),
                            selected = pendingMode == mode,
                            onClick = { pendingMode = mode },
                        )
                    }
                    if (rowModes.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { pendingMode = READ_MODE_WEBTOON },
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("恢复默认")
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onApply(pendingMode)
                        onDismiss()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("应用")
                }
            }
        }
    }
}

@Composable
private fun ReaderModeOption(
    modifier: Modifier,
    label: String,
    @DrawableRes iconRes: Int,
    iconRotation: Float,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(iconRotation),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 快捷亮度滑块：贴近屏幕右侧显示，拖动即时生效。 */
@Composable
internal fun ReaderBrightnessOverlay(
    percent: Int,
    onPercentChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val panelInteractionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .fillMaxHeight(0.5f)
                .width(56.dp)
                .clickable(
                    interactionSource = panelInteractionSource,
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(28.dp),
            color = ReaderBarColor,
            contentColor = ReaderBarContentColor,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Brightness6,
                    contentDescription = "亮度",
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "$percent",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Slider(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalSlider(),
                    value = percent.toFloat(),
                    onValueChange = { onPercentChange(it.roundToInt().coerceIn(1, 100)) },
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                    ),
                )
            }
        }
    }
}

/** 把 MD3 横向 Slider 旋转成竖向：交换测量约束并让绘制区域与布局尺寸一致。 */
private fun Modifier.verticalSlider(): Modifier = this
    .graphicsLayer {
        rotationZ = 270f
        transformOrigin = TransformOrigin(0f, 0f)
    }
    .layout { measurable, constraints ->
        val placeable = measurable.measure(
            Constraints(
                minWidth = constraints.minHeight,
                maxWidth = constraints.maxHeight,
                minHeight = constraints.minWidth,
                maxHeight = constraints.maxWidth,
            )
        )
        layout(placeable.height, placeable.width) {
            placeable.place(-placeable.width, 0)
        }
    }

/** 章节之间的过渡页：显示已读完的章节与下一章名称。 */
@Composable
internal fun ChapterTransitionPage(
    finishedLabel: String,
    nextLabel: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "已读完：",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
            )
            Text(
                text = finishedLabel,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "下一章：",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
            )
            Text(
                text = nextLabel,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun ReaderTapZoneHints(
    modifier: Modifier = Modifier,
    rightToLeft: Boolean,
) {
    Row(modifier = modifier.fillMaxSize()) {
        ReaderTapZoneHint(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            icon = Icons.Default.ChevronLeft,
            label = if (rightToLeft) "下一页" else "上一页",
        )
        ReaderTapZoneHint(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            icon = Icons.Default.Menu,
            label = "菜单",
        )
        ReaderTapZoneHint(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            icon = Icons.Default.ChevronRight,
            label = if (rightToLeft) "上一页" else "下一页",
        )
    }
}

@Composable
private fun ReaderTapZoneHint(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
) {
    Box(
        modifier = modifier.background(Color.White.copy(alpha = 0.03f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(26.dp),
                tint = Color.White.copy(alpha = 0.55f),
            )
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettingsSheet(
    readMode: String,
    readerBackground: String,
    brightnessPercent: Int,
    brightnessOverridden: Boolean,
    showTapZones: Boolean,
    doubleTapZoomEnabled: Boolean,
    showPageNumber: Boolean,
    volumeKeyPageTurningEnabled: Boolean,
    onReadModeChange: (String) -> Unit,
    onBackgroundChange: (String) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onRestoreBrightness: () -> Unit,
    onShowTapZonesChange: (Boolean) -> Unit,
    onDoubleTapZoomChange: (Boolean) -> Unit,
    onShowPageNumberChange: (Boolean) -> Unit,
    onVolumeKeyPageTurningChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            PrimaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = Color.Transparent,
            ) {
                Tab(
                    selected = pagerState.currentPage == 0,
                    onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                    text = { Text("阅读模式") },
                )
                Tab(
                    selected = pagerState.currentPage == 1,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                    text = { Text("常规") },
                )
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                ) {
                    if (page == 0) {
                        ReaderSettingsSection(title = "阅读模式") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(READ_MODE_LIST) { mode ->
                                    FilterChip(
                                        selected = readMode == mode,
                                        onClick = { onReadModeChange(mode) },
                                        label = { Text(readerModeLabel(mode)) },
                                    )
                                }
                            }
                            Text(
                                text = readerModeDescription(readMode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ReaderSettingsSection(title = "背景颜色") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(READER_BACKGROUND_LIST) { background ->
                                    FilterChip(
                                        selected = readerBackground == background,
                                        onClick = { onBackgroundChange(background) },
                                        label = { Text(readerBackgroundLabel(background)) },
                                    )
                                }
                            }
                        }
                    } else {
                        ReaderSettingsSection(title = "亮度") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Brightness6,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp),
                                    value = brightnessPercent.toFloat(),
                                    onValueChange = { onBrightnessChange(it.roundToInt()) },
                                    valueRange = 1f..100f,
                                )
                                Text(
                                    text = "$brightnessPercent%",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (brightnessOverridden) "本次阅读亮度" else "跟随阅读设置",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    enabled = brightnessOverridden,
                                    onClick = onRestoreBrightness,
                                ) {
                                    Text("恢复设置")
                                }
                            }
                        }
                        ReaderSettingsSection(title = "交互") {
                            ReaderSwitchRow(
                                title = "显示点按区域",
                                checked = showTapZones,
                                onCheckedChange = onShowTapZonesChange,
                            )
                            ReaderSwitchRow(
                                title = "双击中央缩放",
                                checked = doubleTapZoomEnabled,
                                onCheckedChange = onDoubleTapZoomChange,
                            )
                            ReaderSwitchRow(
                                title = "工具栏隐藏时显示页码",
                                checked = showPageNumber,
                                onCheckedChange = onShowPageNumberChange,
                            )
                            ReaderSwitchRow(
                                title = "音量键翻页",
                                checked = volumeKeyPageTurningEnabled,
                                onCheckedChange = onVolumeKeyPageTurningChange,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderSettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun ReaderSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

internal enum class ReaderTapZone { Previous, Menu, Next }

/**
 * Mihon 风格点按区域：左侧上一页、右侧下一页、中央切换菜单。
 * 中央区域在开启双击缩放时会等待双击超时后再切换菜单。
 */
@Composable
internal fun Modifier.readerTapZones(
    rightToLeft: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMenu: () -> Unit,
    onDoubleTapCenter: ((Offset) -> Unit)? = null,
): Modifier {
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnMenu by rememberUpdatedState(onMenu)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTapCenter)
    val scope = rememberCoroutineScope()
    var pendingMenuJob by remember { mutableStateOf<Job?>(null) }
    var lastCenterTapAt by remember { mutableLongStateOf(0L) }

    return this.pointerInput(rightToLeft, currentOnDoubleTap != null) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Final,
                )
                val up = waitForUpOrCancellation(pass = PointerEventPass.Final)
                if (up == null || up.isConsumed) continue
                if ((up.position - down.position).getDistance() >= 10.dp.toPx()) continue

                val width = size.width.toFloat()
                val zone = when {
                    up.position.x < width / 3f ->
                        if (rightToLeft) ReaderTapZone.Next else ReaderTapZone.Previous
                    up.position.x > width * 2f / 3f ->
                        if (rightToLeft) ReaderTapZone.Previous else ReaderTapZone.Next
                    else -> ReaderTapZone.Menu
                }
                if (zone == ReaderTapZone.Menu && currentOnDoubleTap != null) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastCenterTapAt <= viewConfiguration.doubleTapTimeoutMillis) {
                        lastCenterTapAt = 0L
                        pendingMenuJob?.cancel()
                        pendingMenuJob = null
                        currentOnDoubleTap?.invoke(up.position)
                    } else {
                        lastCenterTapAt = now
                        pendingMenuJob?.cancel()
                        pendingMenuJob = scope.launch {
                            delay(viewConfiguration.doubleTapTimeoutMillis)
                            currentOnMenu()
                        }
                    }
                } else {
                    when (zone) {
                        ReaderTapZone.Previous -> currentOnPrevious()
                        ReaderTapZone.Next -> currentOnNext()
                        ReaderTapZone.Menu -> currentOnMenu()
                    }
                }
            }
        }
    }
}
