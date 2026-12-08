package com.par9uet.jm.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.PREVIOUS_RELEASE_COMIC_API_DOMAINS
import com.par9uet.jm.network.ComicApiEndpointTestResult
import com.par9uet.jm.network.ComicApiEndpointTester
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.ui.components.CommonScaffold
import kotlinx.coroutines.launch
import org.koin.compose.getKoin

@Composable
fun ComicApiSettingScreen(
    localSettingManager: LocalSettingManager = getKoin().get(),
    endpointTester: ComicApiEndpointTester = getKoin().get(),
) {
    val setting by localSettingManager.localSettingState.collectAsState()
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<ComicApiEndpointTestResult>>(emptyList()) }
    val domains = remember(setting.apiList, setting.api) {
        (setting.apiList + setting.api + PREVIOUS_RELEASE_COMIC_API_DOMAINS)
            .map { it.trim().removeSuffix("/") }
            .filter(String::isNotBlank)
            .distinct()
    }
    val resultByDomain = remember(results) { results.associateBy { it.domain } }
    val manualSelection = remember(setting.apiManualSelectedDomains, setting.api) {
        setting.apiManualSelectedDomains.ifEmpty { listOf(setting.api) }.toSet()
    }
    val workingCount = results.count { it.available }

    CommonScaffold(title = "内置 API 地址") {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = if (setting.apiAutoRoutingEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = MaterialTheme.shapes.large,
                            color = if (setting.apiAutoRoutingEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (setting.apiAutoRoutingEnabled) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Api,
                                contentDescription = null,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                if (setting.apiAutoRoutingEnabled) "自动分流已开启" else "手动选择线路",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (setting.apiAutoRoutingEnabled) {
                                    "优先使用已验证的线路，故障时自动切换"
                                } else {
                                    "仅在你勾选的地址中进行故障切换"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "当前优先 · ${setting.api.removePrefix("https://").removePrefix("http://")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动分流", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (setting.apiAutoRoutingEnabled) {
                                        "自动按可用性与延迟选择，失败时切换线路"
                                    } else {
                                        "关闭后可以手动多选候选线路"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = setting.apiAutoRoutingEnabled,
                                enabled = !testing,
                                onCheckedChange = localSettingManager::updateApiAutoRoutingEnabled,
                            )
                        }

                        FilledTonalButton(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !testing,
                            onClick = {
                                testing = true
                                results = emptyList()
                                scope.launch {
                                    try {
                                        val checked = endpointTester.test(domains)
                                        results = checked
                                        val available = checked.filter { it.available }.map { it.domain }
                                        val unavailable = checked.filterNot { it.available }.map { it.domain }
                                        localSettingManager.updateApiAutoCheckResults(
                                            availableDomains = available,
                                            unavailableDomains = unavailable,
                                            preferredDomain = if (setting.apiAutoRoutingEnabled) {
                                                available.firstOrNull()
                                            } else {
                                                null
                                            },
                                        )
                                    } finally {
                                        testing = false
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        ) {
                            if (testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text("正在测速与检查…", modifier = Modifier.padding(start = 10.dp))
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Text("测速并检查全部线路", modifier = Modifier.padding(start = 8.dp))
                            }
                        }

                        if (results.isNotEmpty()) {
                            RouteHealthSummary(
                                availableCount = workingCount,
                                totalCount = results.size,
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("线路列表", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (setting.apiAutoRoutingEnabled) {
                            "自动模式不可手动选择；可用线路按延迟排序，不可用线路置底。"
                        } else {
                            "点选多条线路作为候选，至少保留一条。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val unavailable = setting.apiAutoUnavailableDomains.toSet()
            val displayDomains = if (results.isNotEmpty()) {
                results.map { it.domain }
            } else {
                (setting.apiAutoRouteOrder + domains.filterNot { it in unavailable } + domains)
                    .filter { it in domains }
                    .distinct()
            }
            items(displayDomains, key = { it }) { domain ->
                val result = resultByDomain[domain]
                val selectable = !setting.apiAutoRoutingEnabled && !testing
                val selected = if (setting.apiAutoRoutingEnabled) {
                    domain == setting.api
                } else {
                    domain in manualSelection
                }
                ApiDomainRow(
                    domain = domain,
                    selected = selected,
                    selectable = selectable,
                    autoMode = setting.apiAutoRoutingEnabled,
                    result = result,
                    onClick = {
                        val updated = if (domain in manualSelection) {
                            manualSelection - domain
                        } else {
                            manualSelection + domain
                        }
                        if (updated.isNotEmpty()) {
                            localSettingManager.updateApiManualSelectedDomains(updated.toList())
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RouteHealthSummary(
    availableCount: Int,
    totalCount: Int,
) {
    val allHealthy = availableCount == totalCount && totalCount > 0
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (allHealthy) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                if (availableCount > 0) Icons.Rounded.Check else Icons.Rounded.Refresh,
                contentDescription = null,
                tint = if (allHealthy) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (availableCount == 0) {
                    "未检测到可用线路"
                } else {
                    "检查完成 · $availableCount / $totalCount 条线路可用"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (allHealthy) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun ApiDomainRow(
    domain: String,
    selected: Boolean,
    selectable: Boolean,
    autoMode: Boolean,
    result: ComicApiEndpointTestResult?,
    onClick: () -> Unit,
) {
    val stateColor = when {
        result?.available == true -> MaterialTheme.colorScheme.tertiary
        result?.available == false -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = selectable, onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = MaterialTheme.shapes.large,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Icon(
                    if (selected) Icons.Rounded.Check else Icons.Rounded.Api,
                    contentDescription = if (selected) "当前首选线路" else null,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    domain.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sublabel = when {
                    autoMode && selected -> "当前优先线路"
                    autoMode && result?.available == true -> "自动候选"
                    autoMode && result?.available == false -> "自动模式暂不选用"
                    selectable && selected -> "已加入手动候选"
                    selectable -> "点按加入候选"
                    else -> "后台启动时会检查线路可用性"
                }
                Text(
                    sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (result != null) {
                    Text(
                        text = when {
                            result.available && result.latencyMs != null -> "可用 · ${result.latencyMs} ms"
                            result.available -> "可用"
                            else -> "不可用 · ${result.detail}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = stateColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selectable) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            }
        }
    }
}
