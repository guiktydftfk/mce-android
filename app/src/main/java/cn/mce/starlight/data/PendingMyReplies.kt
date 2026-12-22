package cn.mce.starlight.data

import cn.mce.starlight.core.SessionStore

/**
 * v0.4.25：刚发布的回复先在「我的回复」里本地展示。
 *
 * 论坛“我的回复”页由服务端异步索引，移动端页面又不返回回复时间/pid 以外的准确时间。
 * 发布成功后记下 tid、正文和服务端发送前的最大 pid；等“我的回复”页出现对应主题的新回复
 * （pid 更大且正文匹配）后移除本地占位。只存在内存里，换号/退出或超过 10 分钟后自动丢弃。
 */
object PendingMyReplies {
    private const val TTL_MS = 10 * 60_000L

    private data class Entry(
        val tid: Int,
        val title: String,
        val content: String,
        /** 发送前该主题详情里的最大 pid；新回复索引后服务端该主题的最新回复 pid 会大于它 */
        val baselinePid: Int,
        val uid: Int?,
        val at: Long,
    )

    private val entries = mutableListOf<Entry>()

    @Synchronized
    fun record(
        tid: Int,
        title: String,
        content: String,
        baselinePid: Int,
        uid: Int? = SessionStore.uid,
        now: Long = System.currentTimeMillis(),
    ) {
        prune(now, uid)
        val body = content.trim()
        if (body.isEmpty()) return
        entries.removeAll { it.tid == tid }
        entries.add(0, Entry(tid, title.trim(), body, baselinePid, uid, now))
    }

    /**
     * 返回仍需本地展示的回复，同时移除已被服务端新回复覆盖/过期的条目。
     * 需要同时满足“pid 超过发送前基线”和“正文能对上”，避免被历史同主题旧回复误清除。
     */
    @Synchronized
    fun remaining(
        server: List<PersonalClient.ReplyItem>,
        uid: Int? = SessionStore.uid,
        now: Long = System.currentTimeMillis(),
    ): List<PersonalClient.ReplyItem> {
        prune(now, uid)
        entries.removeAll { entry ->
            server.any { s ->
                s.tid == entry.tid &&
                    (entry.baselinePid <= 0 || s.lastReplyPid > entry.baselinePid) &&
                    contentMatches(entry.content, s.content)
            }
        }
        return entries.map { entry ->
            PersonalClient.ReplyItem(
                tid = entry.tid,
                title = entry.title,
                content = entry.content,
                time = "刚刚",
                forum = null,
                lastReplyPid = 0,
            )
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun prune(now: Long, uid: Int?) {
        entries.removeAll { it.uid != uid || now - it.at > TTL_MS }
    }

    /** 本地正文来自 BBCode 渲染，服务端列表正文可能被截断（末尾 …）或含额外空白 */
    private fun contentMatches(local: String, server: String): Boolean {
        val a = local.replace(Regex("""\s+"""), "")
        val b = server
            .replace(Regex("""\s+"""), "")
            .removeSuffix("...")
            .removeSuffix("…")
        if (a.isEmpty() || b.isEmpty()) return false
        if (b.contains(a) || a == b) return true
        // 服务端截断：本地正文以服务端截断后的文本开头（至少 8 字，避免“收到”这类短句误判）
        return b.length >= 8 && a.startsWith(b)
    }
}
