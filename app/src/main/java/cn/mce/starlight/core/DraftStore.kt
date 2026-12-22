package cn.mce.starlight.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** 本地草稿（v0.3.3）：Discuz 手机模板没有草稿箱，存草稿只能由客户端自己保存 */
/** 草稿里的一张已上传图片：aid + 本地备份路径（重启后靠它恢复缩略图） */
data class DraftImage(val aid: String, val path: String = "")

data class Draft(
    val id: Long,
    val fid: Int,
    val fidName: String,
    val title: String,
    val content: String,
    val pollMode: Boolean,
    val pollOptions: String,
    val maxChoices: String,
    val expireDays: String,
    val resultVisible: Boolean,
    val publicVoters: Boolean,
    val savedAt: Long,
    // v0.4.10：草稿补全分类 / 图片 / 高级选项 / 光标，强杀后可以完整恢复
    val categoryId: String = "",
    val categoryName: String = "",
    val images: List<DraftImage> = emptyList(),
    val hiddenReplies: Boolean = false,
    val orderType: Boolean = false,
    val noticeAuthor: Boolean = true,
    val useSign: Boolean = true,
    val disableSmiley: Boolean = false,
    val parseUrlOff: Boolean = false,
    val creditTimes: String = "",
    val creditValue: String = "",
    val cursor: Int = 0,
)

/**
 * 草稿箱（本地持久化）。
 *
 * 旧实现点「存草稿」是把 `save=1` 塞进发帖 POST —— Discuz 手机模板不支持存草稿，
 * 结果草稿要么被丢弃、要么直接发布出去，用户根本找不到草稿箱。
 * 现在改为客户端本地保存：草稿只在「草稿箱」里出现，不会混进「我的主题」。
 */
object DraftStore {
    private const val PREFS = "mce_drafts"
    private const val KEY = "drafts"
    private const val MAX_DRAFTS = 30
    private const val IMAGE_DIR = "draft_images"

    /** 清理孤儿的宽限时间：避免误删当前发帖页刚上传、还没进入草稿快照的本地图 */
    private const val ORPHAN_GRACE_MS = 10 * 60_000L

    private var appContext: Context? = null

