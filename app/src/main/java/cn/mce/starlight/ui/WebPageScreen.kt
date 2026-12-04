package cn.mce.starlight.ui

import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp

/**
 * v0.4.4：内置 WebView 页面（举报 / 编辑帖子等需要网页表单的操作）。
 * 打开前把 App 的登录 Cookie 注入 WebView，保证进去就是已登录状态。
 */
@Composable
fun WebPageScreen(
    url: String,
    title: String,
    onMenu: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            // v0.4.9：页面退出时销毁 WebView，避免泄漏与后台继续执行
            onRelease = { wv -> runCatching { wv.destroy() } },
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // v0.4.9：WebView 加固——禁止文件/内容访问与本机调试
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    android.webkit.WebView.setWebContentsDebuggingEnabled(false)
                    webViewClient = object : WebViewClient() {
                        @Suppress("DEPRECATION")
                        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                            if (url.isNullOrBlank()) return false
                            val host = android.net.Uri.parse(url).host
                            if (host == "mce.msi.cn" || host?.endsWith(".mce.msi.cn") == true) return false
                            // v0.4.9：站外链接交给系统浏览器，避免在带登录 Cookie 的 WebView 里打开
                            runCatching {
                                view?.context?.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url),
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                            return true
                        }
                    }
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    runCatching {
                        cn.mce.starlight.core.CookieJar.all().forEach { (k, v) ->
                            cm.setCookie("https://mce.msi.cn/", "$k=$v; path=/")
                        }
                        cm.flush()
                    }
                    loadUrl(url)
                }
            },
        )
        ImmersiveTopBar(
            title = title,
            modifier = Modifier.align(Alignment.TopStart),
            onMenu = onMenu,
        )
    }
}
