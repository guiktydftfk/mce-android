@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.mce.starlight.ui

import cn.mce.starlight.core.runCatchingCancellable

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import cn.mce.starlight.core.DarkMode
import cn.mce.starlight.core.Diagnostics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cn.mce.starlight.ui.theme.AccentTheme
import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.core.SettingsStore
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File

/** Settings: appearance (dark mode / background image), account, about */
@Composable
@androidx.annotation.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun SettingsScreen(
    onMenu: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit = {},
    /** v0.4.8：打开缓存管理页 */
    onOpenCacheManager: () -> Unit = {},
    /** v0.4.8：打开崩溃日志页 */
    onOpenCrashLogs: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var diagTid by remember { mutableStateOf("") }
    // v0.4.3：最近生成的自检报告预览（仅展示，不做导出）
    var diagPreview by remember { mutableStateOf<String?>(null) }
    var diagBusy by remember { mutableStateOf(false) }
    // v0.4.7：最近错误日志
    var showErrLog by remember { mutableStateOf(false) }
    // v0.4.7：下拉刷新（替代顶栏刷新按钮）
    var pullRefreshing by remember { mutableStateOf(false) }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = pullRefreshing,
        onRefresh = {
            pullRefreshing = true
            scope.launch {
                kotlinx.coroutines.delay(400)
                pullRefreshing = false
                message = "设置已刷新"
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 100.dp, start = 20.dp, end = 20.dp, bottom = 40.dp),
        ) {
            SettingsAppearanceSection(
                message = message,
                onMessage = { message = it },
            )
            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            // v0.3.8：首页帖子过滤（按字数）
            SectionTitle("内容")
            Text(
                "首页帖子过滤",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (SettingsStore.feedMinChars == 0) {
                    "关闭：首页显示全部帖子"
                } else {
                    "首页隐藏少于 ${SettingsStore.feedMinChars} 字的帖子（不影响板块 / 搜索）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = SettingsStore.feedMinChars.toFloat(),
                onValueChange = { v ->
                    // 每 10 字一档：0 / 10 / 20 … 200；拖动时只改内存，松手才落盘
                    SettingsStore.updateFeedMinChars(Math.round(v / 10f) * 10, persist = false)
                },
                onValueChangeFinished = {
                    SettingsStore.updateFeedMinChars(SettingsStore.feedMinChars)
                },
                valueRange = 0f..200f,
                steps = 19,
            )

            // v0.3.9：低数据流量模式（首页/列表不加载帖子配图，详情页正文图不受影响）
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "低数据流量模式",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "首页/板块列表不加载帖子配图（省流量）；点进帖子仍可正常看图",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Switch(
                    checked = SettingsStore.lowDataMode,
                    onCheckedChange = { SettingsStore.updateLowDataMode(it) },
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            // v0.4.1：存储 —— 显示缓存占用 + 一键清理（图片/首页列表等可再生成缓存）
            SectionTitle("存储")
            Spacer(Modifier.height(8.dp))
            var cacheBytes by remember { mutableStateOf(0L) }
            var clearingCache by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    cn.mce.starlight.core.CacheManager.sizeBytes(context)
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("缓存占用", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "图片 / 首页列表 / 帖子离线缓存，当前约 " +
                            cn.mce.starlight.core.CacheManager.format(cacheBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (clearingCache) return@TextButton
                        clearingCache = true
                        scope.launch {
                            val before = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                cn.mce.starlight.core.CacheManager.clear(context)
                            }
                            cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                cn.mce.starlight.core.CacheManager.sizeBytes(context)
                            }
                            message = "已清理 " + cn.mce.starlight.core.CacheManager.format(before)
                            clearingCache = false
                        }
                    },
                ) { Text(if (clearingCache) "清理中…" else "清理缓存") }
            }
            // v0.4.8：缓存管理页（分类查看/清理）
            Text(
                "缓存管理（分类查看与清理）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCacheManager() }
                    .padding(vertical = 10.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SettingsUpdateSection(
                onCheckUpdate = onCheckUpdate,
                onMessage = { message = it },
            )
            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SigninReminderSection()

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("通知")
            Spacer(Modifier.height(8.dp))
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("未读私信通知", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "后台每 15 分钟检查一次未读私信并提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = SettingsStore.notifyUnreadEnabled, onCheckedChange = {
                    SettingsStore.updateNotifyUnread(it)
                })
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("提醒通知（@ / 回复 / 系统）", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "后台巡检到新提醒时单独发通知，与私信通知互不影响",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = SettingsStore.notifyNoticeEnabled, onCheckedChange = {
                    SettingsStore.updateNotifyNotice(it)
                })
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("夜间免打扰（23:00–7:00）", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "开启后夜间不弹未读提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = SettingsStore.notifyQuietEnabled, onCheckedChange = {
                    SettingsStore.updateNotifyQuiet(it)
                })
            }

            // v0.4.8：应用锁（使用系统锁屏凭据）
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("应用锁", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "开启后，打开应用 / 从后台回来需验证系统锁屏；不会保存密码",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = SettingsStore.appLockEnabled, onCheckedChange = { on ->
                    if (on && !cn.mce.starlight.core.AppLock.isDeviceSecure(context)) {
                        message = "请先在系统设置里设置锁屏密码 / 指纹后再开启应用锁"
                    } else {
                        SettingsStore.updateAppLock(on)
                        message = if (on) "应用锁已开启" else "应用锁已关闭"
                    }
                })
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            SectionTitle("诊断")
            Spacer(Modifier.height(8.dp))
            // v0.4.8：崩溃日志（本地滚动归档）
            Text(
                "崩溃日志（查看 / 复制 / 清空）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCrashLogs() }
                    .padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
            // v0.4.7：布局诊断（窗口/配置 dp、是否双栏、旋转、密度），用于排查宽屏不生效
            val cfgDiag = androidx.compose.ui.platform.LocalConfiguration.current
            val viewDiag = androidx.compose.ui.platform.LocalView.current
            val denDiag = androidx.compose.ui.platform.LocalDensity.current
            val winW = with(denDiag) { viewDiag.width.toDp().value.toInt() }
            val winH = with(denDiag) { viewDiag.height.toDp().value.toInt() }
            val dualDiag = cn.mce.starlight.core.WindowLayout.isDualPane(winW, winH) ||
                cn.mce.starlight.core.WindowLayout.isDualPane(cfgDiag.screenWidthDp, cfgDiag.screenHeightDp)
            Text(
                "布局诊断：窗口 ${winW}×${winH}dp · 配置 ${cfgDiag.screenWidthDp}×${cfgDiag.screenHeightDp}dp · 双栏 " +
                    (if (dualDiag) "是" else "否") + " · 旋转 " + viewDiag.display?.rotation + " · 密度 " + denDiag.density,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                "自检报告（含图片自检，一键复制）",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "包含版本、设备、登录态（不含 Cookie 值）、设置与最近抓取页面，可直接粘贴反馈",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = diagTid,
                onValueChange = { diagTid = it.filter { ch -> ch.isDigit() }.take(8) },
                label = { Text("帖子 ID（可选）") },
                placeholder = { Text("填了会顺带检查该帖图片是否可加载") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = !diagBusy,
                onClick = {
                    diagBusy = true
                    scope.launch {
                        val report = Diagnostics.build(context, diagTid.toIntOrNull())
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("MCE 自检报告", report))
                    diagPreview = report
                        diagBusy = false
                        message = if (diagTid.isBlank()) "自检报告已复制到剪贴板"
                        else "自检报告（含图片自检）已复制到剪贴板"
                    }
                },
            ) { Text(if (diagBusy) "生成中…" else "生成并复制自检报告") }
            // v0.4.3：报告预览（含设备标识 / 网络 / 解析 / 错误统计）
            diagPreview?.let { preview ->
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                ) {
                    androidx.compose.foundation.layout.Column(
                        Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                    ) {
                        Text(
                            "报告预览（已复制到剪贴板）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(
                                preview,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("账号")
            Spacer(Modifier.height(8.dp))
            Text(
                if (SessionStore.isLoggedIn) "已登录：${SessionStore.username ?: "成员"}" else "未登录",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            if (SessionStore.isLoggedIn) {
                Text(
                    "退出登录",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onLogout)
                        .padding(vertical = 12.dp),
                )
            } else {
                Text(
                    "登录 / 注册",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onLogin)
                        .padding(vertical = 12.dp),
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp))

            SectionTitle("关于")
            Spacer(Modifier.height(8.dp))
            Text("aMCE · MCE星光班 Android 客户端", style = MaterialTheme.typography.bodyMedium)
            Text(
                "github.com/guiktydftfk/mce-android",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))
            Text("开源协议", style = MaterialTheme.typography.bodyLarge)
            Text(
                "本应用（含代码与文档）采用 CC BY-NC 4.0 国际许可协议" +
                    "（Creative Commons Attribution-NonCommercial 4.0 International，" +
                    "署名—非商业性使用 4.0 国际）。",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "您可以自由地共享（复制、发行）和改编本作品，但必须：① 署名（注明原作者与本项目出处并附协议链接）；" +
                    "② 非商业性使用（不得用于商业目的）。协议全文：https://creativecommons.org/licenses/by-nc/4.0/legalcode.zh-hans",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

        }

        ImmersiveTopBar(
            title = "设置",
            onMenu = onMenu,
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    // v0.4.13：分组标题做成小色块条，扫读时一眼分开各段
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
    }
}
