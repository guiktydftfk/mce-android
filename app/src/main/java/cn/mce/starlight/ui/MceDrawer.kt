package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.DraftStore
import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.data.Boards

/** 抽屉导航目标；由 MceApp 负责把目标映射成 dest/stack 并关闭抽屉 */
internal sealed interface MceDrawerTarget {
    data object Feed : MceDrawerTarget
    data object Profile : MceDrawerTarget
    data object SignIn : MceDrawerTarget
    data object CallThread : MceDrawerTarget
    data object NewThread : MceDrawerTarget
    data object DraftBox : MceDrawerTarget
    data object Tasks : MceDrawerTarget
    data object SummaryThread : MceDrawerTarget
    data object Search : MceDrawerTarget
    data object Ranklist : MceDrawerTarget
    data object Notice : MceDrawerTarget
    data object Settings : MceDrawerTarget
    data object FavoriteGroups : MceDrawerTarget
    data object BoardFavorites : MceDrawerTarget
    data object RecentThreads : MceDrawerTarget
    data object FavFeed : MceDrawerTarget
    data object Online : MceDrawerTarget
    data class Board(val fid: Int, val name: String) : MceDrawerTarget
}

/**
 * v0.4.28：从 MceApp 抽出的抽屉内容（玻璃底板、导航菜单、板块分组、拖动高亮）。
 * 抽屉动画只在 progressProvider/sheenProvider 被本函数读取，避免右侧内容随动画重组。
 */
@Composable
internal fun MceDrawerContent(
    dest: Dest,
    stack: List<Route>,
    progressProvider: () -> Float,
    sheenProvider: () -> Float,
    onNavigate: (MceDrawerTarget) -> Unit,
) {
    val progress = progressProvider()
    val sheen = -0.35f + sheenProvider() * 1.7f
    var expandedGroups by remember { mutableStateOf(emptySet<String>()) }
    var drawerDragIndex by remember { mutableStateOf(-1) }
    val drawerItemBounds = remember { mutableStateMapOf<Int, ClosedFloatingPointRange<Float>>() }
    var drawerDragActive by remember { mutableStateOf(false) }
    var drawerDragDelta by remember { mutableStateOf(0f) }
    var drawerDragStartTop by remember { mutableStateOf(0f) }
    var drawerContentTop by remember { mutableStateOf(0f) }

    // v0.4.1：可拖动切换的菜单项（与索引一一对应）
    val dragActions = listOf<() -> Unit>(
        { onNavigate(MceDrawerTarget.Feed) },
        { onNavigate(MceDrawerTarget.Profile) },
        { onNavigate(MceDrawerTarget.SignIn) },
        // v0.4.1：打 Call —— 打开「为星打Call」活动任务帖（签到下面）
        { onNavigate(MceDrawerTarget.CallThread) },
        { onNavigate(MceDrawerTarget.NewThread) },
        { onNavigate(MceDrawerTarget.DraftBox) },
        { onNavigate(MceDrawerTarget.Tasks) },
        { onNavigate(MceDrawerTarget.SummaryThread) },
        { onNavigate(MceDrawerTarget.Search) },
        { onNavigate(MceDrawerTarget.Ranklist) },
        { onNavigate(MceDrawerTarget.Notice) },
        { onNavigate(MceDrawerTarget.Settings) },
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
    }

    Box(
        Modifier
            .fillMaxHeight()
            // v0.4.7：侧边栏占屏幕 60%，随屏幕宽度自适应，保证各机型视觉一致
            .width(
                minOf(
                    LocalConfiguration.current.screenWidthDp * 0.6f,
                    LocalConfiguration.current.screenWidthDp * 0.9f,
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
                            onNavigate(MceDrawerTarget.Board(board.fid, board.name))
                        },
                    )

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))

                    DrawerSection("创作与管理")
                    DrawerEntry(4, "发帖", false)
                    DrawerEntry(
                        5,
                        "草稿箱" + if (DraftStore.drafts.isEmpty()) "" else "（${DraftStore.drafts.size}）",
                        false,
                    )
                    DrawerEntry(6, "任务中心", dest == Dest.Tasks)
                    DrawerEntry(7, "常用表单汇总", false)
                    // v0.4.5：收藏板块管理 / v0.4.6：收藏分组/备注
                    DrawerItem(label = "收藏分组", selected = false, sheen = sheen, icon = Icons.Filled.Star) {
                        onNavigate(MceDrawerTarget.FavoriteGroups)
                    }
                    DrawerItem(label = "收藏板块", selected = false, sheen = sheen, icon = Icons.Filled.Star) {
                        onNavigate(MceDrawerTarget.BoardFavorites)
                    }
                    // v0.4.4：最近浏览（放在常用表单下面）
                    DrawerItem(label = "最近浏览", selected = false, sheen = sheen, icon = Icons.Filled.List) {
                        onNavigate(MceDrawerTarget.RecentThreads)
                    }
                    // v0.4.8：关注板块聚合（收藏板块新帖）
                    DrawerItem(label = "关注板块", selected = false, sheen = sheen, icon = Icons.Filled.Favorite) {
                        onNavigate(MceDrawerTarget.FavFeed)
                    }
                    DrawerSection("更多")
                    DrawerEntry(8, "搜索", dest == Dest.Search)
                    DrawerEntry(9, "排行榜", dest == Dest.Ranklist)
                    // v0.4.8：在线会员
                    DrawerItem(label = "在线会员", selected = false, sheen = sheen, icon = Icons.Filled.Person) {
                        onNavigate(MceDrawerTarget.Online)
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
}
