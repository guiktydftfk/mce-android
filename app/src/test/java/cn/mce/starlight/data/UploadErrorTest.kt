package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v0.4.20：Discuz 上传失败回包的提示翻译（状态 13 = 分辨率过高）。 */
class UploadErrorTest {

    @Test
    fun resolutionTooHigh_status13() {
        assertEquals(
            "图片分辨率过高，服务器拒绝上传",
            PostActions.friendlyUploadError("DISCUZUPLOAD|1|13|0|0|0|0|0"),
        )
    }

    @Test
    fun fileTooBig_status2WithLimit() {
        assertEquals(
            "图片过大（单张不能超过 1.0 MB），服务器拒绝上传",
            PostActions.friendlyUploadError("DISCUZUPLOAD|1|2|0|0|0|0|1048576"),
        )
    }

    @Test
    fun dailyCountLimit_status6() {
        assertEquals(
            "今日上传的附件数量已达上限",
            PostActions.friendlyUploadError("DISCUZUPLOAD|1|6|0|0|0|0|0"),
        )
    }

    @Test
    fun successCodeReturnsNull() {
        assertNull(PostActions.friendlyUploadError("DISCUZUPLOAD|1|0|123|0|0|0|0"))
    }

    @Test
    fun nonDiscuzResponseReturnsNull() {
        assertNull(PostActions.friendlyUploadError("<html>login</html>"))
    }
}
