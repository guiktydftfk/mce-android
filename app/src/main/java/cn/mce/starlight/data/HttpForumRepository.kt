package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Forum repository: all requests go through GenericPageClient
 * (single network stack, cookies saved on every redirect hop).
 */
class HttpForumRepository(
    private val baseHost: String = Net.BASE,
) : ForumRepository {

    companion object {
        const val MOBILE_UA = Net.MOBILE_UA

        /** v0.4.1：全板块最新主题缓存（companion 共享，启动预热线程与首页实例共用） */
        @Volatile
        private var latestAllCache: Pair<Long, List<ThreadSummary>>? = null

        /** 启动预热：后台拉一次全板块最新页填缓存，首页刷新直接命中 */
        suspend fun prewarmLatestAllBoards() {
            runCatchingCancellable { HttpForumRepository().loadLatestAllBoards() }
        }
    }

    override suspend fun loadBoards(): List<ForumBoard> = Boards.all

    override suspend fun loadThreads(fid: Int, page: Int, filter: String?): ForumPage =
        withContext(Dispatchers.IO) {
            val extra = when (filter) {
                "lastpost" -> "&filter=lastpost&orderby=lastpost"
                "heat" -> "&filter=heat&orderby=heats"
                "digest" -> "&filter=digest&digest=1"
                else -> ""
            }
            val url = "$baseHost/forum.php?mod=forumdisplay&fid=$fid&page=$page$extra&t=${System.currentTimeMillis()}"
            MobileForumParser.parse(fetch(url), url, page)
        }

    override suspend fun loadGuide(view: String, page: Int): ForumPage =
        withContext(Dispatchers.IO) {
            val url = "$baseHost/forum.php?mod=guide&view=$view&page=$page&t=${System.currentTimeMillis()}"
            MobileForumParser.parse(fetch(url), url, page)
        }

    // v0.4.4：帖子详情页 1 缓存（返回列表再点进同一帖可秒开）
    private val detailCache = java.util.concurrent.ConcurrentHashMap<Int, Pair<Long, ThreadDetail>>()
    // v0.4.4：评分缓存（评分变化很少，避免每次进帖都补抓电脑版页面）
    private val ratingsCache = java.util.concurrent.ConcurrentHashMap<Int, Pair<Long, ThreadRatingsBundle?>>()

    private fun cachedDetail(tid: Int): ThreadDetail? {
        val entry = detailCache[tid] ?: return null
        if (System.currentTimeMillis() - entry.first > 3 * 60_000L) { detailCache.remove(tid); return null }
        return entry.second
    }

    private fun putDetail(tid: Int, detail: ThreadDetail) {
        if (detailCache.size > 5) detailCache.clear()
        detailCache[tid] = System.currentTimeMillis() to detail
    }
    /** v0.4.7：帖子阅读数（来自电脑版页面「查看 N」）；缓存 1 小时过期 */
    private val viewsCache = java.util.concurrent.ConcurrentHashMap<Int, Pair<Long, Int>>()

    fun viewsOf(tid: Int): Int? {
        val e = viewsCache[tid] ?: return null
        if (System.currentTimeMillis() - e.first > 60 * 60_000L) {
            viewsCache.remove(tid)
            return null
        }
        return e.second
    }

    private fun putViews(tid: Int, views: Int) {
        if (viewsCache.size > 100) viewsCache.clear()
        viewsCache[tid] = System.currentTimeMillis() to views
    }

    private fun cachedRatings(tid: Int): Pair<Boolean, ThreadRatingsBundle?> {
        val entry = ratingsCache[tid] ?: return false to null
        if (System.currentTimeMillis() - entry.first > 10 * 60_000L) { ratingsCache.remove(tid); return false to null }
        return true to entry.second
    }

    private fun putRatings(tid: Int, ratings: ThreadRatingsBundle?) {
        if (ratingsCache.size > 50) ratingsCache.clear()
        ratingsCache[tid] = System.currentTimeMillis() to ratings
    }

    /** v0.4.5：抓帖子页；网络失败时用磁盘缓存兜底（离线可读） */
    /** v0.4.7：供收藏等场景预热正文缓存（公开包装） */
    suspend fun cacheThreadHtml(tid: Int, page: Int, url: String): String = fetchThreadHtml(tid, page, url)

    private suspend fun fetchThreadHtml(tid: Int, page: Int, url: String): String =
        runCatchingCancellable { fetch(url).also { cn.mce.starlight.core.ThreadHtmlCache.put(tid, page, it) } }
            .getOrElse { e ->
                val cached = cn.mce.starlight.core.ThreadHtmlCache.get(tid, page)
                if (cached != null) {
                    cn.mce.starlight.core.DiagLog.record("thread-offline", e)
                    cached
                } else {
                    throw e
                }
            }

    /**
     * v0.4.8：提交「需要密码」帖子的密码。
     * 论坛把密码校验绑定在 viewthread 表单里，提交成功后返回的 HTML 就是正文页面。
     */
    suspend fun submitThreadPassword(
        tid: Int,
        form: PageBlock.Form,
        password: String,
    ): ThreadDetail = withContext(Dispatchers.IO) {
        val fields = form.fields.map { (k, v) ->
            if (k == "password") k to password else k to v
        }.filter { (k, v) -> k != "password" || v.isNotBlank() }.distinctBy { it.first }
        val html = GenericPageClient.submit(form.copy(fields = fields))
            ?: throw IOException("密码提交失败，请检查网络后重试")
        val url = "$baseHost/forum.php?mod=viewthread&tid=$tid"
        val detail = ThreadDetailParser.parse(html, url, tid, 1)
        if (!detail.passwordRequired) putDetail(tid, detail)
        detail
    }

    /** v0.4.6：评分卡片所需的电脑版页面单独加载（延迟到内容渲染后，避免和图片抢带宽） */
    suspend fun loadRatings(tid: Int, noCache: Boolean = false): ThreadRatingsBundle = withContext(Dispatchers.IO) {
        val (hit, cached) = if (noCache) false to null else cachedRatings(tid)
        val haveViews = viewsOf(tid) != null
        // 评分与阅读数都已有缓存 → 直接返回
        if (hit && haveViews) return@withContext cached ?: ThreadRatingsBundle()
        val desktopUrl = "$baseHost/forum.php?mod=viewthread&tid=$tid&mobile=no"
        val desktopHtml = runCatchingCancellable {
            GenericPageClient.get(
                desktopUrl,
                userAgent = Net.DESKTOP_UA,
                isolateCookies = true,
                retryOnFailure = false,
            )
        }.onFailure { cn.mce.starlight.core.DiagLog.record("thread-desktop", it) }.getOrNull()
            ?: return@withContext cached ?: ThreadRatingsBundle()
        // v0.4.30：按「查看: <span>56</span>」结构取阅读数；旧实现对整段 HTML 的正则会先匹配到 class="xi1" 里的 1
        ThreadDetailParser.parseViewsFromDesktopHtml(desktopHtml, desktopUrl)?.let { putViews(tid, it) }
        if (hit) return@withContext cached ?: ThreadRatingsBundle()
        val parsed = runCatchingCancellable {
            ThreadDetailParser.parseRatingsWithPostsFromHtml(desktopHtml, desktopUrl)
        }.onFailure { e -> cn.mce.starlight.core.DiagLog.record("ratings", e) }
            .getOrDefault(ThreadRatingsBundle())
        putRatings(tid, parsed)
        parsed
    }

    override suspend fun loadThreadDetail(tid: Int, page: Int, noCache: Boolean): ThreadDetail =
        withContext(Dispatchers.IO) {
            if (!noCache && page == 1) cachedDetail(tid)?.let { return@withContext it }
            val cacheBust = if (noCache) "&t=${System.currentTimeMillis()}&mobile=2" else ""
            val url = "$baseHost/forum.php?mod=viewthread&tid=$tid&page=$page$cacheBust"
            // v0.4.6：只抓手机页；电脑版（评分）改由 loadRatings() 在内容渲染后单独延迟加载
            val d = ThreadDetailParser.parse(fetchThreadHtml(tid, page, url), url, tid, page)
            // v0.4.30：手机页头自带「17阅读」，先写入阅读数缓存；评分补抓时不再靠猜测
            if (page == 1) d.views?.let { putViews(tid, it) }
            if (!noCache && page == 1) putDetail(tid, d)
            d
        }
    /**
     * v0.4.1：并行拉取**所有板块**的最新一页主题，合并去重后按发布时间倒序。
     * 首页「最新」用它兜底导读延迟收录（用户要求覆盖全部板块）。
     * - 并发 6，避免一次打满论坛导致限流；
     * - 结果带 120 秒内存缓存：首次刷新并行拉全板块，后续刷新直接命中缓存（明显更快）。
     */
    /**
     * v0.4.3：只取「已就绪的全板块缓存」，**绝不等待网络**。
     * 首页首屏用它：缓存没热就跳过全板块合并（返回 null），让首屏只等导读；
     * 同时调用方可以后台触发 [prewarmLatestAllBoards] 补缓存，下次刷新再合并。
     *
     * 背景：0.4.2 把全板块改成「按分组串行」后，冷缓存时首页第一页要等 34 个板块
     * 分 4 组串行拉完（弱网 5s+），用户感知就是「打开应用一直在加载」。
     */
    fun latestAllBoardsIfCached(): List<ThreadSummary>? {
        val cached = latestAllCache
        return if (cached != null && System.currentTimeMillis() - cached.first < 300_000L) cached.second else null
    }

    suspend fun loadLatestAllBoards(): List<ThreadSummary> = withContext(Dispatchers.IO) {
        val cached = latestAllCache
        if (cached != null && System.currentTimeMillis() - cached.first < 300_000L) {
            return@withContext cached.second
        }
        // v0.4.1：按分组优先级顺序拉取：全国交流 → 项目和活动 → 城市板块 → 星光大厅（最后）
        // 组内仍并发（并发 6），组与组之间串行，保证优先级高的板块先返回。
        val all = coroutineScope {
            val collected = mutableListOf<ThreadSummary>()
            val semaphore = Semaphore(6)
            Boards.groups.forEach { (_, boards) ->
                val fids = boards.map { it.fid }.filter { it > 0 }.distinct()
                if (fids.isEmpty()) return@forEach
                val partial = fids.map { fid ->
                    async {
                        semaphore.withPermit {
                            runCatchingCancellable { loadThreads(fid, 1).threads }.getOrDefault(emptyList())
                        }
                    }
                }.awaitAll().flatten()
                collected += partial
            }
            collected
        }
        val merged = all.distinctBy { it.id }
            .sortedWith(
                compareByDescending { cn.mce.starlight.core.FeedTime.parseApproxMs(it.metaText) ?: 0L },
            )
        latestAllCache = System.currentTimeMillis() to merged
        merged
    }

    private fun fetch(url: String): String {
        val html = GenericPageClient.get(url)
        if (GenericPageClient.isBlockedPage(html)) {
            throw IOException("\u8bbf\u95ee\u8fc7\u4e8e\u9891\u7e41\uff0c\u8bf7\u7a0d\u540e\u518d\u8bd5")
        }
        if (GenericPageClient.isLoginPage(html)) {
            throw IOException("\u9700\u8981\u767b\u5f55\uff0c\u8bf7\u5148\u767b\u5f55\u540e\u518d\u8bd5")
        }
        // v0.4.7：站点部分标题存在 &amp;#129402; 之类多重转义（列表/详情都见过），
        // 在交给 Jsoup 前先把 &amp; 循环还原，让数字实体能被正常解码成 emoji。
        var out = html
        if (out.contains("&amp;#")) {
            repeat(3) {
                val next = out.replace("&amp;", "&")
                if (next == out) return@repeat
                out = next
            }
        }
        return out
    }
}