    /** v0.4.23：单线程串行写盘，避免自动保存时在主线程加密 + commit 卡顿 */
    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "draft-io").apply { isDaemon = true }
    }

    var drafts by mutableStateOf<List<Draft>>(emptyList())
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        drafts = load()
        // v0.4.0：草稿含个人信息（正文/标题），改为加密存储；旧明文数据在后台迁移
        // v0.4.23：写盘与孤儿图片清理统一走单线程队列
        io.execute {
            runCatchingCancellable {
                if (prefs()?.getString(KEY, null)?.let { CryptoBox.isEncrypted(it) } == false) persist(drafts)
            }
            cleanupOrphanImages(drafts)
        }
    }

    fun get(id: Long): Draft? = drafts.firstOrNull { it.id == id }

    /** 新增或覆盖（同 id）一份草稿；返回是否受理写入 */
    fun save(draft: Draft): Boolean {
        val next = (drafts.filterNot { it.id == draft.id } + draft)
            .sortedByDescending { it.savedAt }
            .take(MAX_DRAFTS)
        drafts = next
        return enqueuePersist(next)
    }

    fun delete(id: Long) {
        val next = drafts.filterNot { it.id == id }
        drafts = next
        enqueuePersist(next)
    }

    fun clear() {
        drafts = emptyList()
        enqueuePersist(emptyList())
    }

    /** 入队串行持久化；不阻塞 UI 线程，删除/清理也按队列顺序执行 */
    private fun enqueuePersist(list: List<Draft>): Boolean {
        if (appContext == null) return false
        io.execute {
            runCatchingCancellable {
                persist(list)
                cleanupOrphanImages(list)
            }
        }
        return true
    }

    /** 删除 files/draft_images 里已不被任何草稿引用、且超过宽限期的本地图片 */
    private fun cleanupOrphanImages(list: List<Draft>) {
        val ctx = appContext ?: return
        val dir = File(ctx.filesDir, IMAGE_DIR)
        if (!dir.exists()) return
        val keep = list.flatMap { d ->
            d.images.mapNotNull { img ->
                img.path.takeIf { it.isNotBlank() }?.let { p ->
                    runCatchingCancellable { File(p).canonicalPath }.getOrNull()
                }
            }
        }.toSet()
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { f ->
            if (!f.isFile) return@forEach
            if (now - f.lastModified() < ORPHAN_GRACE_MS) return@forEach
            runCatchingCancellable {
                if (f.canonicalPath !in keep) f.delete()
            }
        }
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(): List<Draft> {
        val raw = CryptoBox.decrypt(prefs()?.getString(KEY, null)) ?: return emptyList()
        return runCatchingCancellable {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Draft(
                    id = o.optLong("id"),
                    fid = o.optInt("fid"),
                    fidName = o.optString("fidName"),
                    title = o.optString("title"),
                    content = o.optString("content"),
                    pollMode = o.optBoolean("pollMode"),
                    pollOptions = o.optString("pollOptions"),
                    maxChoices = o.optString("maxChoices"),
                    expireDays = o.optString("expireDays"),
                    resultVisible = o.optBoolean("resultVisible"),
                    publicVoters = o.optBoolean("publicVoters"),
                    savedAt = o.optLong("savedAt"),
                    categoryId = o.optString("categoryId"),
                    categoryName = o.optString("categoryName"),
                    images = o.optJSONArray("images")?.let { arr ->
                        (0 until arr.length()).mapNotNull { ix ->
                            val io = arr.optJSONObject(ix) ?: return@mapNotNull null
                            val aid = io.optString("aid")
                            if (aid.isBlank()) null else DraftImage(aid, io.optString("path"))
                        }
                    }.orEmpty(),
                    hiddenReplies = o.optBoolean("hiddenReplies", false),
                    orderType = o.optBoolean("orderType", false),
                    noticeAuthor = o.optBoolean("noticeAuthor", true),
                    useSign = o.optBoolean("useSign", true),
                    disableSmiley = o.optBoolean("disableSmiley", false),
                    parseUrlOff = o.optBoolean("parseUrlOff", false),
                    creditTimes = o.optString("creditTimes"),
                    creditValue = o.optString("creditValue"),
                    cursor = o.optInt("cursor", 0),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<Draft>): Boolean {
        return runCatchingCancellable {
            val arr = JSONArray()
            list.forEach { d ->
                val imgArr = JSONArray()
                d.images.forEach { img ->
                    imgArr.put(JSONObject().put("aid", img.aid).put("path", img.path))
                }
                arr.put(
                    JSONObject()
                        .put("id", d.id)
                        .put("fid", d.fid)
                        .put("fidName", d.fidName)
                        .put("title", d.title)
                        .put("content", d.content)
                        .put("pollMode", d.pollMode)
                        .put("pollOptions", d.pollOptions)
                        .put("maxChoices", d.maxChoices)
                        .put("expireDays", d.expireDays)
                        .put("resultVisible", d.resultVisible)
                        .put("publicVoters", d.publicVoters)
                        .put("savedAt", d.savedAt)
                        .put("categoryId", d.categoryId)
                        .put("categoryName", d.categoryName)
                        .put("images", imgArr)
                        .put("hiddenReplies", d.hiddenReplies)
                        .put("orderType", d.orderType)
                        .put("noticeAuthor", d.noticeAuthor)
                        .put("useSign", d.useSign)
                        .put("disableSmiley", d.disableSmiley)
                        .put("parseUrlOff", d.parseUrlOff)
                        .put("creditTimes", d.creditTimes)
                        .put("creditValue", d.creditValue)
                        .put("cursor", d.cursor),
                )
            }
            prefs()?.edit()?.putString(KEY, CryptoBox.encrypt(arr.toString()))?.commit() ?: false
        }.getOrDefault(false)
    }
}
