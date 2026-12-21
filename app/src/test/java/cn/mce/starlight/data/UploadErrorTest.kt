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

    @Test
    fun mimeTypeMatchesFileExtension() {
        assertEquals("image/png", PostActions.mimeTypeForFilename("emoji_a.PNG"))
        assertEquals("image/gif", PostActions.mimeTypeForFilename("emoji_a.gif"))
        assertEquals("image/webp", PostActions.mimeTypeForFilename("emoji_a.webp"))
        assertEquals("image/jpeg", PostActions.mimeTypeForFilename("emoji_a.jpg"))
        assertEquals("image/jpeg", PostActions.mimeTypeForFilename("without_extension"))
    }

    @Test
    fun mimeTypeSniffsBytesWhenExtensionIsWrong() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0)
        val gif = "GIF89a\u0000\u0000\u0000".toByteArray()
        assertEquals("image/png", PostActions.mimeTypeForBytes(png, "e_1.png"))
        assertEquals("image/jpeg", PostActions.mimeTypeForBytes(jpeg, "e_1.png"))
        assertEquals("image/gif", PostActions.mimeTypeForBytes(gif, "e_1.png"))
        assertEquals("png", PostActions.extensionForMime("image/png"))
        assertEquals("jpg", PostActions.extensionForMime("image/jpeg"))
    }
}
