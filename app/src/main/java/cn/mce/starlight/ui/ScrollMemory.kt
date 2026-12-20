package cn.mce.starlight.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember

/**
 * v0.4.11：给 `verticalScroll` 页面用的滚动位置缓存。
 * 离开页面时把偏移记到 ScrollOffsetCache，返回时从上次位置继续（不再回顶）。
 */
@Composable
internal fun rememberCachedScrollState(key: String): ScrollState {
    val state = remember { ScrollState(cn.mce.starlight.core.ScrollOffsetCache.get(key)) }
    DisposableEffect(key) {
        onDispose { cn.mce.starlight.core.ScrollOffsetCache.put(key, state.value) }
    }
    return state
}
