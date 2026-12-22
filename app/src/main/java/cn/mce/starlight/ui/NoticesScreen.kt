package cn.mce.starlight.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import cn.mce.starlight.core.MessageCenter
import cn.mce.starlight.core.runCatchingCancellable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.ThreadSummary
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/// 消息页上次打开的页签（进程内保持，v0.3.7）
private var noticeTabIndex = 0

// v0.4.11：私信列表分页缓存（进程内保持）——切走再回来不丢已加载的后续页与滚动位置
private var pmCacheItems: List<PersonalClient.PmItem> = emptyList()
private var pmCachePage = 1
private var pmCacheHasMore = true
private var pmCacheLoaded = false

/** 消息中心（v0.3.4）：提醒 + 私信两个页签；进入即标记已读（清顶部提示） */
@Composable
fun NoticesScreen(
    onMenu: () -> Unit,
    onOpenThread: (Int, String) -> Unit,
    onOpenPage: (String, String) -> Unit = { _, _ -> },
    onOpenPm: (Int, String) -> Unit = { _, _ -> },
    onOpenUser: (Int, String) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    // v0.3.7：记住上次页签 —— 从私信会话返回时不再跳回「提醒」
    var tab by remember { mutableStateOf(noticeTabIndex) } // 0 = 提醒，1 = 私信
    var noticeState by remember { mutableStateOf<PState<PersonalClient.NoticeItem>>(PState.Loading) }
    var pmState by remember {
        mutableStateOf<PState<PersonalClient.PmItem>>(
            if (pmCacheLoaded) PState.Content(pmCacheItems) else PState.Loading,
        )
    }
    // v0.4.11：提醒 / 私信各自的滚动状态（跨页面保持滚动位置）
    val noticeListState = remember { cn.mce.starlight.core.ListStateCache.get("notices") }
    val pmListState = remember { cn.mce.starlight.core.ListStateCache.get("pm_list") }
    // v0.4.8：提醒分类（全部 / 系统 / 帖子 / 用户 / 应用）+ 好友请求处理中标记
    var noticeView by remember { mutableStateOf<String?>(null) }
    var friendHandlingUrl by remember { mutableStateOf<String?>(null) }
    val friendCtx = androidx.compose.ui.platform.LocalContext.current
    // v0.4.7：私信列表分页（加载更多；v0.4.11 从进程缓存恢复）
    var pmPage by remember { mutableStateOf(pmCachePage) }
    var pmLoadingMore by remember { mutableStateOf(false) }
    var pmHasMore by remember { mutableStateOf(pmCacheHasMore) }

    suspend fun loadNotices() {
        // v0.3.10：消息提醒逐页拉取合并（每次 30 条）—— 旧实现只看第 1 页，
        // 较早的「打赏/评分」提醒会整批消失（用户反馈"部分打赏不显示"）。
        val merged = LinkedHashMap<String, PersonalClient.NoticeItem>()
        for (page in 1..4) {
            val items = runCatchingCancellable { PersonalClient.loadNotices(page, noticeView) }.getOrNull()
            if (items == null) {
                if (page == 1) {
                    noticeState = PState.Error("加载失败")
                    return
                }
                break
            }
            if (items.isEmpty()) break
            items.forEach { item ->
                // 同一提醒的去重键：内容 + 时间（时间在模板里是相对时间，只用于去重）
                val key = (item.note ?: "") + "|" + (item.time ?: "") + "|" + (item.author ?: "")
                merged.putIfAbsent(key, item)
            }
            if (items.size < 25) break
        }
        noticeState = PState.Content(merged.values.toList())
    }

    suspend fun loadPm() {
        runCatchingCancellable { PersonalClient.loadPm(1) }
            .onSuccess {
                // v0.4.1：列表先套本地已读账本，已读会话不再显示红点/角标
                val overlaid = cn.mce.starlight.core.PmReadStore.overlay(it)
                pmState = PState.Content(overlaid)
                // v0.4.11：重拉第一页后分页游标复位
                pmPage = 1
                pmHasMore = it.isNotEmpty()
                // v0.3.7：列表就是未读真源 —— 拉到什么就写回 MessageCenter，
                // 页签角标与列表行不再出现「列表读完了、角标还挂着 (2)」的错位
                MessageCenter.applyPmItems(overlaid)
            }
            .onFailure { pmState = PState.Error(cn.mce.starlight.core.UiError.friendly(it)) }
    }

    suspend fun loadMorePm() {
        pmLoadingMore = true
        val next = pmPage + 1
        val more = runCatchingCancellable { PersonalClient.loadPm(next) }.getOrDefault(emptyList())
        val cur = (pmState as? PState.Content)?.items.orEmpty()
        val seen = cur.mapTo(HashSet()) { it.touid }
        val merged = cur + more.filterNot { it.touid in seen }
        if (merged.size > cur.size) {
            pmState = PState.Content(cn.mce.starlight.core.PmReadStore.overlay(merged))
            pmPage = next
        } else {
            pmHasMore = false
        }
        pmLoadingMore = false
    }

    // 进入消息页 / 切到私信页签：只清顶部提示（私信角标交给列表真值，避免出现「角标 0 但列表还有红点」）
    LaunchedEffect(tab) {
        if (tab == 1) MessageCenter.dismissBanner()
    }

    LaunchedEffect(Unit) {
        loadNotices()
        // v0.4.11：私信列表有缓存且停在较深位置时直接复用，不再重拉第 1 页（在顶部则照常刷新）
        if (!pmCacheLoaded || pmListState.firstVisibleItemIndex <= 1) {
            loadPm()
        }
        MessageCenter.markAllSeen()
    }

    // v0.4.11：把私信分页写回进程缓存（用 key 读取状态，分页/已读变化时一定会触发）
    LaunchedEffect(pmState, pmPage, pmHasMore) {
        (pmState as? PState.Content)?.let { s ->
            pmCacheItems = s.items
            pmCacheLoaded = true
        }
        pmCachePage = pmPage
        pmCacheHasMore = pmHasMore
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding() + 56.dp, start = 14.dp, end = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    0 to ("提醒" + if (MessageCenter.unreadNotices > 0) " (${MessageCenter.unreadNotices})" else ""),
                    1 to ("私信" + if (MessageCenter.unreadPm > 0) " (${MessageCenter.unreadPm})" else ""),
                ).forEach { (value, label) ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (tab == value) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (tab == value) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .clickable { tab = value; noticeTabIndex = value }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // v0.4.14：删除原「全部标为已读」小字，改由顶栏在有未读时显示（见顶部 ImmersiveTopBar.actions）

            if (tab == 0) {
                when (val s = noticeState) {
                    is PState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    is PState.Error -> ErrorBlock(s.message) { scope.launch { noticeState = PState.Loading; loadNotices() } }
                    is PState.Content -> LazyColumn(
                        // v0.4.11：进入帖子/用户再回来保持滚动位置
                        state = noticeListState,
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
                    ) {
                        if (s.items.isEmpty()) { item { EmptyHint("暂无提醒") } }
                        items(s.items.size, key = { i -> "n-${s.items[i].tid ?: -1}-$i" }) { i ->
                            val item = s.items[i]
                            NoticeRow(
                                avatar = item.avatar,
                                title = item.author ?: "通知",
                                time = item.time,
                                text = item.note,
                                unread = false,
                            ) {
                                val t = item.tid
                                val u = item.uid
                                if (t != null) {
                                    onOpenThread(t, item.note?.take(20) ?: "消息")
                                } else if (u != null) {
                                    onOpenUser(u, item.author ?: "用户")
                                }
                            }
                            HorizontalDivider(Modifier.padding(start = 68.dp))
                        }
                    }
                }
            } else {
                when (val s = pmState) {
                    is PState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    is PState.Error -> ErrorBlock(s.message) { scope.launch { pmState = PState.Loading; loadPm() } }
                    is PState.Content -> LazyColumn(
                        // v0.4.11：进入私信再回来保持滚动位置
                        state = pmListState,
                        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
                    ) {
                        if (s.items.isEmpty()) { item { EmptyHint("暂无私信") } }
                        // v0.4.7：私信分页（加载更多）
                        if (s.items.isNotEmpty() && pmHasMore) {
                            item {
                                TextButton(
                                    enabled = !pmLoadingMore,
                                    onClick = { scope.launch { loadMorePm() } },
                                ) { Text(if (pmLoadingMore) "加载中…" else "加载更多私信") }
                            }
                        }
                        items(s.items.size, key = { i -> "p-${s.items[i].touid}" }) { i ->
                            val item = s.items[i]
                            NoticeRow(
                                avatar = item.avatar,
                                title = item.title,
                                time = item.time,
                                text = item.preview,
                                unread = item.unread > 0,
                            ) {
                                // v0.3.7：论坛侧读完私信仍返回未读 → 客户端自己记录「这个会话我已看过」，
                                // 返回列表后重拉时该会话红点/角标清零；对方再来新消息签名变化会重新标未读
                                cn.mce.starlight.core.PmReadStore.markRead(
                                    item.touid,
                                    cn.mce.starlight.core.PmReadStore.signature(item),
                                )
                                // v0.4.1：点开会话立即把该会话从未读里扣掉（不必等返回列表重拉）
                                cn.mce.starlight.core.MessageCenter.applyPmItems(
                                    cn.mce.starlight.core.PmReadStore.overlay(s.items),
                                )
                                onOpenPm(item.touid, item.title.ifBlank { "私信" })
                            }
                            HorizontalDivider(Modifier.padding(start = 68.dp))
                        }
                    }
                }
            }
        }

        ImmersiveTopBar(
            title = "消息提醒",
            modifier = Modifier.align(Alignment.TopStart),
            onMenu = onMenu,
            actions = {
                // v0.4.14：仅当前页签有未读时出现「全部已读」，避免常驻占位
                if (tab == 1 && MessageCenter.unreadPm > 0) {
                    TextButton(onClick = {
                        scope.launch {
                            runCatchingCancellable { PersonalClient.loadPm(1) }
                                .onSuccess { items ->
                                    cn.mce.starlight.core.PmReadStore.markAllRead(items)
                                    val effective = cn.mce.starlight.core.PmReadStore.overlay(items)
                                    pmState = PState.Content(effective)
                                    MessageCenter.applyPmItems(effective)
                                    MessageCenter.dismissBanner()
                                }
                                .onFailure { }
                        }
                    }) { Text("全部已读") }
                }
            },
        )
    }
}

@Composable
private fun NoticeRow(
    avatar: String?,
    title: String,
    time: String?,
    text: String?,
    unread: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // v0.3.7：未读红点原来画在「已 clip(CircleShape) 的头像 Box」内部，会被圆形裁剪吃掉，
        // 表现为「页签角标有未读、列表却像全已读」。改成外层 Box 承载头像 + 红点，红点不再被裁。
        Box(Modifier.size(40.dp)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                avatar?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (unread) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                )
                Spacer(Modifier.width(8.dp))
                time?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            text?.let {
                Spacer(Modifier.height(4.dp))
                // v0.4.14：站点提示文本末尾带「查看」纯文本，去掉后改用行尾箭头表达可点
                val shown = it.trim().removeSuffix("查看").trim()
                Text(
                    shown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp),
        )
    }
}
