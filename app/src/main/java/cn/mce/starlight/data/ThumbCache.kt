package cn.mce.starlight.data

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 帖子缩略图 URL 的磁盘缓存（容量 200）。
 *
 * v0.3.3 批 1：真正的访问序 LRU + get/put 同步（原来注释写 LRU 实为插入序）。
 * v0.3.3 批 2：[init] 只存 SharedPreferences 引用（很便宜），200 条记录的解析
 * 推迟到首次 [get]/[put] 才做，避免冷启动首帧前在主线程解析整份 XML 字符串。
 */
object ThumbCache {
    private const val PREFS = "mce_thumbs"
    private const val KEY = "map"
    private const val CAP = 200
    private const val WRITE_DEBOUNCE_MS = 2_000L

    private var prefs: SharedPreferences? = null
    private var map: LinkedHashMap<Int, String>? = null
    private var dirty = false
    private var scheduled: ScheduledFuture<*>? = null

    /** v0.4.25：缩略图 URL 批量写盘，不再每次 put 都重写整份 SharedPreferences */
    private val writer = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "thumb-cache-writer").apply { isDaemon = true }
    }

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    @Synchronized
    fun get(tid: Int): String? = ensureLoaded()?.get(tid)

    @Synchronized
    fun put(tid: Int, url: String) {
        val m = ensureLoaded() ?: return
        m[tid] = url
        dirty = true
        if (scheduled?.isDone != false) {
            scheduled = writer.schedule({ flush() }, WRITE_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
        }
    }

    @Synchronized
    private fun ensureLoaded(): LinkedHashMap<Int, String>? {
        map?.let { return it }
        val p = prefs ?: return null
        val lru = object : LinkedHashMap<Int, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>?): Boolean =
                size > CAP
        }
        p.getString(KEY, "").orEmpty().split('\n').forEach { line ->
            val i = line.indexOf('|')
            if (i > 0) {
                line.substring(0, i).toIntOrNull()?.let { tid -> lru[tid] = line.substring(i + 1) }
            }
        }
        map = lru
        return lru
    }

    /** 登录/退出时清理磁盘缩略图缓存，避免换号后残留旧账号的附件地址 */
    @Synchronized
    fun clear() {
        dirty = false
        scheduled?.cancel(false)
        scheduled = null
        map?.clear()
        prefs?.edit()?.remove(KEY)?.apply()
    }

    @Synchronized
    private fun flush() {
        scheduled = null
        val m = map ?: return
        if (!dirty) return
        dirty = false
        persist(m)
    }

    private fun persist(m: LinkedHashMap<Int, String>) {
        val sb = StringBuilder()
        m.entries.forEach { sb.append(it.key).append('|').append(it.value).append('\n') }
        prefs?.edit()?.putString(KEY, sb.toString())?.apply()
    }
}
