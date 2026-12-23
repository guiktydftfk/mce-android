package cn.mce.starlight.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * v0.4.30：论坛正文/签名来自旧版 HTML，颜色都是按「白底」设计的。
 *
 * 例如截图帖大量使用 `<font color="#000000">`，暗色模式下直接照搬会变成黑底黑字。
 * 这里在 UI 渲染前做一次可读性适配：
 * - 暗色主题：足够亮的颜色保留；近灰/黑色的字改用主题默认色；有彩色但太暗的朝白色提亮；
 * - 浅色主题：足够深的颜色保留；近白字改用主题默认色；浅色但太亮的朝黑色压暗。
 *
 * 用纯 ARGB 实现，方便 JVM 单测，也避免 data 层依赖 Compose。
 */
object LegacyTextColor {

    /** 暗色模式下，彩色文字至少提到这个相对亮度（对 #0E0F11 背景约 8:1 对比度） */
    private const val DARK_MIN_LUMINANCE = 0.42f

    /** 浅色模式下，超过该亮度的彩色文字才压暗 */
    private const val LIGHT_MAX_LUMINANCE = 0.78f
    private const val LIGHT_TARGET_LUMINANCE = 0.28f

    /** RGB 三通道极差低于该值视为灰/黑/白，直接用主题默认色 */
    private const val ACHROMATIC_CHROMA = 0.12f

    fun adapt(argb: Int, darkTheme: Boolean, fallbackArgb: Int): Int {
        val alpha = (argb ushr 24) and 0xFF
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val luminance = relativeLuminance(r, g, b)
        val chroma = max(r, max(g, b)) - min(r, min(g, b))

        if (darkTheme) {
            if (luminance >= DARK_MIN_LUMINANCE) return argb
            if (chroma < ACHROMATIC_CHROMA) return withAlpha(fallbackArgb, alpha)
            return withAlpha(blendToward(argb, white = true, targetLuminance = DARK_MIN_LUMINANCE), alpha)
        }
        if (luminance <= LIGHT_MAX_LUMINANCE) return argb
        if (chroma < ACHROMATIC_CHROMA) return withAlpha(fallbackArgb, alpha)
        return withAlpha(blendToward(argb, white = false, targetLuminance = LIGHT_TARGET_LUMINANCE), alpha)
    }

    private fun blendToward(argb: Int, white: Boolean, targetLuminance: Float): Int {
        val source = if (white) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        var low = 0f
        var high = 1f
        repeat(14) {
            val mid = (low + high) / 2f
            val blended = blend(argb, source, mid)
            val meetsTarget = if (white) {
                relativeLuminanceOf(blended) >= targetLuminance
            } else {
                relativeLuminanceOf(blended) <= targetLuminance
            }
            if (meetsTarget) high = mid else low = mid
        }
        return blend(argb, source, high)
    }

    private fun blend(a: Int, b: Int, fraction: Float): Int {
        val alpha = (a ushr 24) and 0xFF
        fun channel(shift: Int): Int {
            val ca = (a ushr shift) and 0xFF
            val cb = (b ushr shift) and 0xFF
            return (ca + (cb - ca) * fraction).toInt().coerceIn(0, 255)
        }
        return (alpha shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun relativeLuminanceOf(argb: Int): Float = relativeLuminance(
        ((argb ushr 16) and 0xFF) / 255f,
        ((argb ushr 8) and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
    )

    private fun relativeLuminance(r: Float, g: Float, b: Float): Float =
        0.2126f * linear(r) + 0.7152f * linear(g) + 0.0722f * linear(b)

    private fun linear(channel: Float): Float =
        if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)

    private fun withAlpha(argb: Int, alpha: Int): Int =
        (alpha shl 24) or (argb and 0x00FFFFFF)
}
