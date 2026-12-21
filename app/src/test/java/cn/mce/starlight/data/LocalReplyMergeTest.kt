package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.9-beta2：乐观插入的本地回复与刷新结果的合并规则 */
class LocalReplyMergeTest {

    private val me = 4146
    private val other = 3303

    private fun post(pid: Int, uid: Int?, text: String) = Post(
        pid = pid,
        uid = uid,
        author = if (uid == me) "我" else "别人",
        avatarUrl = null,
        contentHtml = "",
        contentText = text,
        images = emptyList(),
        floorLabel = null,
        dateText = null,
        isOp = false,
    )

    @Test
    fun localReplyStaysWhenServerHasNotIndexedIt() {
        val local = listOf(post(-100, me, "刚发的回复"))
        val server = listOf(post(1, other, "别人的回复"))
        val kept = LocalReplyMerge.stillPending(local, server)
        assertEquals(1, kept.size)
        assertEquals(-100, kept[0].pid)
    }

    @Test
    fun localReplyDropsWhenServerReturnsSamePid() {
        val local = listOf(post(-100, me, "刚发的回复"))
        val server = listOf(post(-100, me, "刚发的回复"))
        assertTrue(LocalReplyMerge.stillPending(local, server).isEmpty())
    }

    @Test
    fun localReplyDropsWhenSameUserAndTextAppear() {
        val local = listOf(post(-100, me, "刚发的回复"))
        val server = listOf(post(987654, me, "刚发的回复"))
        assertTrue(LocalReplyMerge.stillPending(local, server).isEmpty())
    }

    @Test
    fun sameTextFromAnotherUserIsNotAMatch() {
        val local = listOf(post(-100, me, "收到"))
        val server = listOf(post(987654, other, "收到"))
        assertEquals(1, LocalReplyMerge.stillPending(local, server).size)
    }

    @Test
    fun whitespaceDifferencesStillMatch() {
        val local = listOf(post(-100, me, "  好的  "))
        val server = listOf(post(987654, me, "好的"))
        assertTrue(LocalReplyMerge.stillPending(local, server).isEmpty())
    }

    @Test
    fun nullUidNeverMatchesByText() {
        val local = listOf(post(-100, null, "测试"))
        val server = listOf(post(1, null, "测试"))
        assertEquals(1, LocalReplyMerge.stillPending(local, server).size)
    }

    @Test
    fun emptyPendingReturnsEmpty() {
        assertTrue(LocalReplyMerge.stillPending(emptyList(), listOf(post(1, other, "x"))).isEmpty())
    }

    @Test
    fun containsDetection() {
        assertTrue(LocalReplyMerge.contains(post(5, me, "a"), listOf(post(5, me, "a"))))
        assertFalse(LocalReplyMerge.contains(post(5, me, "a"), listOf(post(6, me, "b"))))
    }

    // ---------------- v0.4.19：按发送前最大 pid 基线匹配（带引用回复不再留空白占位） ----------------

    @Test
    fun baseline_newServerReplyWithQuoteContainsLocalBody() {
        val local = listOf(post(-100, me, "OK的"))
        val server = listOf(
            post(50, me, "OK的"), // 历史同文回复，不应误匹配（pid <= 基线）
            post(101, me, "引用：门捷列帅发表于 1 小时前\n\nOK的"),
        )
        assertTrue(LocalReplyMerge.stillPending(local, server, mapOf(-100 to 100)).isEmpty())
    }

    @Test
    fun baseline_oldSameTextDoesNotClearPending() {
        val local = listOf(post(-100, me, "OK的"))
        val server = listOf(post(50, me, "OK的"))
        assertEquals(1, LocalReplyMerge.stillPending(local, server, mapOf(-100 to 100)).size)
    }

    @Test
    fun baseline_staysPendingUntilNewPidAppears() {
        val local = listOf(post(-100, me, "OK的"))
        val server = listOf(post(101, other, "别人回复：OK的"))
        assertEquals(1, LocalReplyMerge.stillPending(local, server, mapOf(-100 to 100)).size)
    }

    @Test
    fun baseline_ignoresWhitespaceDifferences() {
        val local = listOf(post(-100, me, "  好的  "))
        val server = listOf(post(101, me, "引用\n\n好的"))
        assertTrue(LocalReplyMerge.stillPending(local, server, mapOf(-100 to 100)).isEmpty())
    }

    @Test
    fun baseline_emptyLocalBodyNeverMatches() {
        val local = listOf(post(-100, me, ""))
        val server = listOf(post(101, me, "任意新回复"))
        assertEquals(1, LocalReplyMerge.stillPending(local, server, mapOf(-100 to 100)).size)
    }

    // ---------------- v0.4.19：本地乐观回复的正文渲染（修复空白「我 / 刚刚」） ----------------

    @Test
    fun previewBlocks_plainAndBold() {
        val blocks = LocalReplyMerge.previewBlocks("[b]加粗[/b]正文\n第二行")
        assertEquals(
            listOf("加粗正文", "第二行"),
            blocks.filterIsInstance<ContentBlock.Text>().map { it.text },
        )
    }

    @Test
    fun previewBlocks_attachmentOnlyHasNoVisibleBlock() {
        assertTrue(LocalReplyMerge.previewBlocks("[attach]123[/attach]").isEmpty())
    }

    @Test
    fun previewBlocks_keepsRemoteImage() {
        val blocks = LocalReplyMerge.previewBlocks("看图\n[img]https://example.com/a.png[/img]")
        assertEquals(
            listOf("https://example.com/a.png"),
            blocks.filterIsInstance<ContentBlock.Image>().map { it.url },
        )
    }
}
