package cn.mce.starlight.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

/**
 * 个人中心列表（我的主题 / 我的回复 / 我的收藏 / 消息提醒）。
 * 选择器参考鸿蒙版 DiscuzParser 的实测结构。
 *
 * v0.3.3 批 3：循环内的 `Regex(...)` 全部提升为常量；
 * 收藏/提醒不再对每个 `li` 做 `li.html()` 全量序列化，改用 `:has()` 选择器一次筛出目标条目。
 */
object PersonalClient {
    private const val BASE = Net.BASE

    private val tidRegex = Regex("""(?:ptid|tid)=(\d+)""")
    private val viewTidRegex = Regex("""tid=(\d+)""")
    private val uidRegex = Regex("""uid=(\d+)""")
    private val pidRegex = Regex("""pid=(\d+)""")
    private val dateRegex = Regex("""\d{4}-\d{1,2}-\d{1,2}[^\s<]{0,10}""")
    private val shortTextRegex = Regex("""[^<]{4,30}""")

    data class ReplyItem(
        val tid: Int,
        val title: String,
        val content: String,
        val time: String?,
        /** v0.4.1：所在版块（网页端条目里带 forumdisplay 链接） */
        val forum: String? = null,
        /** v0.4.21：该主题下我最新一条回复的 pid（越大越新），用于按最近回复排序 */
        val lastReplyPid: Int = 0,
    )
    /** 我的回复分页结果；hasMore 来自页面底部的“加载更多”链接 */
    data class ReplyPage(val items: List<ReplyItem>, val hasMore: Boolean)
    data class FavoriteItem(val tid: Int, val title: String, val forumName: String?)
    /** 私信会话条目（v0.3.4） */
    data class PmItem(
        val touid: Int,
        val avatar: String?,
        /** "我对 X 说" / "X 对我说" */
        val title: String,
        val time: String?,
        val preview: String?,
        /** 未读数（span.num；0 表示已读） */
        val unread: Int,
        val url: String,
    )

    data class NoticeItem(
        val avatar: String?,
        val author: String?,
        val time: String?,
        val note: String?,
        val tid: Int?,
        val uid: Int? = null,
        /** v0.4.8：提醒对应楼层 pid（@ / 引用提醒可直达楼层） */
        val pid: Int? = null,
        /** v0.4.8：好友请求提醒（同意 / 拒绝链接） */
        val friendUid: Int? = null,
        val acceptUrl: String? = null,
        val ignoreUrl: String? = null,
    )

    /** 我的主题（沿用帖子列表模板） */
    suspend fun loadMyThreads(page: Int): ForumPage = withContext(Dispatchers.IO) {
        val url = "$BASE/home.php?mod=space&do=thread&view=me&page=$page"
        MobileForumParser.parse(GenericPageClient.get(url), url, page)
    }

    /** 我的回复：li.home_thread_reply */
    suspend fun loadMyReplies(page: Int): List<ReplyItem> = loadMyRepliesPage(page).items

    /**
     * v0.4.24：分页加载“我的回复”。
     * 第 1 页仍使用原 URL；后续页沿用论坛“加载更多”链接的 `order=dateline` 排序参数。
     */
    suspend fun loadMyRepliesPage(page: Int): ReplyPage = withContext(Dispatchers.IO) {
        val url = if (page <= 1) {
            "$BASE/home.php?mod=space&do=thread&view=me&from=space&type=reply&page=$page"
        } else {
            "$BASE/home.php?mod=space&do=thread&view=me&type=reply&order=dateline&from=space&page=$page"
        }
        parseMyRepliesPage(GenericPageClient.get(url))
    }

    /**
     * v0.4.21：解析“我的回复”。
     *
     * 论坛移动端把同一主题下的多条回复合并在一个 li.home_thread_reply 里，但主题顺序按 tid
     * 输出（最新回复的主题不一定在上面）。旧实现直接按页面顺序展示，刚回复的主题会沉在底部，
     * 看起来像“我的回复不更新”。这里按该主题下最后一条回复的 pid（越大越新）倒序排列。
     */
    internal fun parseMyReplies(html: String): List<ReplyItem> =
        parseMyRepliesDoc(Jsoup.parse(html, BASE))

    internal fun parseMyRepliesPage(html: String): ReplyPage {
        val doc = Jsoup.parse(html, BASE)
        return ReplyPage(
            items = parseMyRepliesDoc(doc),
            hasMore = doc.selectFirst("a[class*=morelink]") != null,
        )
    }

