package cn.mce.starlight.core

import android.content.Context
import java.io.File

/**
 * v0.4.5：帖子 HTML 磁盘缓存 —— 弱网/断网时用上次成功抓取的页面兜底（离线可读）。
 * 只缓存帖子页面本身，最多 40 个文件，登录态变化不影响（页面内容由服务端渲染）。
 */
object ThreadHtmlCache {
    private var ctx: Context? = null
    private const val DIR = "thread_cache"
    private const val MAX_FILES = 40

    fun init(context: Context) { ctx = context.applicationContext }

    private fun dir(): File? = ctx?.let { File(it.filesDir, DIR) }

    fun put(tid: Int, page: Int, html: String) {
        val d = dir() ?: return
        runCatchingCancellable {
            d.mkdirs()
            File(d, "${tid}_$page.html").writeText(html)
            val files = d.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            files.drop(MAX_FILES).forEach { it.delete() }
        }
    }

    fun get(tid: Int, page: Int): String? {
        val d = dir() ?: return null
        val f = File(d, "${tid}_$page.html")
        return runCatchingCancellable { if (f.isFile && f.length() > 0) f.readText() else null }.getOrNull()
    }

    /** v0.4.8：离线帖子缓存占用（字节） */
    fun sizeBytes(): Long = runCatchingCancellable {
        dir()?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    fun clear() {
        dir()?.listFiles()?.forEach { it.delete() }
    }
}
