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

/** v0.4.29：设置页外观区（布局、明暗、定时深色、字号、背景图、启动页首图） */
@Composable
internal fun SettingsAppearanceSection(
    message: String?,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // v0.4.7：启动页首图（切换后刷新预览）
    var splashTick by remember { mutableStateOf(0) }
    // v0.4.13：定时深色时段用时间选择器编辑（null / "start" / "end"）
    var editingDarkHour by remember { mutableStateOf<String?>(null) }

    // v0.4.7：启动页首图选择器
    val pickSplash = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    cn.mce.starlight.core.SplashImageStore.save(context, uri)
                }
                splashTick++
                onMessage(if (ok) "启动页首图已设置（下次启动生效）" else "图片保存失败")
            }
        }
    }
    val pickBackground = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // v0.3.3 批 2：拷贝整张原图是 MB 级 IO，挪到 IO 协程（旧实现直接在 ActivityResult 主线程回调里 copyTo）
        scope.launch {
            runCatchingCancellable {
                val target = File(context.filesDir, "background.jpg")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                // 清理历史遗留的 background_<时间戳>.jpg（旧实现每次选图都新建文件、从不删除）
                context.filesDir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("background_") && it.name.endsWith(".jpg") }
                    ?.forEach { it.delete() }
                SettingsStore.updateBackground(target.absolutePath)
                onMessage("背景已更新")
            }.onFailure { onMessage("设置背景失败：${it.message}") }
        }
    }


    /** v0.4.8：清除自定义背景时删除本地图片文件（含历史 background_*.jpg 遗留） */
    fun clearBackgroundFiles() {
        runCatchingCancellable {
            context.filesDir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name == "background.jpg" || (f.name.startsWith("background_") && f.name.endsWith(".jpg")))) {
                    f.delete()
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
            SectionTitle("外观")
            Spacer(Modifier.height(8.dp))
            // v0.4.8：平板/横屏布局模式（自动 / 双栏 / 三栏）
            Text("大屏布局", style = MaterialTheme.typography.bodyLarge)
            Text(
                "平板 / 横屏时使用双栏（列表+帖子）或三栏（列表+帖子+目录）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "auto" to "自动",
                    "dual" to "双栏",
                    "triple" to "三栏",
                ).forEach { (value, label) ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (SettingsStore.layoutMode == value) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (SettingsStore.layoutMode == value) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .clickable { SettingsStore.updateLayoutMode(value) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            // v0.3.7：明暗模式三态（浅色 / 深色 / 跟随系统）
            Text("明暗模式", style = MaterialTheme.typography.bodyLarge)
            Text(
                "「跟随系统」会随手机的深色模式自动切换",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DarkMode.entries.forEach { mode ->
                    val active = SettingsStore.darkModeSetting == mode
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .clickable { SettingsStore.updateDarkModeSetting(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

            }

            // v0.4.5：定时深色时段（放在外观/明暗模式下方）
            Spacer(Modifier.height(6.dp))
            // 定时深色时间段
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("定时深色时段", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "当前：${SettingsStore.darkStartHour}:00 – ${SettingsStore.darkEndHour}:00（明暗模式选「定时」时生效）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { editingDarkHour = "start" }) {
                    Text("开始 ${SettingsStore.darkStartHour}:00")
                }
                TextButton(onClick = { editingDarkHour = "end" }) {
                    Text("结束 ${SettingsStore.darkEndHour}:00")
                }
            }
            // v0.4.13：时间选择器（替代只能 +1 循环的小时按钮）
            editingDarkHour?.let { which ->
                val isStart = which == "start"
                val initial = if (isStart) SettingsStore.darkStartHour else SettingsStore.darkEndHour
                val pickerState = androidx.compose.material3.rememberTimePickerState(
                    initialHour = initial,
                    initialMinute = 0,
                    is24Hour = true,
                )
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { editingDarkHour = null },
                    title = { Text(if (isStart) "选择开始时间" else "选择结束时间") },
                    text = { androidx.compose.material3.TimePicker(state = pickerState) },
                    confirmButton = {
                        TextButton(onClick = {
                            if (isStart) {
                                SettingsStore.updateDarkHours(pickerState.hour, SettingsStore.darkEndHour)
                            } else {
                                SettingsStore.updateDarkHours(SettingsStore.darkStartHour, pickerState.hour)
                            }
                            editingDarkHour = null
                        }) { Text("确定") }
                    },
                    dismissButton = {
                        TextButton(onClick = { editingDarkHour = null }) { Text("取消") }
                    },
                )
            }

            Spacer(Modifier.height(8.dp))

            // v0.3.6：界面大小与字体大小合并为单一「字体大小」
            // v0.3.9：拖动时只改本地预览值，松手才写回设置并重建字体（旧实现每帧改全局字体 → 整页重排卡顿）
            var fontScaleLocal by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableFloatStateOf(SettingsStore.fontScale)
            }
            Text("字体大小 ${(fontScaleLocal * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = fontScaleLocal,
                onValueChange = { fontScaleLocal = it },
                onValueChangeFinished = { SettingsStore.updateFontScale(fontScaleLocal) },
                valueRange = 0.8f..1.4f,
            )
            Spacer(Modifier.height(8.dp))
            // v0.4.7：帖子详情正文字号（独立于全局字体大小）
            Text("帖子正文字号 ${(SettingsStore.threadFontScale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = SettingsStore.threadFontScale,
                onValueChange = { SettingsStore.updateThreadFontScale(it) },
                valueRange = 0.85f..1.3f,
            )
            Text(
                "只缩放文字，不改变整体布局；即时生效，重启后保持",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 主题色（保留原有「莫奈蓝」为默认，新增 Edge 风格配色）
            Text("主题色", style = MaterialTheme.typography.bodyLarge)
            Text(
                "默认沿用原有莫奈蓝配色；切换后立即生效",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val current = AccentTheme.fromName(SettingsStore.accentTheme)
                AccentTheme.entries.forEach { theme ->
                    val active = theme == current
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { SettingsStore.updateAccentTheme(theme.name) }
                            .padding(4.dp),
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(theme.lightPrimary)
                                .then(
                                    if (active) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(15.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        Text(
                            theme.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // background image
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自定义背景", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (SettingsStore.backgroundPath != null) "已设置背景图" else "未设置背景图",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "清除",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (SettingsStore.backgroundPath != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier
                        .clickable(enabled = SettingsStore.backgroundPath != null) {
                            clearBackgroundFiles()
                            SettingsStore.updateBackground(null)
                            onMessage("自定义背景已清除（本地图片已删除）")
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    "选择图片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { pickBackground.launch("image/*") }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            SettingsStore.backgroundPath?.let { path ->
                Spacer(Modifier.height(8.dp))
                AsyncImage(
                    model = File(path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    "透明度 ${(SettingsStore.backgroundAlpha * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = SettingsStore.backgroundAlpha,
                    // 拖动时只改内存 state（实时预览），松手才落盘
                    onValueChange = { SettingsStore.updateBackgroundAlpha(it, persist = false) },
                    onValueChangeFinished = {
                        SettingsStore.updateBackgroundAlpha(SettingsStore.backgroundAlpha)
                    },
                    valueRange = 0.05f..1f,
                )

                Text(
                    "模糊度 ${SettingsStore.backgroundBlur.toInt()}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = SettingsStore.backgroundBlur,
                    onValueChange = { SettingsStore.updateBackgroundBlur(it, persist = false) },
                    onValueChangeFinished = {
                        SettingsStore.updateBackgroundBlur(SettingsStore.backgroundBlur)
                    },
                    valueRange = 0f..25f,
                )
            }

            Spacer(Modifier.height(10.dp))
            // v0.4.7：自定义启动页首图
            val splashFile = remember(splashTick) { cn.mce.starlight.core.SplashImageStore.current(context) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("启动页首图", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (splashFile != null) "已设置首图（下次启动生效）" else "未设置首图",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "清除",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (splashFile != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier
                        .clickable(enabled = splashFile != null) {
                            cn.mce.starlight.core.SplashImageStore.clear(context)
                            // 顺带清掉 splash 目录里可能残留的其它图片
                            runCatchingCancellable {
                                java.io.File(context.filesDir, "splash").listFiles()?.forEach { f ->
                                    if (f.isFile) f.delete()
                                }
                            }
                            splashTick++
                            onMessage("启动页首图已清除")
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    "选择图片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { pickSplash.launch("image/*") }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            splashFile?.let { f ->
                Spacer(Modifier.height(8.dp))
                AsyncImage(
                    model = f,
                    contentDescription = "启动页首图预览",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp)),
                )
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

    }
}
