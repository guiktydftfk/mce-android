package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import org.jsoup.Jsoup
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Compose / reply actions implemented against Discuz endpoints.
 *
 * newthread: POST forum.php?mod=post&action=newthread&fid=X&topicsubmit=yes
 *   core: formhash / typeid / subject / message / usesig / posttime
 *   attachments: attachnew[<aid>]=1 (uploaded via misc.php?mod=swfupload&operation=upload)
 *   options: hiddenreplies / ordertype / allownoticeauthor / smileyoff / parseurloff / usesig
 *   reply credit: replycredit_times / replycredit_extcredits
 *   draft: save=1
 * poll:   GET forum.php?mod=post&action=newthread&fid=X&special=1  (mobile 模板「发投票」)
 *         POST 同发帖地址 + special=1 / polls=yes / tpolloption=2 /
 *              polloptions（每行一个选项）/ maxchoices / expiration /
 *              visibilitypoll（投票后结果可见）/ overt（公开投票参与人）
 * reply: POST forum.php?mod=post&action=reply&fid=X&tid=Y&replysubmit=yes (+reppost)
 * upload: POST misc.php?mod=swfupload&action=swfupload&operation=upload&simple=1&type=image&fid=X (Filedata)
 */
object PostActions {
    private const val BASE = Net.BASE
    // v0.3.3 批 3：正则常量（避免每次调用编译）
    private val aidJsonRegex = Regex(""""aid"\s*:\s*"?(\d+)""")
    private val aidQueryRegex = Regex("""aid=(\d+)""")

    data class Result(val ok: Boolean, val message: String?)

    data class Category(val id: String, val name: String)

    data class ComposeForm(
        val fid: Int,
        val formhash: String,
        val categories: List<Category>,
        val posttime: String?,
    )

    data class Options(
        val hiddenReplies: Boolean = false,
        val orderType: Boolean = false,
        val noticeAuthor: Boolean = true,
        val useSign: Boolean = true,
        val disableSmiley: Boolean = false,
        val parseUrlOff: Boolean = false,
        val replyCreditTimes: String = "",
        val replyCreditValue: String = "",
        val draft: Boolean = false,
    )

    /** 投票参数（对应移动模板「发投票」表单） */
    data class Poll(
        val choices: List<String>,
        val maxChoices: Int? = null,
        val expireDays: Int? = null,
        /** visibilitypoll：投票后结果可见 */
        val resultVisible: Boolean = false,
        /** overt：公开投票参与人 */
        val publicVoters: Boolean = false,
    ) {
        val validChoices: List<String>
            get() = choices.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(MAX_CHOICES)

        companion object {
            const val MAX_CHOICES = 20
        }
    }

    private fun formhash(html: String): String = Net.formhashOf(html).orEmpty()

    private fun encode(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") {
            URLEncoder.encode(it.first, "UTF-8") + "=" + URLEncoder.encode(it.second, "UTF-8")
        }

    /** Load compose form: formhash + topic categories (poll = 使用「发投票」表单) */
    suspend fun loadComposeForm(fid: Int, poll: Boolean = false): ComposeForm? =
        withContext(Dispatchers.IO) {
            runCatchingCancellable {
                val special = if (poll) "&special=1" else ""
                val html = GenericPageClient.get("$BASE/forum.php?mod=post&action=newthread&fid=$fid$special")
                val doc = Jsoup.parse(html, BASE)
                val hash = formhash(html)
                if (hash.isEmpty()) return@runCatchingCancellable null

                val categories = doc.select("select[name=typeid] option").mapNotNull { opt ->
                    val id = opt.attr("value")
                    val name = opt.text().trim()
                    if (id.isBlank() || id == "0" || name.contains("\u9009\u62e9")) null
                    else Category(id, name)
                }

                val posttime = doc.selectFirst("input[name=posttime]")?.attr("value")

                ComposeForm(fid, hash, categories, posttime)
            }.getOrNull()
        }

