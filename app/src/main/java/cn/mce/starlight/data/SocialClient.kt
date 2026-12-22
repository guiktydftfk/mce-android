package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

/**
 * 我的勋章 / 我的好友：专用解析，避免通用列表把导航等无关条目也抓进来。
 */
object SocialClient {
    private const val BASE = Net.BASE

    private val uidRegex = Regex("""uid=(\d+)""")
    /** v0.4.7：好友列表分页 */
    private val pageRegex = Regex("""page=(\d+)""")

    /** v0.4.1：勋章墙 —— 补全未解锁勋章 + 进度文案 */
    data class Medal(
        val name: String,
        val desc: String?,
        val image: String?,
        val unlocked: Boolean = true,
        val progress: String? = null,
        /** v0.4.1：条件已满足、可点「领取」（勋章中心里显示「领取」链接） */
        val claimable: Boolean = false,
        /** v0.4.8：领取链接（勋章中心「领取」按钮的 href） */
        val claimUrl: String? = null,
    )

    /** v0.4.8：处理好友请求（同意 / 拒绝），传入提醒里解析出的链接 */
    suspend fun respondFriendRequest(url: String): PostActions.Result = withContext(Dispatchers.IO) {
        val html = runCatchingCancellable {
            GenericPageClient.get(url, retryOnFailure = false)
        }.getOrNull()
            ?: return@withContext PostActions.Result(false, "网络较弱，请稍后重试")
        val ok = DiscuzResponse.isSuccess(html) || html.contains("成功")
        PostActions.Result(ok, if (ok) "处理成功" else (DiscuzResponse.failureMessage(html) ?: "操作失败"))
    }

    /** v0.4.8：领取勋章（GET 领取链接，按 Discuz 响应判定结果） */
    suspend fun claimMedal(medal: Medal): PostActions.Result = withContext(Dispatchers.IO) {
        val url = medal.claimUrl
            ?: return@withContext PostActions.Result(false, "该勋章暂不支持在客户端领取")
        val html = runCatchingCancellable {
            GenericPageClient.get(url, retryOnFailure = false)
        }.getOrNull()
            ?: return@withContext PostActions.Result(false, "网络较弱，请稍后重试")
        val ok = DiscuzResponse.isSuccess(html) || html.contains("领取成功")
        if (ok) {
            PostActions.Result(true, "领取成功")
        } else {
            PostActions.Result(false, DiscuzResponse.failureMessage(html) ?: "领取失败，可能条件还未满足")
        }
    }

    /** v0.4.1：好友增加在线状态（true=在线 / false=离线 / null=未知） */
    data class Friend(
        val uid: Int,
        val name: String,
        val avatar: String?,
        val extra: String?,
        val online: Boolean? = null,
    )

