package cn.mce.starlight

import cn.mce.starlight.core.runCatchingCancellable

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import cn.mce.starlight.core.DarkMode
import cn.mce.starlight.core.SettingsStore
import cn.mce.starlight.ui.MceApp
import cn.mce.starlight.ui.theme.AppTheme

class MainActivity : ComponentActivity() {

    /** 按「设置里的明暗模式」解析当前是否深色（v0.4.0：启动窗口背景用它，避免暗色模式启动白屏） */
    private fun resolveDark(): Boolean {
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return SettingsStore.darkModeSetting.isDarkNow(systemDark)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cn.mce.starlight.core.DiagStats.markLaunchStart()
        // v0.4.5：点通知直达私信会话
        runCatchingCancellable {
            val touid = intent?.getIntExtra("mce_open_pm", 0) ?: 0
            if (touid > 0) {
                cn.mce.starlight.core.PendingNav.pmTouid = touid
                intent?.removeExtra("mce_open_pm")
            }
            // v0.4.7：从分享卡片/网页链接触发的 VIEW intent → 打开对应帖子
            intent?.data?.let { uri ->
                if (uri.host == "mce.msi.cn") {
                    Regex("""tid=(\d+)""").find(uri.toString())?.groupValues?.get(1)
                        ?.toIntOrNull()?.let { tid ->
                            if (tid > 0) cn.mce.starlight.core.PendingNav.threadTid = tid
                        }
                }
            }
        }
        // v0.4.4：Android 13+ 申请通知权限（用于未读私信提醒）
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatchingCancellable {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
        val darkNow = resolveDark()
        // v0.4.8：启动窗口固定深色——应用内深色模式（系统仍浅色）时不再白屏闪一下
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (darkNow) {
                    0xFF000000.toInt()
                } else {
                    0xFF0E0F11.toInt()
                },
            ),
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { darkNow },
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { darkNow },
        )
        setContent {
            val base = LocalDensity.current
            // v0.3.7：明暗模式三态（浅色 / 深色 / 跟随系统）
            val systemDark = isSystemInDarkTheme()
            val darkTheme = SettingsStore.darkModeSetting.isDarkNow(systemDark)
            CompositionLocalProvider(
                // 只保留「字体大小」一个滑杆（原「界面大小」已并入），不再缩放 dp
                LocalDensity provides Density(
                    density = base.density,
                    fontScale = base.fontScale * SettingsStore.fontScale,
                ),
            ) {
                AppTheme(darkTheme = darkTheme) {
                    // v0.4.7：按「真实窗口尺寸」判定宽屏，旋转/分屏/自由窗口都能正确进入双栏
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        androidx.compose.ui.Modifier.fillMaxSize(),
                    ) {
                        val wide = cn.mce.starlight.core.WindowLayout.isDualPane(
                            maxWidth.value.toInt(),
                            maxHeight.value.toInt(),
                        )
                        CompositionLocalProvider(
                            cn.mce.starlight.ui.LocalWideLayout provides wide,
                            cn.mce.starlight.ui.LocalWindowWidthDp provides maxWidth.value.toInt(),
                        ) {
                            cn.mce.starlight.ui.CustomSplashHost { cn.mce.starlight.ui.LockGate { MceApp() } }
                        }
                    }
                }
            }
        }
    }
}
