package cn.mce.starlight.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

/**
 * v0.4.9：更新下载的网络策略。
 *
 * 需求：**低数据流量模式开启时，自动更新只在 WiFi / 不计费网络下下载**，
 * 避免用户用移动流量更新安装包；关闭低数据流量模式后恢复任意网络可下载。
 */
object UpdateNetworkPolicy {

    /** 纯函数便于单测：有 WiFi/以太网或不计费 → 允许下载 */
    fun allowed(isWifi: Boolean, isEthernet: Boolean, isUnmetered: Boolean): Boolean =
        isWifi || isEthernet || isUnmetered

    /** 当前网络是否允许在低数据流量模式下下载更新 */
    fun canDownloadNow(context: Context): Boolean {
        if (!SettingsStore.lowDataMode) return true
        return runCatchingCancellable {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val unmetered = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            } else {
                true
            }
            allowed(isWifi, isEthernet, unmetered)
        }.getOrDefault(true)
    }
}