    /** v0.4.22：一次上传的结果。成功带 aid（原图/表情）与 bytes（压缩上传时）；失败带原因和服务端状态码 */
    data class UploadResult(
        val aid: String?,
        val error: String? = null,
        val code: Int? = null,
        val bytes: ByteArray? = null,
        /** v0.4.24：连网络都没走完的失败（可做一次保守重试） */
        val networkError: Boolean = false,
    ) {
        val ok: Boolean get() = aid != null
    }

    /** 上传令牌缓存：key = tid（回帖）或 -fid（发帖）；带 TTL + uid 校验，登录/退出时清空 */
    private data class UploadAuth(val uid: String, val hash: String, val fetchedAt: Long)
    private const val UPLOAD_AUTH_TTL_MS = 10 * 60_000L
    private val uploadAuthCache = ConcurrentHashMap<Int, UploadAuth>()
    private val uploadHashRegex = Regex("""hash\s*:\s*"([a-fA-F0-9]{32})"""")
    private val uploadUidRegex = Regex("""uid\s*=\s*'(\d+)'""")
    private val discuzUploadSplit = "|"

    /** 登录/退出时由 AuthClient 调用，避免把上一个账号的上传令牌带到新账号 */
    fun clearUploadAuthCache() {
        uploadAuthCache.clear()
    }

    /** 按文件名后缀选 MIME（自定义表情保留 PNG/GIF 等格式，不再一律 image/jpeg） */
    fun mimeTypeForFilename(filename: String): String =
        when (filename.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
            else -> "image/jpeg"
        }

    /**
     * 按文件头判断图片类型，扩展名不对时以内容为准（自定义表情历史上统一存成 .png，
     * 但源图可能是 JPEG/GIF）。无法识别时再退回扩展名。
     */
    fun mimeTypeForBytes(bytes: ByteArray, filename: String = ""): String {
        if (bytes.size >= 4) {
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            ) return "image/png"
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "image/jpeg"
            if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte()
            ) return "image/gif"
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes.size >= 12 &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) return "image/webp"
            if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "image/bmp"
        }
        return mimeTypeForFilename(filename)
    }

    /** 与 [mimeTypeForFilename] / [mimeTypeForBytes] 对应的上传后缀 */
    fun extensionForMime(mime: String): String = when (mime) {
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/bmp" -> "bmp"
        "image/heic" -> "heic"
        else -> "jpg"
    }

    /**
     * 取上传鉴权（uid + hash）。
     * v0.3.8：抓包确认手机模板的上传是 html5upload 流程，需要在发帖/回帖页里拿 `uid:'N'` 与 `hash:'32位hex'`，
     * 然后 POST 到 `misc.php?mod=swfupload&operation=upload&type=image&inajax=yes&infloat=yes&simple=2`。
     */
    private suspend fun fetchUploadAuth(fid: Int, tid: Int?): Pair<String, String>? = withContext(Dispatchers.IO) {
        val cacheKey = tid ?: -fid
        val currentUid = cn.mce.starlight.core.SessionStore.uid?.toString()
        uploadAuthCache[cacheKey]?.let { cached ->
            val fresh = System.currentTimeMillis() - cached.fetchedAt < UPLOAD_AUTH_TTL_MS
            if (fresh && currentUid != null && cached.uid == currentUid) {
                return@withContext cached.uid to cached.hash
            }
            uploadAuthCache.remove(cacheKey, cached)
        }
        val pageUrl = if (tid != null) {
            "$BASE/forum.php?mod=post&action=reply&fid=$fid&tid=$tid&mobile=2"
        } else {
            "$BASE/forum.php?mod=post&action=newthread&fid=$fid&mobile=2"
        }
        val page = try {
            GenericPageClient.get(pageUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return@withContext null
        val hash = uploadHashRegex.find(page)?.groupValues?.get(1) ?: return@withContext null
        val uid = uploadUidRegex.find(page)?.groupValues?.get(1)
            ?: cn.mce.starlight.core.SessionStore.uid?.toString()
            ?: return@withContext null
        uploadAuthCache[cacheKey] = UploadAuth(uid, hash, System.currentTimeMillis())
        uid to hash
    }

    /**
     * 上传一张图片/表情，返回 [UploadResult]（v0.4.22：不再用全局错误状态传递错误）。
     * @param tid 回帖上传时传帖子 id（用于取该帖回帖页的上传令牌）；发新帖传 null
     * @param contentType multipart 里真实的图片类型；自定义表情的 PNG/GIF 也能按原格式上传
     */
    suspend fun uploadImage(
        fid: Int,
        tid: Int? = null,
        bytes: ByteArray,
        filename: String,
        onProgress: ((Int) -> Unit)? = null,
        contentType: String = "image/jpeg",
    ): UploadResult = withContext(Dispatchers.IO) {
        val outcome = runCatchingCancellable {
            val auth = fetchUploadAuth(fid, tid)
            if (auth == null) {
                return@runCatchingCancellable UploadResult(null, "无法获取上传令牌（uid/hash）")
            }
            val (uid, hash) = auth
            val url = "$BASE/misc.php?mod=swfupload&operation=upload&type=image&inajax=yes&infloat=yes&simple=2"
            val boundary = "----MCEBoundary${System.currentTimeMillis()}"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", HttpForumRepository.MOBILE_UA)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                setRequestProperty(
                    "Referer",
                    if (tid != null) "$BASE/forum.php?mod=post&action=reply&fid=$fid&tid=$tid&mobile=2"
                    else "$BASE/forum.php?mod=post&action=newthread&fid=$fid&mobile=2",
                )
                cn.mce.starlight.core.WebCookies.cookieHeader()?.let {
                    setRequestProperty("Cookie", it)
                }
            }
            DataOutputStream(conn.outputStream).use { out ->
                fun write(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
                fun field(name: String, value: String) {
                    write("--$boundary\r\n")
                    write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    write("$value\r\n")
                }
                field("uid", uid)
                field("hash", hash)
                write("--$boundary\r\n")
                write("Content-Disposition: form-data; name=\"Filedata\"; filename=\"$filename\"\r\n")
                write("Content-Type: $contentType\r\n\r\n")
                // v0.4.9：分块写入并回调进度（0-100）
                val total = bytes.size.coerceAtLeast(1)
                var sent = 0
                var lastPct = -1
                while (sent < bytes.size) {
                    val n = minOf(16 * 1024, bytes.size - sent)
                    out.write(bytes, sent, n)
                    sent += n
                    val pct = (sent * 100 / total).coerceIn(0, 100)
                    if (pct != lastPct) {
                        lastPct = pct
                        onProgress?.invoke(pct)
                    }
                }
                onProgress?.invoke(100)
                write("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = runCatchingCancellable { conn.responseCode }.getOrDefault(-1)
            val resp = runCatchingCancellable {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.getOrElse { "" }
            conn.disconnect()
            // 成功回包：DISCUZUPLOAD|1|0|<aid>|...（aid 在第 4 个字段）
            val aid = if (resp.startsWith("DISCUZUPLOAD")) {
                val parts = resp.trim().split(discuzUploadSplit)
                if (parts.getOrNull(1) == "1") parts.getOrNull(3)?.takeIf { it.isNotBlank() } else null
            } else {
                aidJsonRegex.find(resp)?.groupValues?.get(1)
                    ?: aidQueryRegex.find(resp)?.groupValues?.get(1)
            }
            if (aid == null) {
                // 令牌可能过期：清缓存，下次重取
                uploadAuthCache.remove(tid ?: -fid)
                UploadResult(
                    aid = null,
                    error = friendlyUploadError(resp) ?: ("HTTP $code " + resp.take(180)),
                    code = parseUploadStatus(resp),
                )
            } else {
                UploadResult(aid)
            }
        }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException) throw failure
        outcome.getOrElse {
            UploadResult(null, "上传失败：" + (it.message ?: "网络错误"), networkError = true)
        }
    }

    private fun parseUploadStatus(resp: String): Int? {
        val s = resp.trim()
        if (!s.startsWith("DISCUZUPLOAD")) return null
        return s.split(discuzUploadSplit).getOrNull(2)?.toIntOrNull()
    }

    /**
     * v0.4.20：压缩后上传；服务器提示「过大 / 分辨率过高」时自动降档重试。
     * v0.4.22：返回 [UploadResult]（成功时带成功那一档的压缩字节），不再使用全局错误状态。
     */
    suspend fun uploadImageSmart(
        context: Context,
        fid: Int,
        tid: Int?,
        uri: Uri,
        namePrefix: String,
        onProgress: ((Int) -> Unit)? = null,
    ): UploadResult = withContext(Dispatchers.IO) {
        val tiers = cn.mce.starlight.core.ImageCompressor.UPLOAD_TIERS
        var lastFailure = UploadResult(null, "图片上传失败")
        for ((index, tier) in tiers.withIndex()) {
            val (maxDim, quality) = tier
            val compressed = runCatchingCancellable {
                cn.mce.starlight.core.ImageCompressor.compress(context, uri, maxDim, quality)
            }
            val cancel = compressed.exceptionOrNull()
            if (cancel is CancellationException) throw cancel
            val bytes = compressed.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                return@withContext UploadResult(null, "图片读取失败（格式不支持或文件损坏）")
            }
            val name = "${namePrefix}_${System.currentTimeMillis()}.jpg"
            var result = uploadImage(fid, tid, bytes, name, onProgress, "image/jpeg")
            // v0.4.24：完全没走完网络（连接/响应异常）时保守重试一次；已收到服务端回包的情况
            // 不再重试，避免重复上传附件
            if (!result.ok && result.networkError) {
                kotlinx.coroutines.delay(800)
                result = uploadImage(fid, tid, bytes, name, onProgress, "image/jpeg")
            }
            if (result.ok) return@withContext result.copy(bytes = bytes)
            if (result.networkError) return@withContext result
            lastFailure = result
            // 只有服务端明确说「过大/分辨率过高/不合法」才降档重试
            if (index == tiers.lastIndex || result.code !in RETRYABLE_UPLOAD_CODES) {
                return@withContext result
            }
        }
        lastFailure
    }

    /** 可通过压缩/降分辨率重试的上传失败状态码 */
    private val RETRYABLE_UPLOAD_CODES = setOf(2, 3, 5, 7, 9, 11, 13)

    /**
     * v0.4.10：把 Discuz 上传失败回包（DISCUZUPLOAD|1|错误码|...|扩展名|错误类型|限制字节）
     * 翻译成用户看得懂的话。发帖表单 HTML 里不带大小/类型限制字段（已抓包核对），
     * 只能从失败回包里的限制值反推，不再只显示一坨原始响应。
     */
    internal fun friendlyUploadError(resp: String): String? {
        val s = resp.trim()
        if (!s.startsWith("DISCUZUPLOAD")) return null
        val parts = s.split(discuzUploadSplit)
        val code = parts.getOrNull(2)?.toIntOrNull() ?: 0
        if (code == 0) return null
        val errType = parts.getOrNull(7).orEmpty()
        val limit = when {
            errType == "perday" -> parts.getOrNull(8)?.toLongOrNull()
            errType.toLongOrNull() != null -> errType.toLongOrNull()
            else -> null
        }
        val limitText = limit?.takeIf { it > 0 }?.let {
            if (it >= 1024 * 1024) String.format(java.util.Locale.US, "%.1f MB", it / 1024.0 / 1024.0)
            else "${(it + 1023) / 1024} KB"
        }
        return when {
            errType == "ban" -> "该图片类型不允许上传"
            errType == "perday" ->
                if (limitText != null) "今日上传额度已用完（单张不能超过 $limitText）" else "今日上传额度已用完"
            code == 13 -> "图片分辨率过高，服务器拒绝上传"
            code == 2 || code == 3 || code == 5 || code == 11 ->
                "图片过大" + (limitText?.let { "（单张不能超过 $it）" } ?: "") + "，服务器拒绝上传"
            code == 6 -> "今日上传的附件数量已达上限"
            code == 7 || code == 9 -> "没有合法的文件被上传"
            code == 8 -> "附件文件无法保存"
            code == 10 -> "非法操作"
            code == 12 -> "文件名包含敏感词"
            limitText != null -> "图片过大，单张不能超过 $limitText"
            else -> "图片上传失败（错误码 $code）"
        }
    }

    /**
     * 参与投票（v0.3.3）。
     * 提交地址取自帖内 `form#poll` 的 action；选项用 Discuz 的数组参数 `pollanswers[]`。
     * 成功判定：响应里出现已投标记（`poll_done` / 「您已经投过票」）——
     * 注意模板 JS 里本身就有 `oksmg = '投票成功'` 字样，不能只靠这个字符串判定。
     */
    suspend fun votePoll(
        action: String,
        formhash: String,
        optionIds: List<String>,
    ): Result = withContext(Dispatchers.IO) {
        if (optionIds.isEmpty()) return@withContext Result(false, "\u8bf7\u5148\u9009\u62e9\u6295\u7968\u9009\u9879")
        runCatchingCancellable {
            val url = if (action.startsWith("http")) action else "$BASE/$action"
            val body = buildString {
                append("formhash=").append(URLEncoder.encode(formhash, "UTF-8"))
                append("&pollsubmit=").append(URLEncoder.encode("\u63d0\u4ea4", "UTF-8"))
                optionIds.forEach { id ->
                    append("&pollanswers%5B%5D=").append(URLEncoder.encode(id, "UTF-8"))
                }
            }
            val resp = GenericPageClient.httpPost(url, body, null)
            when {
                resp.contains("poll_done") || resp.contains("\u60a8\u5df2\u7ecf\u6295\u8fc7\u7968") ->
                    Result(true, "\u6295\u7968\u6210\u529f")
                else -> {
                    val failure = DiscuzResponse.failureMessage(resp)
                    if (failure != null) Result(false, failure)
                    else Result(false, "\u6295\u7968\u7ed3\u679c\u672a\u786e\u8ba4\uff0c\u8bf7\u5237\u65b0\u67e5\u770b")
                }
            }
        }.getOrElse { Result(false, "\u6295\u7968\u5931\u8d25\uff1a" + (it.message ?: "\u7f51\u7edc\u9519\u8bef")) }
    }

    /** 发送私信（v0.3.4）：POST 到会话页表单 action */
    suspend fun sendPm(
        action: String,
        formhash: String,
        touid: Int,
        message: String,
    ): Result = withContext(Dispatchers.IO) {
        if (message.isBlank()) return@withContext Result(false, "\u6d88\u606f\u4e0d\u80fd\u4e3a\u7a7a")
        runCatchingCancellable {
            val url = if (action.startsWith("http")) action else "$BASE/$action"
            val body = buildString {
                append("formhash=").append(URLEncoder.encode(formhash, "UTF-8"))
                append("&touid=").append(touid)
                append("&message=").append(URLEncoder.encode(message, "UTF-8"))
                append("&pmsubmit=").append(URLEncoder.encode("\u56de\u590d", "UTF-8"))
            }
            val resp = GenericPageClient.httpPost(url, body, null)
            when {
                resp.contains("\u53d1\u9001\u6210\u529f") || resp.contains("show_success") ->
                    Result(true, "\u5df2\u53d1\u9001")
                else -> {
                    val failure = DiscuzResponse.failureMessage(resp)
                    if (failure != null) Result(false, failure)
                    else Result(true, "\u5df2\u53d1\u9001")
                }
            }
        }.getOrElse { Result(false, "\u53d1\u9001\u5931\u8d25\uff1a" + (it.message ?: "\u7f51\u7edc\u9519\u8bef")) }
    }

    suspend fun newThread(
        fid: Int,
        subject: String,
        message: String,
        typeid: String? = null,
        aids: List<String> = emptyList(),
        options: Options = Options(),
        poll: Poll? = null,
    ): Result = withContext(Dispatchers.IO) {
        if (subject.isBlank()) return@withContext Result(false, "\u6807\u9898\u4e0d\u80fd\u4e3a\u7a7a")
        if (message.isBlank()) return@withContext Result(false, "\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a")
        if (poll != null && poll.validChoices.size < 2) {
            return@withContext Result(false, "\u6295\u7968\u81f3\u5c11\u9700\u8981 2 \u4e2a\u9009\u9879")
        }
        runCatchingCancellable {
            // formhash 由 UI 预热到 FormhashStore，避免重复抓页面
            val hash = FormhashStore.get()
            if (hash.isEmpty()) {
                return@withContext Result(false, "\u672a\u83b7\u53d6 formhash\uff08\u53ef\u80fd\u672a\u767b\u5f55\uff09")
            }

            val fields = mutableListOf(
                "formhash" to hash,
                "typeid" to (typeid ?: "0"),
                "subject" to subject,
                "message" to message,
                "posttime" to (System.currentTimeMillis() / 1000).toString(),
                "wysiwyg" to "0",
                "usesig" to if (options.useSign) "1" else "",
            )
            if (options.hiddenReplies) fields += "hiddenreplies" to "1"
            if (options.orderType) fields += "ordertype" to "1"
            if (options.noticeAuthor) fields += "allownoticeauthor" to "1"
            if (options.disableSmiley) fields += "smileyoff" to "1"
            if (options.parseUrlOff) fields += "parseurloff" to "1"
            if (options.replyCreditTimes.isNotBlank()) {
                fields += "replycredit_times" to options.replyCreditTimes
                fields += "replycredit_extcredits" to options.replyCreditValue.ifBlank { "0" }
            }
            if (options.draft) fields += "save" to "1"
            aids.forEach { aid -> fields += "attachnew[$aid]" to "1" }

            // 投票：special=1 + polls=yes；tpolloption=2 表示单框（换行分隔）模式
            if (poll != null) {
                fields += "special" to "1"
                fields += "polls" to "yes"
                fields += "tpolloption" to "2"
                fields += "polloptions" to poll.validChoices.joinToString("\n")
                poll.maxChoices?.let { if (it > 0) fields += "maxchoices" to it.toString() }
                poll.expireDays?.let { if (it > 0) fields += "expiration" to it.toString() }
                if (poll.resultVisible) fields += "visibilitypoll" to "1"
                if (poll.publicVoters) fields += "overt" to "1"
            }

            val body = fields.joinToString("&") {
                URLEncoder.encode(it.first, "UTF-8") + "=" + URLEncoder.encode(it.second, "UTF-8")
            }
            val url = "$BASE/forum.php?mod=post&action=newthread&fid=$fid&topicsubmit=yes&mobile=2"
            val resp = GenericPageClient.httpPost(url, body, null)
            // v0.3.3 批 4：统一走 DiscuzResponse（显式成功标记 + 失败原文）
            val (ok, msg) = DiscuzResponse.judge(resp, "\u53d1\u5e03\u6210\u529f")
            Result(ok, msg)
        }.getOrElse { Result(false, it.message) }
    }

    suspend fun reply(
        tid: Int,
        fid: Int,
        message: String,
        replyToPid: Int? = null,
        /** v0.3.8：回帖附图（先 uploadImage 拿到 aid，再随回复一起提交） */
        aids: List<String> = emptyList(),
    ): Result =
        withContext(Dispatchers.IO) {
            if (message.isBlank() && aids.isEmpty()) {
                return@withContext Result(false, "\u56de\u590d\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a")
            }
            runCatchingCancellable {
                val hash = FormhashStore.get()
                if (hash.isEmpty()) {
                    return@withContext Result(false, "\u672a\u83b7\u53d6 formhash\uff08\u53ef\u80fd\u672a\u767b\u5f55\uff09")
                }

                val fields = mutableListOf(
                    "formhash" to hash,
                    "message" to message.ifBlank { "\u56de\u5e16\u9644\u56fe" },
                    "usesig" to "1",
                    "subject" to "",
                    "reppost" to (replyToPid?.toString() ?: ""),
                )
                // 已上传的附件要在回帖请求里登记，否则服务端会当孤儿附件
                aids.forEach { aid -> fields += "attachnew[$aid]" to "1" }
                val body = encode(*fields.toTypedArray())
                val url = "$BASE/forum.php?mod=post&action=reply&fid=$fid&tid=$tid&replysubmit=yes&mobile=2"
                val resp = GenericPageClient.httpPost(url, body, null)
                // v0.3.3 批 4：旧判定 `!resp.contains("登录后") && !resp.contains("请输入内容")` 几乎恒真，
                // 失败（来路不正确 / 两次发表间隔 / 内容过短…）也会提示"回复成功"。
                val (ok, msg) = DiscuzResponse.judge(resp, "\u56de\u590d\u6210\u529f")
                Result(ok, msg)
            }.getOrElse { Result(false, it.message) }
        }

    /** Favorite a thread */
    suspend fun favorite(tid: Int): Result = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val page = GenericPageClient.get("$BASE/forum.php?mod=viewthread&tid=$tid")
            val hash = formhash(page)
            if (hash.isEmpty()) {
                return@withContext Result(false, "\u672a\u83b7\u53d6 formhash\uff08\u53ef\u80fd\u672a\u767b\u5f55\uff09")
            }
            if (page.contains("action=unfavorite")) {
                return@withContext Result(false, "\u5df2\u7ecf\u6536\u85cf\u8fc7\u4e86")
            }
            val resp = GenericPageClient.get(
                "$BASE/home.php?mod=spacecp&ac=favorite&type=thread&id=$tid&formhash=$hash&handlekey=favorite",
            )
            // v0.3.3 批 4：以前收藏后无条件返回成功，现在按响应判定
            val (ok, msg) = DiscuzResponse.judge(resp, "\u5df2\u6536\u85cf")
            Result(ok, msg)
        }.getOrElse { Result(false, it.message) }
    }


    /**
     * v0.4.8：取消收藏。
     * 手机版帖子页在「已收藏」时会给取消链接：
     *   home.php?mod=spacecp&ac=favorite&op=delete&favid=3926&formhash=xxx
     * 这里从页面里取真实链接（favid 每次不同），GET 失败再用 ajax 的 deletesubmit POST 兜底。
     */
    suspend fun unfavorite(tid: Int): Result = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val page = GenericPageClient.get("$BASE/forum.php?mod=viewthread&tid=$tid")
            val href = Regex("""href="([^"]*ac=favorite[^"]*op=delete[^"]*)"""")
                .find(page)?.groupValues?.get(1)?.replace("&amp;", "&")
            val favid = Regex("""favid=(\d+)""").find(page)?.groupValues?.get(1)
            val hash = formhash(page)
            val target = when {
                href != null -> Net.absolutize(href)
                favid != null && hash.isNotEmpty() ->
                    "$BASE/home.php?mod=spacecp&ac=favorite&op=delete&favid=$favid&formhash=$hash"
                else -> return@runCatchingCancellable Result(false, "没有找到收藏记录（可能未收藏或未登录）")
            }
            val resp = runCatchingCancellable { GenericPageClient.get(target, retryOnFailure = false) }.getOrNull()
            val ok = resp != null && (
                DiscuzResponse.isSuccess(resp) || resp.contains("取消收藏") ||
                    resp.contains("删除成功") || resp.contains("\"msg\"")
                )
            if (ok) {
                Result(true, "已取消收藏")
            } else {
                // ajaxdelfav 走 deletesubmit POST 的兜底
                val post = runCatchingCancellable {
                    GenericPageClient.httpPost(target, "deletesubmit=true&formhash=$hash", null)
                }.getOrNull().orEmpty()
                val ok2 = DiscuzResponse.isSuccess(post) || post.contains("取消收藏") ||
                    post.contains("删除成功") || post.contains("\"msg\"")
                Result(ok2, if (ok2) "已取消收藏" else "取消收藏失败，请稍后重试")
            }
        }.getOrElse { Result(false, it.message) }
    }

    /** v0.4.5：删除自己的帖子/回复（Discuz: forum.php?mod=post&action=delete + formhash） */
    suspend fun deletePost(tid: Int, pid: Int): Result = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val page = GenericPageClient.get("$BASE/forum.php?mod=viewthread&tid=$tid")
            val hash = formhash(page)
            if (hash.isEmpty()) {
                return@withContext Result(false, "未获取 formhash（可能未登录）")
            }
            val resp = GenericPageClient.httpPost(
                url = "$BASE/forum.php?mod=post&action=delete&tid=$tid&pid=$pid&formhash=$hash&mobile=2",
                body = "formhash=$hash&deletesubmit=yes&delete_reason=",
                cookie = null,
            )
            val (ok, msg) = DiscuzResponse.judge(resp, "删除")
            Result(ok, msg)
        }.getOrElse { Result(false, it.message) }
    }
}
