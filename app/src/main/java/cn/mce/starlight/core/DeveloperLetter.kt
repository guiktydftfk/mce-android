package cn.mce.starlight.core

/** v0.4.9：开发者留言（每个版本一条，更新后首次进入显示一次） */
object DeveloperLetter {
    data class Letter(val versionCode: Int, val body: String)

    private val letters = mapOf(
        58 to Letter(
            58,
            "0.4.9 更新完成，感谢一路陪伴。\n\n" +
                "本次更新：深色模式默认纯黑、首屏图片更顺滑、低流量模式仅 WiFi 更新、图片上传进度、收藏帖新回复提醒。\n\n" +
                "私信暂不支持直接发图片（Discuz 私信本身没有附件能力），如有需要可以先在帖子里发图再分享链接。\n\n" +
                "—— 开发者",
        ),
    )

    fun forVersion(code: Int): Letter? = letters[code]
}