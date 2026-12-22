@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.mce.starlight.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.TextKind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.HttpForumRepository
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ContentBlock
import cn.mce.starlight.data.PollData
import cn.mce.starlight.data.PostActions
import cn.mce.starlight.data.RateClient
import cn.mce.starlight.data.SmileyClient
import cn.mce.starlight.data.ThreadDetail
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private sealed interface DetailState {
    data object Loading : DetailState
    data class Error(val message: String) : DetailState
    data class Content(val detail: ThreadDetail) : DetailState
}

/** 帖子详情：楼层 + 图片 + 楼层回复 + 评分（v0.3.8 起为流水式阅读：后续页自动追加，不翻页） */
@Composable
@androidx.annotation.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun ThreadDetailScreen(
    tid: Int,
    fallbackTitle: String,
    modifier: Modifier = Modifier,
    onMenu: () -> Unit,
    reloadKey: Int = 0,
    onOpenUser: (Int, String) -> Unit = { _, _ -> },
    onOpenPage: (String, String) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    // v0.3.8 流水式阅读：整帖一个列表，用于回帖后滚到最新楼层
    // v0.4.4：列表/帖子滚动位置跨页面保留（打开帖子再返回、重进同帖都能回到原位置）
    val detailListState = cn.mce.starlight.core.ListStateCache.get("thread_$tid")
    val repo = remember { HttpForumRepository() }
    // v0.4.4：上次阅读进度（楼层 + 滚动位置），15 分钟内重进直接恢复
    val restored = remember(tid) { cn.mce.starlight.core.ThreadProgressCache.get(tid) }
    var state by remember {
        mutableStateOf<DetailState>(
            restored?.detail?.let { DetailState.Content(it) } ?: DetailState.Loading,
        )
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // v0.4.11：页内筛选（只看楼主 / 倒序 / 只看某作者）跨页面保持——从用户主页等子页返回不丢
    var opOnly by remember(tid) { mutableStateOf(cn.mce.starlight.core.UiMemory.getInt("thread_op_$tid", 0) == 1) }
    // v0.4.8：倒序浏览 / 只看某作者
    var reverseOrder by remember(tid) { mutableStateOf(cn.mce.starlight.core.UiMemory.getInt("thread_rev_$tid", 0) == 1) }
    var onlyAuthor by remember(tid) {
        mutableStateOf(cn.mce.starlight.core.UiMemory.getString("thread_author_$tid", "").ifBlank { null })
    }
    // v0.4.11：页内筛选变化写回进程记忆（用 key 读取状态，确保父级一定会重组并触发）
    LaunchedEffect(opOnly, reverseOrder, onlyAuthor) {
        cn.mce.starlight.core.UiMemory.putInt("thread_op_$tid", if (opOnly) 1 else 0)
        cn.mce.starlight.core.UiMemory.putInt("thread_rev_$tid", if (reverseOrder) 1 else 0)
        cn.mce.starlight.core.UiMemory.putString("thread_author_$tid", onlyAuthor.orEmpty())
    }
    var showJump by remember { mutableStateOf(false) }
    // v0.4.8：帖子目录（楼层大纲）
    var showToc by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    // v0.4.4：楼层长按菜单（复制链接 / 举报 / 编辑自己的帖子）
    var actionPost by remember { mutableStateOf<Post?>(null) }
    // v0.4.7：原生举报表单（主题 / 楼层）
    var reportForm by remember { mutableStateOf<cn.mce.starlight.data.ReportClient.ReportForm?>(null) }
    var reportBusy by remember { mutableStateOf(false) }
    // v0.4.5：帖内搜索关键词
    var showSearch by remember { mutableStateOf(false) }
    // v0.4.6：原生编辑弹窗状态
    var editPost by remember { mutableStateOf<Post?>(null) }
    var editSubject by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var editBusy by remember { mutableStateOf(false) }
    // v0.4.6：收藏分组/备注
    var showFavDialog by remember { mutableStateOf(false) }
    // v0.4.7：分享面板（复制文案 / 分享卡片 / 分享链接）
    var showShare by remember { mutableStateOf(false) }
    // v0.4.8：收藏状态（详情页解析 + 操作后本地覆盖，支持「取消收藏」）
    var favOverride by remember(tid) { mutableStateOf<Boolean?>(null) }
    var favGroup by remember { mutableStateOf("") }
    var favNote by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf(TextFieldValue("")) }
    var replyTo by remember { mutableStateOf<Post?>(null) }
    var sending by remember { mutableStateOf(false) }
    // v0.4.9-beta2：回帖成功后本地先插入的楼层。服务端索引比刷新慢时，刷新会把它们冲掉；
    // 这里单独留存，刷新后只要服务端还没返回同一条，就继续续在列表末尾。
    var pendingLocalReplies by remember(tid) { mutableStateOf(listOf<Post>()) }
    // v0.4.19：发送每条本地回复前服务端最大 pid（用于带引用回复也能正确对齐，不再留空白占位）
    var pendingLocalBaselines by remember(tid) { mutableStateOf(mapOf<Int, Int>()) }
    var toast by remember { mutableStateOf<String?>(null) }
    // v0.4.8：需要密码的帖子
    var passwordInput by remember { mutableStateOf("") }
    var passwordBusy by remember { mutableStateOf(false) }
    // v0.4.8：附件下载状态
    var downloadingAttUrl by remember { mutableStateOf<String?>(null) }

    // v0.4.7：原生举报弹窗（Dialog 独立窗口，放置位置不影响布局）
    reportForm?.let { form ->
        ReportDialog(
            form = form,
            busy = reportBusy,
            onDismiss = { if (!reportBusy) reportForm = null },
            onSubmit = { reason, msg ->
                reportBusy = true
                scope.launch {
                    val r = cn.mce.starlight.data.ReportClient.submit(form, reason, msg)
                    reportBusy = false
                    reportForm = null
                    toast = r.message ?: if (r.ok) "举报已提交" else "举报失败"
                }
            },
        )
    }
    // v0.4.8：需要密码的帖子 → 输入密码后提交解锁
    (state as? DetailState.Content)?.detail
        ?.takeIf { it.passwordRequired && it.passwordForm != null }
        ?.let { d ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {},
                title = { Text("该帖子需要密码") },
                text = {
                    Column {
                        Text("请输入帖子密码后查看内容")
                        androidx.compose.material3.OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            singleLine = true,
                            label = { Text("帖子密码") },
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !passwordBusy && passwordInput.isNotBlank(),
                        onClick = {
                            passwordBusy = true
                            scope.launch {
                                val r = runCatchingCancellable {
                                    repo.submitThreadPassword(tid, d.passwordForm!!, passwordInput)
                                }
                                passwordBusy = false
                                r.onSuccess { nd ->
                                    if (nd.passwordRequired) {
                                        toast = "密码不正确，请重新输入"
                                    } else {
                                        state = DetailState.Content(nd)
                                        passwordInput = ""
                                        toast = "密码正确，已解锁"
                                    }
                                }.onFailure { e ->
                                    toast = e.message ?: "密码提交失败，请重试"
                                }
                            }
                        },
                    ) { Text(if (passwordBusy) "提交中" else "确定") }
                },
                dismissButton = null,
            )
        }
    // v0.3.9：屏内提示 2.6s 后自动消失（旧实现 toast 永不清空 → 小弹窗一直挂在界面上）
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2600)
            toast = null
        }
    }
    var rateForm by remember { mutableStateOf<RateClient.Form?>(null) }
    var ratePid by remember { mutableStateOf<Int?>(null) }
    /** 当前弹窗是「赞赏楼主」(true) 还是「评分某楼」(false)，只用于成功提示文案 */
    var rateIsReward by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(restored?.page ?: 1) }
    // v0.4.23：请求代际号；刷新/回帖/评分并发时，旧响应不再覆盖新状态
    var requestGen by remember(tid) { mutableStateOf(0) }
    var pollSubmitting by remember { mutableStateOf(false) }

    // v0.4.4：离开页面时保存阅读进度
    androidx.compose.runtime.DisposableEffect(tid) {
        onDispose {
            (state as? DetailState.Content)?.detail?.let {
                cn.mce.starlight.core.ThreadProgressCache.put(
                    tid, it, page, detailListState.firstVisibleItemIndex,
                )
            }
        }
    }

    // v0.3.6：回帖输入框支持表情 + @ 提及
    var showSmiley by remember { mutableStateOf(false) }
    // v0.4.13：@ 面板同时展示最近私信联系人（与发帖页一致）
    var mentionRecent by remember { mutableStateOf(emptyList<cn.mce.starlight.data.PersonalClient.PmItem>()) }
    // v0.4.12：操作行「更多」下拉 / 打赏明细弹窗 / 回复框聚焦
    var moreActionsExpanded by remember { mutableStateOf(false) }
    var showRewardList by remember { mutableStateOf(false) }
    val replyFocus = remember { FocusRequester() }
    var smileySets by remember { mutableStateOf(emptyList<SmileyClient.SmileySet>()) }
    var smileySetIndex by remember { mutableIntStateOf(0) }
    // v0.4.2：帖子图片点开看大图
    // v0.4.7：图片查看器支持多图左右滑动
    var viewerList by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerIndex by remember { mutableStateOf(0) }
    var showMention by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    /**
     * v0.3.8 流水式阅读：第 2 页起把楼层追加到已有列表（不再翻页），
     * 页内楼层号由解析层按 `page` 计算，所以追加后序号连续。
     *
     * v0.3.9 弱网：[keepOnError] = true 时（当前已有内容）失败不清空界面，
     * 只刷新失败的提示，避免弱网「刷新一次整帖变空白」。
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
                val merged = if (existing != null && targetPage > 1) {
                    val seen = existing.posts.mapTo(HashSet()) { it.pid }
                    // v0.4.2：同样保留详情级字段（评分等）
                    existing.copy(
                        posts = existing.posts + d.posts.filterNot { it.pid in seen },
                        page = d.page,
                        hasNextPage = d.hasNextPage,
                    )
                } else if (existing != null) {
                    // v0.4.7：刷新（第 1 页重载）时保留手机模板不渲染的详情级字段，
                    // 否则评分/赞赏卡片与阅读数会在下拉刷新后消失
                    d.copy(
                        ratings = d.ratings ?: existing.ratings,
                        views = d.views ?: existing.views,
                        rewardCount = d.rewardCount ?: existing.rewardCount,
                    )
                } else {
                    d
                }
                // v0.4.9-beta2：服务端还没索引到的新回复继续保留在末尾，避免「刚发的回复一刷新就消失」
                // v0.4.19：先从列表里剔掉本地占位（负 pid），只拿服务端楼层做合并判断，
                // 避免把上一轮的本地占位误当“服务端已返回”，或在后续页加载时重复追加。
                val serverPosts = merged.posts.filter { it.pid > 0 }
                val stillPending = cn.mce.starlight.data.LocalReplyMerge.stillPending(
                    pendingLocalReplies,
                    serverPosts,
                    pendingLocalBaselines,
                )
                pendingLocalReplies = stillPending
                if (pendingLocalBaselines.isNotEmpty()) {
                    pendingLocalBaselines = pendingLocalBaselines.filterKeys { id ->
                        stillPending.any { it.pid == id }
                    }
                }
                val finalPosts = if (stillPending.isEmpty()) serverPosts else serverPosts + stillPending
                state = if (finalPosts.isEmpty()) DetailState.Error("没有解析到楼层内容")
                else DetailState.Content(merged.copy(posts = finalPosts))
            }
            .onFailure { e ->
                // v0.4.4：失败原因记入诊断日志（自检报告可见），不再静默吞掉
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

    /** 依次把后续页全部拉下来追加（流水式阅读）；failed 时保留已有内容 */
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
                        // v0.4.0：手机模板对超范围的 page 会重复返回同一页（同批 pid），
                        // 旧实现直接 append 会把楼层重复累加（详情页出现「共 300 楼」而实际 10 楼）
                        page = nextPage
                        val seen = cur.posts.mapTo(HashSet()) { it.pid }
                        val fresh = d.posts.filterNot { it.pid in seen }
                        if (fresh.isEmpty()) {
                            state = DetailState.Content(cur.copy(hasNextPage = false))
                            return
                        }
                        // v0.4.2：保留详情级字段（评分/fid…）——旧写法从「下一页」对象 copy 会丢掉这些字段
                        // v0.4.19：后续页里可能终于出现刚发的回复 → 这里也合并一次，及时清掉本地占位
                        val mergedPosts = cur.posts + fresh
                        val serverPosts = mergedPosts.filter { it.pid > 0 }
                        val stillPending = cn.mce.starlight.data.LocalReplyMerge.stillPending(
                            pendingLocalReplies,
                            serverPosts,
                            pendingLocalBaselines,
                        )
                        pendingLocalReplies = stillPending
                        if (pendingLocalBaselines.isNotEmpty()) {
                            pendingLocalBaselines = pendingLocalBaselines.filterKeys { id ->
                                stillPending.any { it.pid == id }
                            }
                        }
                        state = DetailState.Content(
                            cur.copy(
                                posts = serverPosts + stillPending,
                                page = d.page,
                                hasNextPage = d.hasNextPage,
                            ),
                        )
                    } else {
                        // 没有更多楼层：把当前页标记为最后一页即可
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
     * - [scrollToBottom] = true：回帖成功后直接滚到最底层，方便看到自己刚发的回复；
     * - 否则保持当前滚动位置（赞赏/评分刷新不跳回顶部）。
     */
    suspend fun reloadKeepScroll(scrollToBottom: Boolean = false, noCache: Boolean = false) {
        val keepIndex = detailListState.firstVisibleItemIndex
        val keepOffset = detailListState.firstVisibleItemScrollOffset
        page = 1
        val gen = load(1, keepOnError = true, noCache = noCache)
        if (gen != requestGen) return
        loadRemainingPages(gen)
        if (gen != requestGen) return
        if (scrollToBottom) {
            val total = (state as? DetailState.Content)?.detail?.posts?.size ?: 0
            if (total > 0) runCatchingCancellable { detailListState.scrollToItem(total - 1) }
        } else {
            runCatchingCancellable { detailListState.scrollToItem(keepIndex, keepOffset) }
        // v0.4.7：刷新后补拉评分/阅读数（手机模板不渲染这些字段，刷新会丢卡片）
        if (cn.mce.starlight.core.SessionStore.isLoggedIn) {
            runCatchingCancellable { repo.loadRatings(tid, noCache = noCache) }.getOrNull()?.let { r ->
                if (gen != requestGen) return@let
                val now = (state as? DetailState.Content)?.detail
                if (now != null) {
                    state = DetailState.Content(now.copy(ratings = r, views = repo.viewsOf(tid) ?: now.views))
                }
            }
        }
        }
    }

    // v0.3.7：首屏只发一次请求（旧实现 LaunchedEffect(tid) 与 LaunchedEffect(tid, reloadKey) 同时跑，
    // 进帖子必然连发 2 次整页 GET，加载态被置两次，既慢又闪）
    LaunchedEffect(tid, reloadKey) {
        // v0.3.9 弱网：已有内容时重新进入/刷新不再先切成整屏转圈，失败也能保留旧内容
        val hadContent = state is DetailState.Content
        if (!hadContent) state = DetailState.Loading
        // v0.3.8：恢复上次浏览页（默认第 1 页）——回帖会跳到最后一页，退出再进仍停在那一页，
        // 避免「自己刚发的图/回复在最后一页，重新进来又回第 1 页以为没发出去」
        page = 1
        val gen = load(1, keepOnError = hadContent)
        if (gen != requestGen) return@LaunchedEffect
        // v0.4.8：把楼层列表同步给大屏三栏的目录栏
        cn.mce.starlight.core.ThreadTocState.posts =
            (state as? DetailState.Content)?.detail?.posts.orEmpty()
        // v0.4.8：三栏目录点击 → 滚动到对应楼层
        val tocRequestPid = cn.mce.starlight.core.ThreadScrollRequest.pid
        if (tocRequestPid > 0) {
            cn.mce.starlight.core.ThreadScrollRequest.pid = 0
            val tocPosts = (state as? DetailState.Content)?.detail?.posts.orEmpty()
            val tocIndex = tocPosts.indexOfFirst { it.pid == tocRequestPid }
            if (tocIndex >= 0) {
                kotlinx.coroutines.delay(120)
                runCatchingCancellable { detailListState.scrollToItem(tocIndex) }
            }
        }
        // v0.4.8：从提醒点进来时直达对应楼层（@ / 引用提醒）
        loadRemainingPages(gen)
        if (gen != requestGen) return@LaunchedEffect
        val pendingFloorPid = cn.mce.starlight.core.PendingNav.floorPid
        if (pendingFloorPid > 0) {
            cn.mce.starlight.core.PendingNav.floorPid = 0
            val allPosts = (state as? DetailState.Content)?.detail?.posts.orEmpty()
            val floorIndex = allPosts.indexOfFirst { it.pid == pendingFloorPid }
            if (floorIndex >= 0) {
                kotlinx.coroutines.delay(350)
                if (gen != requestGen) return@LaunchedEffect
                runCatchingCancellable { detailListState.scrollToItem(floorIndex) }
                toast = "已定位到对应楼层"
            }
        }
        // v0.4.6：内容渲染完成后再拉评分（电脑版页面），避免和图片抢带宽
        if (cn.mce.starlight.core.SessionStore.isLoggedIn) {
            val cur = (state as? DetailState.Content)?.detail
        // v0.4.7：评分或阅读数任一缺失都需要补抓电脑版页面
        if (cur != null && (cur.ratings == null || cur.views == null)) {
                kotlinx.coroutines.delay(400)
                if (gen != requestGen) return@LaunchedEffect
                val r = runCatchingCancellable { repo.loadRatings(tid) }.getOrNull()
                // v0.4.7：阅读数（电脑版页面解析）一并回填
                repo.viewsOf(tid)?.let { views ->
                    val nowV = (state as? DetailState.Content)?.detail
                    if (nowV != null) state = DetailState.Content(nowV.copy(views = views))
                }
                if (r != null) {
                    val now = (state as? DetailState.Content)?.detail
                    if (now != null) state = DetailState.Content(now.copy(ratings = r))
                }
            }
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val detail = (state as? DetailState.Content)?.detail
    val title = cn.mce.starlight.core.HtmlText.decode(detail?.title ?: fallbackTitle)
    // v0.4.4：记录最近浏览
    LaunchedEffect(detail?.title) {
        detail?.title?.takeIf { it.isNotBlank() }?.let { cn.mce.starlight.core.RecentThreads.add(tid, it, cn.mce.starlight.data.Boards.all.firstOrNull { b -> b.fid == detail?.fid }?.name) }
    }

    // 表情集（SmileyClient 内部有进程级缓存，重复调用不会再走网络）
    LaunchedEffect(showSmiley) {
        if (showSmiley && smileySets.isEmpty()) {
            smileySets = SmileyClient.load(detail?.fid ?: Boards.default.fid)
        }
    }

    // @ 提及候选：当前页楼层作者（按 uid / 昵称去重，最多 50 人）
    val mentionAuthors = remember(detail) {
        detail?.posts
            ?.filter { it.author.isNotBlank() }
            ?.distinctBy { it.uid ?: it.author }
            ?.take(50)
            .orEmpty()
    }

    // v0.3.8：回帖附图（本地 uri + 服务端 aid）；上传成功后随回复一起提交
    val replyImages = remember { androidx.compose.runtime.mutableStateListOf<Pair<Uri, String>>() }
    var uploadingImage by remember { mutableStateOf(false) }
    val pickContext = androidx.compose.ui.platform.LocalContext.current
    val pickReplyImages = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        val uploadFid = detail?.fid ?: return@rememberLauncherForActivityResult
        scope.launch {
            uploadingImage = true
            var failed = 0
            var lastErr: String? = null
            uris.forEach { uri ->
                val result = try {
                    // v0.4.20：多选后逐张统一压缩；服务器提示过大/分辨率过高时自动降档重试
                    PostActions.uploadImageSmart(
                        context = pickContext,
                        fid = uploadFid,
                        tid = tid,
                        uri = uri,
                        namePrefix = "reply",
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    PostActions.UploadResult(null, "图片上传失败：" + (e.message ?: "未知错误"))
                }
                val aid = result.aid
                if (result.ok && aid != null) {
                    replyImages.add(uri to aid)
                } else {
                    failed++
                    lastErr = result.error ?: "未知原因"
                }
            }
            uploadingImage = false
            val uploadedNow = uris.size - failed
            val lastErrText = lastErr?.take(80)?.replace("\n", " ")
            toast = when {
                replyImages.isEmpty() -> "图片上传失败：" + (lastErrText ?: "未知原因")
                failed > 0 -> "本次上传 $uploadedNow 张，$failed 张失败：" + (lastErrText ?: "未知原因")
                else -> "已上传 ${replyImages.size} 张图片"
            }
        }
    }

    // v0.4.7：本地自定义表情包（回帖时作为附件上传）
    var customEmojis by remember { mutableStateOf(cn.mce.starlight.core.CustomEmojiStore.list()) }
    val pickCustomEmoji = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runCatchingCancellable { cn.mce.starlight.core.CustomEmojiStore.add(uri) }
            customEmojis = cn.mce.starlight.core.CustomEmojiStore.list()
        }
    }

    // v0.4.7：下拉刷新（替代顶栏刷新按钮）
    var pullRefreshing by remember { mutableStateOf(false) }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = pullRefreshing,
        onRefresh = {
            pullRefreshing = true
            scope.launch {
                reloadKeepScroll(noCache = true)
                pullRefreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        when (val s = state) {
            is DetailState.Loading -> DetailSkeleton(topPadding = clampTopInset(topInset) + 56.dp)

            is DetailState.Error -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { scope.launch { state = DetailState.Loading; load() } }) {
                        Text("重试")
                    }
                }
            }

            is DetailState.Content -> LazyColumn(
                Modifier.fillMaxSize(),
                state = detailListState,
                // v0.4.7：异常系统栏/异形屏兜底，避免顶部出现超大空白
                contentPadding = PaddingValues(top = topInset.coerceAtMost(96.dp) + 56.dp, bottom = 148.dp),
            ) {
                item {
                    Text(
                    text = cn.mce.starlight.core.HtmlText.decode(s.detail.title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
                    )
                    // v0.4.12：打赏人数可点 → 打开明细
                    s.detail.rewardCount?.let { count ->
                        Text(
                            "已有 $count 人打赏楼主 ›",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { showRewardList = true }
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    // v0.4.12：楼层/回复/阅读统计独立一行（原来挤在可横滑操作行末尾会被裁切）
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                    ) {
                        val floorCount = s.detail.posts.size
                        val replyCount = s.detail.replies ?: (floorCount - 1).coerceAtLeast(0)
                        Text(
                            "共 $floorCount 楼 · $replyCount 条回复" + (s.detail.views?.let { " · 阅读 $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // v0.4.12：高频操作（收藏/分享/赞赏/回复）图标+文字；低频操作进「更多」下拉
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // v0.4.8：收藏 / 取消收藏（按详情页解析的真实状态切换）
                        val isFav = favOverride ?: cn.mce.starlight.core.FavState.get(tid) ?: s.detail.favorited
                        ThreadActionButton(
                            icon = Icons.Filled.Star,
                            label = if (isFav == true) "已收藏" else "收藏",
                            active = isFav == true,
                        ) {
                            scope.launch {
                                if (isFav == true) {
                                    val r = PostActions.unfavorite(tid)
                                    toast = r.message
                                    if (r.ok) {
                                        favOverride = false
                                        cn.mce.starlight.core.PostFavoriteStore.remove(tid)
                                    }
                                } else {
                                    val r = PostActions.favorite(tid)
                                    toast = r.message
                                    if (r.ok) favOverride = true
                                }
                            }
                        }
                        ThreadActionButton(icon = Icons.Filled.Share, label = "分享") { showShare = true }
                        ThreadActionButton(icon = Icons.Filled.Send, label = "回复") {
                            replyFocus.requestFocus()
                        }
                        Spacer(Modifier.weight(1f))
                        Box {
                            ThreadActionButton(
                                icon = Icons.Filled.MoreVert,
                                label = "更多",
                                onClick = { moreActionsExpanded = true },
                            )
                            DropdownMenu(
                                expanded = moreActionsExpanded,
                                onDismissRequest = { moreActionsExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("收藏备注") },
                                    onClick = {
                                        moreActionsExpanded = false
                                        val cur = cn.mce.starlight.core.PostFavoriteStore.items()
                                            .firstOrNull { it.tid == tid }
                                        favGroup = cur?.group ?: ""
                                        favNote = cur?.note ?: ""
                                        showFavDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (opOnly) "只看楼主（已开启）" else "只看楼主") },
                                    onClick = { moreActionsExpanded = false; opOnly = !opOnly },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (reverseOrder) "倒序（已开启）" else "倒序") },
                                    onClick = { moreActionsExpanded = false; reverseOrder = !reverseOrder },
                                )
                                onlyAuthor?.let { a ->
                                    DropdownMenuItem(
                                        text = { Text("取消作者过滤（$a）") },
                                        onClick = { moreActionsExpanded = false; onlyAuthor = null },
                                    )
                                }
                                if (s.detail.posts.size > 5) {
                                    DropdownMenuItem(
                                        text = { Text("目录") },
                                        onClick = { moreActionsExpanded = false; showToc = true },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("跳楼") },
                                    onClick = { moreActionsExpanded = false; showJump = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("搜索") },
                                    onClick = { moreActionsExpanded = false; showSearch = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("举报") },
                                    onClick = {
                                        moreActionsExpanded = false
                                        scope.launch {
                                            // v0.4.7：原生举报（解析真实表单，避免空白页）
                                            val fid = (state as? DetailState.Content)?.detail?.fid
                                            val f = cn.mce.starlight.data.ReportClient.loadForm(tid, fid, null)
                                            if (f == null) toast = "打开举报失败，请检查网络或登录状态" else reportForm = f
                                        }
                                    },
                                )
                            }
                        }
                    }
                    // v0.4.2：评分 / 打赏卡片（数据来自电脑版页面补抓）
                    s.detail.ratings?.let { ratings ->
                        RatingsCard(
                            ratings = ratings,
                            onOpenUser = { uid, name -> onOpenUser(uid, name) },
                        )
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                }
                // v0.4.8：活动 / 悬赏 / 交易帖信息卡片（只读展示 + 网页参与兜底）
                s.detail.special?.let { special ->
                    item {
                        val label = when (special.kind) {
                            cn.mce.starlight.data.SpecialKind.Activity -> "活动报名"
                            cn.mce.starlight.data.SpecialKind.Bounty -> "悬赏帖"
                            cn.mce.starlight.data.SpecialKind.Trade -> "交易帖"
                        }
                        val action = when (special.kind) {
                            cn.mce.starlight.data.SpecialKind.Activity -> "在网页中报名"
                            cn.mce.starlight.data.SpecialKind.Bounty -> "在网页中查看/回答"
                            cn.mce.starlight.data.SpecialKind.Trade -> "在网页中查看交易"
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(12.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                            special.lines.forEach { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            special.actionUrl?.let { url ->
                                TextButton(onClick = { onOpenPage(url, label) }) { Text(action) }
                            }
                        }
                    }
                }
                // 投票贴：直接在帖子内参与投票（v0.3.3）
                s.detail.poll?.let { poll ->
                    item {
                        PollCard(
                            poll = poll,
                            submitting = pollSubmitting,
                            onSubmit = { ids ->
                                pollSubmitting = true
                                scope.launch {
                                    val r = PostActions.votePoll(
                                        action = poll.action,
                                        formhash = poll.formhash.ifBlank { s.detail.formhash.orEmpty() },
                                        optionIds = ids,
                                    )
                                    pollSubmitting = false
                                    toast = r.message
                                    if (r.ok) {
                                        val fresh = runCatchingCancellable {
                                            repo.loadThreadDetail(tid, page, noCache = true)
                                        }.getOrNull()
                                        if (fresh != null) state = DetailState.Content(fresh)
                                    }
                                }
                            },
                            onOpenVoters = {
                                poll.viewVoteUrl?.let { onOpenPage(it, "投票参与人") }
                            },
                        )
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                }
                // v0.4.8：附件（非图片）列表，点击下载后用系统应用打开
                s.detail.attachments.takeIf { it.isNotEmpty() }?.let { atts ->
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text(
                                "附件（${atts.size}）",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                            atts.forEach { att ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (downloadingAttUrl != null) return@clickable
                                            scope.launch {
                                                downloadingAttUrl = att.url
                                                runCatchingCancellable {
                                                    cn.mce.starlight.data.AttachmentDownloader.download(ctx, att.url, att.name)
                                                }.onSuccess { file ->
                                                    downloadingAttUrl = null
                                                    runCatchingCancellable { cn.mce.starlight.data.AttachmentDownloader.open(ctx, file) }
                                                        .onFailure { toast = "没有可打开该附件的应用" }
                                                }.onFailure { e ->
                                                    downloadingAttUrl = null
                                                    toast = e.message ?: "附件下载失败"
                                                }
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("📎", style = MaterialTheme.typography.bodyLarge)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            att.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        att.sizeText?.let { size ->
                                            Text(
                                                size,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        if (downloadingAttUrl == att.url) "下载中…" else "下载",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(top = 6.dp))
                    }
                }
                // v0.4.8：只看楼主 / 只看某作者 / 倒序浏览
                var shownPosts = s.detail.posts
                if (opOnly) shownPosts = shownPosts.filter { it.isOp }
                onlyAuthor?.let { a -> shownPosts = shownPosts.filter { it.author == a } }
                if (reverseOrder) shownPosts = shownPosts.reversed()
                // v0.4.9.1：主题帖与回复分开呈现——回复计数用于「全部回复 · N」分节标题
                val replyCount = shownPosts.count { !it.isOp }
                itemsIndexed(shownPosts, key = { _, post -> post.pid }) { idx, post ->
                    PostItem(
                        post = post,
                        showReplyHeader = !post.isOp && idx > 0 && shownPosts[idx - 1].isOp,
                        replyCount = replyCount,
                        onReply = {
                            replyTo = post
                            toast = "正在回复 ${post.author}（${post.floorLabel}）"
                        },
                        onOpenUser = { onOpenUser(post.uid ?: 0, post.author ?: "") },
                        onImageClick = { url ->
                        val cur = (state as? DetailState.Content)?.detail
                        val all = cur?.posts.orEmpty()
                            .flatMap { post -> post.blocks.filterIsInstance<cn.mce.starlight.data.ContentBlock.Image>() }
                            .map { it.url }
                            .distinct()
                        val list = if (all.contains(url)) all else listOf(url)
                        viewerList = list
                        viewerIndex = list.indexOf(url).coerceAtLeast(0)
                    },
                    onLongPress = { actionPost = post },
                    // v0.4.12：显式「更多」入口（旧版只靠长按，发现不了）
                    onMore = { actionPost = post },
                        onRate = {
                            scope.launch {
                                val r = RateClient.loadForm(tid, post.pid)
                                val f = r.form
                                if (f == null) {
                                    toast = r.message ?: "评分表单加载失败（可能未登录）"
                                } else {
                                    rateIsReward = false
                                    ratePid = post.pid
                                    rateForm = f
                                }
                            }
                        },
                    )
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }

        // v0.4.14：正文标题滚出屏幕后，顶栏才显示标题，避免与正文大标题上下重复
        val showTopTitle = detailListState.firstVisibleItemIndex > 0
        ImmersiveTopBar(
            title = if (showTopTitle) title else "",
            modifier = Modifier.align(Alignment.TopStart),
            onMenu = onMenu,
        )
        // v0.4.2：图片大图查看器
                    // v0.4.5：帖内搜索
                    if (showSearch) {
                        SearchInThreadDialog(
                            onDismiss = { showSearch = false },
                            onSearch = { kw ->
                                showSearch = false
                                val posts = (state as? DetailState.Content)?.detail?.posts.orEmpty()
                                val pos = posts.indexOfFirst {
                                    it.contentText.contains(kw, ignoreCase = true) ||
                                        it.author.contains(kw, ignoreCase = true)
                                }
                                if (pos >= 0) {
                                    scope.launch { detailListState.scrollToItem(pos) }
                                    toast = "找到：${posts[pos].author} ${posts[pos].floorLabel ?: "楼主"}"
                                } else {
                                    toast = "没有找到包含「$kw」的楼层"
                                }
                            },
                        )
                    }

        // v0.4.4：楼层跳转
                    // v0.4.6：跳楼对话框已拆到 ui/ThreadDetailDialogs.kt
            // v0.4.8：帖子目录弹窗
            val tocDetail = (state as? DetailState.Content)?.detail
            if (showToc && tocDetail != null) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showToc = false },
                    title = { Text("帖子目录（${tocDetail.posts.size} 楼）") },
                    text = {
                        androidx.compose.foundation.lazy.LazyColumn(
                            Modifier.heightIn(max = 420.dp),
                        ) {
                            items(tocDetail.posts.size, key = { i -> tocDetail.posts[i].pid }) { i ->
                                val post = tocDetail.posts[i]
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showToc = false
                                            scope.launch { runCatchingCancellable { detailListState.scrollToItem(i) } }
                                        }
                                        .padding(vertical = 6.dp),
                                ) {
                                    Text(
                                        "${post.floorLabel ?: "楼主"} · ${post.author}",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    Text(
                                        post.contentText.replace("\n", " ").take(48),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                HorizontalDivider()
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { showToc = false }) { Text("关闭") }
                    },
                )
            }
                    if (showJump) {
                        JumpToFloorDialog(
                            total = (state as? DetailState.Content)?.detail?.posts?.size ?: 0,
                            onDismiss = { showJump = false },
                            onJump = { n ->
                                scope.launch {
                                    val t = (state as? DetailState.Content)?.detail?.posts?.size ?: 0
                                    detailListState.scrollToItem((n - 1).coerceIn(0, (t - 1).coerceAtLeast(0)))
                                }
                            },
                        )
                    }
        // v0.4.4：楼层长按菜单（复制链接 / 举报 / 编辑自己的帖子）
                    // v0.4.6：楼层操作对话框（抽到 ui/PostActionDialog.kt）
                    actionPost?.let { post ->
                        PostActionDialog(
                            post = post,
                            tid = tid,
                            title = title,
                            onDismiss = { actionPost = null },
                            onReport = { _url, _label ->
                                // v0.4.7：楼层举报走原生表单（带 reppost）
                                actionPost = null
                                scope.launch {
                                    val fid = (state as? DetailState.Content)?.detail?.fid
                                    val f = cn.mce.starlight.data.ReportClient.loadForm(tid, fid, post.pid)
                                    if (f == null) toast = "打开举报失败，请检查网络或登录状态" else reportForm = f
                                }
                            },
                            onEdit = { p2 ->
                                actionPost = null
                                scope.launch {
                                    val f = cn.mce.starlight.data.PostEditClient.loadForm(tid, p2.pid)
                                    if (f == null) {
                                        toast = "打开编辑失败（可能未登录或帖子不可编辑）"
                                    } else {
                                        editPost = p2
                                        editSubject = f.subject.ifBlank { title }
                                        editBody = f.message
                                    }
                                }
                            },
                            onOnlyAuthor = { p2 ->
                                onlyAuthor = p2.author
                                actionPost = null
                            },
                            onDelete = { p2 ->
                                actionPost = null
                                scope.launch {
                                    val r = cn.mce.starlight.data.PostActions.deletePost(tid, p2.pid)
                                    toast = r.message ?: if (r.ok) "已删除" else "删除失败"
                                    if (r.ok) { page = 1; load(1, keepOnError = true) }
                                }
                            },
                        )
                    }
                    // v0.4.6：原生编辑弹窗（预填原始 BBCode，原样提交）
                    // v0.4.6：编辑弹窗已拆到 ui/ThreadDetailDialogs.kt
                    editPost?.let { post ->
                        EditPostDialog(
                            post = post,
                            busy = editBusy,
                            initialSubject = editSubject,
                            initialBody = editBody,
                            onDismiss = { if (!editBusy) editPost = null },
                            onSave = { subj, body ->
                                editSubject = subj
                                editBody = body
                                editBusy = true
                                scope.launch {
                                    val r = cn.mce.starlight.data.PostEditClient.submit(tid, post.pid, subj, body)
                                    editBusy = false
                                    if (r.ok) {
                                        editPost = null
                                        toast = "已保存"
                                        page = 1
                                        load(1, keepOnError = true)
                                    } else {
                                        toast = r.message ?: "保存失败"
                                    }
                                }
                            },
                        )
                    }
                    // v0.4.6：收藏分组/备注
                    // v0.4.6：收藏分组/备注弹窗已拆到 ui/ThreadDetailDialogs.kt
                    if (showFavDialog) {
                        FavoriteNoteDialog(
                            initialGroup = favGroup,
                            initialNote = favNote,
                            onDismiss = { showFavDialog = false },
                            onSave = { group, note ->
                                favGroup = group
                                favNote = note
                                cn.mce.starlight.core.PostFavoriteStore.put(tid, title, group, note)
                                // v0.4.7：收藏即缓存正文，断网可读
                                scope.launch {
                                    runCatchingCancellable {
                                        repo.cacheThreadHtml(
                                            tid, 1,
                                            cn.mce.starlight.data.Net.BASE + "/forum.php?mod=viewthread&tid=" + tid,
                                        )
                                    }
                                }
                                showFavDialog = false
                                toast = "已保存收藏分组/备注"
                            },
                        )
                    }
                    // v0.4.7：分享面板
                    if (showShare) {
                        val pageUrl = cn.mce.starlight.data.Net.BASE + "/forum.php?mod=viewthread&tid=" + tid
                        val cardAuthor = (state as? DetailState.Content)?.detail?.posts?.firstOrNull()?.author ?: ""
                        val cardBoard = (state as? DetailState.Content)?.detail?.fid?.let { fid ->
                            cn.mce.starlight.data.Boards.all.firstOrNull { it.fid == fid }?.name
                        } ?: ""
                        val shareText = buildString {
                            append(title)
                            append("\n作者：").append(cardAuthor)
                            if (cardBoard.isNotBlank()) append("\n来源：MCE 星光班 · ").append(cardBoard)
                            append("\n").append(pageUrl)
                        }
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showShare = false },
                            title = { Text("分享帖子") },
                            text = {
                                androidx.compose.foundation.layout.Column(
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(shareText, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    runCatchingCancellable {
                                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("帖子分享", shareText))
                                    }
                                    showShare = false
                                    toast = "分享文案已复制"
                                }) { Text("复制文案") }
                            },
                            dismissButton = {
                                androidx.compose.foundation.layout.Row {
                                    androidx.compose.material3.TextButton(onClick = {
                                        showShare = false
                                        // v0.4.7：带帖子首图的分享卡片（异步加载封面）
                                        scope.launch {
                                            val coverUrl = (state as? DetailState.Content)?.detail?.posts.orEmpty()
                                                .flatMap { p -> p.blocks.filterIsInstance<cn.mce.starlight.data.ContentBlock.Image>() }
                                                .firstOrNull()?.url
                                            val uri = runCatchingCancellable {
                                                cn.mce.starlight.ui.ShareCard.createWithCover(
                                                    ctx, tid, title, cardAuthor, cardBoard, coverUrl,
                                                )
                                            }.getOrNull()
                                            val send = if (uri != null) android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            } else android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                            }
                                            runCatchingCancellable { ctx.startActivity(android.content.Intent.createChooser(send, "分享帖子")) }
                                        }
                                    }) { Text("分享卡片") }
                                    androidx.compose.material3.TextButton(onClick = {
                                        showShare = false
                                        // v0.4.7：复制卡片图片到剪贴板（部分应用可直接粘贴图片）
                                        scope.launch {
                                            val coverUrl2 = (state as? DetailState.Content)?.detail?.posts.orEmpty()
                                                .flatMap { p -> p.blocks.filterIsInstance<cn.mce.starlight.data.ContentBlock.Image>() }
                                                .firstOrNull()?.url
                                            val uri2 = runCatchingCancellable {
                                                cn.mce.starlight.ui.ShareCard.createWithCover(
                                                    ctx, tid, title, cardAuthor, cardBoard, coverUrl2,
                                                )
                                            }.getOrNull()
                                            if (uri2 != null) {
                                                runCatchingCancellable {
                                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                                        as android.content.ClipboardManager
                                                    cm.setPrimaryClip(android.content.ClipData.newUri(ctx.contentResolver, "帖子分享卡片", uri2))
                                                }
                                                toast = "卡片图片已复制"
                                            } else {
                                                toast = "卡片生成失败"
                                            }
                                        }
                                    }) { Text("复制图片") }
                                    androidx.compose.material3.TextButton(onClick = {
                                        showShare = false
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                        }
                                        runCatchingCancellable { ctx.startActivity(android.content.Intent.createChooser(send, "分享帖子")) }
                                    }) { Text("文字分享") }
                                }
                            },
                        )
                    }
            if (viewerList.isNotEmpty()) {
                ImageViewerDialog(urls = viewerList, startIndex = viewerIndex) { viewerList = emptyList() }
            }

        // v0.4.13：按用户要求保留右下角「赞赏」悬浮按钮（操作行不再重复放入）
        detail?.let { d ->
            val opPid = d.posts.firstOrNull()?.pid
            if (opPid != null) {
                TextButton(
                    onClick = {
                        scope.launch {
                            val r = RateClient.loadForm(tid, opPid)
                            val f = r.form
                            if (f == null) {
                                toast = r.message ?: "赞赏表单加载失败（可能未登录）"
                            } else {
                                rateIsReward = true
                                ratePid = opPid
                                rateForm = f
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 128.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(20.dp),
                        ),
                ) {
                    Text(
                        "赞赏",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        // v0.4.7：回帖发送逻辑（UI 已抽到 ReplyComposer）
        fun sendReply() {
            val d = detail ?: return
            val fid = d.fid ?: return
            sending = true
            val aids = replyImages.map { it.second }
            val message = buildString {
                val body = replyText.text.trim()
                replyTo?.let { target ->
                    val quoteBody = target.contentText.trim().replace("\n", " ").take(300)
                    val quoteTime = target.dateText ?: target.floorLabel ?: ""
                    append("[quote][size=2][url=forum.php?mod=redirect&goto=findpost&pid=")
                    append(target.pid)
                    append("&ptid=").append(tid)
                    append("][color=#999999]").append(target.author).append(" 发表于 ")
                    append(quoteTime).append("[/color][/url][/size]")
                    append(quoteBody).append("[/quote]\n")
                }
                if (body.isNotEmpty()) append(body)
                aids.forEach { aid ->
                    if (isNotEmpty()) append('\n')
                    append("[attach]").append(aid).append("[/attach]")
                }
            }
            scope.launch {
                // v0.4.8：弱网失败自动重试一次（仅网络类错误）
                var r = PostActions.reply(tid, fid, message, replyTo?.pid, aids = aids)
                if (!r.ok && cn.mce.starlight.core.RetryPolicy.shouldRetry(r.message)) {
                    toast = "网络较弱，正在重试…"
                    kotlinx.coroutines.delay(900)
                    r = PostActions.reply(tid, fid, message, replyTo?.pid, aids = aids)
                }
                sending = false
                toast = r.message
                if (r.ok) {
                    // v0.4.9：乐观插入自己的回复，先立刻可见；随后后台强制刷新对齐服务端
                    // v0.4.19：之前本地块的 blocks 留空 → 显示空白「我 / 刚刚」；
                    // 且带引用回复时服务端 contentText 是「引用+正文」，旧合并规则永远对不上，
                    // 空白占位会一直留在列表末尾。现在按 BBCode 渲染本地正文，并记录发送前的
                    // 最大 pid 作为合并基线（见 LocalReplyMerge）。
                    val myText = replyText.text.trim()
                    val myBlocks = cn.mce.starlight.data.LocalReplyMerge.previewBlocks(myText)
                    val myPlain = myBlocks.filterIsInstance<ContentBlock.Text>()
                        .joinToString("\n") { it.text }.trim()
                    val myDetail = (state as? DetailState.Content)?.detail
                    val myBasePid = myDetail?.posts?.filter { it.pid > 0 }?.maxOfOrNull { it.pid } ?: 0
                    // v0.4.25：先记到本地 pending，进入“我的回复”时立即显示“刚刚”，
                    // 服务端索引到新回复（pid 超过基线且正文匹配）后自动移除。
                    if (myPlain.isNotBlank()) {
                        cn.mce.starlight.data.PendingMyReplies.record(
                            tid = tid,
                            title = myDetail?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                            content = myPlain,
                            baselinePid = myBasePid,
                        )
                    }
                    (state as? DetailState.Content)?.let { st ->
                        val lastPost = st.detail.posts.lastOrNull()
                        if (myPlain.isNotBlank() && lastPost != null) {
                            val localPid = -System.currentTimeMillis().toInt()
                            val basePid = myBasePid
                            val local = lastPost.copy(
                                pid = localPid,
                                uid = cn.mce.starlight.core.SessionStore.uid,
                                author = "我",
                                avatarUrl = cn.mce.starlight.core.SessionStore.avatarUrl,
                                contentHtml = "",
                                contentText = myPlain,
                                images = myBlocks.filterIsInstance<ContentBlock.Image>().map { it.url },
                                blocks = myBlocks,
                                floorLabel = "刚刚",
                                dateText = "刚刚",
                                isOp = false,
                            )
                            pendingLocalReplies = pendingLocalReplies + local
                            pendingLocalBaselines = pendingLocalBaselines + (localPid to basePid)
                            state = DetailState.Content(st.detail.copy(posts = st.detail.posts + local))
                            runCatchingCancellable { detailListState.scrollToItem(st.detail.posts.size) }
                        }
                    }
                    replyText = TextFieldValue("")
                    replyTo = null
                    replyImages.clear()
                    keyboard?.hide()
                    focusManager.clearFocus()
                    reloadKeepScroll(scrollToBottom = true, noCache = true)
                }
            }
        }

        // v0.4.7：回帖输入区（抽到 ui/ReplyComposer.kt）
        detail?.let { d ->
            ReplyComposer(
                fid = d.fid,
                replyText = replyText,
                onReplyTextChange = { replyText = it },
                replyToAuthor = replyTo?.author,
                onCancelReply = { replyTo = null },
                sending = sending,
                canSend = replyText.text.isNotBlank() || replyImages.isNotEmpty(),
                onSend = { sendReply() },
                images = replyImages,
                onRemoveImage = { replyImages.remove(it) },
                uploadingImage = uploadingImage,
                onPickImage = {
                    if (!androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
                            .isPhotoPickerAvailable(pickContext)
                    ) {
                        android.widget.Toast.makeText(
                            pickContext,
                            "长按图片可多选，选完点右上角「选择」",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                    pickReplyImages.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                onOpenSmiley = { keyboard?.hide(); showSmiley = true },
                onOpenMention = {
                    keyboard?.hide()
                    showMention = true
                    // v0.4.13：加载最近私信联系人（与发帖页 @ 面板一致）
                    scope.launch {
                        mentionRecent = runCatchingCancellable {
                            cn.mce.starlight.data.PersonalClient.loadPm(1)
                        }.getOrDefault(emptyList())
                    }
                },
                focusRequester = replyFocus,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        toast?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 132.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }

    // 表情弹窗（与发帖页共用 SmileyPickerDialog）
    if (showSmiley) {
        SmileyPickerDialog(
            sets = smileySets,
            selectedIndex = smileySetIndex,
            onSelectSet = { smileySetIndex = it },
            onPick = { smiley ->
                replyText = replyText.insertAtCursor(smiley.code)
                showSmiley = false
            },
            customEmojis = customEmojis,
            onAddCustom = { pickCustomEmoji.launch("image/*") },
            onDeleteCustom = { f ->
                cn.mce.starlight.core.CustomEmojiStore.delete(f)
                customEmojis = cn.mce.starlight.core.CustomEmojiStore.list()
            },
            onPickCustom = { file ->
                showSmiley = false
                val uploadFid2 = detail?.fid
                if (uploadFid2 == null) {
                    toast = "该板块不支持贴图"
                } else {
                    scope.launch {
                        uploadingImage = true
                        try {
                            val bytes = file.readBytes()
                            val mime = PostActions.mimeTypeForBytes(bytes, file.name)
                            val result = PostActions.uploadImage(
                                uploadFid2,
                                tid,
                                bytes,
                                "emoji_${System.currentTimeMillis()}.${PostActions.extensionForMime(mime)}",
                                contentType = mime,
                            )
                            val aid = result.aid
                            if (result.ok && aid != null) {
                                replyImages.add(android.net.Uri.fromFile(file) to aid)
                                toast = "表情已加入回复"
                            } else {
                                toast = "表情上传失败：" + (result.error?.take(60) ?: "未知原因")
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            toast = "表情上传失败：" + (e.message?.take(60) ?: "未知错误")
                        } finally {
                            uploadingImage = false
                        }
                    }
                }
            },
            onDismiss = { showSmiley = false },
        )
    }

    // @ 提及弹窗：从本页楼层作者里选人，插入 Discuz @ BBCode
    if (showMention) {
        AlertDialog(
            onDismissRequest = { showMention = false },
            title = { Text("选择要 @ 的人") },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (mentionAuthors.isEmpty()) {
                        Text("本页还没有可 @ 的楼层作者", style = MaterialTheme.typography.bodySmall)
                    }
                    mentionAuthors.forEach { post ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    replyText = replyText.insertAtCursor(mentionBbcode(post.uid, post.author))
                                    showMention = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = post.author,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = post.floorLabel.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // v0.4.13：最近私信联系人（联系人面板不再只在本页作者里选）
                    if (mentionRecent.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Text(
                            "最近联系人",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        mentionRecent.forEach { pm ->
                            val name = pmPeerName(pm.title)
                            if (name.isNotBlank()) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            replyText = replyText.insertAtCursor("@$name ")
                                            showMention = false
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    replyText = replyText.insertAtCursor("@")
                    showMention = false
                }) { Text("只输入 @") }
            },
            dismissButton = {
                TextButton(onClick = { showMention = false }) { Text("取消") }
            },
        )
    }

    // v0.4.12：打赏明细弹窗（点「已有 N 人打赏楼主」打开）
    if (showRewardList) {
        val ratings = (state as? DetailState.Content)?.detail?.ratings
        AlertDialog(
            onDismissRequest = { showRewardList = false },
            title = { Text("打赏/评分明细") },
            text = {
                val entries = ratings?.entries.orEmpty()
                if (entries.isEmpty()) {
                    Text("暂无明细")
                } else {
                    Column(
                        Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        entries.forEach { e ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.name, style = MaterialTheme.typography.bodyMedium)
                                    e.reason?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    e.amount,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRewardList = false }) { Text("关闭") }
            },
        )
    }

    // 评分 / 赞赏弹窗
    val form = rateForm
    if (form != null) {
        RateDialog(
            form = form,
            onDismiss = { rateForm = null; ratePid = null },
            onSubmit = { score, reason ->
                rateForm = null
                scope.launch {
                    // v0.3.9：赞赏/评分的「赞赏人数」在提交前后用来兜底确认是否真的成功
                    // （Discuz 的 AJAX 回包不一定带「评分成功」标记，旧实现只弹一句 toast，
                    //  界面不刷新，用户根本不知道有没有生效）
                    val beforeReward = (state as? DetailState.Content)?.detail?.rewardCount ?: 0
                    val (ok, msg) = RateClient.submit(
                        form,
                        score,
                        reason,
                        successText = if (rateIsReward) "赞赏成功" else "评分成功",
                    )
                    toast = msg
                    // 不管回包判定结果如何，都重新聚合整帖：楼层里的赞赏状态 / 赞赏人数由服务端页面决定
                    // v0.4.7：赞赏/评分后刷新但保持滚动位置（不回到顶部）
                    reloadKeepScroll()
                    if (!ok) {
                        val afterReward = (state as? DetailState.Content)?.detail?.rewardCount ?: 0
                        if (afterReward > beforeReward) toast = "赞赏成功（已刷新赞赏状态）"
                    }
                }
            },
        )
    }
}

/** v0.4.12：帖子操作行的紧凑图标按钮（44dp 级别触控 + 图标 + 文字，选中态轻微弹跳） */
@Composable
private fun ThreadActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "actionActive",
    )
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** v0.4.13：从私信会话标题里取对方名字（与发帖页 @ 面板一致） */
private fun pmPeerName(title: String): String {
    val t = title.trim()
    return when {
        t.startsWith("我对 ") && t.endsWith(" 说") -> t.removePrefix("我对 ").removeSuffix(" 说").trim()
        t.endsWith(" 对我说") -> t.removeSuffix(" 对我说").trim()
        else -> t
    }
}
