package cn.mce.starlight.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.4.17：更新清单选择回归。
 *
 * 背景：v0.4.7 加了 version.json 的 canary 段和 parseCanary()，但 checkDetailed 一直只调用
 * 正式版解析，parseCanary 从未被调用 → 「参与灰度测试」实际收不到 beta。
 * 这里覆盖正式版/灰度段的完整选择逻辑（JSON 解析 + UID 白名单 + 开关 + 取版本号较大者）。
 *
 * 注意：本测试在 run-tests.ps1 下运行（classpath 额外带 org.json 实现）；
 * Gradle 的 testDebugUnitTest 里 android.jar 的 org.json 是桩，会抛 NotImplementedError。
 */
class UpdateClientManifestTest {

    private val manifest = """
        {
          "versionName": "0.4.8",
          "versionCode": 57,
          "sha256": "STABLE",
          "apk": "https://example/stable.apk",
          "canary": {
            "versionName": "0.4.9-beta3",
            "versionCode": 61,
            "sha256": "CANARY",
            "uids": [2549, 3303, 4146, 2782],
            "notes": "beta",
            "apk": "https://example/canary.apk"
          }
        }
    """.trimIndent()

    @Test
    fun canary_optedInAndWhitelisted_returnsCanary() {
        val r = UpdateClient.releaseFromManifest(manifest, 60, 2782, true)
        assertNotNull(r)
        assertEquals("0.4.9-beta3", r!!.versionName)
        assertEquals(61, r.versionCode)
        assertTrue(r.isBeta)
        assertEquals("CANARY", r.sha256)
        assertEquals("https://example/canary.apk", r.apkUrl)
    }

    @Test
    fun canary_optOut_returnsNull() {
        assertNull(UpdateClient.releaseFromManifest(manifest, 60, 2782, false))
    }

    @Test
    fun canary_uidNotWhitelisted_returnsNull() {
        assertNull(UpdateClient.releaseFromManifest(manifest, 60, 9999, true))
    }

    @Test
    fun canary_noUid_returnsNull() {
        assertNull(UpdateClient.releaseFromManifest(manifest, 60, null, true))
    }

    @Test
    fun canary_sameCodeAsCurrent_returnsNull() {
        assertNull(UpdateClient.releaseFromManifest(manifest, 61, 2782, true))
    }

    @Test
    fun stableBuild_whitelistedAndOptedIn_getsCanary() {
        val r = UpdateClient.releaseFromManifest(manifest, 57, 2782, true)
        assertEquals(61, r?.versionCode)
        assertEquals(true, r?.isBeta)
    }

    @Test
    fun stableNewerThanCanary_returnsStableForEveryone() {
        val newerStable = manifest
            .replace("\"versionName\": \"0.4.8\"", "\"versionName\": \"0.5.0\"")
            .replace("\"versionCode\": 57", "\"versionCode\": 62")
        val r = UpdateClient.releaseFromManifest(newerStable, 61, 2782, true)
        assertNotNull(r)
        assertEquals(62, r!!.versionCode)
        assertEquals("0.5.0", r.versionName)
        assertFalse(r.isBeta)
        assertEquals("STABLE", r.sha256)
    }

    @Test
    fun canaryOptOut_stillGetsNewerStable() {
        val r = UpdateClient.releaseFromManifest(manifest, 56, 2782, false)
        assertEquals(57, r?.versionCode)
        assertEquals(false, r?.isBeta)
    }

    /**
     * 模拟 0.4.9 正式版（versionCode 62）已发布后，下一批正式版 0.4.10 / 63 + 灰度 0.4.11-beta1 / 64。
     * 这是「0.4.9 正式版用户还能不能收到后续更新」的回归场景。
     */
    private val afterOfficial049Manifest = """
        {
          "versionName": "0.4.10",
          "versionCode": 63,
          "sha256": "STABLE2",
          "apk": "https://example/stable2.apk",
          "canary": {
            "versionName": "0.4.11-beta1",
            "versionCode": 64,
            "sha256": "CANARY2",
            "uids": [2549, 3303, 4146, 2782],
            "notes": "next beta",
            "apk": "https://example/canary2.apk"
          }
        }
    """.trimIndent()

    @Test
    fun official049_receivesNextStable() {
        val r = UpdateClient.releaseFromManifest(afterOfficial049Manifest, 62, 2782, false)
        assertNotNull(r)
        assertEquals("0.4.10", r!!.versionName)
        assertEquals(63, r.versionCode)
        assertFalse(r.isBeta)
        assertEquals("STABLE2", r.sha256)
    }

    @Test
    fun official049_whitelistedOptIn_receivesNextCanary() {
        val r = UpdateClient.releaseFromManifest(afterOfficial049Manifest, 62, 2782, true)
        assertNotNull(r)
        assertEquals("0.4.11-beta1", r!!.versionName)
        assertEquals(64, r.versionCode)
        assertTrue(r.isBeta)
        assertEquals("CANARY2", r.sha256)
    }

    @Test
    fun official049_notWhitelisted_stillReceivesNextStable() {
        val r = UpdateClient.releaseFromManifest(afterOfficial049Manifest, 62, 9999, true)
        assertNotNull(r)
        assertEquals(63, r!!.versionCode)
        assertFalse(r.isBeta)
    }

    @Test
    fun beta3_canUpgradeToOfficial049() {
        val official049 = manifest
            .replace("\"versionName\": \"0.4.8\"", "\"versionName\": \"0.4.9\"")
            .replace("\"versionCode\": 57", "\"versionCode\": 62")
        val r = UpdateClient.releaseFromManifest(official049, 61, 2782, true)
        assertNotNull(r)
        assertEquals("0.4.9", r!!.versionName)
        assertEquals(62, r.versionCode)
        assertFalse(r.isBeta)
    }

    @Test
    fun malformedJson_returnsNull() {
        assertNull(UpdateClient.releaseFromManifest("not json", 1, 2782, true))
    }
}
