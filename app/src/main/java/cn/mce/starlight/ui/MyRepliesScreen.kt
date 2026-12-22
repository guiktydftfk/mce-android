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

/** 我的回复 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MyRepliesScreen(
    onMenu: () -> Unit,
    onOpenThread: (Int, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var state by remember { mutableStateOf<PState<PersonalClient.ReplyItem>>(PState.Loading) }
    var refreshing by remember { mutableStateOf(false) }
    var loadGen by remember { mutableStateOf(0) }
    var currentPage by remember { mutableStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    // v0.4.25：刚发出的回复先在本地显示“刚刚”，服务端索引后由 remaining() 清除
    var pendingReplies by remember { mutableStateOf<List<PersonalClient.ReplyItem>>(emptyList()) }

    suspend fun load(showLoading: Boolean = true) {
        val gen = ++loadGen
        if (showLoading) state = PState.Loading
        val result = runCatchingCancellable { PersonalClient.loadMyRepliesPage(1) }
        if (gen != loadGen) return
        result
            .onSuccess {
                state = PState.Content(it.items)
                currentPage = 1
                hasMore = it.hasMore
                pendingReplies = cn.mce.starlight.data.PendingMyReplies.remaining(it.items)
            }
            .onFailure { e ->
                if (!showLoading && state is PState.Content) {
                    // v0.4.21：下拉刷新失败时保留旧列表，给个提示
                    android.widget.Toast.makeText(
                        ctx,
                        "刷新失败：" + cn.mce.starlight.core.UiError.friendly(e),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    state = PState.Error(cn.mce.starlight.core.UiError.friendly(e))
                }
            }
    }

    suspend fun loadMore() {
        if (loadingMore || !hasMore) return
        val gen = loadGen
        val next = currentPage + 1
        loadingMore = true
        val result = runCatchingCancellable { PersonalClient.loadMyRepliesPage(next) }
        if (gen != loadGen) {
            loadingMore = false
            return
        }
        result
            .onSuccess { page ->
                val current = (state as? PState.Content)?.items.orEmpty()
                val merged = PersonalClient.mergeReplyPages(current, page.items)
                state = PState.Content(merged)
                pendingReplies = cn.mce.starlight.data.PendingMyReplies.remaining(merged)
                currentPage = next
                hasMore = page.hasMore && page.items.isNotEmpty()
            }
            .onFailure { e ->
                android.widget.Toast.makeText(
                    ctx,
                    "加载更多失败：" + cn.mce.starlight.core.UiError.friendly(e),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        loadingMore = false
    }
    LaunchedEffect(Unit) { load() }
    val pendingTids = pendingReplies.mapTo(HashSet()) { it.tid }
    val displayItems = pendingReplies +
        ((state as? PState.Content)?.items.orEmpty().filterNot { it.tid in pendingTids })
    Box(Modifier.fillMaxSize()) {
        // v0.4.21：支持下拉刷新（按最新回复 pid 倒序，见 PersonalClient.parseMyReplies）
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!refreshing) {
                    refreshing = true
                    scope.launch {
                        load(showLoading = false)
                        refreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val s = state) {
            is PState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is PState.Error -> ErrorBlock(s.message) { scope.launch { state = PState.Loading; load() } }
            is PState.Content -> LazyColumn(
                // v0.4.11：进入帖子再回来保持滚动位置
                state = remember { cn.mce.starlight.core.ListStateCache.get("my_replies") },
                contentPadding = PaddingValues(top = topPadding() + 64.dp, bottom = 100.dp, start = 14.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (displayItems.isEmpty()) { item { EmptyHint("还没有回复过帖子") } }
                items(displayItems.size, key = { i -> "${displayItems[i].tid}-$i" }) { i ->
                    val item = displayItems[i]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                    cn.mce.starlight.core.FavState.set(item.tid, true)
                                    onOpenThread(item.tid, item.title)
                                }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.content.isNotBlank()) {
                            Text(item.content, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                                overflow = TextOverflow.Ellipsis)
                        }
                        // v0.4.1：补全信息 —— 版块 + 回复时间
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item.forum?.let { forum ->
                                Text(
                                    forum,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            item.time?.let {
                                Text(
                                    "回复于 " + it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (s.items.isNotEmpty() && hasMore) {
                    item(key = "my_replies_more") {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loadingMore) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = { scope.launch { loadMore() } }) {
                                    Text("加载更多")
                                }
                            }
                        }
                    }
                } else if (s.items.isNotEmpty() && currentPage > 1) {
                    item(key = "my_replies_end") {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "没有更多了",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            }
        }
        ImmersiveTopBar(title = "我的回复", modifier = Modifier.align(Alignment.TopStart), onMenu = onMenu)
    }
}

