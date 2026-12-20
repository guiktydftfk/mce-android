package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 沉浸式顶栏：悬浮在内容之上，主题色→透明渐变，内容可从下方滑过。
 */
@Composable
fun ImmersiveTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    // v0.4.10：顶栏右侧自定义动作槽（发帖页的「存草稿」图标按钮）
    actions: @Composable RowScope.() -> Unit = {},
    /** v0.4.12：实底顶栏（首页顶栏+导读 tab 需要实底，避免滚动内容透出来） */
    solid: Boolean = false,
) {
    val surface = MaterialTheme.colorScheme.surface
    // v0.3.10：渐变画刷缓存，避免每次重组都新建 Brush（滚动/重组时可省一次分配）
    val gradient = androidx.compose.runtime.remember(surface) {
        Brush.verticalGradient(
            listOf(surface, surface.copy(alpha = 0.94f), Color.Transparent),
        )
    }
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (solid) Modifier.background(surface)
                else Modifier.background(gradient),
            )
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onMenu != null) {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Filled.Menu, contentDescription = "菜单")
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (onMenu == null) 12.dp else 0.dp),
            )
            actions()
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
}
