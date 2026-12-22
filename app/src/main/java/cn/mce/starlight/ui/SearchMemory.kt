package cn.mce.starlight.ui

import cn.mce.starlight.data.SearchClient

/**
 * v0.4.11：搜索会话记忆（进程内）。
 * 单页渲染架构下，从搜索结果进入帖子/用户页后 SearchScreen 会被销毁重建；
 * 之前只缓存了列表滚动位置，查询词与结果全部丢失（返回后是空白搜索页）。
 * 这里把查询与结果状态留在进程内存里，返回时原样恢复。
 */
internal object SearchMemory {
    var mode = "thread"
    var keyword = ""
    var error: String? = null
    var notice: String? = null
    var threads: List<SearchClient.Hit> = emptyList()
    var searchPage = 1
    var users: List<SearchClient.UserHit> = emptyList()
    var showAdvanced = false
    var author = ""
    var boardIndex = -1
    var daysIndex = 0
    var orderIndex = 0
    var resultFilter = ""
}
