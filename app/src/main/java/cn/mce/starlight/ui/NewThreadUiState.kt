@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.mce.starlight.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import cn.mce.starlight.core.DiagStats
import cn.mce.starlight.core.Draft
import cn.mce.starlight.core.DraftImage
import cn.mce.starlight.core.DraftStore
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.PostActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * v0.4.30：NewThreadScreen 的状态与编辑/发布逻辑持有者。
 * 只承载页面状态、文本编辑、图片上传、草稿保存与提交校验；布局和弹窗由 NewThreadScreen 负责。
 */
internal class NewThreadUiState(
    private val context: Context,
    private val scope: CoroutineScope,
    initialDraft: Draft?,
    initialFid: Int?,
    private val pageScroll: ScrollState,
    private val bodyFocus: FocusRequester,
    private val bodyBiv: BringIntoViewRequester,
    private val pollFocus: FocusRequester,
    private val pollBiv: BringIntoViewRequester,
    private val onDraftSaved: () -> Unit,
    private val onPosted: () -> Unit,
) {
    var selectedFid by mutableStateOf(initialDraft?.fid ?: initialFid ?: Boards.default.fid)
    var expandedBoardGroups by mutableStateOf(setOf("全国交流"))
    var boardExpanded by mutableStateOf(false)
    var restoredCategoryId by mutableStateOf(initialDraft?.categoryId ?: "")
    var pollMode by mutableStateOf(initialDraft?.pollMode ?: false)
    var categories by mutableStateOf(emptyList<PostActions.Category>())
    var selectedCategory by mutableStateOf<PostActions.Category?>(null)
    var loadingForm by mutableStateOf(false)
    var reloadTick by mutableStateOf(0)
    var formError by mutableStateOf<String?>(null)
    var categoryError by mutableStateOf(false)
    var subject by mutableStateOf(initialDraft?.title ?: "")
    var contentField by mutableStateOf(TextFieldValue(initialDraft?.content ?: ""))
    var sending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var pollOptions by mutableStateOf(initialDraft?.pollOptions ?: "")
    var maxChoices by mutableStateOf(initialDraft?.maxChoices ?: "")
    var expireDays by mutableStateOf(initialDraft?.expireDays ?: "")
    var resultVisible by mutableStateOf(initialDraft?.resultVisible ?: false)
    var publicVoters by mutableStateOf(initialDraft?.publicVoters ?: false)
    var hiddenReplies by mutableStateOf(initialDraft?.hiddenReplies ?: false)
    var orderType by mutableStateOf(initialDraft?.orderType ?: false)
    var noticeAuthor by mutableStateOf(initialDraft?.noticeAuthor ?: true)
    var useSign by mutableStateOf(initialDraft?.useSign ?: true)
    var disableSmiley by mutableStateOf(initialDraft?.disableSmiley ?: false)
    var parseUrlOff by mutableStateOf(initialDraft?.parseUrlOff ?: false)
    var creditTimes by mutableStateOf(initialDraft?.creditTimes ?: "")
    var creditValue by mutableStateOf(initialDraft?.creditValue ?: "")
    var draftId by mutableStateOf(initialDraft?.id)
    var draftTip by mutableStateOf<String?>(null)
    var saveState by mutableStateOf("")
    val images = mutableStateListOf<ComposeImage>()
    var nextImageKey by mutableStateOf(0L)
    var pendingDeleteImage by mutableStateOf<ComposeImage?>(null)
    var showColorPicker by mutableStateOf(false)
    var showExitConfirm by mutableStateOf(false)
    var showPreview by mutableStateOf(false)
    var showMoreTools by mutableStateOf(false)
    var lastSelection by mutableStateOf(TextRange(0, 0))
    var lastSelectionTextLen by mutableStateOf(-1)
    var lastCursor by mutableStateOf(0)
    var pendingColorSelection by mutableStateOf<TextRange?>(null)
    var showVideoDialog by mutableStateOf(false)
    var videoUrl by mutableStateOf("")
    var showMentionPanel by mutableStateOf(false)
    var mentionContacts by mutableStateOf(emptyList<PersonalClient.PmItem>())
    var mentionLoading by mutableStateOf(false)
    var showImageViewer by mutableStateOf(false)
    var viewerStartIndex by mutableIntStateOf(0)
    var isOnline by mutableStateOf(true)
    var lastAutoSaved by mutableStateOf("")

    val fid: Int get() = selectedFid
    val pollChoices: List<String>
        get() = pollOptions.split('\n').map { it.trim() }.filter { it.isNotBlank() }.distinct()

    fun updateImage(key: Long, transform: (ComposeImage) -> ComposeImage) {
        val i = images.indexOfFirst { it.key == key }
        if (i >= 0) images[i] = transform(images[i])
    }

    /** 压缩并上传一张图片；成功后在光标处插入 [attach]aid[/attach]。返回是否成功 */
    suspend fun uploadOne(item: ComposeImage): Boolean {
        updateImage(item.key) { it.copy(uploading = true, failed = false, error = null, progress = 0) }
        // v0.4.20：统一压缩且服务器提示过大/分辨率过高时自动降档重试
        // （旧实现 ≤512KB 直接传原图，小体积高分辨率图片会被论坛拒绝）
        val result = try {
            PostActions.uploadImageSmart(
                context = context,
                fid = fid,
                tid = null,
                uri = item.uri,
                namePrefix = "image",
                onProgress = { p ->
                    scope.launch { updateImage(item.key) { it.copy(progress = p) } }
                },
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            PostActions.UploadResult(null, "图片上传失败：" + (e.message ?: "未知错误"))
        }
        val aid = result.aid
        val bytes = result.bytes
        if (!result.ok || aid == null || bytes == null) {
            val err = result.error?.take(120) ?: "图片上传失败"
            updateImage(item.key) { it.copy(uploading = false, failed = true, error = err) }
            DiagStats.recordCompose("img_upload_fail")
            return false
        }
        // 本地留一份压缩后的图片：草稿恢复/预览用（来源 Uri 的临时授权重启后失效）
        val localFile = java.io.File(java.io.File(context.filesDir, "draft_images").apply { mkdirs() }, "img_${item.key}.jpg")
        val savedLocal = runCatchingCancellable { localFile.outputStream().use { it.write(bytes) }; true }.getOrDefault(false)
        updateImage(item.key) {
            it.copy(
                uploading = false,
                aid = aid,
                progress = 100,
                localPath = if (savedLocal) localFile.absolutePath else null,
                uri = if (savedLocal) Uri.fromFile(localFile) else it.uri,
            )
        }
        // v0.3.10：类「小黑盒」图文 —— 选完图就在光标处插入，图片跟着文字段落走，
        // 不再像旧版那样先攒着、等发布时统一堆到正文末尾
        if (images.any { it.key == item.key }) {
            contentField = contentField.insertAtCursor("\n[attach]$aid[/attach]\n")
        }
        return true
    }

    /** 删除一张图片，同时把正文里的 [attach] 标记去掉 */
    fun removeImageItem(item: ComposeImage) {
        images.removeAll { it.key == item.key }
        contentField = TextFieldValue(
            text = NewThreadLogic.stripAttachment(contentField.text, item.aid),
        )
    }

    // 在光标处插入 BBCode（实现见 ui/TextEditing.kt，与回帖框共用）
    fun wrap(open: String, close: String, placeholder: String) {
        contentField = contentField.wrapSelection(open, close, placeholder)
    }

    fun insertText(text: String) {
        contentField = contentField.insertAtCursor(text)
    }

    /**
     * 取「有效选区」：优先当前选区；如果因为点工具栏/弹窗失焦被输入法清掉，
     * 就用最近一次非空选区（v0.4.0：修「全选文字后点颜色改不了颜色」）。
     */
    fun effectiveSelection(): TextRange? {
        val cur = contentField.selection
        if (cur.min != cur.max && contentField.text.substring(cur.min, cur.max).isNotBlank()) return cur
        val last = lastSelection
        // 只有「文本长度未变」时才信任记住的选区，避免用户改过正文后把标签包错位置
        if (lastSelectionTextLen == contentField.text.length &&
            last.min != last.max && last.max <= contentField.text.length &&
            contentField.text.substring(last.min, last.max).isNotBlank()
        ) {
            return last
        }
        return null
    }

    /**
     * v0.4.0：B/I/U 只对选中文字生效；没选中就只给提示，
     * 不再往内容框里塞 `[b]加粗文字[/b]` 这类占位文字。
     */
    fun styleSelection(open: String, close: String, label: String) {
        val sel = effectiveSelection()
        if (sel == null) {
            draftTip = "请先选中要${label}的文字，再点「${label}」"
            return
        }
        contentField = contentField.wrapRange(sel.min, sel.max, open, close)
        lastSelection = contentField.selection
        lastSelectionTextLen = contentField.text.length
    }

    /** 打开颜色弹窗时记住选区（弹窗打开后输入框会失焦，选区可能被清掉） */
    fun openColorPicker() {
        val sel = effectiveSelection()
        if (sel == null) {
            draftTip = "请先选中要变色的文字，再点「颜色」"
            return
        }
        pendingColorSelection = sel
        showColorPicker = true
    }

    /** 用打开弹窗时记住的选区套用颜色 —— 即使输入框已失焦也不会丢 */
    fun applyColor(hex: String) {
        val sel = pendingColorSelection ?: effectiveSelection()
        showColorPicker = false
        pendingColorSelection = null
        if (sel == null) {
            draftTip = "请先选中要变色的文字，再点「颜色」"
            return
        }
        contentField = contentField.wrapRange(sel.min, sel.max, "[color=$hex]", "[/color]")
        lastSelection = contentField.selection
        lastSelectionTextLen = contentField.text.length
    }

    /**
     * 对齐（v0.4.1）：
     *  - 有选中 → 作用于选区；没选中 → 作用于光标所在行（空行则整段）；
     *  - 若目标已被对齐标签包裹，直接**替换**对齐方式，不产生嵌套标签；
     *  - 套用后保持选中，连续点「居中/右对齐」无需重新全选。
     */
    fun applyAlign(direction: String) {
        val label = when (direction) {
            "left" -> "左对齐"
            "center" -> "居中"
            "right" -> "右对齐"
            else -> "对齐"
        }
        val text = contentField.text
        if (text.isBlank()) {
            draftTip = "内容还是空的，先写点东西再${label}"
            return
        }
        val sel = effectiveSelection()
        val cursor = contentField.selection.min.takeIf { it > 0 } ?: lastCursor.coerceIn(0, text.length)
        var start: Int
        var end: Int
        if (sel != null) {
            start = sel.min
            end = sel.max
        } else {
            val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
            val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
            if (text.substring(lineStart, lineEnd).isBlank()) {
                start = 0
                end = text.length
            } else {
                start = lineStart
                end = lineEnd
            }
        }
        // 若目标外面已经包着 [align=x]…[/align]，把这一对标签一起纳入替换范围，避免嵌套
        val before = text.substring(0, start)
        val openTail = alignOpenTailRegex.find(before)
        if (openTail != null && text.startsWith("[/align]", end)) {
            start = openTail.range.first
            end += "[/align]".length
        }
        val target = text.substring(start, end).replace(alignAnyRegex, "")
        if (target.isBlank()) {
            draftTip = "请先选中要${label}的内容"
            return
        }
        contentField = contentField.wrapRange(start, end, "[align=$direction]", "[/align]", target)
        lastSelection = contentField.selection
        lastSelectionTextLen = contentField.text.length
        draftTip = "已$label"
    }

    /** 存草稿：只存本地（Discuz 手机模板没有草稿箱），不会发布 */
    /** v0.4.8：silent=true 时不显示提示（自动保存用） */
    fun saveDraftInternal(silent: Boolean = false): Boolean {
        if (subject.isBlank() && contentField.text.isBlank() && images.isEmpty()) {
            error = "标题和内容不能都为空"
            return false
        }
        val id = draftId ?: System.currentTimeMillis()
        // v0.4.10：草稿补全分类 / 图片 / 高级选项 / 光标，强杀后可完整恢复
        val ok = runCatchingCancellable {
            DraftStore.save(
                Draft(
                    id = id,
                    fid = fid,
                    fidName = Boards.byFid(fid)?.name.orEmpty(),
                    title = subject.trim(),
                    content = contentField.text,
                    pollMode = pollMode,
                    pollOptions = pollOptions,
                    maxChoices = maxChoices,
                    expireDays = expireDays,
                    resultVisible = resultVisible,
                    publicVoters = publicVoters,
                    savedAt = System.currentTimeMillis(),
                    categoryId = selectedCategory?.id ?: restoredCategoryId,
                    categoryName = selectedCategory?.name.orEmpty(),
                    images = images.filter { it.aid != null }.map { DraftImage(it.aid!!, it.localPath.orEmpty()) },
                    hiddenReplies = hiddenReplies,
                    orderType = orderType,
                    noticeAuthor = noticeAuthor,
                    useSign = useSign,
                    disableSmiley = disableSmiley,
                    parseUrlOff = parseUrlOff,
                    creditTimes = creditTimes,
                    creditValue = creditValue,
                    cursor = contentField.selection.start.coerceIn(0, contentField.text.length),
                ),
            )
        }.getOrDefault(false)
        if (ok) {
            draftId = id
            error = null
            saveState = "已保存 " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date())
            if (!silent) draftTip = "已保存到草稿箱（抽屉 → 草稿箱 可找到）"
            if (!silent) onDraftSaved()
        } else {
            saveState = "保存失败，点「草稿」重试"
            DiagStats.recordCompose("draft_save_fail")
        }
        return ok
    }

    fun saveDraft() = saveDraftInternal(silent = false)

    suspend fun submit(draft: Boolean) {
        sending = true
        error = null
        val poll = if (pollMode) {
            PostActions.Poll(
                choices = pollChoices,
                maxChoices = maxChoices.trim().toIntOrNull(),
                expireDays = expireDays.trim().toIntOrNull(),
                resultVisible = resultVisible,
                publicVoters = publicVoters,
            )
        } else {
            null
        }
        // v0.4.8：弱网发布失败自动重试一次（仅网络类错误）
        var r = PostActions.newThread(
            fid = fid,
            subject = subject.trim(),
            message = contentField.text.trim(),
            typeid = selectedCategory?.id,
            aids = images.mapNotNull { it.aid },
            options = PostActions.Options(
                hiddenReplies = hiddenReplies,
                orderType = orderType,
                noticeAuthor = noticeAuthor,
                useSign = useSign,
                disableSmiley = disableSmiley,
                parseUrlOff = parseUrlOff,
                replyCreditTimes = creditTimes,
                replyCreditValue = creditValue,
                draft = draft,
            ),
            poll = poll,
        )
        if (!r.ok && cn.mce.starlight.core.RetryPolicy.shouldRetry(r.message)) {
            draftTip = "网络较弱，正在重试…"
            kotlinx.coroutines.delay(900)
            r = PostActions.newThread(
                fid = fid,
                subject = subject.trim(),
                message = contentField.text.trim(),
                typeid = selectedCategory?.id,
                aids = images.mapNotNull { it.aid },
                options = PostActions.Options(
                    hiddenReplies = hiddenReplies,
                    orderType = orderType,
                    noticeAuthor = noticeAuthor,
                    useSign = useSign,
                    disableSmiley = disableSmiley,
                    parseUrlOff = parseUrlOff,
                    replyCreditTimes = creditTimes,
                    replyCreditValue = creditValue,
                    draft = draft,
                ),
                poll = poll,
            )
        }
        sending = false
        if (r.ok) {
            DiagStats.recordCompose("post_ok")
            draftId?.let { DraftStore.delete(it) }
            onPosted()
        } else {
            DiagStats.recordCompose("post_fail:" + (r.message?.take(24) ?: "unknown"))
            error = r.message ?: "发布失败"
            // v0.4.10：失败原因同时显示在底部操作条上方，避免用户在页面顶部看不到
            draftTip = r.message ?: "发布失败"
        }
    }

    // v0.4.10（A2）：发布按钮常驻可点，点击后按顺序校验，定位到第一个缺失项并说明
    fun validateAndSubmit() {
        if (sending) return
        val titleMissing = subject.isBlank()
        val categoryMissing = categories.isNotEmpty() && selectedCategory == null
        val bodyMissing = contentField.text.isBlank()
        val pollMissing = pollMode && pollChoices.size < 2
        val uploadingImages = images.any { it.uploading }
        val failedImages = images.any { it.failed }
        val field = NewThreadLogic.validationField(
            titleBlank = titleMissing,
            categoryMissing = categoryMissing,
            bodyBlank = bodyMissing,
            pollMissing = pollMissing,
            uploadingImages = uploadingImages,
            failedImages = failedImages,
        )
        categoryError = field == NewThreadLogic.FIELD_CATEGORY
        if (field.isNotEmpty()) {
            DiagStats.recordCompose("validate_fail:$field")
            draftTip = NewThreadLogic.validationMessage(field)
            scope.launch {
                runCatchingCancellable {
                    when (field) {
                        NewThreadLogic.FIELD_TITLE, NewThreadLogic.FIELD_CATEGORY -> pageScroll.animateScrollTo(0)
                        NewThreadLogic.FIELD_BODY -> {
                            bodyBiv.bringIntoView()
                            bodyFocus.requestFocus()
                        }
                        NewThreadLogic.FIELD_POLL -> {
                            pollBiv.bringIntoView()
                            pollFocus.requestFocus()
                        }
                        else -> {}
                    }
                }
            }
            return
        }
        scope.launch { submit(false) }
    }

}
