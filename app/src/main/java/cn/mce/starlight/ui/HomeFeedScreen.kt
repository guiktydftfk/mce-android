package cn.mce.starlight.ui

import cn.mce.starlight.core.runCatchingCancellable

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import cn.mce.starlight.core.SettingsStore
import cn.mce.starlight.data.HttpForumRepository
import cn.mce.starlight.data.ThreadSummary

/** 导读分类（对应 forum.php?mod=guide&view=xxx） */
private val GUIDE_TABS = listOf(
    "newthread" to "最新",
    "hot" to "热帖",
    "digest" to "精华",
    "sofa" to "最新回复",
)

/**
 * 首页动态流（借鉴鸿蒙版设计）：
 * 卡片式布局 —— 头像/作者 + 版块标签 + 时间、标题、摘要、大图、分类与回复数。
 *
 * v0.3.3 批 5：列表状态/刷新/加载更多/空态统一由 [PagedThreadList] 承担；
 * 换导读分类时列表与滚动位置一起重置；去掉重复的顶部 LinearProgressIndicator。
 */
@Composable
fun HomeFeedScreen(
    onMenu: () -> Unit,
    reloadKey: Int = 0,
    onOpenThread: (ThreadSummary) -> Unit,
    /** v0.4.1：从帖子返回时回到顶部 */
    scrollToTopKey: Int = 0,
    /** v0.4.1：首页各导读 tab 的滚动状态（由 MceApp 持有，从帖子返回时保持位置） */
    listStates: MutableMap<String, androidx.compose.foundation.lazy.LazyListState>? = null,
    /** v0.4.11：当前导读 tab 由上层持有——去「我的」再回来不会被重置回「最新」 */
    view: String = "newthread",
    onViewChange: (String) -> Unit = {},
) {
    val repo = remember { HttpForumRepository() }
    // v0.4.1：每个导读 tab 独立滚动状态；从帖子返回时同一 tab 复用原状态（不再回顶）
    val listState: androidx.compose.foundation.lazy.LazyListState? =
        if (listStates == null) null
        else remember(view) { listStates.getOrPut(view) { androidx.compose.foundation.lazy.LazyListState() } }
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // v0.3.10：首页列表缓存 —— 首次打开/从帖子返回时先用缓存秒开，再后台刷新
    val filterFn: (ThreadSummary) -> Boolean = { thread ->
        val min = SettingsStore.feedMinChars
        min <= 0 || threadCharCount(thread) >= min
    }
    val cacheKey = "guide_$view"
    // v0.4.3：首屏的非关键后台任务（全板块预热）用独立 scope，不阻塞列表加载
    val bgScope = androidx.compose.runtime.rememberCoroutineScope()
    // v0.4.7：后台阅读数到达后递增，触发列表局部刷新
    var viewsTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // v0.4.1：缓存由 Application 后台预热；未就绪时先走网络加载，不在主线程解析 JSON
    val cached = remember(view, reloadKey) {
        if (cn.mce.starlight.core.FeedCache.isReady()) {
            cn.mce.starlight.core.FeedCache.get(cacheKey)
        } else {
            null
        }
    }

    // v0.4.6：首页卡片附带阅读数（来自后台补抓的电脑版列表），并顺带触发本页板块的补抓
    fun withViews(p: cn.mce.starlight.data.ForumPage): cn.mce.starlight.data.ForumPage {
        val merged = p.copy(threads = cn.mce.starlight.core.ThreadViewsCache.attach(p.threads))
        p.threads.mapNotNull { cn.mce.starlight.core.ThreadViewsCache.fidOfName(it.forumName) }
            .distinct()
            .filter { it > 0 && cn.mce.starlight.core.ThreadViewsCache.shouldFetch(it) }
            .take(3)
            .forEach { fid ->
                cn.mce.starlight.core.ThreadViewsCache.markFetching(fid)
                bgScope.launch {
                    val views = runCatchingCancellable { cn.mce.starlight.data.ThreadViewsClient.load(fid, 1) }.getOrDefault(emptyMap())
                    if (views.isNotEmpty()) {
                        cn.mce.starlight.core.ThreadViewsCache.putAll(views)
                        viewsTick++
                    }
                }
            }
        return merged
    }

    Box(Modifier.fillMaxSize()) {        PagedThreadList(
            // 过滤阈值变化时也重建列表（resetKey 变化 → 重新加载第 1 页）
            resetKey = Triple(view, reloadKey, SettingsStore.feedMinChars),
            scrollToTopKey = scrollToTopKey,
            viewPatchTick = viewsTick,
            externalListState = listState,
            // v0.4.11：按 tab + 刷新版本缓存已加载分页——离开首页再回来不重拉第一页、不丢滚动位置
            stateCacheKey = "feed_${view}_${reloadKey}_${SettingsStore.feedMinChars}",
            topPadding = clampTopInset(topInset) + 104.dp,
            horizontalPadding = 12.dp,
            initialItems = cached?.threads.orEmpty(),
            initialHasNext = cached?.hasNext ?: true,
            onFirstPage = { page -> cn.mce.starlight.core.FeedCache.put(cacheKey, page) },
            emptyText = if (SettingsStore.feedFilterEnabled) {
                "当前设置过滤了少于 ${SettingsStore.feedMinChars} 字的帖子\n可在「设置 → 内容」里调整或关闭"
            } else {
                "这个分类还没有帖子，下拉刷新试试"
            },
            loader = { page ->
                if (page == 1 && view == "newthread") {
                    // v0.4.3：首屏**不再等待全板块合并** —— 导读 + 我的主题并行即可返回；
                    // 全板块缓存没热时只能「跳过本次合并 + 后台预热」，避免冷启动等 34 个板块请求。
                    val startedAt = System.currentTimeMillis()
                    val (base, mine) = coroutineScope {
                        val guideAsync = async { repo.loadGuide(view, page) }
                        val mineAsync = async {
                            runCatchingCancellable { repo.loadGuide("my", 1) }.getOrNull()
                        }
                        guideAsync.await() to mineAsync.await()
                    }
                    val allBoards = repo.latestAllBoardsIfCached()
                    if (allBoards == null) {
                        // 后台预热（不阻塞首屏）；下次下拉刷新就能合并全板块
                        bgScope.launch {
                            runCatchingCancellable { cn.mce.starlight.data.HttpForumRepository.prewarmLatestAllBoards() }
                        }
                    }
                    cn.mce.starlight.core.DiagStats.recordStartup(
                        "首页首屏", System.currentTimeMillis() - startedAt,
                    )
                    cn.mce.starlight.core.DiagStats.recordParse(
                        "首页", "${base.threads.size} 帖（全板块合并=" + if (allBoards == null) "后台预热" else "命中缓存" + "）",
                    )
                    val known = base.threads.mapTo(HashSet()) { it.id }
                    val extras = (allBoards.orEmpty() + mine?.threads.orEmpty())
                        .filter { it.id !in known }
                        .distinctBy { it.id }
                        .sortedByDescending {
                            cn.mce.starlight.core.FeedTime.parseApproxMs(it.metaText) ?: 0L
                        }
                        .take(20)
                    withViews(
                        if (extras.isEmpty()) base else base.copy(
                            threads = cn.mce.starlight.core.FeedTime.mergeExtras(base.threads, extras),
                        ),
                    )
                } else {
                    // 非「最新」页/非第 1 页：直接走导读，无需额外合并
                    withViews(repo.loadGuide(view, page))
                }
            },
            // v0.3.8：按字数过滤（只看首页信息流，不影响板块/搜索）
            filter = filterFn,
            onOpenThread = onOpenThread,
        )

        // v0.4.12：顶栏+导读 tab 改成实底容器（之前是透明渐变叠层，卡片文字会从 tab 缝里漏出来）
        Column(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            ImmersiveTopBar(
                title = "全部最新",
                onMenu = onMenu,
                solid = true,
            )

            // 导读分类
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GUIDE_TABS.forEach { (value, label) ->
                    val selected = view == value
                    // v0.4.13：选中态颜色平滑过渡
                    val tabBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        animationSpec = androidx.compose.animation.core.tween(180),
                        label = "guideTabBg",
                    )
                    val tabFg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = androidx.compose.animation.core.tween(180),
                        label = "guideTabFg",
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tabFg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tabBg)
                            .clickable { if (!selected) onViewChange(value) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

/** 首页过滤用的「字数」：优先用摘要（正文节选），没有摘要时退回标题长度 */
private fun threadCharCount(thread: ThreadSummary): Int {
    val s = thread.summary?.trim().orEmpty()
    return if (s.isNotEmpty()) s.length else thread.title.trim().length
}

