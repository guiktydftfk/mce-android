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

    private val whitespace = Regex("""\s+""")

    private fun norm(text: String): String = text.replace(whitespace, "").trim()

    /** 服务端列表里是否已经有这条本地回复（旧接口：按 pid 或同用户同正文精确匹配） */
    fun contains(local: Post, server: List<Post>): Boolean = server.any { sp ->
        sp.pid == local.pid ||
            (local.uid != null && sp.uid == local.uid && sp.contentText.trim() == local.contentText.trim())
    }

    /**
     * v0.4.19：把回帖输入框里的 BBCode 正文转成可渲染的正文块，用于「刚发的回复」本地乐观展示。
     * 之前本地块的 blocks 留空 → 发完回复会出现空白「我 / 刚刚」；
     * 附件图没有本地 URL 时跳过，等服务器刷新对齐。
     */
    fun previewBlocks(text: String): List<ContentBlock> {
        val out = mutableListOf<ContentBlock>()
        BbcodePreview.render(text).forEach { block ->
            when (block) {
                is BbcodePreview.Block.Text -> {
                    val plain = block.segments.joinToString("") { it.text }.trim()
                    if (plain.isNotEmpty()) out.add(ContentBlock.Text(plain))
                }
                is BbcodePreview.Block.Image -> if (block.attachAid == null && block.src.isNotBlank()) {
                    out.add(ContentBlock.Image(block.src))
                }
                is BbcodePreview.Block.Video -> if (block.src.isNotBlank()) {
                    out.add(ContentBlock.Media(block.src, MediaKind.Video))
                }
            }
        }
        return out
    }

    /**
     * v0.4.19：刷新后仍需保留的本地回复（服务端还没返回的那些）。
     *
     * 带引用回复时，服务端 contentText 是「引用文字 + 正文」，和本地正文做整串相等比较永远
     * 对不上 → 本地「我 / 刚刚」占位会一直留在列表末尾（v0.4.18 用户反馈的空白回复框）。
     * 现在按发送前最大 pid 作为基线：
     *  - 只认比基线更新的服务端楼层（避免误匹配同用户的历史同文回复）；
     *  - 新楼层正文包含本地渲染后的正文（忽略空白差异）即视为已对齐。
     * 没有基线时退回旧规则（兼容旧调用/测试）。
     */
    fun stillPending(
        local: List<Post>,
        server: List<Post>,
        baselineMaxPid: Map<Int, Int> = emptyMap(),
    ): List<Post> {
        if (local.isEmpty()) return emptyList()
        return local.filterNot { lp ->
            val base = baselineMaxPid[lp.pid]
            if (base != null) {
                val body = norm(lp.contentText)
                body.isNotEmpty() && server.any { sp ->
                    sp.pid > 0 && sp.pid > base && lp.uid != null && sp.uid == lp.uid &&
                        norm(sp.contentText).contains(body)
                }
            } else {
                contains(lp, server)
            }
        }
    }
}
