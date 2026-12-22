package cn.mce.starlight.ui

import cn.mce.starlight.data.ContentBlock
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ThreadDetail
import cn.mce.starlight.data.ThreadRatings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.26：ThreadDetailScreen 抽出的纯逻辑 */
class ThreadDetailLogicTest {

    private fun post(
        pid: Int,
        author: String = "A",
        uid: Int = 1,
        content: String = "正文",
        isOp: Boolean = false,
        floor: String? = null,
        date: String? = null,
    ) = Post(
        pid = pid,
        uid = uid,
        author = author,
        avatarUrl = null,
        contentHtml = "",
        contentText = content,
        images = emptyList(),
        floorLabel = floor,
        dateText = date,
        isOp = isOp,
    )

    private fun detail(posts: List<Post>, page: Int = 1, hasNextPage: Boolean = false) = ThreadDetail(
        tid = 38042,
        title = "主题",
        replies = 1,
        posts = posts,
        page = page,
        hasNextPage = hasNextPage,
    )

    @Test
    fun buildReplyMessageIncludesQuoteBodyAndAttachments() {
        val target = post(
            pid = 50, author = "张三", content = "原帖内容\n第二行",
            floor = "#3", date = "昨天",
        )
        val message = ThreadDetailLogic.buildReplyMessage(
            tid = 38042,
            body = "我的回复",
            replyTo = target,
            aids = listOf("100", "200"),
        )

        assertEquals(
            "[quote][size=2][url=forum.php?mod=redirect&goto=findpost&pid=50&ptid=38042]" +
                "[color=#999999]张三 发表于 昨天[/color][/url][/size]原帖内容 第二行[/quote]\n" +
                "我的回复\n[attach]100[/attach]\n[attach]200[/attach]",
            message,
        )
    }

    @Test
    fun buildReplyMessageWithoutQuoteStartsWithBody() {
        val message = ThreadDetailLogic.buildReplyMessage(
            tid = 1, body = "  hi  ", replyTo = null, aids = emptyList(),
        )
        assertEquals("hi", message)
    }

    @Test
    fun optimisticReplyPostUsesCurrentUserAndBlocks() {
        val last = post(pid = 10, content = "旧内容", floor = "#9", date = "今天")
        val blocks = listOf(ContentBlock.Text("新内容"), ContentBlock.Image("https://img"))
        val local = ThreadDetailLogic.buildOptimisticReplyPost(
            lastPost = last,
            plain = "新内容",
            blocks = blocks,
            uid = 7,
            avatarUrl = "avatar",
            localPid = -1,
        )

        assertEquals(-1, local.pid)
        assertEquals(7, local.uid)
        assertEquals("我", local.author)
        assertEquals("avatar", local.avatarUrl)
        assertEquals("新内容", local.contentText)
        assertEquals(listOf("https://img"), local.images)
        assertEquals(blocks, local.blocks)
        assertEquals("刚刚", local.floorLabel)
        assertEquals("刚刚", local.dateText)
        assertFalse(local.isOp)
    }

    @Test
    fun filterPostsForDisplayAppliesFiltersAndReverse() {
        val op = post(1, author = "楼主", isOp = true)
        val a1 = post(2, author = "A")
        val b = post(3, author = "B")
        val a2 = post(4, author = "A")
        val posts = listOf(op, a1, b, a2)

        assertEquals(listOf(op), ThreadDetailLogic.filterPostsForDisplay(posts, true, null, false))
        assertEquals(
            listOf(a1, a2),
            ThreadDetailLogic.filterPostsForDisplay(posts, false, "A", false),
        )
        assertEquals(
            listOf(a2, b, a1, op),
            ThreadDetailLogic.filterPostsForDisplay(posts, false, null, true),
        )
    }

    @Test
    fun mergeRefreshedDetailKeepsCachedFields() {
        val ratings = ThreadRatings(count = 1, total = "5", entries = emptyList())
        val old = detail(listOf(post(1))).copy(ratings = ratings, views = 12, rewardCount = 2)
        val incoming = detail(listOf(post(2)))

        val merged = ThreadDetailLogic.mergeRefreshedDetail(old, incoming)

        assertEquals(ratings, merged.ratings)
        assertEquals(12, merged.views)
        assertEquals(2, merged.rewardCount)
        assertEquals(listOf(2), merged.posts.map { it.pid })
        assertEquals(incoming, ThreadDetailLogic.mergeRefreshedDetail(null, incoming))
    }

    @Test
    fun mergeRefreshedDetailKeepsPostRatings() {
        val entry = cn.mce.starlight.data.RatingEntry(7, "甲", null, "+2", "很好")
        val postRatings = mapOf(1 to ThreadRatings(1, "+2", listOf(entry)))
        val old = detail(listOf(post(pid = 1, uid = 7))).copy(postRatings = postRatings)
        val incoming = detail(listOf(post(pid = 1, uid = 7)))

        assertEquals(
            postRatings,
            ThreadDetailLogic.mergeRefreshedDetail(old, incoming).postRatings,
        )
    }

    @Test
    fun mergeMoreDetailDedupesPostsAndKeepsDetails() {
        val old = detail(listOf(post(1), post(2))).copy(views = 30, page = 1, hasNextPage = true)
        val incoming = detail(listOf(post(2), post(3)), page = 2, hasNextPage = true)

        val merged = ThreadDetailLogic.mergeMoreDetail(old, incoming)

        assertEquals(listOf(1, 2, 3), merged.posts.map { it.pid })
        assertEquals(2, merged.page)
        assertTrue(merged.hasNextPage)
        assertEquals(30, merged.views)
    }

    @Test
    fun reconcilePendingRepliesDropsAlignedReplyAndBaseline() {
        val local = post(pid = -1, uid = 7, content = "新回复")
        val server = listOf(post(pid = 1, uid = 2), post(pid = 150, uid = 7, content = "新回复"))
        val result = ThreadDetailLogic.reconcilePendingReplies(
            posts = server,
            pendingReplies = listOf(local),
            baselines = mapOf(-1 to 100),
        )

        assertTrue(result.pendingReplies.isEmpty())
        assertTrue(result.baselines.isEmpty())
        assertEquals(listOf(1, 150), result.posts.map { it.pid })
    }

    @Test
    fun reconcilePendingRepliesKeepsUnmatchedReplyAtEnd() {
        val local = post(pid = -1, uid = 7, content = "新回复")
        val server = listOf(post(pid = 1, uid = 2), post(pid = 90, uid = 7, content = "旧回复"))
        val result = ThreadDetailLogic.reconcilePendingReplies(
            posts = server,
            pendingReplies = listOf(local),
            baselines = mapOf(-1 to 100),
        )

        assertEquals(listOf(-1), result.pendingReplies.map { it.pid })
        assertEquals(mapOf(-1 to 100), result.baselines)
        assertEquals(listOf(1, 90, -1), result.posts.map { it.pid })
    }
}
