package cn.mce.starlight.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** v0.4.30：暗色/浅色模式下旧 HTML 颜色的可读性适配 */
class LegacyTextColorTest {

    private val darkFallback = 0xFFE6E1E5.toInt()
    private val lightFallback = 0xFF1B1B1F.toInt()

    @Test
    fun darkModeBlackTextFallsBackToThemeColor() {
        assertEquals(darkFallback, LegacyTextColor.adapt(0xFF000000.toInt(), true, darkFallback))
        assertEquals(darkFallback, LegacyTextColor.adapt(0xFF696969.toInt(), true, darkFallback))
    }

    @Test
    fun darkModeDarkColorIsLightened() {
        val source = 0xFF4169E1.toInt()
        val adapted = LegacyTextColor.adapt(source, true, darkFallback)
        assertNotEquals(source, adapted)
        assertEquals(0xFF, (adapted ushr 24) and 0xFF)
        // 向白色混合，红/绿/蓝通道都应不比原来更暗
        assertEquals(true, ((adapted ushr 16) and 0xFF) >= 0x41)
        assertEquals(true, ((adapted ushr 8) and 0xFF) >= 0x69)
        assertEquals(true, (adapted and 0xFF) >= 0xE1)
    }

    @Test
    fun darkModeBrightColorIsKept() {
        val gold = 0xFFFFD700.toInt()
        assertEquals(gold, LegacyTextColor.adapt(gold, true, darkFallback))
    }

    @Test
    fun lightModeWhiteTextFallsBackToThemeColor() {
        assertEquals(lightFallback, LegacyTextColor.adapt(0xFFFFFFFF.toInt(), false, lightFallback))
        assertEquals(lightFallback, LegacyTextColor.adapt(0xFFEEEEEE.toInt(), false, lightFallback))
    }

    @Test
    fun lightModeDarkColorIsKeptAndBrightColorIsDarkened() {
        val black = 0xFF000000.toInt()
        assertEquals(black, LegacyTextColor.adapt(black, false, lightFallback))
        val yellow = 0xFFFFFF00.toInt()
        val adapted = LegacyTextColor.adapt(yellow, false, lightFallback)
        assertNotEquals(yellow, adapted)
        assertEquals(0xFF, (adapted ushr 24) and 0xFF)
    }

    @Test
    fun alphaIsPreserved() {
        val semiRed = 0x80FF0000.toInt()
        val adapted = LegacyTextColor.adapt(semiRed, true, darkFallback)
        assertEquals(0x80, (adapted ushr 24) and 0xFF)
    }
}
