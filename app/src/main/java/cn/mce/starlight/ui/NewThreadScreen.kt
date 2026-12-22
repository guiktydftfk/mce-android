package cn.mce.starlight.ui

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.DiagStats
import cn.mce.starlight.core.Draft
import cn.mce.starlight.core.DraftImage
import cn.mce.starlight.core.DraftStore
import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.PostActions
import cn.mce.starlight.data.SmileyClient
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * Compose page (native), covering the web compose essentials:
 *  board + topic category + title + BBCode content
 *  tabs: 发表帖子 / 发起投票 (v0.3.2 新增投票)
 *  poll: 选项（每行一个）/ 最多可选 / 记票天数 / 投票后结果可见 / 公开投票参与人
 *  image upload (multi) via misc.php?mod=swfupload
 *  extra options (hidden replies / order / notify / signature / disable smiley / no-parse url)
 *  reply credit, draft saving
 */
/** v0.4.10：发帖页里的一张图片（上传中/完成/失败），草稿恢复时也用它渲染网格 */
internal data class ComposeImage(
    val key: Long,
    val uri: Uri,
    val aid: String? = null,
    val localPath: String? = null,
    val progress: Int = 0,
    val uploading: Boolean = false,
    val failed: Boolean = false,
    val error: String? = null,
)

