package cn.mce.starlight.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.4.9：低数据流量模式下更新仅 WiFi 下载。
 */
class UpdateNetworkPolicyTest {

    @Test
    fun allowsWifiOrEthernetOrUnmetered() {
        assertTrue(UpdateNetworkPolicy.allowed(isWifi = true, isEthernet = false, isUnmetered = false))
        assertTrue(UpdateNetworkPolicy.allowed(isWifi = false, isEthernet = true, isUnmetered = false))
        // 不计费网络（例如某些不限量套餐）也允许
        assertTrue(UpdateNetworkPolicy.allowed(isWifi = false, isEthernet = false, isUnmetered = true))
    }

    @Test
    fun blocksMeteredCellular() {
        assertFalse(UpdateNetworkPolicy.allowed(isWifi = false, isEthernet = false, isUnmetered = false))
    }
}
