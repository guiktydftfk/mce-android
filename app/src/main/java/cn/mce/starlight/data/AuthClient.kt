package cn.mce.starlight.data

import cn.mce.starlight.core.runCatchingCancellable

import cn.mce.starlight.core.SessionStore
import cn.mce.starlight.core.WebCookies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * 原生登录（Discuz 表单 POST，无需 WebView）。
 *
 * 流程：
 *  1. GET 登录页 → 取 formhash + form action（含 loginhash）
 *  2. POST 用户名/密码 → Discuz 下发 auth Cookie（写入 CookieManager）
 *  3. GET 论坛首页校验是否出现「退出」链接
 */
object AuthClient {
    private const val BASE = Net.BASE
    // v0.3.3 批 3：正则常量
    private val formhashQueryRegex = Regex("""formhash=([a-z0-9]+)""")
    private val errorPatterns = listOf(
        Regex("""登录失败[^。]{0,40}"""),
        Regex("""密码错误[^。]{0,30}"""),
        Regex("""(?:请|需要)[^。]{0,20}登录[^。]{0,20}"""),
        Regex("""验证码[^。]{0,20}"""),
    )

    sealed interface Result {
        data object Success : Result
        data class Failure(val message: String) : Result
    }

    suspend fun login(username: String, password: String): Result =
        withContext(Dispatchers.IO) {
            if (username.isBlank() || password.isBlank()) {
                return@withContext Result.Failure("请输入用户名和密码")
            }

            val loginPage = runCatchingCancellable {
                GenericPageClient.get("$BASE/member.php?mod=logging&action=login&mobile=2")
            }.getOrElse { return@withContext Result.Failure("网络错误：${it.message}") }

            val doc = Jsoup.parse(loginPage, BASE)
            val form = doc.selectFirst("form#loginform")
                ?: return@withContext Result.Failure("登录页结构异常，找不到登录表单")

            val action = form.attr("action").replace("&amp;", "&")
                .takeIf { it.isNotBlank() }
                ?.let { if (it.startsWith("http")) it else "$BASE/$it" }
                ?: return@withContext Result.Failure("登录表单缺少提交地址")

            val formhash = form.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
            val referer = form.selectFirst("input[name=referer]")?.attr("value")
                ?.takeIf { it.isNotBlank() } ?: "$BASE/"

            val fields = listOf(
                "formhash" to formhash,
                "referer" to referer,
                "loginfield" to "username",
                "fastloginfield" to "username",
                "cookietime" to "2592000",
                "username" to username,
                "password" to password,
            )

            val body = fields.joinToString("&") {
                URLEncoder.encode(it.first, "UTF-8") + "=" + URLEncoder.encode(it.second, "UTF-8")
            }

            val response = runCatchingCancellable {
                GenericPageClient.httpPost(action, body, WebCookies.cookieHeader())
            }.getOrElse { return@withContext Result.Failure("网络错误：${it.message}") }

            // 校验：论坛首页是否出现退出链接
            val check = runCatchingCancellable { GenericPageClient.get("$BASE/forum.php") }.getOrNull()
            val ok = check != null && (check.contains("action=logout") || check.contains("action=logout"))

            if (ok) {
                // 登录成功后清掉上一账号/游客期的缓存、缩略图、表单令牌与上传令牌
                SessionStore.clearAccountCaches()
                Result.Success
            } else {
                val msg = extractError(response)
                Result.Failure(msg ?: "登录失败：账号或密码不正确")
            }
        }

    /** 原生退出登录 */
    suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        // 先尽量通知服务端退出；即使网络失败也继续清本地会话，避免旧令牌/缓存残留到下一个账号
        try {
            val forumHtml = GenericPageClient.get("$BASE/forum.php")
            val formhash = Net.formhashOf(forumHtml).orEmpty()
            if (formhash.isNotEmpty()) {
                GenericPageClient.get("$BASE/member.php?mod=logging&action=logout&formhash=$formhash")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // 离线/弱网也要能本地退出
        }
        runCatchingCancellable {
            cn.mce.starlight.core.WebCookies.clear()
            SessionStore.clearAccountCaches()
            true
        }.getOrDefault(false)
    }

    private fun extractError(html: String): String? {
        val text = Jsoup.parse(html).text()
        for (p in errorPatterns) {
            p.find(text)?.let { return it.value.take(60) }
        }
        return null
    }
}
