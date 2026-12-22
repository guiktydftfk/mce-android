package cn.mce.starlight.ui

/** v0.4.28：更新检查结果的处理分支（纯逻辑，便于单测） */
internal object MceUpdateLogic {
    enum class Action {
        /** 紧急更新且未处理过：直接后台下载 */
        URGENT_DOWNLOAD,
        /** 紧急更新已自动处理过：不再弹 */
        IGNORE_HANDLED_URGENT,
        /** 用户暂停了自动检查且本次是静默检查：不打扰 */
        IGNORE_SNOOZED,
        /** 启动时发现更新：延后到第二次回首页 */
        DEFER,
        /** 直接展示更新弹窗 */
        SHOW,
    }

    fun action(
        emergency: Boolean,
        urgentHandled: Boolean,
        snoozed: Boolean,
        silent: Boolean,
        deferDialog: Boolean,
    ): Action = when {
        emergency && !urgentHandled -> Action.URGENT_DOWNLOAD
        emergency -> Action.IGNORE_HANDLED_URGENT
        snoozed && silent -> Action.IGNORE_SNOOZED
        deferDialog -> Action.DEFER
        else -> Action.SHOW
    }
}
