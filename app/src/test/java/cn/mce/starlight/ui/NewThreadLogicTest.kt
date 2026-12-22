package cn.mce.starlight.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.27：NewThreadScreen 抽出的纯校验/摘要逻辑 */
class NewThreadLogicTest {

    @Test
    fun validationPicksFirstMissingFieldInOrder() {
        assertEquals(
            NewThreadLogic.FIELD_TITLE,
            NewThreadLogic.validationField(true, true, true, true, true, true),
        )
        assertEquals(
            NewThreadLogic.FIELD_CATEGORY,
            NewThreadLogic.validationField(false, true, true, true, true, true),
        )
        assertEquals(
            NewThreadLogic.FIELD_BODY,
            NewThreadLogic.validationField(false, false, true, true, true, true),
        )
        assertEquals(
            NewThreadLogic.FIELD_POLL,
            NewThreadLogic.validationField(false, false, false, true, true, true),
        )
        assertEquals(
            NewThreadLogic.FIELD_UPLOADING,
            NewThreadLogic.validationField(false, false, false, false, true, true),
        )
        assertEquals(
            NewThreadLogic.FIELD_IMAGES,
            NewThreadLogic.validationField(false, false, false, false, false, true),
        )
        assertEquals(
            "",
            NewThreadLogic.validationField(false, false, false, false, false, false),
        )
    }

    @Test
    fun validationMessagesMatchTips() {
        assertEquals("请先填写标题", NewThreadLogic.validationMessage(NewThreadLogic.FIELD_TITLE))
        assertEquals("投票至少需要 2 个选项", NewThreadLogic.validationMessage(NewThreadLogic.FIELD_POLL))
        assertEquals(
            "有图片上传失败，请重试或删除后再发布",
            NewThreadLogic.validationMessage(NewThreadLogic.FIELD_IMAGES),
        )
    }

    @Test
    fun optionSummaryUsesEnabledOptions() {
        assertEquals(
            "回帖仅作者可见 · 不接收回复通知 · 回帖倒序 · 禁用表情 · 回帖奖励",
            NewThreadLogic.optionSummary(
                hiddenReplies = true,
                noticeAuthor = false,
                orderType = true,
                useSign = true,
                disableSmiley = true,
                parseUrlOff = false,
                creditTimes = "2",
                creditValue = "10",
            ),
        )
        assertEquals(
            "默认设置",
            NewThreadLogic.optionSummary(false, true, false, true, false, false, "", "")
                .ifBlank { "默认设置" },
        )
    }

    @Test
    fun stripAttachmentRemovesOnlyTargetMarkerAndExtraBlankLines() {
        val content = "前文\n\n[attach]7[/attach]\n\n\n后文[attach]8[/attach]"
        val stripped = NewThreadLogic.stripAttachment(content, "7")
        assertEquals("前文\n\n后文[attach]8[/attach]", stripped)
        assertEquals("内容", NewThreadLogic.stripAttachment("内容", null))
    }
}
