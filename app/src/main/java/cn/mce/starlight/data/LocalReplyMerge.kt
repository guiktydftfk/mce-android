package cn.mce.starlight.data

/**
 * v0.4.9-beta2：回帖乐观插入的合并规则。
 *
 * 回帖成功后本地会先插一条「我」的楼层（pid 为负数），随后后台强制刷新对齐服务端。
 * 服务端索引偶尔比刷新慢，刷新回来的列表里没有这一条 —— 旧实现直接整表替换，刚发的回复就"消失"了。
 *
 * 规则：本地条目只要在服务端列表里出现（pid 相同，或同一 uid + 正文相同）就算对齐，可以丢弃；
 * 其余继续保留在列表末尾，等下一次刷新再对齐。
 */
object LocalReplyMerge {

    /** 服务端列表里是否已经有这条本地回复 */
    fun contains(local: Post, server: List<Post>): Boolean = server.any { sp ->
        sp.pid == local.pid ||
            (local.uid != null && sp.uid == local.uid && sp.contentText.trim() == local.contentText.trim())
    }

    /** 刷新后仍需保留的本地回复（服务端还没返回的那些） */
    fun stillPending(local: List<Post>, server: List<Post>): List<Post> =
        if (local.isEmpty()) emptyList() else local.filterNot { contains(it, server) }
}
