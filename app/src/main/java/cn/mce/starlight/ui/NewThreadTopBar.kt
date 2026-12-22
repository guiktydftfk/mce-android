package cn.mce.starlight.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** v0.4.27：发帖页顶栏（菜单 + 保存/更新草稿） */
@Composable
internal fun NewThreadTopBar(
    onMenu: () -> Unit,
    draftId: Long?,
    canSaveDraft: Boolean,
    onSaveDraft: () -> Unit,
) {
    ImmersiveTopBar(
        title = "发帖",
        onMenu = onMenu,
        actions = {
            IconButton(
                onClick = onSaveDraft,
                // v0.4.13：与底部「存草稿」保持同一禁用态
                enabled = canSaveDraft,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = if (draftId != null) "更新草稿" else "存草稿",
                    tint = if (canSaveDraft) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
            }
        },
    )
}