    private fun parseMyRepliesDoc(doc: org.jsoup.nodes.Document): List<ReplyItem> =
        doc.select("li.home_thread_reply, li[class*=home_thread_reply]").mapNotNull { li ->
            val link = li.selectFirst("div.mbm a, a[href*=ptid], a[href*=tid]") ?: return@mapNotNull null
            val tid = tidRegex.find(link.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val content = li.selectFirst("p.my_reply, p")?.text()?.trim().orEmpty()
            val time = dateRegex.find(li.text())?.value
            // v0.4.1：版块名（用字面量 contains，避免正则里 ? 的转义坑）
            val forum = li.select("a[href]")
                .firstOrNull { it.attr("href").contains("forumdisplay") && it.text().trim().length in 2..12 }
                ?.text()?.trim()
            // 同一主题下有多条 p.my_reply：链接 pid 越大 = 我最近一次回复越新
            val lastReplyPid = li.select("p.my_reply a[href*=goto=findpost]").mapNotNull { a ->
                pidRegex.find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
            }.maxOrNull() ?: 0
            ReplyItem(tid, link.text().trim(), content, time, forum, lastReplyPid)
        }.sortedWith(
            compareByDescending<ReplyItem> { it.lastReplyPid }
                .thenByDescending { it.tid },
        )

    /** v0.4.24：合并“我的回复”多页结果；同主题保留最新条目，整体按最新回复 pid 倒序 */
    internal fun mergeReplyPages(existing: List<ReplyItem>, incoming: List<ReplyItem>): List<ReplyItem> {
        val byTid = LinkedHashMap<Int, ReplyItem>()
        (existing + incoming).forEach { item ->
            val prev = byTid[item.tid]
            if (prev == null || item.lastReplyPid > prev.lastReplyPid) byTid[item.tid] = item
        }
        return byTid.values.sortedWith(
            compareByDescending<ReplyItem> { it.lastReplyPid }
                .thenByDescending { it.tid },
        )
    }

    /** 我的收藏：带 favid= 的条目 */
    suspend fun loadFavorites(page: Int): List<FavoriteItem> = withContext(Dispatchers.IO) {
        val url = "$BASE/home.php?mod=space&do=favorite&page=$page"
        val doc = Jsoup.parse(GenericPageClient.get(url), url)
        // 先用选择器筛出收藏条目（旧实现遍历所有 li 并逐个 li.html() 只为一次 contains）
        doc.select("li:has(a[href*=favid=])").mapNotNull { li ->
            val href = li.selectFirst("a[href*=tid]")?.attr("href").orEmpty()
            val tid = viewTidRegex.find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val title = li.selectFirst("p a, a[href*=viewthread]")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val forum = li.select("a").map { it.text().trim() }
                .firstOrNull { it.length in 2..12 && it != title }
            FavoriteItem(tid, title, forum)
        }.distinctBy { it.tid }
    }

    /**
     * 私信列表（v0.3.4）：`ul#alist.pmbox li > a.pmtxt`
     * 结构：头像 + span.num（未读）+ div.pm_authi（span.name / span.time）+ div.pmmes（正文摘要）
     */
    suspend fun loadPm(page: Int): List<PmItem> = withContext(Dispatchers.IO) {
        val url = "$BASE/home.php?mod=space&do=pm&page=$page"
        val doc = Jsoup.parse(GenericPageClient.get(url), url)
        val items = doc.select("ul#alist li > a[href*=do=pm], ul.pmbox li a[href*=subop=view]").mapNotNull { a ->
            val href = a.attr("href").replace("&amp;", "&")
            val touid = Regex("""touid=(\d+)""").find(href)?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val avatar = a.selectFirst("img[src*=avatar.php]")?.attr("src")
                ?.takeIf { it.isNotBlank() }?.let(::absolutize)
            val name = a.selectFirst("div.pm_authi span.name")?.text()?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val time = a.selectFirst("div.pm_authi span.time")?.text()?.trim()
            val preview = a.selectFirst("div.pmmes")?.text()?.trim()
            val unread = a.selectFirst("span.num")?.text()?.trim()?.toIntOrNull() ?: 0
            PmItem(
                touid = touid,
                avatar = avatar,
                title = name,
                time = time,
                preview = preview,
                unread = unread,
                url = Net.absolutize(href),
            )
        }
        // 同一个好友可能有多条往来消息：按 touid 合并（保留最新一条，未读数取该会话最大值），
        // 否则"我对他说"和"他对我说"会被 distinctBy 丢掉未读那条 → 新私信弹窗不触发。
        val merged = items.groupBy { it.touid }.values.map { group ->
            val first = group.first()
            first.copy(unread = group.maxOf { it.unread })
        }
        // v0.3.7：论坛手机模板在「APP 里读完私信」后仍会返回 span.num 未读（网页端同样如此，属论坛侧问题），
        // 这里叠加客户端本地已读记录：签名未变的会话未读归零，一旦来新消息签名变化会重新显示未读。
        cn.mce.starlight.core.PmReadStore.overlay(merged)
    }

    /** 消息提醒：li.notice_item（v0.3.10：补 uid，翻页由 UI 逐页拉取合并） */
    /**
     * 消息提醒：li.notice_item（v0.3.10：补 uid，翻页由 UI 逐页拉取合并）。
     * v0.4.8：支持按分类筛选（view = system / post / user / app）。
     */
    suspend fun loadNotices(page: Int, view: String? = null): List<NoticeItem> = withContext(Dispatchers.IO) {
        val viewParam = if (!view.isNullOrBlank()) "&view=$view" else ""
        val url = "$BASE/home.php?mod=space&do=notice&page=$page$viewParam"
        val doc = Jsoup.parse(GenericPageClient.get(url), url)
        parseNoticeItems(doc)
    }

    /** v0.4.8：提醒条目解析（提取为可测试函数） */
    internal fun parseNoticeItems(doc: org.jsoup.nodes.Document): List<NoticeItem> {
        return doc.select("li.notice_item, li[class*=notice_item]").map { li ->
            val avatarLink = li.selectFirst("a.avatars, a[href*=space][href*=uid=]")
            val avatar = li.selectFirst("img[src*=avatar.php]")?.attr("src")
                ?.takeIf { it.isNotBlank() }?.let(::absolutize)
            val time = li.selectFirst("p.notice_time")?.text()
                ?.let { shortTextRegex.find(it)?.value?.trim() }
            val noteBlock = li.selectFirst("div.notice_note")
            val note = noteBlock?.text()?.trim()
            // 旧实现为了拿 fallback 链接会做一次整块 li.html()（每条的 DOM 序列化）
            val linkEl = noteBlock?.selectFirst("a[href*=ptid], a[href*=pid=]") ?: noteBlock?.selectFirst("a[href*=findpost]") ?: li.selectFirst("a[href*=ptid], a[href*=tid]")
            val tid = linkEl?.attr("href")?.let { href ->
                tidRegex.find(href)?.groupValues?.get(1)?.toIntOrNull()
            }
            val author = noteBlock?.selectFirst("a[href*=space]")?.text()?.trim()
            val uid = uidRegex.find(avatarLink?.attr("href").orEmpty())
                ?.groupValues?.get(1)?.toIntOrNull()
            val pid = linkEl?.attr("href")?.let { href ->
                pidRegex.find(href)?.groupValues?.get(1)?.toIntOrNull()
            }
            // v0.4.8：好友请求提醒（同意 / 拒绝链接）
            val friendLinks = li.select("a[href*=ac=friend]").map { it.attr("href").replace("&amp;", "&") }
            val acceptUrl = friendLinks
                .firstOrNull { it.contains("op=add") || it.contains("op=confirm") || it.contains("op=accept") }
                ?.let(::absolutize)
            val ignoreUrl = friendLinks
                .firstOrNull { it.contains("op=ignore") || it.contains("op=del") || it.contains("op=refuse") }
                ?.let(::absolutize)
            val friendUid = friendLinks.firstOrNull()
                ?.let { uidRegex.find(it)?.groupValues?.get(1)?.toIntOrNull() }
                ?: uid
            NoticeItem(avatar, author, time, note, tid, uid, pid, friendUid, acceptUrl, ignoreUrl)
        }
    }

    /** 私信聊天条目：incoming=true 表示对方发来 */
    data class PmMessage(
        val incoming: Boolean,
        val avatar: String?,
        val time: String?,
        val text: String,
    )

    /** 私信会话页（home.php?mod=space&do=pm&subop=view&touid=X） */
    data class PmChat(
        val touid: Int,
        val messages: List<PmMessage>,
        /** 发送表单 action（含 pmid/formhash 等参数） */
        val action: String,
        val formhash: String,
    )

    suspend fun loadPmChat(touid: Int, name: String? = null): PmChat = withContext(Dispatchers.IO) {
        val url = "$BASE/home.php?mod=space&do=pm&subop=view&touid=$touid"
        val doc = Jsoup.parse(GenericPageClient.get(url), url)
        val messages = doc.select("div.friend_msg, div.self_msg").mapNotNull { el ->
            val incoming = el.hasClass("friend_msg")
            val text = el.selectFirst("div.dialog_white, div.dialog_green")?.text()?.trim()
                ?: return@mapNotNull null
            val avatar = el.selectFirst("img[src*=avatar.php]")?.attr("src")
                ?.takeIf { it.isNotBlank() }?.let(::absolutize)
            val time = el.selectFirst("div.date")?.text()?.trim()
            PmMessage(incoming, avatar, time, text)
        }
        val form = doc.selectFirst("form#pmform")
        PmChat(
            touid = touid,
            messages = messages,
            action = form?.attr("action")?.replace("&amp;", "&")
                ?: "home.php?mod=spacecp&ac=pm&op=send&touid=$touid&pmsubmit=yes&mobile=2",
            formhash = form?.selectFirst("input[name=formhash]")?.attr("value")
                ?: Net.formhashOf(doc.outerHtml()).orEmpty(),
        )
    }

    private fun absolutize(src: String): String = Net.absolutize(src)
}
