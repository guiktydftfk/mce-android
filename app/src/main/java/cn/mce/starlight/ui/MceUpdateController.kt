package cn.mce.starlight.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.mce.starlight.core.ApkSignatureVerifier
import cn.mce.starlight.core.InstallGate
import cn.mce.starlight.core.SettingsStore
import cn.mce.starlight.core.UpdateNetworkPolicy
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.UpdateClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * v0.4.28：从 MceApp 抽出的更新检查/下载/校验状态机。
 * 注意：它只持有更新相关状态，不负责导航或启动流程。
 */
internal class MceUpdateController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
) {
    var release by mutableStateOf<UpdateClient.Release?>(null)
        private set
    var deferred by mutableStateOf<UpdateClient.Release?>(null)
        private set
    var blockedByNetwork by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun dismiss() {
        release = null
        blockedByNetwork = false
    }

    fun snooze() {
        SettingsStore.snoozeUpdates(7)
        dismiss()
    }

    /** 第二次回到首页时把启动时延后的更新弹出来；返回是否真的弹出 */
    fun promoteDeferred(): Boolean {
        val d = deferred ?: return false
        deferred = null
        release = d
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
                    when (MceUpdateLogic.action(
                        emergency = release.emergency,
                        urgentHandled = SettingsStore.urgentHandledCode == release.versionCode,
                        snoozed = SettingsStore.isUpdateSnoozed(),
                        silent = silent,
                        deferDialog = deferDialog,
                    )) {
                        MceUpdateLogic.Action.URGENT_DOWNLOAD -> {
                            SettingsStore.markUrgentHandled(release.versionCode)
                            SettingsStore.clearSnooze()
                            // v0.4.9-beta2：移动网络 + 低数据模式时不会真的开始下载，别提示「正在下载」
                            val started = startUpdate(release)
                            if (started) onToast("紧急更新 ${release.versionName}：正在自动下载…")
                        }
                        MceUpdateLogic.Action.IGNORE_HANDLED_URGENT -> {
                            // 该紧急版本已自动处理过：不再重复下载 / 弹安装器
                        }
                        MceUpdateLogic.Action.IGNORE_SNOOZED -> {
                            // 用户暂停了自动检查：自动检查在暂停期内不打扰；
                            // v0.4.23：手动点「检查更新」仍然展示结果，不被暂停拦截
                        }
                        MceUpdateLogic.Action.DEFER -> {
                            // v0.4.1：启动后台检查到更新 → 先不弹，记下版本号；
                            // 等用户「第二次进入首页」或「下次打开软件」时再弹
                            deferred = release
                            SettingsStore.setPendingUpdateCode(release.versionCode)
                        }
                        MceUpdateLogic.Action.SHOW -> {
                            SettingsStore.clearPendingUpdate()
                            this@MceUpdateController.release = release
                        }
                    }
                }
                is UpdateClient.CheckResult.Latest ->
                    if (!silent) onToast("已是最新版本")
                is UpdateClient.CheckResult.Failed ->
                    onToast(result.reason)
            }
        }
    }

    /** 下载并拉起安装（普通更新与紧急更新共用） */
    fun startUpdate(release: UpdateClient.Release, force: Boolean = false): Boolean {
        val url = release.apkUrl
        if (url.isNullOrBlank()) {
            error = "缺少更新下载地址"
            this@MceUpdateController.release = release
            return false
        }
        if (downloading) return false
        // v0.4.9-beta2：低数据流量模式下只在 WiFi / 不计费网络下载（0.4.9 里策略写好了但没接线），
        // 移动网络时先暂停并把弹窗切到「仍要下载」态，用户可显式覆盖。
        if (!force && !UpdateNetworkPolicy.canDownloadNow(context)) {
            blockedByNetwork = true
            error = null
            this@MceUpdateController.release = release
            return false
        }
        blockedByNetwork = false
        downloading = true
        error = null
        progress = 0
        scope.launch {
            var file = UpdateClient.download(context, url) { p -> progress = p }
            if (file == null) {
                // 备用源：直连 raw.githubusercontent（部分网络可用）
                val backup = url.replace("https://gh-proxy.com/", "")
                file = UpdateClient.download(context, backup) { p -> progress = p }
            }
            downloading = false
            if (file != null) {
                // v0.4.9：清单提供 sha256 时先校验，失败删除并提示
                val expectedSha = release.sha256
                if (!expectedSha.isNullOrBlank()) {
                    val actualSha = UpdateClient.sha256Of(file)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        runCatchingCancellable { file.delete() }
                        downloading = false
                        error = "更新包校验失败（SHA-256 不匹配），已删除，请重试"
                        this@MceUpdateController.release = release
                        return@launch
                    }
                }
                // v0.4.22：再校验 APK 签名证书必须与当前应用一致；即使清单/镜像被替换，
                // 也不能把其他签名的安装包交给系统安装器。
                if (!ApkSignatureVerifier.isSameSignerAsInstalled(context, file)) {
                    runCatchingCancellable { file.delete() }
                    downloading = false
                    error = "更新包签名校验失败（与当前应用签名不一致），已删除，请重试"
                    this@MceUpdateController.release = release
                    return@launch
                }
                this@MceUpdateController.release = null
                // v0.4.8：vivo/iQOO 的 Super Care 会校验“应用注册”，未注册应用安装时被拦。
                // 先确保「安装未知应用」权限，并提前提示点「authorize its installation」授权安装。
                if (!InstallGate.canRequestInstalls(context)) {
                    InstallGate.openUnknownSourcesSettings(context)
                    this@MceUpdateController.release = release
                    onToast("请先允许「安装未知应用」，再回来点「立即更新」")
                    return@launch
                }
                val started = UpdateClient.install(context, file)
                if (!started) {
                    InstallGate.openUnknownSourcesSettings(context)
                    onToast(
                        if (InstallGate.isVivoDevice) InstallGate.vivoInstallHint
                        else "无法启动安装器，请在系统设置中允许安装未知应用",
                    )
                } else if (InstallGate.isVivoDevice) {
                    // 安装器已拉起，但 vivo 可能随后弹 Super Care 校验 → 提示用户点授权
                    onToast(InstallGate.vivoInstallHint)
                }
            } else {
                error = "下载失败，请检查网络后重试"
                this@MceUpdateController.release = release
            }
        }
        return true
    }
}
