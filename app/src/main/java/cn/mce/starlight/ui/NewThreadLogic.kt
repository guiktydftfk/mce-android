package cn.mce.starlight.ui

/**
 * v0.4.27：发帖页的纯校验/摘要逻辑。
 * 不依赖 Compose 状态，便于单测。
 */
internal object NewThreadLogic {
    /** 这些校验提示在用户补上内容后自动消失 */
    val validationTips = setOf(
        "请先填写标题",
        "请选择主题分类（必选）",
        "请填写正文",
        "投票至少需要 2 个选项",
        "图片还在上传中，请稍候",
        "有图片上传失败，请重试或删除后再发布",
    )

    const val FIELD_TITLE = "title"
    const val FIELD_CATEGORY = "category"
    const val FIELD_BODY = "body"
    const val FIELD_POLL = "poll"
    const val FIELD_UPLOADING = "uploading"
    const val FIELD_IMAGES = "images"

    fun validationField(
        titleBlank: Boolean,
        categoryMissing: Boolean,
        bodyBlank: Boolean,
        pollMissing: Boolean,
        uploadingImages: Boolean,
        failedImages: Boolean,
    ): String = when {
        titleBlank -> FIELD_TITLE
        categoryMissing -> FIELD_CATEGORY
        bodyBlank -> FIELD_BODY
        pollMissing -> FIELD_POLL
        uploadingImages -> FIELD_UPLOADING
        failedImages -> FIELD_IMAGES
        else -> ""
    }

    fun validationMessage(field: String): String = when (field) {
        FIELD_TITLE -> "请先填写标题"
        FIELD_CATEGORY -> "请选择主题分类（必选）"
        FIELD_BODY -> "请填写正文"
        FIELD_POLL -> "投票至少需要 2 个选项"
        FIELD_UPLOADING -> "图片还在上传中，请稍候"
        else -> "有图片上传失败，请重试或删除后再发布"
    }

    fun optionSummary(
        hiddenReplies: Boolean,
        noticeAuthor: Boolean,
        orderType: Boolean,
        useSign: Boolean,
        disableSmiley: Boolean,
        parseUrlOff: Boolean,
        creditTimes: String,
        creditValue: String,
    ): String = buildList {
        if (hiddenReplies) add("回帖仅作者可见")
        if (!noticeAuthor) add("不接收回复通知")
        if (orderType) add("回帖倒序")
        if (!useSign) add("不使用签名")
        if (disableSmiley) add("禁用表情")
        if (parseUrlOff) add("禁用链接识别")
        if (creditTimes.isNotBlank() || creditValue.isNotBlank()) add("回帖奖励")
    }.joinToString(" · ")

    /** 删除图片时同时去掉正文里的 [attach]aid[/attach] 标记，并压缩多余空行 */
    fun stripAttachment(content: String, aid: String?): String {
        if (aid == null) return content
        val marker = "[attach]$aid[/attach]"
        return content.replace(marker, "").replace(Regex("""\n{3,}"""), "\n\n")
    }
}
