package cn.mce.starlight.ui

import cn.mce.starlight.core.runCatchingCancellable
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.mce.starlight.R
import cn.mce.starlight.core.DiagStats
import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.core.SettingsStore
import cn.mce.starlight.data.AuthClient
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.HttpForumRepository
import cn.mce.starlight.data.UpdateClient
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 导航栈 */
sealed interface Route {
    data class Thread(val tid: Int, val title: String) : Route
    data class Page(val url: String, val title: String) : Route
    data class Compose(val fid: Int?, val draftId: Long? = null) : Route
    data class Board(val fid: Int, val name: String) : Route
    data object MyThreads : Route
    data object MyReplies : Route
    data object Favorites : Route
    data object Notices : Route
    data object ProfileEdit : Route
    data object Medals : Route
    data object Friends : Route
    data class User(val uid: Int?, val name: String) : Route
    /** v0.4.3：TA 的全部主题（按作者搜索接口） */
    data class UserThreads(val uid: Int?, val name: String) : Route
    data object DraftBox : Route
    /** v0.4.4：最近浏览 */
    data object RecentThreads : Route
    /** v0.4.5：收藏板块管理页 */
    /** v0.4.6：收藏分组/备注 */
    data object FavoriteGroups : Route
    data object BoardFavorites : Route
    data object FriendQr : Route
    data class Pm(val touid: Int, val name: String) : Route
    data object Scan : Route
    data class GenericList(val title: String, val path: String) : Route
    /** v0.4.8：个人空间扩展（日志/相册/留言板/访客） */
    data class Space(val uid: Int?, val name: String) : Route
    /** v0.4.8：账号安全（修改密码 / 邮箱 / 安全问题） */
    data object Security : Route
    /** v0.4.8：缓存管理 */
    data object CacheManager : Route
    /** v0.4.8：关注板块聚合页 */
    data object FavFeed : Route
    /** v0.4.8：崩溃日志 */
    data object CrashLogs : Route
    /** v0.4.8：在线会员 / 在线统计 */
    data object Online : Route
    /** v0.4.1：道具中心专用页 */
    data object Magic : Route
}

/** 抽屉一级目的地 */
private enum class Dest(val label: String) {
    Feed("全部最新"),
    Profile("我的"),
    SignIn("签到"),
    Tasks("任务中心"),
    Search("搜索"),
    Ranklist("排行榜"),
    Notice("消息提醒"),
    Settings("设置"),
}

