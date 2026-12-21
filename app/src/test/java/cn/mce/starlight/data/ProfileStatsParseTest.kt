package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v0.4.7：资料页统计数字解析回归测试。
 * 背景：用户反馈网页端积分 13661，App 显示 1（整页正则先命中了页面里别处的「积分 1」）。
 */
class ProfileStatsParseTest {

    @Test
    fun numberAfterLabel_plain() {
        assertEquals("6716", ProfileCommon.numberAfterLabel("积分 6716", "积分"))
    }

    @Test
    fun numberAfterLabel_withColon() {
        assertEquals("13661", ProfileCommon.numberAfterLabel("积分：13661", "积分"))
    }

    @Test
    fun numberAfterLabel_thousandsSeparator() {
        assertEquals("13661", ProfileCommon.numberAfterLabel("积分 13,661", "积分"))
    }

    @Test
    fun numberAfterLabel_wanUnit() {
        assertEquals("13000", ProfileCommon.numberAfterLabel("积分 1.3万", "积分"))
    }

    @Test
    fun numberAfterLabel_wrongLabel_returnsNull() {
        assertNull(ProfileCommon.numberAfterLabel("回帖 12", "积分"))
    }

    @Test
    fun statsFromDoc_prefersRealLargeValue() {
        // 页面别处有「积分 1 分」的说明文本，统计区真实值是 13661
        val html = """
            <html><body>
              <div class="tip"><span>积分 1 分</span></div>
              <ul class="user_stats">
                <li><i class="vt-gift"></i><p>积分 13661</p></li>
                <li><p>主题 114</p></li>
              </ul>
            </body></html>
        """.trimIndent()
        val doc = org.jsoup.Jsoup.parse(html)
        val stats = ProfileCommon.statsFromDoc(doc, listOf("主题", "积分"))
        assertEquals("13661", stats["积分"])
        assertEquals("114", stats["主题"])
    }

    @Test
    fun statsFromDoc_newUserSmallValueStillWorks() {
        val html = """<html><body><ul><li><p>积分 1</p></li></ul></body></html>"""
        val doc = org.jsoup.Jsoup.parse(html)
        assertEquals("1", ProfileCommon.statsFromDoc(doc, listOf("积分"))["积分"])
    }

    /** v0.4.8：他人主页「积分 2.3万」被整页正则截成「2」的回归用例 */
    @Test
    fun statsFromDoc_wansUnitInOtherProfile() {
        val html = """
            <html><body>
              <div class="tip">积分 2 可以兑换</div>
              <ul class="user_data">
                <li><a href="home.php?mod=space&amp;uid=3106&amp;do=thread&amp;view=me"><p>主题 172</p></a></li>
                <li><i class="vt-gift"></i><p>积分 2.3万</p></li>
              </ul>
            </body></html>
        """.trimIndent()
        val stats = ProfileCommon.statsFromDoc(org.jsoup.Jsoup.parse(html), listOf("主题", "积分"))
        assertEquals("23000", stats["积分"])
        assertEquals("172", stats["主题"])
    }

    /** v0.4.8：电脑版统计块 <li><em>积分</em>23345</li>（标签与数字无空格） */
    @Test
    fun statsFromDoc_desktopNoSpace() {
        val html = """
            <html><body>
              <div class="tip">积分 : 6787（navbar 里的另一处积分）</div>
              <ul class="pf_l">
                <li><em>主题数</em>172</li>
                <li><em>积分</em>23345</li>
              </ul>
            </body></html>
        """.trimIndent()
        val stats = ProfileCommon.statsFromDoc(org.jsoup.Jsoup.parse(html), listOf("主题数", "积分"))
        assertEquals("23345", stats["积分"])
        assertEquals("172", stats["主题数"])
    }

    /** v0.4.14：积分记录页「今日新增」只汇总今天的正数入账，不含昨天和扣减 */
    @Test
    fun creditTodayGain_sumsTodayPositiveOnly() {
        val html = """
            <html><body><table>
              <tr><th>操作</th><th>积分变更</th><th>详情</th><th>变更时间</th></tr>
              <tr><td>社区签到</td><td>社区值 +2</td><td></td><td>2026-12-21 09:09</td></tr>
              <tr><td>社区签到</td><td>社区值 +3</td><td></td><td>2026-12-20 11:43</td></tr>
              <tr><td>帖子被评分</td><td>赞赏值 +5</td><td>帖子标题 2026 版</td><td>2026-12-21 10:00</td></tr>
              <tr><td>兑换礼品</td><td>已使用星光值 -10</td><td></td><td>2026-12-21 11:00</td></tr>
            </table></body></html>
        """.trimIndent()
        val gain = ProfileCommon.creditTodayGain(org.jsoup.Jsoup.parse(html), "2026-12-21")
        assertEquals(7, gain)
    }

    @Test
    fun creditTodayGain_noRowsReturnsNull() {
        val html = "<html><body><p>需要登录</p></body></html>"
        assertNull(ProfileCommon.creditTodayGain(org.jsoup.Jsoup.parse(html), "2026-12-21"))
    }

    @Test
    fun creditTodayGain_noEntryTodayReturnsZero() {
        val html = """
            <html><body><table>
              <tr><td>社区签到</td><td>社区值 +3</td><td></td><td>2026-12-20 11:43</td></tr>
            </table></body></html>
        """.trimIndent()
        assertEquals(0, ProfileCommon.creditTodayGain(org.jsoup.Jsoup.parse(html), "2026-12-21"))
    }
}
