@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.mce.starlight.ui

import cn.mce.starlight.core.runCatchingCancellable

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.SearchClient
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * v0.4.11：搜索会话记忆（进程内）。
 * 单页渲染架构下，从搜索结果进入帖子/用户页后 SearchScreen 会被销毁重建；
 * 之前只缓存了列表滚动位置，查询词与结果全部丢失（返回后是空白搜索页）。
 * 这里把查询与结果状态留在进程内存里，返回时原样恢复。
 */
private object SearchMemory {
    var mode = "thread"
    var keyword = ""
    var error: String? = null
    var notice: String? = null
    var threads: List<SearchClient.Hit> = emptyList()
    var searchPage = 1
    var users: List<SearchClient.UserHit> = emptyList()
    var showAdvanced = false
    var author = ""
    var boardIndex = -1
    var daysIndex = 0
    var orderIndex = 0
    var resultFilter = ""
}

/** 搜索：帖子 / 用户 + 高级搜索（作者、版块、时间、排序） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onMenu: () -> Unit,
    onOpenThread: (Int, String) -> Unit,
    onOpenUser: (String, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resultsState = remember { cn.mce.starlight.core.ListStateCache.get("search_results") }

    var mode by remember { mutableStateOf(SearchMemory.mode) }   // thread | user
    var keyword by remember { mutableStateOf(SearchMemory.keyword) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(SearchMemory.error) }
    // 空结果用中性提示（旧实现塞进 error → 红色报错色，把"没搜到"显示成"出错了"）
    var notice by remember { mutableStateOf(SearchMemory.notice) }
    var threads by remember { mutableStateOf(SearchMemory.threads) }
    // v0.4.7：搜索结果分页（加载更多）
    var searchPage by remember { mutableStateOf(SearchMemory.searchPage) }
    var loadingMore by remember { mutableStateOf(false) }
    // v0.4.7：搜索结果下拉刷新
    var pullRefreshing by remember { mutableStateOf(false) }
    var users by remember { mutableStateOf(SearchMemory.users) }

    // advanced
    var showAdvanced by remember { mutableStateOf(SearchMemory.showAdvanced) }
    var author by remember { mutableStateOf(SearchMemory.author) }
    var boardIndex by remember { mutableStateOf(SearchMemory.boardIndex) }
    var boardExpanded by remember { mutableStateOf(false) }
    var daysIndex by remember { mutableStateOf(SearchMemory.daysIndex) }
    var daysExpanded by remember { mutableStateOf(false) }
    var orderIndex by remember { mutableStateOf(SearchMemory.orderIndex) }
    var orderExpanded by remember { mutableStateOf(false) }
    // v0.4.8：结果内筛选（在已加载结果里按关键词再筛）
    var resultFilter by remember { mutableStateOf(SearchMemory.resultFilter) }

    // v0.4.11：状态变化写回进程记忆，离开页面再回来可恢复查询与结果
    SideEffect {
        SearchMemory.mode = mode
        SearchMemory.keyword = keyword
        SearchMemory.error = error
        SearchMemory.notice = notice
        SearchMemory.threads = threads
        SearchMemory.searchPage = searchPage
        SearchMemory.users = users
        SearchMemory.showAdvanced = showAdvanced
        SearchMemory.author = author
        SearchMemory.boardIndex = boardIndex
        SearchMemory.daysIndex = daysIndex
        SearchMemory.orderIndex = orderIndex
        SearchMemory.resultFilter = resultFilter
    }

    val dayOptions = listOf(null to "不限时间", 7 to "最近 7 天", 30 to "最近 30 天", 365 to "最近一年")
    val orderOptions = listOf("lastpost" to "按回复时间", "dateline" to "按发表时间", "replies" to "按回复数")

    fun doSearch() {
        cn.mce.starlight.core.SearchHistory.add(keyword.trim())
        loading = true
        error = null
        notice = null
        threads = emptyList()
        users = emptyList()
        scope.launch {
            // v0.4.11：新的一次搜索回到结果顶部（从帖子返回时不会触发 doSearch，位置保持）
            runCatchingCancellable { resultsState.requestScrollToItem(0) }
            runCatchingCancellable {
                if (mode == "user") {
                    users = SearchClient.searchUsers(keyword.trim())
                    if (users.isEmpty()) notice = "没有找到相关用户"
                } else {
                    val adv = !showAdvanced && author.isBlank() && boardIndex < 0 && daysIndex == 0
                    threads = if (adv) {
                        SearchClient.searchThreads(keyword.trim())
                    } else {
                        SearchClient.advancedSearch(
                            SearchClient.Advanced(
                                keyword = keyword.trim(),
                                author = author.trim(),
                                fid = if (boardIndex >= 0) Boards.all[boardIndex].fid else null,
                                days = dayOptions[daysIndex].first,
                                orderBy = orderOptions[orderIndex].first,
                            ),
                        )
                    }
                    if (threads.isEmpty()) notice = "没有找到相关帖子"
                }
            }.onFailure {
                val raw = it.message ?: "搜索失败"
                error = if (mode == "user" && (raw.contains("503") || raw.contains("模板"))) {
                    "论坛用户搜索页暂时不可用（服务端模板缺失），已尝试兼容模式仍失败，请稍后再试或先搜帖子"
                } else {
                    raw
                }
            }
            loading = false
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = clampTopInset(topInset) + 60.dp),
        ) {
            // mode tabs
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("thread" to "搜帖子", "user" to "搜用户").forEach { (value, label) ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (mode == value) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (mode == value) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .clickable {
                                mode = value
                                threads = emptyList()
                                users = emptyList()
                                error = null
                                resultsState.requestScrollToItem(0)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (mode == "thread") {
                    Text(
                        text = if (showAdvanced) "收起高级" else "高级搜索",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }

            // v0.4.4：搜索历史（输入为空时显示，点一下直接再搜）
            if (keyword.isBlank()) {
                // v0.4.7：搜索历史支持单条删除 + 清空
                var hist by remember { mutableStateOf(cn.mce.starlight.core.SearchHistory.items()) }
                if (hist.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        hist.forEach { h ->
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    h,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier
                                        .clickable { keyword = h; doSearch() }
                                        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                )
                                // v0.4.13：× 独立成 28dp 触控块并拉开间距，避免点删除时误触搜索
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            cn.mce.starlight.core.SearchHistory.remove(h)
                                            hist = cn.mce.starlight.core.SearchHistory.items()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "×",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Text(
                            "清空",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { cn.mce.starlight.core.SearchHistory.clear() }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // query + button
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text(if (mode == "user") "用户名/UID" else "关键词（匹配标题与正文）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(enabled = !loading, onClick = { doSearch() }) {
                    Icon(Icons.Filled.Search, contentDescription = "搜索")
                }
            }

            // advanced panel
            if (showAdvanced && mode == "thread") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("作者（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    ExposedDropdownMenuBox(
                        expanded = boardExpanded,
                        onExpandedChange = { boardExpanded = !boardExpanded },
                    ) {
                        OutlinedTextField(
                            value = if (boardIndex >= 0) Boards.all[boardIndex].name else "全部版块",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("版块") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = boardExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth(),
                        )
                        ExposedDropdownMenu(
                            expanded = boardExpanded,
                            onDismissRequest = { boardExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部版块") },
                                onClick = { boardIndex = -1; boardExpanded = false },
                            )
                            Boards.all.forEachIndexed { index, board ->
                                DropdownMenuItem(
                                    text = { Text(board.name) },
                                    onClick = { boardIndex = index; boardExpanded = false },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExposedDropdownMenuBox(
                            expanded = daysExpanded,
                            onExpandedChange = { daysExpanded = !daysExpanded },
                            modifier = Modifier.weight(1f),
                        ) {
                            OutlinedTextField(
                                value = dayOptions[daysIndex].second,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("时间") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = daysExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(
                                expanded = daysExpanded,
                                onDismissRequest = { daysExpanded = false },
                            ) {
                                dayOptions.forEachIndexed { index, option ->
                                    DropdownMenuItem(
                                        text = { Text(option.second) },
                                        onClick = { daysIndex = index; daysExpanded = false },
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = orderExpanded,
                            onExpandedChange = { orderExpanded = !orderExpanded },
                            modifier = Modifier.weight(1f),
                        ) {
                            OutlinedTextField(
                                value = orderOptions[orderIndex].second,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("排序") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = orderExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(
                                expanded = orderExpanded,
                                onDismissRequest = { orderExpanded = false },
                            ) {
                                orderOptions.forEachIndexed { index, option ->
                                    DropdownMenuItem(
                                        text = { Text(option.second) },
                                        onClick = { orderIndex = index; orderExpanded = false },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (loading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            } else if (keyword.isBlank() && threads.isEmpty() && users.isEmpty() && error == null) {
                // v0.4.13：空状态不再是一整片纯黑，给图标 + 引导 + 推荐词
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (mode == "user") "输入用户名或 UID，找星宝" else "输入关键词，搜索帖子和用户",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("签到", "龙盾局", "活动").forEach { kw ->
                            Text(
                                kw,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        keyword = kw
                                        doSearch()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            } else {
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                notice?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                    isRefreshing = pullRefreshing,
                    onRefresh = {
                        pullRefreshing = true
                        scope.launch {
                            doSearch()
                            pullRefreshing = false
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                LazyColumn(
                    // v0.4.7：记住搜索结果滚动位置（v0.4.11：新建搜索时回顶）
                    state = resultsState,
                    contentPadding = PaddingValues(bottom = 120.dp),
                ) {
                if (mode == "thread") {
                    // v0.4.8：结果内筛选 + 排序切换（排序会按服务端重新搜索）
                    if (threads.isNotEmpty()) {
                        item {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                OutlinedTextField(
                                    value = resultFilter,
                                    onValueChange = { resultFilter = it },
                                    placeholder = { Text("在结果中筛选标题…") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    orderOptions.forEachIndexed { idx, (_, label) ->
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (orderIndex == idx) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (orderIndex == idx) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant,
                                                )
                                                .clickable {
                                                    if (orderIndex != idx) { orderIndex = idx; doSearch() }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    val shownCount = if (resultFilter.isBlank()) threads.size else threads.count { it.title.contains(resultFilter, true) }
                                    Text("共 $shownCount 条", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    val shownThreads = if (resultFilter.isBlank()) threads else threads.filter { it.title.contains(resultFilter, true) }
                    items(shownThreads, key = { it.tid }) { hit ->
                            // v0.4.7：搜索结果改成卡片式（与首页信息流一致）
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .clickable { onOpenThread(hit.tid, hit.title) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    hit.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    // v0.4.7：加载更多搜索结果
                    if (threads.isNotEmpty()) {
                        item {
                            TextButton(
                                enabled = !loadingMore,
                                onClick = {
                                    loadingMore = true
                                    scope.launch {
                                        val next = searchPage + 1
                                        val more = runCatchingCancellable {
                                            if (!showAdvanced && author.isBlank() && boardIndex < 0 && daysIndex == 0) {
                                                cn.mce.starlight.data.SearchClient.searchThreads(keyword.trim(), next)
                                            } else {
                                                cn.mce.starlight.data.SearchClient.advancedSearch(
                                                    cn.mce.starlight.data.SearchClient.Advanced(
                                                        keyword = keyword.trim(),
                                                        author = author.trim(),
                                                        fid = if (boardIndex >= 0) Boards.all.getOrNull(boardIndex)?.fid else null,
                                                        days = if (daysIndex > 0) dayOptions.getOrNull(daysIndex)?.first else null,
                                                        orderBy = orderOptions.getOrNull(orderIndex)?.first ?: "lastpost",
                                                    ),
                                                    next,
                                                )
                                            }
                                        }.getOrDefault(emptyList())
                                        if (more.isNotEmpty()) {
                                            val seen = threads.mapTo(HashSet()) { it.tid }
                                            threads = threads + more.filterNot { it.tid in seen }
                                            searchPage = next
                                        } else {
                                            notice = "没有更多结果了"
                                        }
                                        loadingMore = false
                                    }
                                },
                            ) { Text(if (loadingMore) "加载中…" else "加载更多") }
                        }
                    }
                    } else {
                        items(users, key = { it.uid }) { user ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenUser(
                                            "https://mce.msi.cn/home.php?mod=space&uid=${user.uid}",
                                            user.name,
                                        )
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    user.avatarUrl?.let {
                                        AsyncImage(
                                            model = it,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        user.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "UID ${user.uid}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider()
                        }
                    }
                }
                }
            }
        }

        ImmersiveTopBar(title = "搜索", modifier = Modifier.align(Alignment.TopStart), onMenu = onMenu)
    }
}
