package cn.mce.starlight.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import cn.mce.starlight.core.ThreadProgressCache
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.HttpForumRepository
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.RateClient
import cn.mce.starlight.data.ReportClient
import cn.mce.starlight.data.SmileyClient

/**
 * v0.4.30：ThreadDetailScreen 的状态/加载逻辑持有者。
 * 只承载页面状态和加载流程；Compose 布局仍由 ThreadDetailScreen 及各子组件负责。
 */
internal class ThreadDetailUiState(
    private val tid: Int,
    private val repo: HttpForumRepository,
    private val listState: LazyListState,
    restored: ThreadProgressCache.Entry?,
) {
    var state by mutableStateOf<DetailState>(
        restored?.detail?.let { DetailState.Content(it) } ?: DetailState.Loading,
    )
    var opOnly by mutableStateOf(cn.mce.starlight.core.UiMemory.getInt("thread_op_$tid", 0) == 1)
    var reverseOrder by mutableStateOf(cn.mce.starlight.core.UiMemory.getInt("thread_rev_$tid", 0) == 1)
    var onlyAuthor by mutableStateOf(
        cn.mce.starlight.core.UiMemory.getString("thread_author_$tid", "").ifBlank { null },
    )
    var showJump by mutableStateOf(false)
    var showToc by mutableStateOf(false)
    var jumpText by mutableStateOf("")
    var actionPost by mutableStateOf<Post?>(null)
    var reportForm by mutableStateOf<ReportClient.ReportForm?>(null)
    var reportBusy by mutableStateOf(false)
    var showSearch by mutableStateOf(false)
    var editPost by mutableStateOf<Post?>(null)
    var editSubject by mutableStateOf("")
    var editBody by mutableStateOf("")
    var editBusy by mutableStateOf(false)
    var showFavDialog by mutableStateOf(false)
    var showShare by mutableStateOf(false)
    var favOverride by mutableStateOf<Boolean?>(null)
    var favGroup by mutableStateOf("")
    var favNote by mutableStateOf("")
    var searchText by mutableStateOf("")
    var replyText by mutableStateOf(TextFieldValue(""))
    var replyTo by mutableStateOf<Post?>(null)
    var sending by mutableStateOf(false)
    // v0.4.9-beta2：回帖成功后本地先插入的楼层
    var pendingLocalReplies by mutableStateOf(listOf<Post>())
    // v0.4.19：发送每条本地回复前服务端最大 pid
    var pendingLocalBaselines by mutableStateOf(mapOf<Int, Int>())
    var toast by mutableStateOf<String?>(null)
    var passwordInput by mutableStateOf("")
    var passwordBusy by mutableStateOf(false)
    var downloadingAttUrl by mutableStateOf<String?>(null)
    var rateForm by mutableStateOf<RateClient.Form?>(null)
    var ratePid by mutableStateOf<Int?>(null)
    /** 当前弹窗是「赞赏楼主」(true) 还是「评分某楼」(false) */
    var rateIsReward by mutableStateOf(false)
    var page by mutableIntStateOf(restored?.page ?: 1)
    // v0.4.23：请求代际号；刷新/回帖/评分并发时，旧响应不再覆盖新状态
    var requestGen by mutableIntStateOf(0)
    var pollSubmitting by mutableStateOf(false)
    var showSmiley by mutableStateOf(false)
    var mentionRecent by mutableStateOf(emptyList<PersonalClient.PmItem>())
    var showRewardList by mutableStateOf(false)
    var smileySets by mutableStateOf(emptyList<SmileyClient.SmileySet>())
    var smileySetIndex by mutableIntStateOf(0)
    var viewerList by mutableStateOf<List<String>>(emptyList())
    var viewerIndex by mutableIntStateOf(0)
    var showMention by mutableStateOf(false)

    /**
     * v0.3.8 流水式阅读：第 2 页起把楼层追加到已有列表（不再翻页）。
     * v0.3.9 弱网：[keepOnError] = true 时失败不清空界面。
     */
    suspend fun load(
        targetPage: Int = page,
        keepOnError: Boolean = false,
        noCache: Boolean = false,
    ): Int {
        val gen = ++requestGen
        runCatchingCancellable { repo.loadThreadDetail(tid, targetPage, noCache) }
            .onSuccess { d ->
                if (gen != requestGen) return@onSuccess
                cn.mce.starlight.data.FormhashStore.seed(d.formhash)
                val existing = (state as? DetailState.Content)?.detail
                val merged = if (targetPage > 1 && existing != null) {
                    ThreadDetailLogic.mergeMoreDetail(existing, d)
                } else {
                    ThreadDetailLogic.mergeRefreshedDetail(existing, d)
                }
                // v0.4.9-beta2：服务端还没索引到的新回复继续保留在末尾
                val reconciled = ThreadDetailLogic.reconcilePendingReplies(
                    merged.posts, pendingLocalReplies, pendingLocalBaselines,
                )
                pendingLocalReplies = reconciled.pendingReplies
                pendingLocalBaselines = reconciled.baselines
                state = if (reconciled.posts.isEmpty()) DetailState.Error("没有解析到楼层内容")
                else DetailState.Content(merged.copy(posts = reconciled.posts))
            }
            .onFailure { e ->
                // v0.4.4：失败原因记入诊断日志
                cn.mce.starlight.core.DiagLog.record("thread-load", e)
                if (gen != requestGen) return@onFailure
                val existing = (state as? DetailState.Content)?.detail
                if (keepOnError && existing != null) {
                    toast = (e.message ?: "刷新失败") + "（已保留上次内容）"
                } else {
                    state = DetailState.Error(cn.mce.starlight.core.UiError.friendly(e))
                }
            }
        return gen
    }

    /** 依次把后续页全部拉下来追加（流水式阅读）；失败时保留已有内容 */
    suspend fun loadRemainingPages(gen: Int = requestGen) {
        var guard = 0
        while (guard < 40) {
            guard++
            if (gen != requestGen) return
            val cur = (state as? DetailState.Content)?.detail ?: return
            if (!cur.hasNextPage) return
            val nextPage = page + 1
            val before = cur.posts.size
            runCatchingCancellable { repo.loadThreadDetail(tid, nextPage) }
                .onFailure { e ->
                    cn.mce.starlight.core.DiagLog.record("thread-page-$nextPage", e)
                    if (gen != requestGen) return
                }
                .onSuccess { d ->
                    if (gen != requestGen) return
                    if (d.posts.isNotEmpty()) {
                        page = nextPage
                        val seen = cur.posts.mapTo(HashSet()) { it.pid }
                        val fresh = d.posts.filterNot { it.pid in seen }
                        if (fresh.isEmpty()) {
                            state = DetailState.Content(cur.copy(hasNextPage = false))
                            return
                        }
                        val mergedPosts = cur.posts + fresh
                        val reconciled = ThreadDetailLogic.reconcilePendingReplies(
                            mergedPosts, pendingLocalReplies, pendingLocalBaselines,
                        )
                        pendingLocalReplies = reconciled.pendingReplies
                        pendingLocalBaselines = reconciled.baselines
                        state = DetailState.Content(
                            cur.copy(
                                posts = reconciled.posts,
                                page = d.page,
                                hasNextPage = d.hasNextPage,
                            ),
                        )
                    } else {
                        state = DetailState.Content(cur.copy(hasNextPage = false))
                        return
                    }
                }
                .onFailure { return }
            val after = (state as? DetailState.Content)?.detail?.posts?.size ?: return
            if (after <= before) return
        }
    }

    /**
     * v0.4.7：刷新整帖。
     * - scrollToBottom = true：回帖成功后滚到最底层；
     * - 否则保持当前滚动位置。
     */
    suspend fun reloadKeepScroll(scrollToBottom: Boolean = false, noCache: Boolean = false) {
        val keepIndex = listState.firstVisibleItemIndex
        val keepOffset = listState.firstVisibleItemScrollOffset
        page = 1
        val gen = load(1, keepOnError = true, noCache = noCache)
        if (gen != requestGen) return
        loadRemainingPages(gen)
        if (gen != requestGen) return
        if (scrollToBottom) {
            val total = (state as? DetailState.Content)?.detail?.posts?.size ?: 0
            if (total > 0) runCatchingCancellable { listState.scrollToItem(total - 1) }
        } else {
            runCatchingCancellable { listState.scrollToItem(keepIndex, keepOffset) }
        // v0.4.7：刷新后补拉评分/阅读数（手机模板不渲染这些字段，刷新会丢卡片）
        if (cn.mce.starlight.core.SessionStore.isLoggedIn) {
            runCatchingCancellable { repo.loadRatings(tid, noCache = noCache) }.getOrNull()?.let { r ->
                if (gen != requestGen) return@let
                val now = (state as? DetailState.Content)?.detail
                if (now != null) {
                    state = DetailState.Content(
                        now.copy(
                            ratings = r.aggregate ?: now.ratings,
                            postRatings = if (r.byPost.isNotEmpty()) r.byPost else now.postRatings,
                            views = repo.viewsOf(tid) ?: now.views,
                        ),
                    )
                }
            }
        }
        }
    }
}
