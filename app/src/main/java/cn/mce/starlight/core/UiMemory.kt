package cn.mce.starlight.core

/**
 * v0.4.11：页面内轻量 UI 记忆（进程内）。
 *
 * 单页渲染架构下，离开页面后 `remember` 状态会销毁；
 * 这里存一些需要跨页面保持的小状态：榜单/空间/签到等页面的当前页签。
 */
object UiMemory {
    private val ints = HashMap<String, Int>()
    private val strings = HashMap<String, String>()

    @Synchronized
    fun getInt(key: String, default: Int): Int = ints[key] ?: default

    @Synchronized
    fun putInt(key: String, value: Int) {
        ints[key] = value
    }

    @Synchronized
    fun getString(key: String, default: String = ""): String = strings[key] ?: default

    @Synchronized
    fun putString(key: String, value: String) {
        strings[key] = value
    }
}
