package cn.mce.starlight.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.28：更新检查结果分支 */
class MceUpdateLogicTest {

    private fun action(
        emergency: Boolean = false,
        urgentHandled: Boolean = false,
        snoozed: Boolean = false,
        silent: Boolean = true,
        deferDialog: Boolean = false,
    ) = MceUpdateLogic.action(emergency, urgentHandled, snoozed, silent, deferDialog)

    @Test
    fun emergencyUpdateDownloadsOnce() {
        assertEquals(
            MceUpdateLogic.Action.URGENT_DOWNLOAD,
            action(emergency = true, urgentHandled = false, deferDialog = true),
        )
        assertEquals(
            MceUpdateLogic.Action.IGNORE_HANDLED_URGENT,
            action(emergency = true, urgentHandled = true, deferDialog = true),
        )
    }

    @Test
    fun silentCheckHonorsSnoozeButManualCheckDoesNot() {
        assertEquals(
            MceUpdateLogic.Action.IGNORE_SNOOZED,
            action(snoozed = true, silent = true, deferDialog = true),
        )
        assertEquals(
            MceUpdateLogic.Action.SHOW,
            action(snoozed = true, silent = false, deferDialog = false),
        )
    }

    @Test
    fun startupCheckDefersAndSecondCheckShows() {
        assertEquals(
            MceUpdateLogic.Action.DEFER,
            action(snoozed = false, silent = true, deferDialog = true),
        )
        assertEquals(
            MceUpdateLogic.Action.SHOW,
            action(snoozed = false, silent = true, deferDialog = false),
        )
    }
}
