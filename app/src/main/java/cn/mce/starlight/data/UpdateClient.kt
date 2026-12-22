package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.core.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 自动更新：
 *  1. 读取仓库里的 version.json（失败则退 GitHub Releases API）
 *  2. 点“更新”后后台静默下载 APK 到 cacheDir/updates
 *  3. 下载完成后拉起系统安装器（普通应用无法完全静默安装，需用户点一次“安装”）
 *  4. 安装后下次启动即为新版
 */
object UpdateClient {
    private val MANIFEST_URLS = listOf(
        "https://gh-proxy.com/https://raw.githubusercontent.com/guiktydftfk/mce-android/main/version.json",
        "https://fastly.jsdelivr.net/gh/guiktydftfk/mce-android@main/version.json",
        "https://gcore.jsdelivr.net/gh/guiktydftfk/mce-android@main/version.json",
        "https://raw.githubusercontent.com/guiktydftfk/mce-android/main/version.json",
    )
    private const val API_LATEST =
        "https://api.github.com/repos/guiktydftfk/mce-android/releases/latest"
    private const val UA = "MCE-Android-Updater"
    private val versionNumberRegex = Regex("""(\d+)""")

    data class Release(
        val versionName: String,
        val versionCode: Int,
        val notes: String,
        val apkUrl: String?,
        /** v0.4.9：清单里的 SHA-256（可为空，空则不校验） */
        val sha256: String? = null,
        /**
         * 紧急推送（v0.3.8）：version.json 里 `"emergency": true` 时，
         * 客户端不弹「是否更新」确认框，直接后台下载；下载完仍会拉起系统安装器（需用户点一次安装）。
         */
        val emergency: Boolean = false,
        /** v0.4.7：是否灰度（beta）通道 */
        val isBeta: Boolean = false,
    )

