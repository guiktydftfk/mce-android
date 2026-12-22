package cn.mce.starlight.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** v0.4.25：刚发布的回复在“我的回复”里本地占位，服务端索引后移除 */
class PendingMyRepliesTest {

    private val me = 4146

    private fun reply(tid: Int, pid: Int, content: String) = PersonalClient.ReplyItem(
        tid = tid,
        title = "主题$tid",
        content = content,
        time = null,
        forum = null,
        lastReplyPid = pid,
    )

    @Before
    fun setUp() = PendingMyReplies.clear()

    @After
    fun tearDown() = PendingMyReplies.clear()

    @Test
    fun pendingReplyIsShownUntilServerIndexesNewPidAndBody() {
        PendingMyReplies.record(
            tid = 10, title = "主题", content = "新回复", baselinePid = 100,
            uid = me, now = 1_000L,
        )
        val before = PendingMyReplies.remaining(
            server = listOf(reply(10, 50, "旧回复")),
            uid = me, now = 2_000L,
        )
        assertEquals(1, before.size)
        assertEquals("新回复", before.first().content)
        assertEquals("刚刚", before.first().time)

        val after = PendingMyReplies.remaining(
            server = listOf(reply(10, 150, "新回复")),
            uid = me, now = 2_000L,
        )
        assertTrue(after.isEmpty())
    }

    @Test
    fun oldReplyWithSameBodyButLowerPidDoesNotClearPending() {
        PendingMyReplies.record(
            tid = 10, title = "主题", content = "收到", baselinePid = 100,
            uid = me, now = 1_000L,
        )
        val remaining = PendingMyReplies.remaining(
            server = listOf(reply(10, 50, "收到")),
            uid = me, now = 2_000L,
        )
        assertEquals(1, remaining.size)
    }

    @Test
    fun serverTruncatedBodyStillMatches() {
        PendingMyReplies.record(
            tid = 10, title = "主题", content = "这是一条很长很长的回复内容，用来验证截断匹配逻辑。", baselinePid = 100,
            uid = me, now = 1_000L,
        )
        val remaining = PendingMyReplies.remaining(
            server = listOf(reply(10, 150, "这是一条很长很长的回复内容，用...")),
            uid = me, now = 2_000L,
        )
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun pendingExpiresAndClearsOnUidChange() {
        PendingMyReplies.record(
            tid = 10, title = "主题", content = "新回复", baselinePid = 100,
            uid = me, now = 1_000L,
        )
        assertTrue(
            PendingMyReplies.remaining(
                server = emptyList(), uid = me, now = 1_000L + 10 * 60_000L + 1,
            ).isEmpty(),
        )
        PendingMyReplies.record(
            tid = 11, title = "主题", content = "新回复2", baselinePid = 100,
            uid = me, now = 5_000L,
        )
        assertTrue(
            PendingMyReplies.remaining(
                server = emptyList(), uid = 9999, now = 6_000L,
            ).isEmpty(),
        )
    }
}