/** 发布校验提示：用户补上对应内容后自动从底部消失 */
private val ComposeValidationTips = setOf(
    "请先填写标题",
    "请选择主题分类（必选）",
    "请填写正文",
    "投票至少需要 2 个选项",
    "图片还在上传中，请稍候",
    "有图片上传失败，请重试或删除后再发布",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NewThreadScreen(
    onMenu: () -> Unit,
    initialFid: Int? = null,
    initialDraft: Draft? = null,
    /** v0.4.8：草稿 id（从草稿箱进入时传；用于 initialDraft 未及时取到时兜底） */
    initialDraftId: Long? = null,
    onDraftSaved: () -> Unit = {},
    onPosted: () -> Unit,
    /** v0.3.10：退出编辑页（存草稿 / 放弃修改后由 MceApp 出栈） */
    onExit: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageScroll = rememberScrollState()
    // v0.4.8：兜底解析草稿（initialDraft 由 MceApp 传入；id 再查一次防止时序问题）
    val entryDraft: Draft? = initialDraft ?: initialDraftId?.let { cn.mce.starlight.core.DraftStore.get(it) }
    // v0.4.12：只有「有实质内容」的草稿才自动恢复/询问——标题+正文 ≥10 字或带图；
    // 1 个字之类的误触残留草稿不再每次打开发帖页就弹「已恢复」
    val autoDraftCandidate = remember {
        if (entryDraft == null) {
            DraftStore.drafts.firstOrNull { d ->
                d.images.isNotEmpty() || (d.title.trim().length + d.content.trim().length) >= 10
            }
        } else null
    }
    val autoDraftSkipped = autoDraftCandidate?.let {
        cn.mce.starlight.core.UiMemory.getInt("draft_skip_${it.id}", 0) == 1
    } ?: false
    // v0.4.12：有实质草稿时先询问「继续编辑 / 新建空白」，不再直接覆盖新帖现场
    var pendingRestoreDraft by remember {
        mutableStateOf(if (autoDraftCandidate != null && !autoDraftSkipped) autoDraftCandidate else null)
    }
    var activeDraft by remember { mutableStateOf(entryDraft) }
    var restoredDraftNotice by remember { mutableStateOf(false) }
    val draft: Draft? = activeDraft

    // 发帖默认板块固定为「综合交流」；从板块页进入时用传入的 fid
    var selectedFid by remember { mutableStateOf(draft?.fid ?: initialFid ?: Boards.default.fid) }
    var expandedBoardGroups by remember { mutableStateOf(setOf("全国交流")) }
    var boardExpanded by remember { mutableStateOf(false) }
    // v0.4.10：分类已前置为标题下方的 Chip 组；这里保留草稿里恢复的 categoryId
    var restoredCategoryId by remember { mutableStateOf(draft?.categoryId ?: "") }

    // 页签：帖子 / 投票
    var pollMode by remember { mutableStateOf(draft?.pollMode ?: false) }

    var categories by remember { mutableStateOf(emptyList<PostActions.Category>()) }
    var selectedCategory by remember { mutableStateOf<PostActions.Category?>(null) }
    var loadingForm by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    var formError by remember { mutableStateOf<String?>(null) }
    // v0.4.13：分类未选不再一进页就标红，校验失败后才红
    var categoryError by remember { mutableStateOf(false) }

    var subject by remember { mutableStateOf(draft?.title ?: "") }
    var contentField by remember { mutableStateOf(TextFieldValue(draft?.content ?: "")) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // 投票字段
    var pollOptions by remember { mutableStateOf(draft?.pollOptions ?: "") }
    var maxChoices by remember { mutableStateOf(draft?.maxChoices ?: "") }
    var expireDays by remember { mutableStateOf(draft?.expireDays ?: "") }
    var resultVisible by remember { mutableStateOf(draft?.resultVisible ?: false) }
    var publicVoters by remember { mutableStateOf(draft?.publicVoters ?: false) }

    // extra options
    var hiddenReplies by remember { mutableStateOf(draft?.hiddenReplies ?: false) }
    var orderType by remember { mutableStateOf(draft?.orderType ?: false) }
    var noticeAuthor by remember { mutableStateOf(draft?.noticeAuthor ?: true) }
    var useSign by remember { mutableStateOf(draft?.useSign ?: true) }
    var disableSmiley by remember { mutableStateOf(draft?.disableSmiley ?: false) }
    var parseUrlOff by remember { mutableStateOf(draft?.parseUrlOff ?: false) }
    var creditTimes by remember { mutableStateOf(draft?.creditTimes ?: "") }
    var creditValue by remember { mutableStateOf(draft?.creditValue ?: "") }
    var showOptions by remember { mutableStateOf(false) }
    // 草稿 id：从草稿箱进入时带上，发布成功或重新保存时复用
    var draftId by remember { mutableStateOf(draft?.id) }
    var draftTip by remember { mutableStateOf<String?>(null) }
    // v0.4.10：草稿保存状态（顶部显示：保存中… / 已保存 HH:mm / 保存失败）
    var saveState by remember { mutableStateOf("") }

    // v0.4.10：图片附件（九宫格：上传中/完成/失败重试），替代原来的小缩略图行
    val images = remember { mutableStateListOf<ComposeImage>() }
    var nextImageKey by remember { mutableStateOf(0L) }
    var pendingDeleteImage by remember { mutableStateOf<ComposeImage?>(null) }
    // v0.3.10：颜色选择器 / 退出提醒
    var showColorPicker by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    // v0.4.0：独立的发帖预览页（非实时）
    var showPreview by remember { mutableStateOf(false) }
    // v0.4.8：底部「更多工具」展开状态
    var showMoreTools by remember { mutableStateOf(false) }
    // v0.4.0：选区跟踪（工具栏/弹窗失焦后仍能作用于原选区）+ 视频插入
    var lastSelection by remember { mutableStateOf(androidx.compose.ui.text.TextRange(0, 0)) }
    var lastSelectionTextLen by remember { mutableStateOf(-1) }
    // v0.4.1：最近一次光标位置（点工具栏时输入框失焦，光标可能被重置为 0）
    var lastCursor by remember { mutableStateOf(0) }
    var pendingColorSelection by remember { mutableStateOf<androidx.compose.ui.text.TextRange?>(null) }
    var showVideoDialog by remember { mutableStateOf(false) }
    var videoUrl by remember { mutableStateOf("") }

    // v0.4.10：焦点/滚动定位（发布校验失败时定位到对应输入项）
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val pollFocus = remember { FocusRequester() }
    val categoryBiv = remember { BringIntoViewRequester() }
    val bodyBiv = remember { BringIntoViewRequester() }
    val pollBiv = remember { BringIntoViewRequester() }
    // v0.4.10：@ 提及面板 / 图片大图预览 / 离线状态
    var showMentionPanel by remember { mutableStateOf(false) }
    var mentionContacts by remember { mutableStateOf(emptyList<PersonalClient.PmItem>()) }
    var mentionLoading by remember { mutableStateOf(false) }
    var showImageViewer by remember { mutableStateOf(false) }
    var viewerStartIndex by remember { mutableIntStateOf(0) }
    var isOnline by remember { mutableStateOf(true) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val maxBodyHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp

    // v0.4.10（B4）：键盘弹出时自动收起「更多工具」，把高度让给编辑区
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(imeBottomPx > 0) {
        if (imeBottomPx > 0) showMoreTools = false
    }

    // v0.4.10：离线时允许继续编辑（草稿照常本地保存）；恢复联网后自动重试失败图片
    DisposableEffect(Unit) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { mainHandler.post { isOnline = true } }
            override fun onLost(network: Network) { mainHandler.post { isOnline = false } }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                mainHandler.post { isOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
            }
        }
        isOnline = runCatchingCancellable {
            val n = cm?.activeNetwork
            n != null && cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(true)
        runCatchingCancellable { cm?.registerDefaultNetworkCallback(cb) }
        onDispose { runCatchingCancellable { cm?.unregisterNetworkCallback(cb) } }
    }

    val fid = selectedFid
    val pollChoices = pollOptions.split('\n').map { it.trim() }.filter { it.isNotBlank() }.distinct()

    // v0.4.10：用户补上缺失项后自动清掉校验提示（避免旧提示一直挂在底部）
    LaunchedEffect(subject, contentField.text, selectedCategory?.id, pollChoices.size, images.size) {
        draftTip?.let { if (it in ComposeValidationTips) draftTip = null }
    }

    // v0.4.10：本地埋点——发帖页进入次数（自检报告可见，不上报）
    LaunchedEffect(Unit) { DiagStats.recordCompose("enter") }


    // 从草稿（或自动恢复的草稿）恢复内容（只在首次组合时执行；之后用户可自由编辑）
    LaunchedEffect(draft?.id) {
        val d = draft ?: return@LaunchedEffect
        draftId = d.id
        selectedFid = d.fid
        subject = d.title
        val cur = d.cursor.coerceIn(0, d.content.length)
        contentField = TextFieldValue(d.content, selection = TextRange(cur))
        lastCursor = cur
        pollMode = d.pollMode
        pollOptions = d.pollOptions
        maxChoices = d.maxChoices
        expireDays = d.expireDays
        resultVisible = d.resultVisible
        publicVoters = d.publicVoters
        // v0.4.10：分类 / 高级选项 / 图片 / 光标一并恢复
        hiddenReplies = d.hiddenReplies
        orderType = d.orderType
        noticeAuthor = d.noticeAuthor
        useSign = d.useSign
        disableSmiley = d.disableSmiley
        parseUrlOff = d.parseUrlOff
        creditTimes = d.creditTimes
        creditValue = d.creditValue
        restoredCategoryId = d.categoryId
        images.clear()
        d.images.forEach { di ->
            val f = if (di.path.isNotBlank()) java.io.File(di.path) else null
            val exists = f != null && f.exists()
            images.add(
                ComposeImage(
                    key = nextImageKey++,
                    uri = if (exists) Uri.fromFile(f!!) else Uri.EMPTY,
                    aid = di.aid,
                    localPath = if (exists) di.path else null,
                ),
            )
        }
        if (entryDraft == null) {
            DiagStats.recordCompose("draft_restore")
            draftTip = "已恢复上次未完成的草稿"
        }
    }

    LaunchedEffect(selectedFid, SessionStore.isLoggedIn, reloadTick, pollMode) {
        loadingForm = true
        formError = null
        val keepCategoryId = selectedCategory?.id ?: restoredCategoryId
        categories = emptyList()
        selectedCategory = null
        val form = PostActions.loadComposeForm(fid, poll = pollMode)
        loadingForm = false
        if (form == null) {
            formError = if (pollMode) "无法加载投票表单（可能未登录 / 该板块不允许投票）" else "无法加载发帖表单（可能未登录）"
        } else {
            categories = form.categories
            selectedCategory = categories.firstOrNull { it.id == keepCategoryId }
            restoredCategoryId = selectedCategory?.id ?: ""
            form.formhash?.let { cn.mce.starlight.data.FormhashStore.seed(it) }
        }
    }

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

    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        val newItems = uris.map { ComposeImage(key = nextImageKey++, uri = it, uploading = true) }
        newItems.forEach { images.add(it) }
        scope.launch {
            var inserted = 0
            for (item in newItems) {
                if (uploadOne(item)) inserted++
            }
            draftTip = if (inserted > 0) {
                "已插入 $inserted 张图片（光标处）"
            } else {
                "图片上传失败，可点图片上的「重试」"
            }
        }
    }

    /** 删除一张图片，同时把正文里的 [attach] 标记去掉 */
    fun removeImageItem(item: ComposeImage) {
        images.removeAll { it.key == item.key }
        val aid = item.aid ?: return
        val marker = "[attach]$aid[/attach]"
        contentField = TextFieldValue(
            text = contentField.text.replace(marker, "").replace(Regex("""\n{3,}"""), "\n\n"),
        )
    }

    // v0.4.10：恢复联网后自动重试上传失败的图片
    LaunchedEffect(isOnline) {
        if (isOnline) {
            images.filter { it.failed }.toList().forEach { uploadOne(it) }
        }
    }

    val hasDraftContent = subject.isNotBlank() || contentField.text.isNotBlank() || images.isNotEmpty()

    // v0.3.10：直接退出编辑页时先提醒存草稿（有内容才拦）
    androidx.activity.compose.BackHandler(enabled = hasDraftContent && !sending) {
        showExitConfirm = true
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

    // v0.4.10：自动保存草稿 —— 停下 1.5 秒就静默写一次（原来 15 秒），并在顶部显示保存状态
    var lastAutoSaved by remember { mutableStateOf("") }
    val autoSaveSnapshot = listOf(
        subject.trim(), contentField.text, pollMode.toString(), pollOptions, maxChoices, expireDays,
        resultVisible.toString(), publicVoters.toString(), selectedCategory?.id.orEmpty(),
        images.joinToString(",") { (it.aid ?: "-") + ":" + (it.localPath ?: "") + ":" + it.uploading + ":" + it.failed },
        hiddenReplies.toString(), orderType.toString(), noticeAuthor.toString(), useSign.toString(),
        disableSmiley.toString(), parseUrlOff.toString(), creditTimes, creditValue,
    ).joinToString("|")
    LaunchedEffect(autoSaveSnapshot, sending) {
        if (sending) return@LaunchedEffect
        if (subject.isBlank() && contentField.text.isBlank() && images.isEmpty()) return@LaunchedEffect
        if (autoSaveSnapshot == lastAutoSaved) return@LaunchedEffect
        kotlinx.coroutines.delay(1500)
        saveState = "保存中…"
        if (saveDraftInternal(silent = true)) lastAutoSaved = autoSaveSnapshot
    }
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

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // v0.4.13：表单填齐时发布按钮才亮主色，空表单用低饱和色（仍可点，点了会校验）
    val formReady = subject.isNotBlank() && contentField.text.isNotBlank() &&
        (categories.isEmpty() || selectedCategory != null) &&
        (!pollMode || pollChoices.size >= 2)
    // v0.4.13：顶栏与底部「存草稿」共用同一可保存条件
    val canSaveDraft = !sending && (subject.isNotBlank() || contentField.text.isNotBlank() || images.isNotEmpty())

    // v0.4.10（A2）：发布按钮常驻可点，点击后按顺序校验，定位到第一个缺失项并说明
    fun validateAndSubmit() {
        if (sending) return
        val titleMissing = subject.isBlank()
        val categoryMissing = categories.isNotEmpty() && selectedCategory == null
        val bodyMissing = contentField.text.isBlank()
        val pollMissing = pollMode && pollChoices.size < 2
        val uploadingImages = images.any { it.uploading }
        val failedImages = images.any { it.failed }
        val field = when {
            titleMissing -> "title"
            categoryMissing -> "category"
            bodyMissing -> "body"
            pollMissing -> "poll"
            uploadingImages -> "uploading"
            failedImages -> "images"
            else -> ""
        }
        categoryError = field == "category"
        if (field.isNotEmpty()) {
            DiagStats.recordCompose("validate_fail:$field")
            draftTip = when (field) {
                "title" -> "请先填写标题"
                "category" -> "请选择主题分类（必选）"
                "body" -> "请填写正文"
                "poll" -> "投票至少需要 2 个选项"
                "uploading" -> "图片还在上传中，请稍候"
                else -> "有图片上传失败，请重试或删除后再发布"
            }
            scope.launch {
                runCatchingCancellable {
                    when (field) {
                        "title", "category" -> pageScroll.animateScrollTo(0)
                        "body" -> {
                            bodyBiv.bringIntoView()
                            bodyFocus.requestFocus()
                        }
                        "poll" -> {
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

    // v0.4.12：自动恢复前先问一句（继续编辑 / 新建空白），不再直接覆盖新帖现场
    pendingRestoreDraft?.let { d ->
        AlertDialog(
            onDismissRequest = {
                cn.mce.starlight.core.UiMemory.putInt("draft_skip_${d.id}", 1)
                pendingRestoreDraft = null
            },
            title = { Text("发现未完成的草稿") },
            text = {
                val preview = d.title.trim().ifBlank { d.content.trim() }.replace('\n', ' ').take(40)
                Text("「$preview」\n要继续编辑这份草稿，还是新建一篇空白帖子？")
            },
            confirmButton = {
                TextButton(onClick = {
                    activeDraft = d
                    draftId = d.id
                    pendingRestoreDraft = null
                    restoredDraftNotice = true
                }) { Text("继续编辑") }
            },
            dismissButton = {
                TextButton(onClick = {
                    // 不删除草稿，留在草稿箱；只是本次进程不再重复询问
                    cn.mce.starlight.core.UiMemory.putInt("draft_skip_${d.id}", 1)
                    pendingRestoreDraft = null
                }) { Text("新建空白") }
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(pageScroll)
            .padding(top = clampTopInset(topInset) + 64.dp, start = 14.dp, end = 14.dp, bottom = 210.dp),
    ) {
        // v0.4.10（A5/A6）：页签和「草稿/发布设置」都从正文区挪走——草稿进顶栏，投票降级为正文里的组件；v0.4.11 齿轮移除、板块直接显示

        // v0.4.10：自动恢复了草稿的提示（可一键新建空白，同时删除这份草稿）
        if (!isOnline) {
            BannerHint("当前离线，内容会保存在本地；联网后可继续上传图片和发布。")
            Spacer(Modifier.height(8.dp))
        }
        if (restoredDraftNotice) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已恢复上次未完成的草稿",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    draftId?.let { DraftStore.delete(it) }
                    draftId = null
                    activeDraft = null
                    pendingRestoreDraft = null
                    subject = ""
                    contentField = TextFieldValue("")
                    pollMode = false
                    pollOptions = ""
                    maxChoices = ""
                    expireDays = ""
                    resultVisible = false
                    publicVoters = false
                    images.clear()
                    selectedCategory = null
                    restoredCategoryId = ""
                    hiddenReplies = false
                    orderType = false
                    noticeAuthor = true
                    useSign = true
                    disableSmiley = false
                    parseUrlOff = false
                    creditTimes = ""
                    creditValue = ""
                    lastAutoSaved = ""
                    restoredDraftNotice = false
                    saveState = ""
                    draftTip = "已清空草稿"
                }) { Text("新建空白") }
            }
        }
        // v0.4.10：草稿保存状态（保存中 / 已保存 HH:mm / 保存失败）
        if (saveState.isNotBlank()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    saveState,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // v0.4.11：板块选择直接显示在正文顶部（原「发布设置」折叠入口已移除）
        // board selector
        ExposedDropdownMenuBox(expanded = boardExpanded, onExpandedChange = { boardExpanded = !boardExpanded }) {
            OutlinedTextField(
                value = Boards.byFid(selectedFid)?.let { "${it.group} · ${it.name}" } ?: "选择板块",
                onValueChange = {},
                readOnly = true,
                label = { Text("板块") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = boardExpanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = boardExpanded, onDismissRequest = { boardExpanded = false }) {
                // 与侧边栏同款：分组折叠
                Boards.groups.forEach { (groupName, groupBoards) ->
                    val expanded = groupName in expandedBoardGroups
                    DropdownMenuItem(
                        text = {
                            Text(
                                (if (expanded) "\u25be " else "\u25b8 ") + groupName,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            expandedBoardGroups = if (expanded) expandedBoardGroups - groupName
                            else expandedBoardGroups + groupName
                        },
                    )
                    if (expanded) {
                        groupBoards.forEach { board ->
                            DropdownMenuItem(
                                text = { Text("    " + board.name) },
                                onClick = {
                                    selectedFid = board.fid
                                    boardExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (loadingForm) {
            Text("正在加载表单…", style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = subject,
            // v0.4.8：标题按 Discuz 上限 80 字截断，并显示字数
            onValueChange = { subject = it.take(80) },
            label = { Text("填写标题") },
            // v0.4.10（B6）：改为「还可输入 X 字」，接近上限变警示色
            supportingText = {
                val remaining = 80 - subject.length
                Text(
                    "还可输入 $remaining 字",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (remaining <= 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            singleLine = true,
            // v0.4.10（A7）：标题回车 → 聚焦正文，不换行
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(titleFocus),
        )

        // v0.4.10：主题分类前置到标题下方（横向滚动 Chip 组），不再藏在「发布设置」里
        if (categories.isNotEmpty()) {
            Text(
                if (selectedCategory == null) "主题分类 *" else "主题分类",
                style = MaterialTheme.typography.labelMedium,
                color = if (categoryError && selectedCategory == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach { category ->
                    val selected = selectedCategory?.id == category.id
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        // v0.4.10（C5/C6）：可选语义（单选）+ 40dp 高触控
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    selectedCategory = category
                                    restoredCategoryId = category.id
                                    categoryError = false
                                },
                            ),
                    ) {
                        Text(
                            category.name,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        } else if (loadingForm) {
            Text("正在加载表单…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = contentField,
            onValueChange = {
                contentField = it
                // 记录最近一次非空选区：弹窗/失焦把选区清掉时还能还原
                if (it.selection.min != it.selection.max) {
                    lastSelection = it.selection
                    lastSelectionTextLen = it.text.length
                } else {
                    lastCursor = it.selection.start
                }
            },
            label = { Text("正文") },
            placeholder = { Text("说点什么吧…支持插入图片、视频、引用") },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            ),
            // v0.4.10（B1/B4）：默认约 5 行、随内容长高，上限约半屏；聚焦时滚入可视区
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = maxBodyHeight)
                .focusRequester(bodyFocus)
                .bringIntoViewRequester(bodyBiv)
                .onFocusChanged { if (it.isFocused) scope.launch { runCatchingCancellable { bodyBiv.bringIntoView() } } },
            minLines = 5,
    // v0.4.0：编辑框内直接预览 BBCode 样式（加粗/斜体/下划线/颜色/链接），不用去预览页确认
    visualTransformation = BbcodeVisualTransformation(),
        )
        // v0.4.10（B6）：正文字数提示
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                "${contentField.text.length} 字",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // v0.4.10（B3b）：选中文字后就地出现格式工具条
        if (contentField.selection.min != contentField.selection.max) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "已选中 ${contentField.selection.max - contentField.selection.min} 字",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    ToolButton("B") { wrap("[b]", "[/b]", "加粗") }
                    ToolButton("引用") { wrap("[quote]", "[/quote]", "引用内容") }
                    ToolButton("颜色") { showColorPicker = true }
                }
            }
        }

        // v0.4.0：预览改为独立页面（点按钮才生成一次），编辑区不再实时预览
        // v0.4.14：预览入口改成整行卡片（图标 + 标题 + 说明），不再是「按钮 + 一行小字」的弱引导
        val previewEnabled = contentField.text.isNotBlank()
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (previewEnabled) 1f else 0.5f),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = previewEnabled) { showPreview = true },
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.List,
                    contentDescription = null,
                    tint = if (previewEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "发帖预览",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "按发布后的样子查看排版/颜色/图片（不是实时预览）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (previewEnabled) {
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---------- 投票（v0.4.10 A6：从 Tab 降级为正文里的组件，可随时移除） ----------
        if (pollMode) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth().animateContentSize(tween(150)),
            ) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "投票",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            pollMode = false
                            DiagStats.recordCompose("poll_toggle:off")
                        }) { Text("移除投票") }
                    }
                    OutlinedTextField(
                        value = pollOptions,
                        onValueChange = { pollOptions = it },
                        label = { Text("投票选项（每行 1 个，2~${PostActions.Poll.MAX_CHOICES} 项）") },
                        placeholder = { Text("选项一\n选项二\n选项三") },
                        minLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(pollFocus)
                            .bringIntoViewRequester(pollBiv),
                    )
                    if (pollChoices.isNotEmpty()) {
                        Text(
                            "已填写 ${pollChoices.size} 个选项" +
                                if (pollChoices.size < 2) "（至少 2 个才能发布）" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pollChoices.size < 2) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = maxChoices,
                            onValueChange = { maxChoices = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("最多可选") },
                            placeholder = { Text("1") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = expireDays,
                            onValueChange = { expireDays = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("记票天数") },
                            placeholder = { Text("不限") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OptionRow("投票后结果可见", resultVisible) { resultVisible = it }
                    OptionRow("公开投票参与人", publicVoters) { publicVoters = it }
                }
            }
        }

        // v0.4.10：图片九宫格（单张进度 / 失败重试 / 删除确认 / 点击看大图）
        if (images.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                images.chunked(3).forEach { rowItems ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { item ->
                            Box(
                                Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        viewerStartIndex = images.indexOf(item).coerceAtLeast(0)
                                        showImageViewer = true
                                        DiagStats.recordCompose("image_preview")
                                    },
                            ) {
                                if (item.uri != Uri.EMPTY) {
                                    AsyncImage(
                                        model = item.uri,
                                        contentDescription = "已选图片",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        "已上传",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.Center),
                                    )
                                }
                                if (item.uploading) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            if (item.progress in 1..99) "${item.progress}%" else "上传中…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = androidx.compose.ui.graphics.Color.White,
                                        )
                                    }
                                }
                                if (item.failed) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                "上传失败",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = androidx.compose.ui.graphics.Color.White,
                                            )
                                            TextButton(onClick = { scope.launch { uploadOne(item) } }) { Text("重试") }
                                        }
                                    }
                                }
                                Text(
                                    "×",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable { pendingDeleteImage = item }
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (rowItems.size < 3) {
                            repeat(3 - rowItems.size) { Spacer(Modifier.size(88.dp)) }
                        }
                    }
                }
                images.lastOrNull { it.failed }?.error?.let { err ->
                    Text(
                        "图片上传失败：$err",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // v0.4.10（A4/C7）：折叠区加 48dp 可点区域，收起时外露已改选项摘要
        val optionSummary = buildList {
            if (hiddenReplies) add("回帖仅作者可见")
            if (!noticeAuthor) add("不接收回复通知")
            if (orderType) add("回帖倒序")
            if (!useSign) add("不使用签名")
            if (disableSmiley) add("禁用表情")
            if (parseUrlOff) add("禁用链接识别")
            if (creditTimes.isNotBlank() || creditValue.isNotBlank()) add("回帖奖励")
        }.joinToString(" · ")
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(tween(150))
                .semantics { stateDescription = if (showOptions) "已展开" else "已收起" }
                .clickable {
                    showOptions = !showOptions
                    DiagStats.recordCompose(if (showOptions) "options_expand" else "options_collapse")
                },
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "可见性与附加选项",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (showOptions) "▲" else "▼", color = MaterialTheme.colorScheme.primary)
                }
                if (!showOptions) {
                    Text(
                        optionSummary.ifBlank { "默认设置" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        if (showOptions) {
            Column(Modifier.fillMaxWidth().animateContentSize(tween(150)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // v0.4.8：可见性与附加选项（Discuz 阅读权限由论坛设置控制，这里映射可用的可见性开关）
                Text(
                    "可见性（阅读权限由论坛控制）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                OptionRow("回帖仅作者可见", hiddenReplies) { hiddenReplies = it }
                Text(
                    "开启后，其他用户看不到本主题的回帖内容",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
                OptionRow("接收回复通知", noticeAuthor) { noticeAuthor = it }
                Text(
                    "有人回复本主题时通过站内提醒通知你",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
                Text(
                    "其它选项",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                OptionRow("回帖倒序排列", orderType) { orderType = it }
                OptionRow("使用个人签名", useSign) { useSign = it }
                OptionRow("禁用表情", disableSmiley) { disableSmiley = it }
                OptionRow("禁用链接识别", parseUrlOff) { parseUrlOff = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("回帖奖励", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(
                        value = creditTimes,
                        onValueChange = { creditTimes = it },
                        label = { Text("次数") },
                        singleLine = true,
                        modifier = Modifier.size(width = 90.dp, height = 56.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    OutlinedTextField(
                        value = creditValue,
                        onValueChange = { creditValue = it },
                        label = { Text("每次值") },
                        singleLine = true,
                        modifier = Modifier.size(width = 90.dp, height = 56.dp),
                    )
                }
            }
        }

        (formError ?: error)?.let {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BannerHint(it, error = true)
                if (formError != null) {
                    TextButton(onClick = { reloadTick += 1 }) { Text("重试") }
                }
            }
        }



        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(24.dp))
    }

    // v0.4.8：底部悬浮工具栏（随键盘上移，滚动内容不再挤压工具条）
    Surface(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    // v0.4.10：底部快捷工具栏（图片 / @ / 视频 / 引用 / B / 投票 / 更多），横向可滚动
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ToolButton("图片") {
                            // 无系统 Photo Picker 的旧机型会回退到文档选择器：多选需要长按，
                            // 给一次提示，避免用户以为只能一张一张选（v0.4.20）
                            if (!ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
                                android.widget.Toast.makeText(
                                    context,
                                    "长按图片可多选，选完点右上角「选择」",
                                    android.widget.Toast.LENGTH_LONG,
                                ).show()
                            }
                            pickImages.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        }
                        ToolButton("@") {
                            showMentionPanel = true
                            if (mentionContacts.isEmpty()) {
                                mentionLoading = true
                                scope.launch {
                                    mentionContacts = runCatchingCancellable { PersonalClient.loadPm(1) }.getOrDefault(emptyList())
                                    mentionLoading = false
                                }
                            }
                            DiagStats.recordCompose("mention_open")
                        }
                        ToolButton("视频") { videoUrl = ""; showVideoDialog = true }
                        ToolButton("引用") { wrap("[quote]", "[/quote]", "引用内容") }
                        ToolButton("B") { styleSelection("[b]", "[/b]", "加粗") }
                        ToolButton(if (pollMode) "移除投票" else "投票") {
                            pollMode = !pollMode
                            DiagStats.recordCompose(if (pollMode) "poll_toggle:on" else "poll_toggle:off")
                        }
                        ToolButton(if (showMoreTools) "收起工具" else "更多工具") {
                            showMoreTools = !showMoreTools
                        }
                    }
                    // 更多工具：颜色 / 对齐 / 链接 / 代码 / 隐藏 / 全选
                    if (showMoreTools) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            ToolButton("I") { styleSelection("[i]", "[/i]", "斜体") }
                            ToolButton("U") { styleSelection("[u]", "[/u]", "下划线") }
                            ToolButton("颜色") { openColorPicker() }
                            ToolButton("左对齐") { applyAlign("left") }
                            ToolButton("居中") { applyAlign("center") }
                            ToolButton("右对齐") { applyAlign("right") }
                            ToolButton("链接") { wrap("[url]", "[/url]", "https://") }
                            ToolButton("图链") { wrap("[img]", "[/img]", "图片链接") }
                            ToolButton("代码") { wrap("[code]", "[/code]", "代码") }
                            ToolButton("隐藏") { wrap("[hide]", "[/hide]", "隐藏内容（回复可见）") }
                            ToolButton("全选") {
                                val all = androidx.compose.ui.text.TextRange(0, contentField.text.length)
                                contentField = contentField.copy(selection = all)
                                lastSelection = all
                                lastSelectionTextLen = contentField.text.length
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            // v0.4.10（A2）：按钮常驻可点，点击后校验并定位到第一个缺失项
                            enabled = !sending,
                            onClick = { validateAndSubmit() },
                            // v0.4.13：空表单用低饱和色，填齐后变亮主色
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = if (formReady) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (formReady) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                when {
                                    sending -> "提交中…"
                                    pollMode -> "发布投票"
                                    else -> "发布"
                                },
                            )
                        }

                        TextButton(
                            enabled = canSaveDraft,
                            onClick = { saveDraft() },
                        ) { Text(if (draftId != null) "更新草稿" else "存草稿") }
                    }
                    draftTip?.let {
                        val isError = it in ComposeValidationTips ||
                            it.startsWith("图片上传失败") ||
                            (error != null && it == error)
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
        }
    }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            onPick = { applyColor(it) },
            onDismiss = { showColorPicker = false; pendingColorSelection = null },
        )
    }

    if (showVideoDialog) {
        AlertDialog(
            onDismissRequest = { showVideoDialog = false },
            title = { Text("插入视频") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "填入视频页面地址（B 站 / 腾讯视频 / 优酷等），发布后由论坛播放器解析。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = videoUrl,
                        onValueChange = { videoUrl = it },
                        label = { Text("视频地址") },
                        placeholder = { Text("https://www.bilibili.com/video/BV…") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = videoUrl.trim()
                    if (url.isBlank()) {
                        draftTip = "视频地址不能为空"
                        return@TextButton
                    }
                    insertText("[media=x,500,375]$url[/media]")
                    showVideoDialog = false
                    draftTip = "已插入视频（发布后由论坛播放器展开）"
                }) { Text("插入") }
            },
            dismissButton = { TextButton(onClick = { showVideoDialog = false }) { Text("取消") } },
        )
    }

    // v0.4.10：删除图片二次确认
    pendingDeleteImage?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteImage = null },
            title = { Text("删除图片") },
            text = {
                Text(
                    if (item.aid != null) "删除后会把正文里对应的图片标记一起去掉。"
                    else "移除这张上传失败的图片。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removeImageItem(item)
                    pendingDeleteImage = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteImage = null }) { Text("取消") } },
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("要存入草稿箱吗？") },
            text = { Text("退出后未发布的标题、正文和图片会丢失。可以先存到草稿箱，之后在「抽屉 → 草稿箱」里继续编辑。") },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    saveDraft()
                    onExit()
                }) { Text("存草稿并退出") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExitConfirm = false
                        // v0.4.10：自动保存的草稿也一并删除，避免下次进页又“恢复”出来
                        draftId?.let { DraftStore.delete(it) }
                        onExit()
                    }) { Text("直接退出", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { showExitConfirm = false }) { Text("取消") }
                }
            },
        )
    }

    if (showPreview) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showPreview = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            DraftPreviewScreen(
                title = subject.trim(),
                content = contentField.text,
                images = images.mapNotNull { item -> item.aid?.let { aid -> item.uri to aid } },
                pollOptions = if (pollMode) pollChoices else emptyList(),
                onBack = { showPreview = false },
            )
        }
    }

    // v0.4.10（B3c）：@ 提示——加载最近私信联系人
    if (showMentionPanel) {
        AlertDialog(
            onDismissRequest = { showMentionPanel = false },
            title = { Text("提醒谁看") },
            text = {
                when {
                    mentionLoading -> Text("正在加载最近联系人…", style = MaterialTheme.typography.bodySmall)
                    mentionContacts.isEmpty() ->
                        Text("没有最近私信联系人，可直接在正文里输入 @用户名", style = MaterialTheme.typography.bodySmall)
                    else -> Column(
                        Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        mentionContacts.forEach { pm ->
                            val name = pmPeerName(pm.title)
                            if (name.isNotBlank()) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            insertText("@${name} ")
                                            showMentionPanel = false
                                        }
                                        .padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMentionPanel = false }) { Text("关闭") } },
        )
    }

    // v0.4.10（B8）：点击九宫格查看大图（复用帖子图片查看器）
    if (showImageViewer) {
        val viewable = images.filter { it.uri != Uri.EMPTY }
        if (viewable.isNotEmpty()) {
            val startKey = images.getOrNull(viewerStartIndex)?.key
            ImageViewerDialog(
                urls = viewable.map { it.uri.toString() },
                startIndex = viewable.indexOfFirst { it.key == startKey }.coerceAtLeast(0),
                onDismiss = { showImageViewer = false },
            )
        }
    }

    // v0.4.10（A5）：草稿上移顶栏；v0.4.11 移除右上角齿轮，板块选择直接显示在正文顶部
    ImmersiveTopBar(
        title = "发帖",
        onMenu = onMenu,
        actions = {
            IconButton(
                onClick = { saveDraft() },
                // v0.4.13：与底部「存草稿」保持同一禁用态
                enabled = canSaveDraft,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = if (draftId != null) "更新草稿" else "存草稿",
                    tint = if (canSaveDraft) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
            }
        },
    )
}

/** 从私信会话标题里取对方名字（"我对 X 说" / "X 对我说"） */
private fun pmPeerName(title: String): String {
    val t = title.trim()
    return when {
        t.startsWith("我对 ") && t.endsWith(" 说") -> t.removePrefix("我对 ").removeSuffix(" 说").trim()
        t.endsWith(" 对我说") -> t.removeSuffix(" 对我说").trim()
        else -> t
    }
}

