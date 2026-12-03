package cn.mce.starlight.core

import android.content.Context
import android.content.SharedPreferences

/**
 * v0.4.9：收藏帖更新提醒的本地快照。
 *
 * 收藏列表接口不返回回复数，因此：打开「我的收藏」时对前几条收藏帖做一次轻量页面抓取，
 * 解析当前回复数并与上次快照比较 → 回复数增加即「有新回复」。
 * 用户点开帖子后更新快照（视为已读）。
 */
object FavUpdateStore {
    private const val PREFS = "fav_update"
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun repliesOf(tid: Int): Int? = prefs?.getInt("r_$tid", -1)?.takeIf { it >= 0 }

    fun markSeen(tid: Int, replies: Int) {
        prefs?.edit()?.putInt("r_$tid", replies.coerceAtLeast(0))?.apply()
    }

    fun clear() {
        prefs?.edit()?.clear()?.apply()
    }
}
