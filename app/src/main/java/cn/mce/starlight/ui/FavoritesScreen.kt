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

/** 我的收藏 */
@Composable
fun FavoritesScreen(
    onMenu: () -> Unit,
    onOpenThread: (Int, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<PState<PersonalClient.FavoriteItem>>(PState.Loading) }
    // v0.4.8：取消收藏（每行可删，服务端 + 本地备注一起清）
    var busyTid by remember { mutableStateOf<Int?>(null) }
    val favCtx = androidx.compose.ui.platform.LocalContext.current
    // v0.4.9：收藏帖更新提醒（打开列表时后台比对前 3 条）
    var favUpdates by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }

    suspend fun load() {
        runCatchingCancellable { PersonalClient.loadFavorites(1) }
            .onSuccess { page ->
                state = PState.Content(page)
                // v0.4.9：后台比对前 3 条收藏的回复数（减少打开收藏页时的后台请求量）
                scope.launch {
                    val found = mutableMapOf<Int, Int>()
                    page.take(3).forEach { item ->
                        val n = runCatchingCancellable {
                            cn.mce.starlight.data.ThreadStatsClient.replyCount(item.tid)
                        }.getOrNull() ?: return@forEach
                        val prev = cn.mce.starlight.core.FavUpdateStore.repliesOf(item.tid)
                        if (prev == null) {
                            cn.mce.starlight.core.FavUpdateStore.markSeen(item.tid, n)
                        } else if (n > prev) {
                            found[item.tid] = n
                        }
                    }
                    favUpdates = found
                }
            }
            .onFailure { state = PState.Error(cn.mce.starlight.core.UiError.friendly(it)) }
    }
        LaunchedEffect(Unit) {
            load()
            // v0.4.7：收藏列表打开后，后台缓存前几个帖子正文（断网可读）
            val items = (state as? PState.Content)?.items.orEmpty().take(6)
            val repo = cn.mce.starlight.data.HttpForumRepository()
            items.forEach { item ->
                runCatchingCancellable {
                    repo.cacheThreadHtml(
                        item.tid, 1,
                        cn.mce.starlight.data.Net.BASE + "/forum.php?mod=viewthread&tid=" + item.tid,
                    )
                }
            }
        }

    Box(Modifier.fillMaxSize()) {
        when (val s = state) {
            is PState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is PState.Error -> ErrorBlock(s.message) { scope.launch { state = PState.Loading; load() } }
            is PState.Content -> LazyColumn(
                // v0.4.11：进入帖子再回来保持滚动位置
                state = remember { cn.mce.starlight.core.ListStateCache.get("favorites") },
                contentPadding = PaddingValues(top = topPadding() + 64.dp, bottom = 100.dp),
            ) {
                if (s.items.isEmpty()) { item { EmptyHint("还没有收藏的帖子") } }
                items(s.items.size, key = { i -> s.items[i].tid }) { i ->
                    val item = s.items[i]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                    cn.mce.starlight.core.FavState.set(item.tid, true)
                                    favUpdates[item.tid]?.let { n ->
                                        cn.mce.starlight.core.FavUpdateStore.markSeen(item.tid, n)
                                        favUpdates = favUpdates - item.tid
                                    }
                                    onOpenThread(item.tid, item.title)
                                }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        item.forumName?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        favUpdates[item.tid]?.let { n ->
                            Text(
                                "有新回复 · $n",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                        // v0.4.7：叠加本地收藏分组/备注
                        cn.mce.starlight.core.PostFavoriteStore.items()
                            .firstOrNull { it.tid == item.tid }
                            ?.let { fav ->
                                val tag = "★ " + fav.group + if (fav.note.isNotBlank()) (" · " + fav.note) else ""
                                Text(
                                    tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                    TextButton(
                        enabled = busyTid != item.tid,
                        onClick = {
                            scope.launch {
                                busyTid = item.tid
                                val r = cn.mce.starlight.data.PostActions.unfavorite(item.tid)
                                android.widget.Toast.makeText(
                                    favCtx, r.message ?: "已取消收藏", android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                if (r.ok) {
                                    cn.mce.starlight.core.FavState.set(item.tid, false)
                                    cn.mce.starlight.core.PostFavoriteStore.remove(item.tid)
                                    state = PState.Content(s.items.filterNot { it.tid == item.tid })
                                }
                                busyTid = null
                            }
                        },
                    ) {
                        Text(
                            if (busyTid == item.tid) "取消中…" else "取消收藏",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
        ImmersiveTopBar(title = "我的收藏", modifier = Modifier.align(Alignment.TopStart), onMenu = onMenu)
    }
}

/// 消息页上次打开的页签（进程内保持，v0.3.7）
private var noticeTabIndex = 0

// v0.4.11：私信列表分页缓存（进程内保持）——切走再回来不丢已加载的后续页与滚动位置
private var pmCacheItems: List<PersonalClient.PmItem> = emptyList()
private var pmCachePage = 1
private var pmCacheHasMore = true
private var pmCacheLoaded = false

