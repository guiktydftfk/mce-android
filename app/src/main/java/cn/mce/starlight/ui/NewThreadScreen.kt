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
import androidx.compose.ui.graphics.luminance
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
    // v0.4.10：分类已前置为标题下方的 Chip 组；这里保留草稿里恢复的 categoryId

    // 页签：帖子 / 投票

    // v0.4.13：分类未选不再一进页就标红，校验失败后才红


    // 投票字段

    // extra options
    // 草稿 id：从草稿箱进入时带上，发布成功或重新保存时复用
    // v0.4.10：草稿保存状态（顶部显示：保存中… / 已保存 HH:mm / 保存失败）

    // v0.4.10：图片附件（九宫格：上传中/完成/失败重试），替代原来的小缩略图行
    // v0.3.10：颜色选择器 / 退出提醒
    // v0.4.0：独立的发帖预览页（非实时）
    // v0.4.8：底部「更多工具」展开状态
    // v0.4.0：选区跟踪（工具栏/弹窗失焦后仍能作用于原选区）+ 视频插入
    // v0.4.1：最近一次光标位置（点工具栏时输入框失焦，光标可能被重置为 0）

    // v0.4.10：焦点/滚动定位（发布校验失败时定位到对应输入项）
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val pollFocus = remember { FocusRequester() }
    val categoryBiv = remember { BringIntoViewRequester() }
    val bodyBiv = remember { BringIntoViewRequester() }
    val pollBiv = remember { BringIntoViewRequester() }
    // v0.4.30：状态与编辑/保存/发布逻辑集中到状态持有者
    val ui = remember {
        NewThreadUiState(
            context = context,
            scope = scope,
            initialDraft = entryDraft,
            initialFid = initialFid,
            pageScroll = pageScroll,
            bodyFocus = bodyFocus,
            bodyBiv = bodyBiv,
            pollFocus = pollFocus,
            pollBiv = pollBiv,
            onDraftSaved = onDraftSaved,
            onPosted = onPosted,
        )
    }
    with(ui) {
    // v0.4.10：@ 提及面板 / 图片大图预览 / 离线状态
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


    // v0.4.10：用户补上缺失项后自动清掉校验提示（避免旧提示一直挂在底部）
    LaunchedEffect(subject, contentField.text, selectedCategory?.id, pollChoices.size, images.size) {
        draftTip?.let { if (it in NewThreadLogic.validationTips) draftTip = null }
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










    // v0.4.10：自动保存草稿 —— 停下 1.5 秒就静默写一次（原来 15 秒），并在顶部显示保存状态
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

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // v0.4.13：表单填齐时发布按钮才亮主色，空表单用低饱和色（仍可点，点了会校验）
    val formReady = subject.isNotBlank() && contentField.text.isNotBlank() &&
        (categories.isEmpty() || selectedCategory != null) &&
        (!pollMode || pollChoices.size >= 2)
    // v0.4.13：顶栏与底部「存草稿」共用同一可保存条件
    val canSaveDraft = !sending && (subject.isNotBlank() || contentField.text.isNotBlank() || images.isNotEmpty())


    // v0.4.12：自动恢复前先问一句（继续编辑 / 新建空白），不再直接覆盖新帖现场
    pendingRestoreDraft?.let { d ->
        NewThreadRestoreDraftDialog(
            draft = d,
            onContinue = {
                activeDraft = d
                draftId = d.id
                pendingRestoreDraft = null
                restoredDraftNotice = true
            },
            onNewBlank = {
                cn.mce.starlight.core.UiMemory.putInt("draft_skip_${d.id}", 1)
                pendingRestoreDraft = null
            },
            onDismiss = {
                cn.mce.starlight.core.UiMemory.putInt("draft_skip_${d.id}", 1)
                pendingRestoreDraft = null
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

        val editorDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val editorFallback = MaterialTheme.colorScheme.onSurface
        val editorTransform = remember(editorDark, editorFallback) {
            BbcodeVisualTransformation(editorDark, editorFallback)
        }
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
    visualTransformation = editorTransform,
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
            NewThreadImageGrid(
                images = images,
                onPreview = { item ->
                    viewerStartIndex = images.indexOf(item).coerceAtLeast(0)
                    showImageViewer = true
                    DiagStats.recordCompose("image_preview")
                },
                onRetry = { item -> scope.launch { uploadOne(item) } },
                onDelete = { item -> pendingDeleteImage = item },
            )
        }

        NewThreadOptionsSection(
            values = NewThreadOptionValues(
                hiddenReplies = hiddenReplies,
                noticeAuthor = noticeAuthor,
                orderType = orderType,
                useSign = useSign,
                disableSmiley = disableSmiley,
                parseUrlOff = parseUrlOff,
                creditTimes = creditTimes,
                creditValue = creditValue,
            ),
            onChange = { v ->
                hiddenReplies = v.hiddenReplies
                noticeAuthor = v.noticeAuthor
                orderType = v.orderType
                useSign = v.useSign
                disableSmiley = v.disableSmiley
                parseUrlOff = v.parseUrlOff
                creditTimes = v.creditTimes
                creditValue = v.creditValue
            },
        )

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
                        val isError = it in NewThreadLogic.validationTips ||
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
        NewThreadVideoDialog(
            videoUrl = videoUrl,
            onVideoUrlChange = { videoUrl = it },
            onInsert = { url ->
                if (url.isBlank()) {
                    draftTip = "视频地址不能为空"
                } else {
                    insertText("[media=x,500,375]$url[/media]")
                    showVideoDialog = false
                    draftTip = "已插入视频（发布后由论坛播放器展开）"
                }
            },
            onDismiss = { showVideoDialog = false },
        )
    }

    // v0.4.10：删除图片二次确认
    pendingDeleteImage?.let { item ->
        NewThreadDeleteImageDialog(
            item = item,
            onDelete = {
                removeImageItem(it)
                pendingDeleteImage = null
            },
            onDismiss = { pendingDeleteImage = null },
        )
    }

    if (showExitConfirm) {
        NewThreadExitConfirmDialog(
            onSaveDraftAndExit = {
                showExitConfirm = false
                saveDraft()
                onExit()
            },
            onExitWithoutSaving = {
                showExitConfirm = false
                // v0.4.10：自动保存的草稿也一并删除，避免下次进页又“恢复”出来
                draftId?.let { DraftStore.delete(it) }
                onExit()
            },
            onDismiss = { showExitConfirm = false },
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
        NewThreadMentionDialog(
            contacts = mentionContacts,
            loading = mentionLoading,
            onPickName = { name ->
                insertText("@$name ")
                showMentionPanel = false
            },
            onDismiss = { showMentionPanel = false },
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
    NewThreadTopBar(
        onMenu = onMenu,
        draftId = draftId,
        canSaveDraft = canSaveDraft,
        onSaveDraft = { saveDraft() },
    )
}
    }

