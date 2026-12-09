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
}