    private fun httpGet(url: String): String? = runCatchingCancellable {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() }
        else conn.errorStream?.bufferedReader()?.use { it.readText() }
        conn.disconnect()
        if (code in 200..299) text else null
    }.getOrNull()

    /** 当前安装版本 */
    fun currentVersionCode(context: Context): Int = runCatchingCancellable {
        context.packageManager.getPackageInfo(context.packageName, 0).let { info ->
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }.getOrDefault(0)

    fun currentVersionName(context: Context): String = runCatchingCancellable {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")

    sealed interface CheckResult {
        data class Available(val release: Release) : CheckResult
        data object Latest : CheckResult
        data class Failed(val reason: String) : CheckResult
    }

    /** 检查更新并能区分「已是最新 / 有新版 / 检查失败」 */
    suspend fun checkDetailed(context: Context): CheckResult = withContext(Dispatchers.IO) {
        // v0.3.3（批 1）：旧实现先对 4 个镜像逐个 httpGet 做"可达性预探测"，再调 check()
        // 把同样的 URL 再抓一遍 → 启动最坏 8 次串行请求。现在每个镜像只抓一次，
        // 并且某个镜像的清单不新时继续试下一个（避免 gh-proxy 缓存旧文件导致"永远已是最新"）。
        val current = currentVersionCode(context)
        var anyReachable = false

        for (manifestUrl in MANIFEST_URLS) {
            val body = httpGet(withTimestamp(manifestUrl)) ?: continue
            anyReachable = true
            // v0.4.17：同时考虑正式版与灰度段（之前 parseCanary 从未被调用 → 灰度测试收不到 beta）
            releaseFromManifest(body, current, SessionStore.uid, SettingsStore.canaryOptIn)
                ?.let { return@withContext CheckResult.Available(it) }
        }

        // 回退 GitHub Releases
        httpGet(API_LATEST)?.let { body ->
            anyReachable = true
            parseGithubRelease(body, current)?.let { return@withContext CheckResult.Available(it) }
            return@withContext CheckResult.Latest
        }

        if (anyReachable) {
            CheckResult.Latest
        } else {
            CheckResult.Failed("\u65e0\u6cd5\u8fde\u63a5\u66f4\u65b0\u670d\u52a1\uff0c\u8bf7\u68c0\u67e5\u7f51\u7edc\u540e\u91cd\u8bd5")
        }
    }

    /** v0.4.7：当前是否为 beta（灰度）构建 */
    fun isBetaBuild(context: Context): Boolean =
        currentVersionName(context).contains("beta", ignoreCase = true)

    /** v0.4.7：读取 version.json 里的最新正式版信息（不比较版本号，供一键回滚用） */
    suspend fun latestStable(context: Context): Release? = withContext(Dispatchers.IO) {
        for (manifestUrl in MANIFEST_URLS) {
            val body = httpGet(withTimestamp(manifestUrl)) ?: continue
            val r = runCatchingCancellable {
                val json = JSONObject(body)
                val code = json.optInt("versionCode", 0)
                if (code <= 0) null else Release(
                    versionName = json.optString("versionName", "?"),
                    versionCode = code,
                    notes = json.optString("notes", ""),
                    apkUrl = json.optString("apk").takeIf { it.isNotBlank() },
                    emergency = false,
                    isBeta = false,
                )
            }.getOrNull()
            if (r != null) return@withContext r
        }
        null
    }

    /** 兼容旧调用：只关心有没有新版（失败/最新都返回 null） */
    suspend fun check(context: Context): Release? =
        when (val r = checkDetailed(context)) {
            is CheckResult.Available -> r.release
            else -> null
        }

    /** 清单 URL 加时间戳绕 CDN 缓存（version.json 很小，开销可忽略；不加会误报"已是最新"） */
    private fun withTimestamp(url: String): String =
        url + (if (url.contains("?")) "&" else "?") + "t=" + System.currentTimeMillis()

    /**
     * v0.4.17：解析一份 version.json，返回当前用户应收到的最新更新。
     * 同时考虑正式版与灰度段（灰度需开启开关且 UID 在白名单），取版本号较大的；
     * 正式版新版本发布后即使灰度用户也会优先升正式版。
     */
    internal fun releaseFromManifest(
        body: String,
        currentCode: Int,
        uid: Int?,
        canaryOptIn: Boolean,
    ): Release? = runCatchingCancellable {
        val stable = parseManifest(body, currentCode)
        val canary = parseCanary(body, currentCode, uid, canaryOptIn)
        listOfNotNull(stable, canary).maxByOrNull { it.versionCode }
    }.getOrNull()

    private fun parseManifest(body: String, currentCode: Int): Release? = runCatchingCancellable {
        val json = JSONObject(body)
        val code = json.optInt("versionCode", 0)
        if (code <= currentCode) return@runCatchingCancellable null
        Release(
            versionName = json.optString("versionName", "?"),
            versionCode = code,
            notes = json.optString("notes", ""),
            apkUrl = json.optString("apk").takeIf { it.isNotBlank() },
            sha256 = json.optString("sha256").takeIf { it.isNotBlank() },
            emergency = json.optBoolean("emergency", false) || json.optBoolean("urgent", false),
        )
    }.getOrNull()

    /** v0.4.7：解析 version.json 的 canary 段（灰度测试）；v0.4.17：开关参数化、补 sha256 */
    private fun parseCanary(
        body: String,
        currentCode: Int,
        uid: Int?,
        canaryOptIn: Boolean,
    ): Release? = runCatchingCancellable {
        if (!canaryOptIn) return@runCatchingCancellable null
        if (uid == null || uid <= 0) return@runCatchingCancellable null
        val json = JSONObject(body)
        val c = json.optJSONObject("canary") ?: return@runCatchingCancellable null
        val code = c.optInt("versionCode", 0)
        if (code <= currentCode) return@runCatchingCancellable null
        val uids = c.optJSONArray("uids") ?: return@runCatchingCancellable null
        var allowed = false
        for (i in 0 until uids.length()) {
            if (uids.optInt(i, -1) == uid) { allowed = true; break }
        }
        if (!allowed) return@runCatchingCancellable null
        Release(
            versionName = c.optString("versionName", "beta"),
            versionCode = code,
            notes = c.optString("notes", ""),
            apkUrl = c.optString("apk").takeIf { it.isNotBlank() },
            sha256 = c.optString("sha256").takeIf { it.isNotBlank() },
            emergency = c.optBoolean("emergency", false),
            isBeta = true,
        )
    }.getOrNull()

    private fun parseGithubRelease(body: String, currentCode: Int): Release? = runCatchingCancellable {
        val json = JSONObject(body)
        val tag = json.optString("tag_name").trimStart('v', 'V')
        val notes = json.optString("body", "")
        val assetUrl = json.optJSONArray("assets")?.let { arr ->
            (0 until arr.length())
                .map { arr.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }
                ?.optString("browser_download_url")
        }
        val code = versionNumberRegex.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if (code > currentCode) Release(tag.ifBlank { "\u65b0\u7248\u672c" }, code, notes, assetUrl) else null
    }.getOrNull()

    /** 静默下载 APK，返回本地文件 */
    suspend fun download(
        context: Context,
        url: String,
        onProgress: (Int) -> Unit = {},
    ): File? = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "MCE-update.apk")
            if (target.exists()) target.delete()

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return@runCatchingCancellable null

            val total = conn.contentLengthLong
            var read = 0L
            var lastPercent = -1
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0) {
                            val percent = (read * 100 / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
            conn.disconnect()

            if (target.length() > 0) {
                SettingsStore.updateDownloadedApk(target.absolutePath)
                target
            } else null
        }.getOrNull()
    }

    /**
     * 拉起系统安装器（普通应用需用户点“安装”）。
     *
     * v0.4.8：部分 ROM（vivo/iQOO 等）对 ACTION_VIEW 处理不完整，
     * 失败时回退到旧版 ACTION_INSTALL_PACKAGE。
     */
    fun install(context: Context, apk: File): Boolean {
        val uri: Uri = runCatchingCancellable {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        }.getOrNull() ?: return false

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatchingCancellable { context.startActivity(viewIntent) }.isSuccess) return true

        val legacyIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatchingCancellable { context.startActivity(legacyIntent) }.isSuccess
    }

    /** v0.4.9：计算文件 SHA-256（十六进制小写） */
    fun sha256Of(file: File): String = runCatchingCancellable {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    /** 已下载但未安装的包 */
    fun pendingApk(context: Context): File? = SettingsStore.downloadedApkPath
        ?.let { File(it) }
        ?.takeIf { it.exists() && it.length() > 0 }
}
