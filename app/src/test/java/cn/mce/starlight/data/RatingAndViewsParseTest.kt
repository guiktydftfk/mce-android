package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.30：阅读数（手机 17阅读 / 电脑 查看: 56）与按楼层评分解析 */
class RatingAndViewsParseTest {

    @Test
    fun mobileViewsReadsNumberBeforeReadSuffix() {
        val html = """
            <html><body>
              <span class="threadviewnums">17阅读</span>
            </body></html>
        """.trimIndent()
        val detail = ThreadDetailParser.parse(html, Net.BASE, 1, 1)
        assertEquals(17, detail.views)
    }

    @Test
    fun desktopViewsReadsSiblingValueNotClassDigit() {
        val html = """
            <html><body>
              <span class="xg1">查看:</span> <span class="xi1">56</span>
              <span class="pipe">|</span><span class="xg1">回复:</span> <span class="xi1">12</span>
            </body></html>
        """.trimIndent()
        assertEquals(56, ThreadDetailParser.parseViewsFromDesktopHtml(html, Net.BASE))
    }

    private fun ratingBlock(pid: Int, uid: Int, name: String, amount: String, reason: String) = """
        <dl id="ratelog_$pid" class="rate"><dd><table class="ratl">
        <tr><th><a href="forum.php?mod=misc&action=viewratings&tid=1&pid=$pid">
            参与人数 <span class="xi1">1</span></a></th>
        <th>赞赏值 <i><span class="xi1">$amount</span></i></th></tr>
        <tbody class="ratl_l"><tr id="rate_${pid}_$uid">
        <td><a href="home.php?mod=space&uid=$uid"><img class="user_avatar"></a>
            <a href="home.php?mod=space&uid=$uid">$name</a></td>
        <td class="xi1"> $amount</td><td class="xg1">$reason</td>
        </tr></tbody></table></dd></dl>
    """.trimIndent()

    @Test
    fun ratingsAreGroupedByPostAndAggregateTotalsSum() {
        val html = "<html><body>" +
            ratingBlock(101, 2782, "流云闲鹿", "+2", "感谢！") +
            ratingBlock(202, 2782, "流云闲鹿", "+3", "写得好") +
            "</body></html>"
        val bundle = ThreadDetailParser.parseRatingsWithPostsFromHtml(html, Net.BASE)

        assertEquals(setOf(101, 202), bundle.byPost.keys)
        assertEquals("+2", bundle.byPost[101]?.entries?.single()?.amount)
        assertEquals("+3", bundle.byPost[202]?.entries?.single()?.amount)
        assertNotNull(bundle.aggregate)
        // 同一用户两次评分在总览里合并为 +5，整体合计也应为 +5
        assertEquals(2, bundle.aggregate!!.count)
        assertEquals("+5", bundle.aggregate!!.total)
        assertEquals(1, bundle.aggregate!!.entries.size)
        assertEquals("+5", bundle.aggregate!!.entries.single().amount)
        assertTrue(bundle.byPost.values.all { it.entries.size == 1 })
    }
}
