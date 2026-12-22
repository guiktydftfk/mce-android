package cn.mce.starlight.core

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * v0.4.22：更新包安装前校验。
 *
 * Android 安装器本身会拒绝签名不一致的包；这里提前比较「待安装 APK 的签名证书」与
 * 「当前应用的签名证书」，避免把被替换/错误签名的包交给系统安装器，也避免清单镜像异常时
 * 下载到其他签名的安装包。
 */
object ApkSignatureVerifier {

    fun isSameSignerAsInstalled(context: Context, apk: File): Boolean = runCatchingCancellable {
        val pm = context.packageManager
        val expected = signerDigests(pm, context.packageName, apk = null) ?: return@runCatchingCancellable false
        val candidate = signerDigests(pm, context.packageName, apk = apk) ?: return@runCatchingCancellable false
        expected.isNotEmpty() && expected == candidate
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun signerDigests(pm: PackageManager, packageName: String, apk: File?): List<String>? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info: PackageInfo = if (apk != null) {
            pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return null
        } else {
            pm.getPackageInfo(packageName, flags)
        }
        if (info.packageName != packageName) return null
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
                ?: info.signingInfo?.signingCertificateHistory
                ?: info.signatures
        } else {
            info.signatures
        } ?: return null
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }.sorted()
    }
}