    /** 勋章墙：只保留带勋章图标的条目 */
    suspend fun loadMedals(): List<Medal> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            // 已获得（我的勋章页）
            val earned = loadEarnedMedals()
            // 全量（勋章中心，含未获得 / 可领取）
            val center = loadMedalCenter()
            val merged = LinkedHashMap<String, Medal>()
            earned.forEach { merged[it.name] = it }
            val ownedNames = earned.mapTo(HashSet()) { it.name }
            center.forEach { c ->
                val e = merged[c.name]
                merged[c.name] = if (e != null) {
                    // 已拥有 → 一律点亮（即便勋章中心还挂着“领取”按钮）
                    e.copy(unlocked = true, claimable = false, progress = null, desc = e.desc ?: c.desc)
                } else {
                    c.copy(unlocked = c.unlocked || c.name in ownedNames, claimable = c.claimable && c.name !in ownedNames)
                }
            }
            merged.values.toList()
        }.getOrDefault(emptyList())
    }

    /**
     * 我拥有的勋章 —— 取自「个人资料页」的荣誉勋章区块：
     *   <li><span>荣誉勋章</span><a class="medal_list"><img alt="星宝勋章"><img alt="暑期训练营"></a></li>
     * （手机模板的 home.php?mod=space&do=medal 实测会回落到资料页，所以直接解析资料页最稳）
     */
    private fun loadEarnedMedals(): List<Medal> {
        val urls = listOf(
            "$BASE/home.php?mod=space&do=profile",
            "$BASE/home.php?mod=space&do=medal",
        )
        for (u in urls) {
            val html = runCatchingCancellable { GenericPageClient.get(u) }.getOrNull() ?: continue
            val doc = Jsoup.parse(html, u)
            val list = doc.select("a.medal_list img[src], img[src*=勋章]")
                .mapNotNull { img ->
                    val name = img.attr("alt").trim()
                    if (name.isBlank() || name.length > 20) return@mapNotNull null
                    Medal(name, null, absolutize(img.attr("src")), unlocked = true)
                }.distinctBy { it.name }
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    /**
     * 勋章中心（桌面版 home.php?mod=medal&mobile=no）：
     *   <li><div id="medal_4" class="mg_img"><img alt="超级版主"></div>
     *       <p class="xw1">超级版主</p><p> 已领取|领取|&nbsp; </p></li>
     * 空 <p> = 未获得；有「领取」链接 = 条件已满足待领取；「已领取」= 已点亮。
     */
    private fun loadMedalCenter(): List<Medal> {
        val url = "$BASE/home.php?mod=medal&mobile=no"
        val html = runCatchingCancellable {
            GenericPageClient.get(url, userAgent = Net.DESKTOP_UA, isolateCookies = true)
        }.getOrNull() ?: return emptyList()
        val doc = Jsoup.parse(html, url)
        return doc.select("li:has(div.mg_img), li:has(div[id^=medal_])").mapNotNull { li ->
            val img = li.selectFirst("div.mg_img img, img[src*=medal]") ?: return@mapNotNull null
            val name = li.selectFirst("p.xw1")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: img.attr("alt").trim()
            if (name.isBlank() || name.length > 20) return@mapNotNull null
            val statusText = li.select("p").map { it.text().trim() }.lastOrNull { it.length <= 8 && it != name }.orEmpty()
            val unlocked = statusText.contains("已领取") || statusText.contains("已获得")
            val claimEl = li.selectFirst("a[href*=action=confirm], a[href*=op=apply], a[href*=op=claim]")
            val claimable = !unlocked && claimEl != null
            val kind = li.selectFirst("div.tip p.mtn")?.text()?.trim()
            val desc = li.selectFirst("div.tip p:not(.mtn)")?.text()?.trim()
                ?.takeIf { it.isNotBlank() && it != name && it.length <= 60 }
            val progress = when {
                unlocked -> null
                claimable -> "可领取"
                kind != null -> kind
                else -> null
            }
            Medal(
                name = name,
                desc = desc,
                image = absolutize(img.attr("src")),
                unlocked = unlocked,
                progress = progress,
                claimable = claimable,
            )
        }.distinctBy { it.name }
    }

    /** v0.4.1：桌面版勋章中心（含未获得的全部勋章） */
    private fun loadMedalsDesktop(): List<Medal> {
        val urls = listOf(
            "$BASE/home.php?mod=space&do=medal&mobile=no",
            "$BASE/home.php?mod=medal&mobile=no",
        )
        for ((idx, u) in urls.withIndex()) {
            val html = runCatchingCancellable {
                GenericPageClient.get(u, userAgent = Net.DESKTOP_UA, isolateCookies = true)
            }.getOrNull() ?: continue
            cn.mce.starlight.core.DebugDump.dump("medals_desktop_$idx", html)
            val doc = Jsoup.parse(html, u)
            val boxes = doc.select("li:has(img), div:has(img)")
            val list = boxes.mapNotNull { box ->
                val img = box.selectFirst("img[src]") ?: return@mapNotNull null
                val src = img.attr("src")
                if (!src.contains("medal") && !src.contains("static/image/common/")) return@mapNotNull null
                val name = img.attr("alt").trim().ifBlank {
                    box.selectFirst("h3, h4, dt, .xs2, strong")?.text()?.trim().orEmpty()
                }
                if (name.isBlank() || name.length > 20) return@mapNotNull null
                val text = box.text()
                val locked = text.contains("未获得") || text.contains("未领取") || text.contains("未点亮") ||
                    text.contains("去申请") || text.contains("已过期")
                val progress = Regex("""(\d+\s*/\s*\d+|\d+\s*%)""").find(text)?.value?.trim()
                val desc = box.selectFirst("p, dd, .xg1")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() && it != name && it.length <= 60 }
                Medal(name, desc, Net.absolutize(src), unlocked = !locked, progress = progress)
            }.distinctBy { it.name }
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    /**
     * 好友列表：多入口兜底（不同模板路径不同）。
     * v0.4.7：修复「好友显示不全」—— 旧实现只取第 1 页（touch 模板一页约 20 人），
     * 现在按分页链接继续抓取后续页并合并去重（最多 20 页兜底防死循环）。
     */
    suspend fun loadFriends(): List<Friend> = withContext(Dispatchers.IO) {
        val candidates = listOf(
            "home.php?mod=space&do=friend&view=me",
            "home.php?mod=space&do=friend",
            "home.php?mod=space&do=friend&from=space",
            "home.php?mod=spacecp&ac=friend",
        )
        for (path in candidates) {
            val url = "$BASE/$path"
            val pageHtml = runCatchingCancellable { GenericPageClient.get(url) }.getOrNull() ?: continue
            cn.mce.starlight.core.DebugDump.dump("friends_mobile", pageHtml)
            val first = runCatchingCancellable { parseFriendsHtml(pageHtml, url) }.getOrDefault(emptyList())
            if (first.isEmpty()) continue
            val merged = LinkedHashMap<Int, Friend>()
            first.forEach { merged[it.uid] = it }
            // v0.4.7：touch 模板没有 page= 链接，用「加载更多」按钮
            // <a class="morelink" href="home.php?mod=space&uid=..&do=friend" data-num="2-1">加载更多</a>
            // data-num = "下一页-剩余页数"；按它循环抓取，直到没有更多。
            var guard = 0
            var curHtml = pageHtml
            var curUrl = url
            var lastPage = nextMorePage(curHtml, curUrl)
            while (lastPage != null && guard < 20) {
                guard++
                val href = moreHref(curHtml, curUrl) ?: break
                val pageUrl = if (href.contains("?")) "$href&page=$lastPage" else "$href?page=$lastPage"
                val html = runCatchingCancellable { GenericPageClient.get(pageUrl) }.getOrNull() ?: break
                val batch = runCatchingCancellable { parseFriendsHtml(html, pageUrl) }.getOrDefault(emptyList())
                batch.forEach { f -> merged.putIfAbsent(f.uid, f) }
                curHtml = html
                curUrl = pageUrl
                val next = nextMorePage(curHtml, curUrl)
                if (next == null || next <= lastPage) break
                lastPage = next
            }
            // v0.4.7：部分设备/模板「加载更多」不生效 —— 再用 view=me&page=N 直接翻页兜底
            var fp = 2
            while (fp <= 8) {
                val fbUrl = "$BASE/home.php?mod=space&do=friend&view=me&page=$fp"
                val fbHtml = runCatchingCancellable { GenericPageClient.get(fbUrl) }.getOrNull() ?: break
                val batch = runCatchingCancellable { parseFriendsHtml(fbHtml, fbUrl) }.getOrDefault(emptyList())
                val before = merged.size
                batch.forEach { f -> merged.putIfAbsent(f.uid, f) }
                if (merged.size == before) break
                fp++
            }
            // v0.4.1：好友列表不带在线状态 —— 用「在线好友」页判断（不在其中 = 离线）
            val onlineUids = runCatchingCancellable { loadOnlineFriendUids() }.getOrDefault(emptySet())
            return@withContext merged.values.map { f -> f.copy(online = f.uid in onlineUids) }
        }
        emptyList()
    }

    /**
     * v0.4.7：touch 模板好友页的「加载更多」
     *   <a class="morelink" href="home.php?mod=space&uid=X&do=friend" data-num="2-1">加载更多</a>
     * data-num = "下一页页码-剩余页数"；返回下一页页码，没有更多返回 null。
     */
    private fun nextMorePage(html: String, url: String): Int? {
        val doc = Jsoup.parse(html, url)
        val more = doc.selectFirst("a.morelink[data-num]") ?: return null
        return more.attr("data-num").substringBefore('-').toIntOrNull()
    }

    /** 「加载更多」链接的绝对地址 */
    private fun moreHref(html: String, url: String): String? {
        val doc = Jsoup.parse(html, url)
        val a = doc.selectFirst("a.morelink[href]") ?: return null
        val href = a.attr("abs:href").ifBlank { a.attr("href") }
        return href.takeIf { it.isNotBlank() }
    }

    /**
     * v0.4.1：在线好友 = 单独页面（好友列表本身不显示在线状态）。
     *   home.php?mod=space&do=friend&view=online&type=friend
     * 解析该页出现的 uid 集合；总好友列表里不在集合中的即视为离线。
     */
    private fun loadOnlineFriendUids(): Set<Int> {
        val urls = listOf(
            "$BASE/home.php?mod=space&do=friend&view=online&type=friend",
            "$BASE/home.php?mod=space&do=friend&view=online&type=friend&mobile=no",
        )
        for (u in urls) {
            val html = runCatchingCancellable {
                GenericPageClient.get(u, userAgent = if (u.contains("mobile=no")) Net.DESKTOP_UA else null, isolateCookies = true)
            }.getOrNull() ?: continue
            val doc = Jsoup.parse(html, u)
            val uids = doc.select("a[href*=uid=]").mapNotNull { a ->
                uidRegex.find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
            }.toSet()
            if (uids.isNotEmpty()) return uids
        }
        return emptySet()
    }

    /**
     * 实测结构（touch 模板）：
     *   <ul id="alist" class="pagelist friend">
     *     <li><div class="locker" id="locker_2499">
     *       <a class="friendavatar"><img class="user_avatar" src="avatar.php?uid=2499"></a>
     *       <h1><a href="...uid=2499&do=profile">Brian</a></h1>
     *       <p>最近主题/签名</p>
     *       <div class="friend_mg">…消息/招呼/备注/分组/删除…</div>
     */
    private fun parseFriendsHtml(html: String, url: String): List<Friend> {
        val doc = Jsoup.parse(html, url)

        val items = doc.select("ul#alist > li")
            .ifEmpty { doc.select("li:has(a.friendavatar), li:has(img.user_avatar)") }

        return items.mapNotNull { li ->
            val avatarImg = li.selectFirst("img.user_avatar, a.friendavatar img")
                ?: return@mapNotNull null
            val link = li.selectFirst("h1 a") ?: li.selectFirst("a.friendavatar")
                ?: return@mapNotNull null
            val uid = uidRegex.find(link.attr("href"))
                ?.groupValues?.get(1)?.toIntOrNull()
                ?: uidRegex.find(avatarImg.attr("src"))
                    ?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val name = link.text().trim()
                .ifBlank { avatarImg.attr("alt").trim() }
                .ifBlank { li.selectFirst("h1, h2")?.text()?.trim().orEmpty() }
            if (name.isBlank() || name.length > 24) return@mapNotNull null
            val extra = li.selectFirst("p")?.text()?.trim()?.takeIf { it.isNotBlank() }
            // v0.4.1：在线状态（em.online / .online / 文本「在线」「离线」）
            val textAll = li.text()
            val online = when {
                li.selectFirst(".online, em.online, .user_online, i[class*=online]") != null -> true
                textAll.contains("在线") -> true
                textAll.contains("离线") -> false
                else -> null
            }
            Friend(uid, name, absolutize(avatarImg.attr("src")), extra, online)
        }.distinctBy { it.uid }
    }
    private fun absolutize(src: String): String = Net.absolutize(src)
}