@Composable
fun MceApp() {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    // v0.4.1：抽屉内容首次打开前不参与组合（关闭状态下也能省掉一整套抽屉 UI 的首次合成）
    var drawerEverOpened by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // v0.3.7 液态玻璃：抽屉开合动画只驱动抽屉自身（右侧内容区不参与逐帧重组）。
    // 模糊只在「完全打开」时一次性开启，避免每帧改 RenderEffect 导致首页掉帧。
    // API < 31 没有 RenderEffect，Modifier.blur 自动降级为无模糊（仍有抽屉遮罩兜底）。
    val drawerAnimation = animateFloatAsState(
        targetValue = if (drawerState.isOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "drawerAnimation",
    )
    val drawerOpened = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open

    // v0.3.8 液态玻璃流光：只在每次打开抽屉时**扫过一遍**（旧实现无限循环，用户觉得重复且偏快）。
    // 用 Animatable + LaunchedEffect(drawerOpened) 触发；值只在抽屉子树里读取，不影响右侧内容重组。
    val glassSheen = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(drawerOpened) {
        // v0.4.1：一旦有打开意图（点菜单或边缘滑动），才真正合成抽屉内容
        if (drawerOpened) drawerEverOpened = true
        if (drawerOpened) {
            glassSheen.snapTo(0f)
            glassSheen.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 900,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing,
                ),
            )
        } else {
            // 关闭后复位，下次打开从头扫一遍
            glassSheen.snapTo(0f)
        }
    }

    // v0.4.7：旋转导致 Activity 重建时保持当前页面与导航栈（NavMemory 为进程内记忆）
    var dest by remember { mutableStateOf(NavMemory.dest ?: Dest.Feed) }
    // v0.4.1：液态玻璃「高亮框」支持上下拖动切换——拖动时高亮跟随手指，松手后执行对应菜单项
    var drawerDragIndex by remember { mutableStateOf(-1) }
    val drawerItemBounds = remember { mutableStateMapOf<Int, ClosedFloatingPointRange<Float>>() }
    var stack by remember { mutableStateOf(NavMemory.stack) }
    // v0.4.11：首页当前导读 tab 放到导航之上——去「我的」再回来仍是原 tab（不再被重置回「最新」）
    var feedView by remember { mutableStateOf(NavMemory.feedView) }

    // v0.4.7：把导航状态写入进程内记忆（旋转重建后可恢复）
    LaunchedEffect(dest, stack, feedView) {
        NavMemory.dest = dest
        NavMemory.stack = stack
        NavMemory.feedView = feedView
    }
    // v0.4.1：类 iOS 页面滑动转场（进新页从右滑入 / 返回轻滑），配合左边缘右滑返回
    val pageSlide = remember { androidx.compose.animation.core.Animatable(0f) }
    val pageAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var lastStackDepth by remember { mutableIntStateOf(stack.size) }
    LaunchedEffect(stack.size) {
        val depth = stack.size
        if (depth > lastStackDepth) {
            pageSlide.snapTo(72f)
            pageAlpha.snapTo(0.4f)
            kotlinx.coroutines.coroutineScope {
                launch { pageSlide.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 480f)) }
                launch { pageAlpha.animateTo(1f, androidx.compose.animation.core.tween(180)) }
            }
        } else if (depth < lastStackDepth) {
            pageSlide.snapTo(-56f)
            pageAlpha.snapTo(0.5f)
            kotlinx.coroutines.coroutineScope {
                launch { pageSlide.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 520f)) }
                launch { pageAlpha.animateTo(1f, androidx.compose.animation.core.tween(150)) }
            }
        }
        lastStackDepth = depth
    }
    var dataVersion by remember { mutableIntStateOf(0) }
    // v0.4.1：从帖子返回首页时回到顶部
    var feedTopTick by remember { mutableIntStateOf(0) }
    // v0.4.1：首页各 tab 的滚动状态放在导航之上——从帖子返回时保持当前滚动位置
    val feedListStates = remember { mutableStateMapOf<String, androidx.compose.foundation.lazy.LazyListState>() }
    // v0.4.1：液态玻璃「重点框」直接拖动（拖动时框跟随手指，松手进入对应菜单）
    var drawerDragActive by remember { mutableStateOf(false) }
    var drawerDragDelta by remember { mutableStateOf(0f) }
    var drawerDragStartTop by remember { mutableStateOf(0f) }
    var drawerContentTop by remember { mutableStateOf(0f) }
    var showLogin by remember { mutableStateOf(false) }
    // v0.3.7：板块分组默认全部折叠（用户要求「全国交流」保持折叠）
    var expandedGroups by remember { mutableStateOf(emptySet<String>()) }

    val context = LocalContext.current
    var lastBackAt by remember { mutableLongStateOf(0L) }
    androidx.compose.runtime.SideEffect { cn.mce.starlight.core.DiagStats.recordFirstFrameIfNeeded() }
    // v0.4.1：启动后台检查到更新时延后弹窗；以及本次启动进入首页的次数
    var deferredUpdate by remember { mutableStateOf<UpdateClient.Release?>(null) }
    var feedEnterCount by remember { mutableIntStateOf(0) }
    var updateRelease by remember { mutableStateOf<UpdateClient.Release?>(null) }
    // v0.4.9-beta2：低数据流量模式 + 移动网络时暂停下载；置 true 后弹窗显示「仍要下载」
    var updateBlockedByNetwork by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableIntStateOf(0) }
    var updateError by remember { mutableStateOf<String?>(null) }
    // v0.4.9：开发者留言（每次更新后首次进入显示一次）
    var devLetter by remember { mutableStateOf<cn.mce.starlight.core.DeveloperLetter.Letter?>(null) }
    LaunchedEffect(Unit) {
        val code = UpdateClient.currentVersionCode(context)
        if (code > 0 && cn.mce.starlight.core.SettingsStore.letterShownVersion != code) {
            devLetter = cn.mce.starlight.core.DeveloperLetter.forVersion(code)
            cn.mce.starlight.core.SettingsStore.markLetterShown(code)
        }
    }
    var showSigninReminder by remember { mutableStateOf(false) }
    // v0.3.9：应用内提示条（替代系统 Toast —— MuMu/部分 ROM 上系统 Toast 会带安卓机器人图标，
    // 与应用无关且样式不可控）。所有「更新相关 / 退出确认」提示统一走这里。
    var appToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(appToast) {
        if (appToast != null) {
            kotlinx.coroutines.delay(2600)
            appToast = null
        }
    }

    fun openDrawer() {
        drawerEverOpened = true
        // v0.4.7：首次打开抽屉提示「长按菜单项拖动切换」（拖动改为长按触发后需要引导）
        if (!SettingsStore.drawerDragHintShown) {
            SettingsStore.markDrawerDragHintShown()
            appToast = "提示：长按菜单项后上下拖动可快速切换"
        }
        scope.launch { drawerState.open() }
    }
    fun closeDrawer() { scope.launch { drawerState.close() } }
    fun push(route: Route) { stack = stack + route }
    fun pop() {
        val popped = stack.lastOrNull()
        stack = stack.dropLast(1)
        // v0.4.1：从帖子详情返回列表时回到顶部（其它页面保持原位）
    }

    /** 下载并拉起安装（普通更新与紧急更新共用；紧急更新只是不需要用户先点「立即更新」） */
    fun startUpdate(release: UpdateClient.Release, force: Boolean = false): Boolean {
        val url = release.apkUrl
        if (url.isNullOrBlank()) {
            updateError = "缺少更新下载地址"
            updateRelease = release
            return false
        }
        if (updateDownloading) return false
        // v0.4.9-beta2：低数据流量模式下只在 WiFi / 不计费网络下载（0.4.9 里策略写好了但没接线），
        // 移动网络时先暂停并把弹窗切到「仍要下载」态，用户可显式覆盖。
        if (!force && !cn.mce.starlight.core.UpdateNetworkPolicy.canDownloadNow(context)) {
            updateBlockedByNetwork = true
            updateError = null
            updateRelease = release
            return false
        }
        updateBlockedByNetwork = false
        updateDownloading = true
        updateError = null
        updateProgress = 0
        scope.launch {
            var file = UpdateClient.download(context, url) { p -> updateProgress = p }
            if (file == null) {
                // 备用源：直连 raw.githubusercontent（部分网络可用）
                val backup = url.replace("https://gh-proxy.com/", "")
                file = UpdateClient.download(context, backup) { p -> updateProgress = p }
            }
            updateDownloading = false
            if (file != null) {
                // v0.4.9：清单提供 sha256 时先校验，失败删除并提示
                val expectedSha = release.sha256
                if (!expectedSha.isNullOrBlank()) {
                    val actualSha = UpdateClient.sha256Of(file)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        runCatchingCancellable { file.delete() }
                        updateDownloading = false
                        updateError = "更新包校验失败（SHA-256 不匹配），已删除，请重试"
                        updateRelease = release
                        return@launch
                    }
                }
                // v0.4.22：再校验 APK 签名证书必须与当前应用一致；即使清单/镜像被替换，
                // 也不能把其他签名的安装包交给系统安装器。
                if (!cn.mce.starlight.core.ApkSignatureVerifier.isSameSignerAsInstalled(context, file)) {
                    runCatchingCancellable { file.delete() }
                    updateDownloading = false
                    updateError = "更新包签名校验失败（与当前应用签名不一致），已删除，请重试"
                    updateRelease = release
                    return@launch
                }
                updateRelease = null
                // v0.4.8：vivo/iQOO 的 Super Care 会校验“应用注册”，未注册应用安装时被拦。
                // 先确保「安装未知应用」权限，并提前提示点「authorize its installation」授权安装。
                if (!cn.mce.starlight.core.InstallGate.canRequestInstalls(context)) {
                    cn.mce.starlight.core.InstallGate.openUnknownSourcesSettings(context)
                    updateRelease = release
                    appToast = "请先允许「安装未知应用」，再回来点「立即更新」"
                    return@launch
                }
                val started = UpdateClient.install(context, file)
                if (!started) {
                    cn.mce.starlight.core.InstallGate.openUnknownSourcesSettings(context)
                    appToast = if (cn.mce.starlight.core.InstallGate.isVivoDevice) {
                        cn.mce.starlight.core.InstallGate.vivoInstallHint
                    } else {
                        "无法启动安装器，请在系统设置中允许安装未知应用"
                    }
                } else if (cn.mce.starlight.core.InstallGate.isVivoDevice) {
                    // 安装器已拉起，但 vivo 可能随后弹 Super Care 校验 → 提示用户点授权
                    appToast = cn.mce.starlight.core.InstallGate.vivoInstallHint
                }
            } else {
                updateError = "下载失败，请检查网络后重试"
                updateRelease = release
            }
        }
        return true
    }

    fun checkUpdate(silent: Boolean, deferDialog: Boolean = false) {
        scope.launch {
            val result = UpdateClient.checkDetailed(context)
            SettingsStore.markUpdateChecked()
            when (result) {
                is UpdateClient.CheckResult.Available -> {
                    val release = result.release
                    // v0.3.8 紧急推送：清单标了 emergency 就跳过「是否更新」确认，直接后台下载，
                    // 下载完自动拉起系统安装器（Android 仍需要用户点一次「安装」）。
                    // 同一版本只自动处理一次，避免每次启动反复下载/弹安装器。
                    if (release.emergency && SettingsStore.urgentHandledCode != release.versionCode) {
                        SettingsStore.markUrgentHandled(release.versionCode)
                        SettingsStore.clearSnooze()
                        // v0.4.9-beta2：移动网络 + 低数据模式时不会真的开始下载，别提示「正在下载」
                        val started = startUpdate(release)
                        if (started) appToast = "紧急更新 ${release.versionName}：正在自动下载…"
                    } else if (release.emergency) {
                        // 该紧急版本已自动处理过：不再重复下载 / 弹安装器
                    } else if (SettingsStore.isUpdateSnoozed() && silent) {
                        // 用户暂停了自动检查：自动检查在暂停期内不打扰；
                        // v0.4.23：手动点「检查更新」仍然展示结果，不被暂停拦截
                    } else if (deferDialog) {
                        // v0.4.1：启动后台检查到更新 → 先不弹，记下版本号；
                        // 等用户「第二次进入首页」或「下次打开软件」时再弹
                        deferredUpdate = release
                        SettingsStore.setPendingUpdateCode(release.versionCode)
                    } else {
                        SettingsStore.clearPendingUpdate()
                        updateRelease = release
                    }
                }
                is UpdateClient.CheckResult.Latest ->
                    if (!silent) appToast = "已是最新版本"
                is UpdateClient.CheckResult.Failed ->
                    appToast = result.reason
            }
        }
    }


    fun refreshSession() {
        scope.launch {
            SessionStore.probeLoginState()
            dataVersion += 1
        }
    }

    LaunchedEffect(Unit) {
        // v0.4.1：启动请求串行化 —— ① 登录探测 → ② 板块/首页数据（HomeFeed 组合时自行加载）
        // → ③ 签到提醒（未开启则跳过）→ ④ 消息刷新 → ⑤ 后台检查更新（弹窗延后）
        val probeStart = System.currentTimeMillis()
        // v0.4.5：从通知进入 → 直接打开对应私信会话
        // v0.4.7：分享链接进入 → 直接打开对应帖子
        if (cn.mce.starlight.core.PendingNav.threadTid > 0) {
            stack = listOf(Route.Thread(cn.mce.starlight.core.PendingNav.threadTid, "帖子"))
            cn.mce.starlight.core.PendingNav.threadTid = 0
        }
        if (cn.mce.starlight.core.PendingNav.pmTouid > 0) {
            stack = listOf(Route.Pm(cn.mce.starlight.core.PendingNav.pmTouid, "私信"))
            dest = Dest.Feed
            cn.mce.starlight.core.PendingNav.pmTouid = 0
        }
        val probe = SessionStore.probeLoginState()
        DiagStats.recordStartup("登录探测", System.currentTimeMillis() - probeStart)
        if (probe == false) showLogin = true
        // 让首页先开始拉取板块数据
        kotlinx.coroutines.delay(200)
        if (SettingsStore.signinReminderEnabled &&
            java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) >=
            SettingsStore.signinReminderHour
        ) {
            runCatchingCancellable { cn.mce.starlight.data.SigninClient.loadStateOnly() }.getOrNull()?.let { s ->
                if (!s.alreadySigned) showSigninReminder = true
            }
        }
        val msgStart = System.currentTimeMillis()
        runCatchingCancellable { cn.mce.starlight.core.MessageCenter.refresh(fromLaunch = true) }
        DiagStats.recordStartup("消息刷新", System.currentTimeMillis() - msgStart)
        kotlinx.coroutines.delay(3000)
        // 上次启动已发现更新 → 本次直接弹；否则本次只后台检查，等用户第二次回到首页再弹
        val hadPending = SettingsStore.pendingUpdateCode > 0
        checkUpdate(silent = true, deferDialog = !hadPending)
    }

    // v0.4.1：第二次进入首页时弹出延后的更新提示（再次打开软件则由 hadPending 直接弹）
    // v0.4.3：记录当前页面（自检报告用）
    LaunchedEffect(dest, stack.size, stack.lastOrNull()) {
        val top = stack.lastOrNull()
        DiagStats.setCurrentPage(
            when {
                top != null -> top.javaClass.simpleName + when (top) {
                    is Route.Thread -> "#" + top.tid
                    is Route.Board -> " fid=" + top.fid
                    else -> ""
                }
                else -> dest.name
            },
        )
    }

    LaunchedEffect(dest, stack.size) {
        if (dest == Dest.Feed && stack.isEmpty()) {
            feedEnterCount += 1
            if (feedEnterCount >= 2) {
                deferredUpdate?.let { release ->
                    deferredUpdate = null
                    SettingsStore.clearPendingUpdate()
                    updateRelease = release
                }
            }
        }
    }

    // 回到前台时检查一次新消息（v0.3.7：加 30s 节流，避免频繁切前后台反复拉消息页）
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var lastMessageCheckAt = 0L
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val now = System.currentTimeMillis()
                if (now - lastMessageCheckAt > 30_000L) {
                    lastMessageCheckAt = now
                    scope.launch { runCatchingCancellable { cn.mce.starlight.core.MessageCenter.refresh() } }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = drawer@{
            // v0.4.1：首次打开前不合成抽屉内容（省启动首帧的合成开销）
            if (!drawerEverOpened) return@drawer
            // 只在抽屉自己的作用域里读动画值：抽屉外观逐帧动画不会导致右侧首页列表重组
            val progress = drawerAnimation.value
            // 玻璃流光：0→1 的一次性扫过（由 MceApp 顶部的 Animatable 驱动，播完即停），
            // 映射到 -0.35→1.35 让高光从中偏左扫到右侧消失
            val sheen = -0.35f + glassSheen.value * 1.7f
            // v0.4.1：可拖动切换的菜单项（与索引一一对应）
            val dragActions = listOf<() -> Unit>(
                { dest = Dest.Feed; stack = emptyList(); closeDrawer() },
                { dest = Dest.Profile; stack = emptyList(); closeDrawer() },
                { dest = Dest.SignIn; stack = emptyList(); closeDrawer() },
                // v0.4.1：打 Call —— 打开「为星打Call」活动任务帖（签到下面）
                {
                    dest = Dest.Feed
                    stack = listOf(Route.Thread(14893, "为星打Call"))
                    closeDrawer()
                },
                { dest = Dest.Feed; stack = listOf(Route.Compose(null)); closeDrawer() },
                { dest = Dest.Feed; stack = listOf(Route.DraftBox); closeDrawer() },
                { dest = Dest.Tasks; stack = emptyList(); closeDrawer() },
                // v0.4.1：常用表单汇总（论坛汇总帖 tid=11219）—— 放在任务中心下面
                {
                    dest = Dest.Feed
                    stack = listOf(Route.Thread(11219, "常用表单汇总"))
                    closeDrawer()
                },
                { dest = Dest.Search; stack = emptyList(); closeDrawer() },
                { dest = Dest.Ranklist; stack = emptyList(); closeDrawer() },
                { dest = Dest.Notice; stack = emptyList(); closeDrawer() },
                { dest = Dest.Settings; stack = emptyList(); closeDrawer() },
            )
            fun dragModifierFor(index: Int, isSelected: Boolean): Modifier {
                if (!isSelected) return Modifier
                // v0.4.7：长按后拖动才切换菜单，普通上下滑动用于抽屉滚动（大屏列表变长后必需）
                return Modifier.pointerInput(index) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            drawerDragStartTop = drawerItemBounds[index]?.start ?: 0f
                            drawerDragDelta = offset.y
                            drawerDragActive = true
                            drawerDragIndex = index
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            drawerDragDelta += dragAmount.y
                            val pointerY = drawerDragStartTop + drawerDragDelta
                            var best = -1
                            var bestDist = Float.MAX_VALUE
                            drawerItemBounds.forEach { (i, range) ->
                                val center = (range.start + range.endInclusive) / 2f
                                val dist = kotlin.math.abs(center - pointerY)
                                if (dist < bestDist) {
                                    bestDist = dist
                                    best = i
                                }
                            }
                            if (best >= 0) drawerDragIndex = best
                        },
                        onDragEnd = {
                            val target = drawerDragIndex
                            drawerDragActive = false
                            drawerDragDelta = 0f
                            drawerDragIndex = -1
                            if (target in dragActions.indices) dragActions[target]()
                        },
                        onDragCancel = {
                            drawerDragActive = false
                            drawerDragDelta = 0f
                            drawerDragIndex = -1
                        },
                    )
                }
            }
            @Composable
            fun DrawerEntry(index: Int, label: String, selected: Boolean) {
                // v0.4.13：菜单项加图标；两个硬编码帖子入口加副标题说明
                val entryIcon = when (index) {
                    0 -> Icons.Filled.Home
                    1 -> Icons.Filled.Person
                    2 -> Icons.Filled.CheckCircle
                    3 -> Icons.Filled.Call
                    4 -> Icons.Filled.Edit
                    5 -> Icons.Filled.List
                    6 -> Icons.Filled.Star
                    7 -> Icons.Filled.List
                    8 -> Icons.Filled.Search
                    9 -> Icons.Filled.Star
                    10 -> Icons.Filled.Notifications
                    11 -> Icons.Filled.Settings
                    else -> null
                }
                DrawerItem(
                    label = label,
                    // 拖动时由浮层画高亮，条目只负责加粗
                    selected = (drawerDragIndex == index) || (selected && !drawerDragActive),
                    showHighlight = !drawerDragActive && selected,
                    sheen = sheen,
                    icon = entryIcon,
                    subtitle = when (index) {
                        3 -> "活动帖 · 为星打Call"
                        7 -> "论坛常用汇总帖"
                        else -> null
                    },
                    onClick = { dragActions[index]() },
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val bounds = coords.boundsInRoot()
                            drawerItemBounds[index] = bounds.top..bounds.bottom
                        }
                        .then(dragModifierFor(index, selected)),
                )
            }            // v0.3.7 液态玻璃抽屉：半透明玻璃底板 + 白色高光/主题色底光（随呼出淡入）+ 玻璃边缘
            Box(
                Modifier
                    .fillMaxHeight()
                    // v0.4.7：侧边栏最多占屏幕一半（小屏自动收窄，宽屏最多 340dp），不影响栏目名完整显示
                    // v0.4.7：侧边栏占屏幕 60%（上限 90%），随屏幕宽度自适应，保证各机型视觉一致
                    .width(
                        minOf(
                            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.6f,
                            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.9f,
                        ).dp,
                    ),
            ) {
                ModalDrawerSheet(
                    modifier = Modifier.fillMaxSize(),
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                    drawerTonalElevation = 0.dp,
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { drawerContentTop = it.boundsInRoot().top },
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.14f * progress),
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f * progress),
                                        ),
                                    ),
                                ),
                        )
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            // v0.4.7：抽屉头部抽到 DrawerContent.kt
                            DrawerHeader(SessionStore.isLoggedIn, SessionStore.username)

                            DrawerSection("导航")
            DrawerEntry(0, "全部最新", dest == Dest.Feed && stack.isEmpty())
                            DrawerEntry(1, "我的", dest == Dest.Profile)
                            // v0.3.7：签到入口提到「我的」下方（用户要求调整菜单顺序）
                            DrawerEntry(2, "签到", dest == Dest.SignIn)
                            // v0.4.1：打 Call 入口（签到下面）
                            DrawerEntry(3, "打Call", false)

                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            // v0.4.7：板块分组抽到 DrawerContent.kt
                            DrawerBoardsSection(
                                groups = Boards.groups,
                                expanded = expandedGroups,
                                selectedFid = (stack.firstOrNull() as? Route.Board)?.fid,
                                sheen = sheen,
                                onToggle = { g ->
                                    expandedGroups = if (g in expandedGroups) expandedGroups - g else expandedGroups + g
                                },
                                onSelect = { board ->
                                    dest = Dest.Feed
                                    stack = listOf(Route.Board(board.fid, board.name))
                                    closeDrawer()
                                },
                            )

                            HorizontalDivider(Modifier.padding(vertical = 6.dp))

                            DrawerSection("创作与管理")
                            DrawerEntry(4, "发帖", false)
                            DrawerEntry(
                                5,
                                "草稿箱" + if (cn.mce.starlight.core.DraftStore.drafts.isEmpty()) "" else "（${cn.mce.starlight.core.DraftStore.drafts.size}）",
                                false,
                            )
                            DrawerEntry(6, "任务中心", dest == Dest.Tasks)
                            DrawerEntry(7, "常用表单汇总", false)
                            // v0.4.5：收藏板块管理
                            // v0.4.6：收藏分组/备注
                            DrawerItem(label = "收藏分组", selected = false, sheen = sheen, icon = Icons.Filled.Star) {
                                dest = Dest.Feed
                                stack = listOf(Route.FavoriteGroups)
                                closeDrawer()
                            }
                            DrawerItem(label = "收藏板块", selected = false, sheen = sheen, icon = Icons.Filled.Star) {
                                dest = Dest.Feed
                                stack = listOf(Route.BoardFavorites)
                                closeDrawer()
                            }
                            // v0.4.4：最近浏览（放在常用表单下面）
                            DrawerItem(label = "最近浏览", selected = false, sheen = sheen, icon = Icons.Filled.List) {
                                dest = Dest.Feed
                                stack = listOf(Route.RecentThreads)
                                closeDrawer()
                            }
                            // v0.4.8：关注板块聚合（收藏板块新帖）
                            DrawerItem(label = "关注板块", selected = false, sheen = sheen, icon = Icons.Filled.Favorite) {
                                dest = Dest.Feed
                                stack = listOf(Route.FavFeed)
                                closeDrawer()
                            }
                            DrawerSection("更多")
                            DrawerEntry(8, "搜索", dest == Dest.Search)
                            DrawerEntry(9, "排行榜", dest == Dest.Ranklist)
                            // v0.4.8：在线会员
                            DrawerItem(label = "在线会员", selected = false, sheen = sheen, icon = Icons.Filled.Person) {
                                dest = Dest.Feed
                                stack = listOf(Route.Online)
                                closeDrawer()
                            }
                            DrawerEntry(10, "消息提醒", dest == Dest.Notice)
                            DrawerEntry(11, "设置", dest == Dest.Settings)
                        }
                        // v0.4.1：拖动时由这个浮层绘制「重点框」，直接跟手移动（条目自身不再画高亮）
                        if (drawerDragActive && drawerDragIndex >= 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .height(56.dp)
                                    .offset {
                                        IntOffset(
                                            x = 0,
                                            y = (drawerDragStartTop + drawerDragDelta - drawerContentTop).toInt(),
                                        )
                                    }
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                                Color.White.copy(alpha = 0.16f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                            ),
                                            start = Offset(1600f * sheen - 300f, 0f),
                                            end = Offset(1600f * sheen + 500f, 420f),
                                        ),
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(28.dp)),
                            )
                        }
                    }
                }
                // 玻璃边缘高光（无指针输入，不影响点击）
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.20f * progress),
                            shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                        ),
                )
            }
        },
        // API<31 没有 RenderEffect，模糊无效 → 用更深的遮罩保证「焦点转移」观感
        scrimColor = Color.Black.copy(
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.20f else 0.44f,
        ),
    ) {
        // v0.3.7：抽屉呼出时右侧内容高斯模糊。
        // 只在「打开/关闭」两态间切换半径，不逐帧改 RenderEffect（逐帧重建全屏离屏缓冲会明显掉帧）。
        val contentBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && drawerOpened) {
            Modifier.blur(radius = 16.dp)
        } else {
            Modifier
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(contentBlur)
                // v0.4.1：页面滑动转场 + 左边缘右滑返回（类 iOS）
                .graphicsLayer {
                    translationX = pageSlide.value
                    alpha = pageAlpha.value
                }
                .pointerInput(stack.isNotEmpty()) {
                    if (stack.isEmpty()) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total > 96f) pop() },
                    ) { change, dragAmount ->
                        if (dragAmount > 0) {
                            total += dragAmount
                            change.consume()
                        }
                    }
                },
        ) {
        BackHandler(enabled = stack.isNotEmpty() || dest != Dest.Feed) {
            // v0.4.14：非根页返回时清掉双击退出计时，避免跨页面误退出
            lastBackAt = 0L
            if (stack.isNotEmpty()) pop() else dest = Dest.Feed
        }

        // 根页面：双击返回退出应用
        BackHandler(enabled = stack.isEmpty() && dest == Dest.Feed) {
            val now = System.currentTimeMillis()
            if (now - lastBackAt < 2000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackAt = now
                appToast = "再按一次退出"
            }
        }

        val current = stack.lastOrNull()
        when (current) {
            is Route.Thread -> {
                // v0.4.7：宽屏判定使用真实窗口尺寸（MainActivity 提供），窗口旋转后立即生效
                val wide = LocalWideLayout.current
                // v0.4.8：大屏三栏（列表 / 帖子 / 目录），设置里可选双栏或三栏
                val triple = wide && SettingsStore.layoutMode == "triple" && LocalWindowWidthDp.current >= 840
                if (wide) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                        androidx.compose.foundation.layout.Box(Modifier.weight(if (triple) 0.24f else 0.42f)) {
                            // v0.4.7：左栏显示「来源列表」——从板块进入就显示板块列表
                            val prev = stack.dropLast(1).lastOrNull()
                            if (prev is Route.Board) {
                                ThreadListScreen(
                                    title = prev.name,
                                    modifier = Modifier.fillMaxSize(),
                                    onMenu = ::openDrawer,
                                    reloadKey = dataVersion,
                                    enableFilters = true,
                                    loader = { page, filter -> HttpForumRepository().loadThreads(prev.fid, page, filter) },
                                    onOpenThread = { push(Route.Thread(it.id, it.title)) },
                                    onCompose = { push(Route.Compose(prev.fid)) },
                                    viewsFid = prev.fid,
                                )
                            } else {
                                HomeFeedScreen(
                                    onMenu = ::openDrawer,
                                    reloadKey = dataVersion,
                                    onOpenThread = { push(Route.Thread(it.id, it.title)) },
                                    scrollToTopKey = feedTopTick,
                                    listStates = feedListStates,
                                    view = feedView,
                                    onViewChange = { feedView = it },
                                )
                            }
                            // v0.4.7：左栏顶部提示当前正在阅读的帖子
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth().height(26.dp),
                            ) {
                                Text(
                                    "正在阅读：" + current.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                        }
                        androidx.compose.material3.VerticalDivider()
                        androidx.compose.foundation.layout.Box(Modifier.weight(if (triple) 0.50f else 0.58f)) {
                            ThreadDetailScreen(
                    tid = current.tid,
                    fallbackTitle = current.title,
                    onMenu = ::openDrawer,
                    reloadKey = dataVersion,
                    onOpenUser = { uid, name -> push(Route.User(if (uid > 0) uid else null, name)) },
                    onOpenPage = { url, title -> push(Route.Page(url, title)) },
                )
                            // v0.4.7：双栏右栏关闭按钮
                            androidx.compose.material3.Surface(
                                shape = androidx.compose.foundation.shape.CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 10.dp),
                            ) {
                                Text(
                                    "×",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .clickable { pop() }
                                        .padding(horizontal = 10.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (triple) {
                            androidx.compose.material3.VerticalDivider()
                            ThreadTocPane(Modifier.weight(0.26f))
                        }
                    }
                } else {
                    ThreadDetailScreen(
                    tid = current.tid,
                    fallbackTitle = current.title,
                    onMenu = ::openDrawer,
                    reloadKey = dataVersion,
                    onOpenUser = { uid, name -> push(Route.User(if (uid > 0) uid else null, name)) },
                    onOpenPage = { url, title -> push(Route.Page(url, title)) },
                )
                }
            }

            is Route.FavoriteGroups -> FavoriteGroupsScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.BoardFavorites -> BoardFavoritesScreen(
                onMenu = ::openDrawer,
                onOpenBoard = { fid, name -> push(Route.Board(fid, name)) },
            )

            is Route.RecentThreads -> RecentThreadsScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.Page -> NativePageScreen(
                initialUrl = current.url,
                fallbackTitle = current.title,
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.Compose -> NewThreadScreen(
                onMenu = ::openDrawer,
                initialFid = current.fid,
                initialDraft = current.draftId?.let { cn.mce.starlight.core.DraftStore.get(it) },
                initialDraftId = current.draftId,
                // v0.3.10：退出发帖页（存草稿/放弃）后出栈
                onExit = { pop() },
                onPosted = {
                    // 发帖成功：回到主页并刷新列表
                    stack = emptyList()
                    dest = Dest.Feed
                    dataVersion += 1
                    // v0.4.10：发布成功反馈
                    appToast = "发布成功"
                },
            )

            is Route.MyThreads -> MyThreadsScreen(
                onMenu = ::openDrawer,
                onOpenDraftBox = { push(Route.DraftBox) },
                onOpenDraft = { id -> push(Route.Compose(null, id)) },
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                reloadKey = dataVersion,
            )

            is Route.MyReplies -> MyRepliesScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.Favorites -> FavoritesScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.ProfileEdit -> ProfileEditScreen(
                onMenu = ::openDrawer,
                onSaved = { dataVersion += 1; pop() },
            )

            is Route.Pm -> PmChatScreen(
                touid = current.touid,
                name = current.name,
                onMenu = ::openDrawer,
                // v0.3.8：点对方头像进入其主页（类微信）
                onOpenUser = { uid, userName -> push(Route.User(uid, userName)) },
            )

            is Route.FriendQr -> FriendQrScreen(
                onMenu = ::openDrawer,
                onOpenScan = { push(Route.Scan) },
            )

            is Route.Scan -> ScanScreen(
                onMenu = ::openDrawer,
                onScanned = { uid, name -> stack = emptyList(); push(Route.User(uid, name)) },
            )

            is Route.DraftBox -> DraftBoxScreen(
                onMenu = ::openDrawer,
                onOpenDraft = { id -> push(Route.Compose(null, id)) },
                onComposeNew = { push(Route.Compose(null)) },
            )

            is Route.UserThreads -> UserThreadsScreen(
                uid = current.uid ?: 0,
                name = current.name,
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )

            is Route.User -> UserProfileScreen(
                onOpenUserThreads = { uid, name -> push(Route.UserThreads(uid, name)) },
                onOpenSpace = { uid, name -> push(Route.Space(uid, name)) },
                uid = current.uid,
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                onOpenPage = { url, title -> push(Route.Page(url, title)) },
            )

            is Route.Medals -> MedalsScreen(onMenu = ::openDrawer)
            is Route.CrashLogs -> CrashLogsScreen(onMenu = ::openDrawer)
            is Route.FavFeed -> FavoritesFeedScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
            )
            is Route.CacheManager -> CacheManagerScreen(onMenu = ::openDrawer)
            is Route.Security -> AccountSecurityScreen(onMenu = ::openDrawer)
            is Route.Space -> SpaceScreen(
                uid = current.uid,
                name = current.name,
                onMenu = ::openDrawer,
                onOpenPage = { url, title -> push(Route.Page(url, title)) },
                onOpenUser = { uid, name -> push(Route.User(uid, name)) },
            )
            is Route.Online -> OnlineMembersScreen(
                onMenu = ::openDrawer,
                onOpenUser = { uid, name -> push(Route.User(uid, name)) },
            )

            is Route.Friends -> FriendsScreen(
                onMenu = ::openDrawer,
                onOpenUser = { uid, title -> push(Route.User(uid, title)) },
            )

            is Route.Magic -> MagicScreen(
                onMenu = ::openDrawer,
                onOpenPage = { url, title -> push(Route.Page(url, title)) },
            )

            is Route.GenericList -> GenericListScreen(
                title = current.title,
                path = current.path,
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                onOpenUser = { uid, name -> push(Route.User(uid, name)) },
            )

            is Route.Notices -> NoticesScreen(
                onMenu = ::openDrawer,
                onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                // v0.3.7：从「我的 → 消息提醒」进入时私信行也需要能点开
                onOpenPm = { uid, name -> push(Route.Pm(uid, name)) },
                onOpenPage = { url, title -> push(Route.Page(url, title)) },
                onOpenUser = { uid, name -> push(Route.User(uid, name)) },
            )

            is Route.Board -> ThreadListScreen(
                title = current.name,
                onMenu = ::openDrawer,
                reloadKey = dataVersion,
                enableFilters = true,
                loader = { page, filter -> HttpForumRepository().loadThreads(current.fid, page, filter) },
                onOpenThread = { push(Route.Thread(it.id, it.title)) },
                onCompose = { push(Route.Compose(current.fid)) },
                viewsFid = current.fid,
            )

            null -> when (dest) {
                // 首页动态流（卡片式，借鉴鸿蒙版布局）
                Dest.Feed -> HomeFeedScreen(
                    onMenu = ::openDrawer,
                    reloadKey = dataVersion,
                    onOpenThread = { push(Route.Thread(it.id, it.title)) },
                    scrollToTopKey = feedTopTick,
                    listStates = feedListStates,
                    view = feedView,
                    onViewChange = { feedView = it },
                )

                Dest.Profile -> ProfileScreen(
                    onMenu = ::openDrawer,
                    reloadKey = dataVersion,
                    onOpenFriendQr = { push(Route.FriendQr) },
                    onOpenMyProfile = {
                        val uid = SessionStore.uid
                        val name = SessionStore.username ?: "我的资料"
                        if (uid != null) push(Route.User(uid, name)) else appToast = "先登录才能查看我的资料"
                    },
                    onOpenScan = { push(Route.Scan) },
                    onLogin = { showLogin = true },
                    onLogout = {
                        scope.launch {
                            AuthClient.logout()
                            SessionStore.clearLocal()
                            cn.mce.starlight.core.MessageCenter.reset()
                            dataVersion += 1
                        }
                    },
                    onOpenPage = { url, _ ->
                        when {
                            url.contains("do=thread") && url.contains("type=reply") -> push(Route.MyReplies)
                            url.contains("do=thread") -> push(Route.MyThreads)
                            url.contains("do=favorite") -> push(Route.Favorites)
                            url.contains("do=notice") -> push(Route.Notices)
                            url.contains("spacecp") && url.contains("ac=profile") -> push(Route.ProfileEdit)
                            url.contains("do=medal") -> push(Route.Medals)
                url.contains("ac=password") -> push(Route.Security)
                            url.contains("do=friend") -> push(Route.Friends)
                            url.contains("mod=magic") -> push(Route.Magic)
                            else -> push(Route.Page(url, url))
                        }
                    },
                )

                Dest.SignIn -> SigninScreen(
                    onMenu = ::openDrawer,
                    reloadKey = dataVersion,
                    onNeedLogin = { showLogin = true },
                )

                Dest.Tasks -> TaskScreen(onMenu = ::openDrawer, reloadKey = dataVersion)

                Dest.Search -> SearchScreen(
                    onMenu = ::openDrawer,
                    onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                    onOpenUser = { url, title -> push(Route.Page(url, title)) },
                )

                Dest.Ranklist -> RanklistScreen(
                    onMenu = ::openDrawer,
                    onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                )

                Dest.Notice -> NoticesScreen(
                    onMenu = ::openDrawer,
                    onOpenUser = { uid, name -> push(Route.User(uid, name)) },
                    onOpenThread = { tid, title -> push(Route.Thread(tid, title)) },
                    onOpenPm = { uid, title -> push(Route.Pm(uid, title)) },
                    onOpenPage = { url, title -> push(Route.Page(url, title)) },
                )

                Dest.Settings -> SettingsScreen(
                    onMenu = ::openDrawer,
                    onCheckUpdate = { checkUpdate(silent = false) },
                    onOpenCacheManager = { push(Route.CacheManager) },
                    onOpenCrashLogs = { push(Route.CrashLogs) },
                    onLogin = { showLogin = true },
                    onLogout = {
                        scope.launch {
                            AuthClient.logout()
                            SessionStore.clearLocal()
                            cn.mce.starlight.core.MessageCenter.reset()
                            dataVersion += 1
                        }
                    },
                )
            }
        }
        } // 关闭「右侧内容模糊」容器
    }

        // v0.3.7：已经在消息页时不再盖一条「有新消息」提示
        if (dest != Dest.Notice) {
            cn.mce.starlight.core.MessageCenter.banner?.let { banner ->
                // v0.3.9：提示条是「弹一次」的瞬时提醒，8 秒后自动收起（也可以点 × 立刻关掉），
                // 不再像旧版那样一直挂到用户手动点掉/进消息页
                LaunchedEffect(banner) {
                    kotlinx.coroutines.delay(8000)
                    cn.mce.starlight.core.MessageCenter.dismissBanner()
                }
                cn.mce.starlight.ui.NewMessageBanner(
                    banner = banner,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding(),
                    onClick = {
                        // 点提示条进消息页 → 视为已看过，清角标并记下签名，避免回前台又弹
                        scope.launch { runCatchingCancellable { cn.mce.starlight.core.MessageCenter.markAllSeen() } }
                        dest = Dest.Notice
                        stack = emptyList()
                    },
                    onDismiss = { cn.mce.starlight.core.MessageCenter.dismissBanner() },
                )
            }
        }

        // v0.3.9：应用内提示条（替代系统 Toast）——左侧放应用图标「小胖星」，右侧文案，
        // 圆角 Surface 与主题一致；2.6s 后由 appToast 的 LaunchedEffect 自动清空。
        appToast?.let { msg ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.97f),
                        RoundedCornerShape(20.dp),
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(20.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_brand_star),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    if (showLogin) {
        LoginDialog(
            onDismiss = { showLogin = false },
            onSuccess = {
                showLogin = false
                refreshSession()
            },
        )
    }

    if (showSigninReminder) {
        SigninReminderDialog(
            onGoSignin = {
                showSigninReminder = false
                dest = Dest.SignIn
                stack = emptyList()
            },
            onDismiss = { showSigninReminder = false },
        )
    }

            devLetter?.let { letter ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { devLetter = null },
                    title = { androidx.compose.material3.Text("开发者留言") },
                    text = {
                        androidx.compose.material3.Text(
                            letter.body,
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { devLetter = null }) {
                            androidx.compose.material3.Text("知道了")
                        }
                    },
                )
            }

    updateRelease?.let { release ->
        UpdateDialog(
            release = release,
            emergency = release.emergency,
            downloading = updateDownloading,
            progress = updateProgress,
            downloadError = updateError,
            vivoHint = cn.mce.starlight.core.InstallGate.isVivoDevice,
            installPermissionMissing = !cn.mce.starlight.core.InstallGate.canRequestInstalls(context),
            onOpenInstallSettings = {
                cn.mce.starlight.core.InstallGate.openUnknownSourcesSettings(context)
            },
            onUpdate = { startUpdate(release) },
            networkBlocked = updateBlockedByNetwork,
            onForceDownload = { startUpdate(release, force = true) },
            onSnooze = {
                SettingsStore.snoozeUpdates(7)
                updateRelease = null
                updateBlockedByNetwork = false
            },
            onDismiss = {
                updateRelease = null
                updateBlockedByNetwork = false
            },
        )
    }
}

/**
 * v0.4.7：进程内导航记忆。
 * 旋转屏幕时 Activity 会重建（manifest 不再拦截 orientation），用它恢复当前页面与栈，
 * 避免旋转后"回到首页/帖子丢失"，也保证宽屏判定使用重建后的真实窗口尺寸。
 */
private object NavMemory {
    var dest: Dest? = null
    var stack: List<Route> = emptyList()
    // v0.4.11：首页当前导读 tab（旋转重建后也保持）
    var feedView: String = "newthread"
}
