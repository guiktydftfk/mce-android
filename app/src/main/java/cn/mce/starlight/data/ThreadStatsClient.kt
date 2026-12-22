package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v0.4.9：轻量帖子统计（目前只取回复数），用于「收藏帖更新提醒」。
 *
 * 只抓移动版帖子页并正则匹配「回复 N / N 回复」，不跑整页楼层解析，开销远小于 loadThread。
 */
object ThreadStatsClient {

    private val replyRegex = Regex("""(?:回复[:：]?\s*(\d+)|(\d+)\s*回复)""")

    /** 纯函数：从帖子页文本解析回复数（便于单测） */
    fun parseReplyCount(text: String): Int? {
        val m = replyRegex.find(text) ?: return null
        return (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()
    }

    suspend fun replyCount(tid: Int): Int? = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val url = "${Net.BASE}/forum.php?mod=viewthread&tid=$tid&mobile=2"
            val html = GenericPageClient.get(url)
            if (GenericPageClient.isBlockedPage(html)) return@runCatchingCancellable null
            parseReplyCount(org.jsoup.Jsoup.parse(html).text())
        }.getOrNull()
    }
}
