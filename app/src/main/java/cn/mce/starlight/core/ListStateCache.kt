package cn.mce.starlight.core

import androidx.compose.foundation.lazy.LazyListState

/**
 * v0.4.3：列表滚动位置缓存。
 *
 * 打开帖子时列表会被销毁（只渲染栈顶路由），返回后重新组合；
 * 这里把 LazyListState 按 key 缓存下来，返回时恢复原位置（和首页一致）。
 */
object ListStateCache {
    // v0.4.4：容量上限，避免页面越开越多时无限累积
    // v0.4.11：更多页面接入滚动缓存后放宽到 60
    private val map = object : LinkedHashMap<String, LazyListState>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LazyListState>?): Boolean = size > 60
    }
    fun get(key: String): LazyListState = map.getOrPut(key) { LazyListState() }
}

/** v0.4.11：非列表页（verticalScroll）的滚动偏移缓存，例如设置页进出子页后保持位置 */
object ScrollOffsetCache {
    private val map = HashMap<String, Int>()

    @Synchronized
    fun get(key: String): Int = map[key] ?: 0

    @Synchronized
    fun put(key: String, offset: Int) {
        map[key] = offset.coerceAtLeast(0)
    }
}

/** v0.4.11：网格页（LazyVerticalGrid）滚动位置缓存，例如道具中心打开详情再回来 */
object GridStateCache {
    private val map = object : LinkedHashMap<String, androidx.compose.foundation.lazy.grid.LazyGridState>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, androidx.compose.foundation.lazy.grid.LazyGridState>?,
        ): Boolean = size > 16
    }

    fun get(key: String): androidx.compose.foundation.lazy.grid.LazyGridState =
        map.getOrPut(key) { androidx.compose.foundation.lazy.grid.LazyGridState() }
}
