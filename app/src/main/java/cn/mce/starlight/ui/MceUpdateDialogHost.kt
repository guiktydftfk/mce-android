package cn.mce.starlight.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import cn.mce.starlight.core.InstallGate

/** v0.4.28：应用级更新弹窗宿主 */
@Composable
internal fun MceUpdateDialogHost(controller: MceUpdateController) {
    val context = LocalContext.current
    controller.release?.let { release ->
        UpdateDialog(
            release = release,
            emergency = release.emergency,
            downloading = controller.downloading,
            progress = controller.progress,
            downloadError = controller.error,
            vivoHint = InstallGate.isVivoDevice,
            installPermissionMissing = !InstallGate.canRequestInstalls(context),
            onOpenInstallSettings = { InstallGate.openUnknownSourcesSettings(context) },
            onUpdate = { controller.startUpdate(release) },
            networkBlocked = controller.blockedByNetwork,
            onForceDownload = { controller.startUpdate(release, force = true) },
            onSnooze = { controller.snooze() },
            onDismiss = { controller.dismiss() },
        )
    }
}
