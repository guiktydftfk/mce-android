package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v0.4.9：收藏帖更新提醒所用的回复数解析。
 */
class ThreadStatsReplyCountTest {

    @Test
    fun parsesMobileReplyLine() {
        assertEquals(12, ThreadStatsClient.parseReplyCount("回复 12"))
        assertEquals(12, ThreadStatsClient.parseReplyCount("回复: 12"))
        assertEquals(7, ThreadStatsClient.parseReplyCount("7 回复"))
    }

    @Test
    fun picksFirstMatch() {
        assertEquals(3, ThreadStatsClient.parseReplyCount("作者 回复 3 查看 100"))
    }

    @Test
    fun returnsNullWhenAbsent() {
        assertNull(ThreadStatsClient.parseReplyCount("这里没有回复数字"))
    }
}
