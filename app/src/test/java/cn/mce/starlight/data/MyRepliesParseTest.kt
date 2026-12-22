package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.21：我的回复按主题下最新一条回复的 pid 倒序，解决新回复沉底/看起来不更新的问题 */
class MyRepliesParseTest {

    @Test
    fun sortsThreadsByLatestReplyPid() {
        val html = """
            <ul id="alist">
              <li class="home_thread_reply mtb">
                <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=100&amp;pid=">旧主题</a></div>
                <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=100&amp;pid=500">旧回复</a></p>
              </li>
              <li class="home_thread_reply mtb">
                <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=200&amp;pid=">新主题</a></div>
                <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=200&amp;pid=600">新回复</a></p>
                <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=200&amp;pid=550">更早回复</a></p>
              </li>
              <li class="home_thread_reply mtb">
                <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=150&amp;pid=">中间主题</a></div>
                <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=150&amp;pid=580">中间回复</a></p>
              </li>
            </ul>
        """.trimIndent()

        val items = PersonalClient.parseMyReplies(html)

        assertEquals(listOf(200, 150, 100), items.map { it.tid })
        assertEquals(listOf(600, 580, 500), items.map { it.lastReplyPid })
        // 同一主题只取最新一条回复（服务端最新在前）
        assertEquals("新回复", items.first().content)
    }

    @Test
    fun sameLatestPidFallsBackToTidDescending() {
        val html = """
            <li class="home_thread_reply">
              <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=10&amp;pid=">A</a></div>
              <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=10&amp;pid=900">A回复</a></p>
            </li>
            <li class="home_thread_reply">
              <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=20&amp;pid=">B</a></div>
              <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=20&amp;pid=900">B回复</a></p>
            </li>
        """.trimIndent()

        val items = PersonalClient.parseMyReplies(html)

        assertEquals(listOf(20, 10), items.map { it.tid })
    }

    @Test
    fun pageHasMoreFollowsMoreLink() {
        val body = """
            <li class="home_thread_reply">
              <div class="mbm"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=10&amp;pid=">A</a></div>
              <p class="my_reply"><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=10&amp;pid=900">A回复</a></p>
            </li>
        """.trimIndent()
        val withMore = PersonalClient.parseMyRepliesPage(
            body + """<a href="home.php?mod=space&type=reply&order=dateline" class="morelink" data-num="50-1">加载更多</a>""",
        )
        val withoutMore = PersonalClient.parseMyRepliesPage(body)

        assertEquals(1, withMore.items.size)
        assertEquals(true, withMore.hasMore)
        assertEquals(false, withoutMore.hasMore)
    }

    @Test
    fun mergeReplyPagesDedupesThreadsAndUsesLatestPid() {
        val old = PersonalClient.ReplyItem(1, "主题1", "旧回复", null, null, lastReplyPid = 100)
        val newer = PersonalClient.ReplyItem(1, "主题1", "新回复", null, null, lastReplyPid = 200)
        val other = PersonalClient.ReplyItem(2, "主题2", "回复2", null, null, lastReplyPid = 150)

        val merged = PersonalClient.mergeReplyPages(listOf(old), listOf(newer, other))

        assertEquals(listOf(1, 2), merged.map { it.tid })
        assertEquals(listOf(200, 150), merged.map { it.lastReplyPid })
        assertEquals("新回复", merged.first().content)
    }
}
