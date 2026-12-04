package cn.mce.starlight.core

/**
 * v0.4.9：开发者留言。
 *
 * 触发规则调整（2026-12-04）：**不再随版本号自动弹**。
 * 只有开发者主动把 [MESSAGE] 填好并把 [ENABLED] 设为 true 时，才会在下一次更新后弹一次。
 * 想再发一条新留言时：更新 [MESSAGE]（并保留 ENABLED=true），装到手机上即可。
 * 没有设置留言时（ENABLED=false / MESSAGE 为空）永远不弹。
 */
object DeveloperLetter {
    data class Letter(val versionCode: Int, val body: String)

    /** 是否启用本次留言（默认关闭：避免每次版本更新都弹） */
    private const val ENABLED = false

    /** 留言正文（开发者设置；空则不弹） */
    private const val MESSAGE = ""

    fun forVersion(code: Int): Letter? {
        if (!ENABLED || MESSAGE.isBlank()) return null
        return Letter(code, MESSAGE)
    }
}
