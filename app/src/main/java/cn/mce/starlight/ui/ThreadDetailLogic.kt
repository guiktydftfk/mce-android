package cn.mce.starlight.ui

import cn.mce.starlight.data.ContentBlock
import cn.mce.starlight.data.LocalReplyMerge
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ThreadDetail

/**
 * v0.4.26：从 ThreadDetailScreen 抽出的纯逻辑，便于单测和不依赖 Compose 复用。
 * 这里不修改任何全局状态；状态的写入仍由界面层负责。
 */
internal object ThreadDetailLogic {

    /** 构造回帖 BBCode（引用 + 正文 + 附件） */
    fun buildReplyMessage(tid: Int, body: String, replyTo: Post?, aids: List<String>): String {
        val trimmedBody = body.trim()
        val out = StringBuilder()
        replyTo?.let { target ->
            val quoteBody = target.contentText.trim().replace("\n", " ").take(300)
            val quoteTime = target.dateText ?: target.floorLabel ?: ""
            out.append("[quote][size=2][url=forum.php?mod=redirect&goto=findpost&pid=")
            out.append(target.pid)
            out.append("&ptid=").append(tid)
            out.append("][color=#999999]").append(target.author).append(" 发表于 ")
            out.append(quoteTime).append("[/color][/url][/size]")
            out.append(quoteBody).append("[/quote]\n")
        }
        if (trimmedBody.isNotEmpty()) out.append(trimmedBody)
        aids.forEach { aid ->
            if (out.isNotEmpty()) out.append('\n')
            out.append("[attach]").append(aid).append("[/attach]")
        }
        return out.toString()
    }

    /** 本地乐观插入的自己的楼层 */
    fun buildOptimisticReplyPost(
        lastPost: Post,
        plain: String,
        blocks: List<ContentBlock>,
        uid: Int?,
        avatarUrl: String?,
        localPid: Int = -System.currentTimeMillis().toInt(),
    ): Post = lastPost.copy(
        pid = localPid,
        uid = uid,
        author = "我",
        avatarUrl = avatarUrl,
        contentHtml = "",
        contentText = plain,
        images = blocks.filterIsInstance<ContentBlock.Image>().map { it.url },
        blocks = blocks,
        floorLabel = "刚刚",
        dateText = "刚刚",
        isOp = false,
    )

    /** 只看楼主 / 只看某作者 / 倒序 */
    fun filterPostsForDisplay(
        posts: List<Post>,
        opOnly: Boolean,
        onlyAuthor: String?,
        reverseOrder: Boolean,
    ): List<Post> {
        var shown = posts
        if (opOnly) shown = shown.filter { it.isOp }
        onlyAuthor?.let { a -> shown = shown.filter { it.author == a } }
        if (reverseOrder) shown = shown.reversed()
        return shown
    }

    /** 刷新第 1 页：手机模板不渲染的详情级字段回退到旧值 */
    fun mergeRefreshedDetail(existing: ThreadDetail?, incoming: ThreadDetail): ThreadDetail {
        if (existing == null) return incoming
        return incoming.copy(
            ratings = incoming.ratings ?: existing.ratings,
            postRatings = incoming.postRatings.ifEmpty { existing.postRatings },
            views = incoming.views ?: existing.views,
            rewardCount = incoming.rewardCount ?: existing.rewardCount,
        )
    }

    /** 追加后续页：按 pid 去重，保留旧详情的其他字段 */
    fun mergeMoreDetail(existing: ThreadDetail, incoming: ThreadDetail): ThreadDetail {
        val seen = existing.posts.mapTo(HashSet()) { it.pid }
        val fresh = incoming.posts.filterNot { it.pid in seen }
        return existing.copy(
            posts = existing.posts + fresh,
            page = incoming.page,
            hasNextPage = incoming.hasNextPage,
        )
    }

    data class PendingMerge(
        val pendingReplies: List<Post>,
        val baselines: Map<Int, Int>,
        val posts: List<Post>,
    )

    /**
     * 合并服务端楼层与本地待对齐回复：
     * - 只拿正 pid 的服务端楼层给 LocalReplyMerge 判断；
     * - 已对齐的本地回复及其基线一起移除；
     * - 返回把待对齐回复续在末尾后的楼层列表。
     */
    fun reconcilePendingReplies(
        posts: List<Post>,
        pendingReplies: List<Post>,
        baselines: Map<Int, Int>,
    ): PendingMerge {
        val serverPosts = posts.filter { it.pid > 0 }
        val stillPending = LocalReplyMerge.stillPending(pendingReplies, serverPosts, baselines)
        val remainingBaselines = if (baselines.isEmpty()) {
            baselines
        } else {
            baselines.filterKeys { id -> stillPending.any { it.pid == id } }
        }
        val finalPosts = if (stillPending.isEmpty()) serverPosts else serverPosts + stillPending
        return PendingMerge(stillPending, remainingBaselines, finalPosts)
    }
}
