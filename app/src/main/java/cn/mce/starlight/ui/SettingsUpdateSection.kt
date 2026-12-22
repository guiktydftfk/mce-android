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

/** v0.4.29：设置页更新区（检查更新、灰度测试、回滚正式版、暂停自动检查） */
@Composable
internal fun SettingsUpdateSection(
    onCheckUpdate: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
            SectionTitle("更新")
            Spacer(Modifier.height(8.dp))
            Text(
                "点击检查更新",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCheckUpdate() }
                    .padding(vertical = 12.dp),
            )
            Text(
                "当前版本 ${cn.mce.starlight.data.UpdateClient.currentVersionName(context)}" +
                    "（${cn.mce.starlight.data.UpdateClient.currentVersionCode(context)}）" + (if (cn.mce.starlight.data.UpdateClient.currentVersionName(context).contains("beta")) " · 灰度测试通道" else ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (cn.mce.starlight.core.InstallGate.isVivoDevice) {
                Spacer(Modifier.height(10.dp))
                Text(
                    cn.mce.starlight.core.InstallGate.vivoInstallHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "打开「安装未知应用」设置",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable {
                            val ok = cn.mce.starlight.core.InstallGate.openUnknownSourcesSettings(context)
                            onMessage(if (ok) "已打开安装权限设置" else "请到系统设置 → 应用 → aMCE 中允许安装未知应用")
                        }
                        .padding(vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            // v0.4.7：灰度测试开关（仅在 version.json 灰度名单内的 UID 生效）
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("参与灰度测试", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "仅当账号 UID 在灰度名单内时才会收到 beta 更新",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = SettingsStore.canaryOptIn,
                    onCheckedChange = { SettingsStore.updateCanaryOptIn(it) },
                )
            }
            // v0.4.7：beta 用户一键回滚到正式版（正式版用户不显示）
            if (cn.mce.starlight.data.UpdateClient.isBetaBuild(context)) {
                var showRollback by remember { mutableStateOf(false) }
                var rollbackBusy by remember { mutableStateOf(false) }
                Text(
                    if (rollbackBusy) "正在回滚…" else "一键回滚到最新正式版",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (rollbackBusy) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !rollbackBusy) { showRollback = true }
                        .padding(vertical = 10.dp),
                )
                Text(
                    "当前为灰度测试版；回滚将下载并安装最新正式版",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (showRollback) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { if (!rollbackBusy) showRollback = false },
                        title = { Text("回滚到正式版？") },
                        text = {
                            Text(
                                "将下载最新正式版并调起系统安装。\n" +
                                    "注意：正式版版本号低于当前 beta，系统可能提示「版本降级」而拒绝安装；" +
                                    "若安装失败，可选择卸载当前 beta 后再安装（本地设置/收藏备注会清空）。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(enabled = !rollbackBusy, onClick = {
                                rollbackBusy = true
                                scope.launch {
                                    val stable = cn.mce.starlight.data.UpdateClient.latestStable(context)
                                    val url = stable?.apkUrl
                                    if (url.isNullOrBlank()) {
                                        rollbackBusy = false
                                        showRollback = false
                                        onMessage("无法获取正式版安装包，请稍后重试")
                                    } else {
                                        val file = cn.mce.starlight.data.UpdateClient.download(context, url)
                                        rollbackBusy = false
                                        showRollback = false
                                        if (file != null) {
                                            val ok = cn.mce.starlight.data.UpdateClient.install(context, file)
                                            onMessage(if (ok) "已开始安装正式版 ${stable?.versionName ?: ""}" else "安装器启动失败")
                                        } else {
                                            onMessage("正式版下载失败，请检查网络")
                                        }
                                    }
                                }
                            }) { Text(if (rollbackBusy) "下载中…" else "下载并安装") }
                        },
                        dismissButton = {
                            androidx.compose.foundation.layout.Row {
                                androidx.compose.material3.TextButton(onClick = {
                                    runCatchingCancellable {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_DELETE,
                                                android.net.Uri.parse("package:" + context.packageName),
                                            ),
                                        )
                                    }
                                    showRollback = false
                                }) { Text("卸载后重装") }
                                androidx.compose.material3.TextButton(onClick = { showRollback = false }) { Text("取消") }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (SettingsStore.isUpdateSnoozed())
                    "已暂停自动检查更新，剩 ${SettingsStore.snoozeRemainingDays()} 天"
                else "启动时会自动检查更新",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "暂停 7 天",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { SettingsStore.snoozeUpdates(7); onMessage("已暂停自动更新 7 天") }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                )
                Text(
                    "暂停 15 天",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { SettingsStore.snoozeUpdates(15); onMessage("已暂停自动更新 15 天") }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                )
                if (SettingsStore.isUpdateSnoozed()) {
                    Text(
                        "取消暂停",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clickable { SettingsStore.clearSnooze(); onMessage("已恢复自动检查更新") }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                    )
                }
            }

    }
}
