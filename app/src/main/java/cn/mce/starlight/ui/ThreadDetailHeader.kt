package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * v0.4.26：帖子详情页头（标题、楼数/回复/阅读、收藏分享回复更多、评分/赞赏卡片）。
 * 交互状态（更多菜单展开）由本组件自己持有，网络/弹窗状态仍由 ThreadDetailScreen 管理。
 */
@Composable
internal fun ThreadDetailHeader(
    title: String,
    detail: cn.mce.starlight.data.ThreadDetail,
    isFav: Boolean?,
    opOnly: Boolean,
    reverseOrder: Boolean,
    onlyAuthor: String?,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onReply: () -> Unit,
    onFavoriteNote: () -> Unit,
    onToggleOpOnly: () -> Unit,
    onToggleReverse: () -> Unit,
    onClearAuthor: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenJump: () -> Unit,
    onOpenSearch: () -> Unit,
    onReport: () -> Unit,
    onRewardClick: () -> Unit,
    onOpenUser: (Int, String) -> Unit,
) {
    var moreActionsExpanded by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
        )
        // v0.4.12：打赏人数可点 → 打开明细
        detail.rewardCount?.let { count ->
            Text(
                "已有 $count 人打赏楼主 ›",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(onClick = onRewardClick)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        // v0.4.12：楼层/回复/阅读统计独立一行（原来挤在可横滑操作行末尾会被裁切）
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
        ) {
            val floorCount = detail.posts.size
            val replyCount = detail.replies ?: (floorCount - 1).coerceAtLeast(0)
            Text(
                "共 $floorCount 楼 · $replyCount 条回复" + (detail.views?.let { " · 阅读 $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // v0.4.12：高频操作（收藏/分享/赞赏/回复）图标+文字；低频操作进「更多」下拉
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThreadActionButton(
                icon = Icons.Filled.Star,
                label = if (isFav == true) "已收藏" else "收藏",
                active = isFav == true,
                onClick = onToggleFavorite,
            )
            ThreadActionButton(icon = Icons.Filled.Share, label = "分享", onClick = onShare)
            ThreadActionButton(icon = Icons.Filled.Send, label = "回复", onClick = onReply)
            Spacer(Modifier.weight(1f))
            Box {
                ThreadActionButton(
                    icon = Icons.Filled.MoreVert,
                    label = "更多",
                    onClick = { moreActionsExpanded = true },
                )
                DropdownMenu(
                    expanded = moreActionsExpanded,
                    onDismissRequest = { moreActionsExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("收藏备注") },
                        onClick = {
                            moreActionsExpanded = false
                            onFavoriteNote()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (opOnly) "只看楼主（已开启）" else "只看楼主") },
                        onClick = { moreActionsExpanded = false; onToggleOpOnly() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (reverseOrder) "倒序（已开启）" else "倒序") },
                        onClick = { moreActionsExpanded = false; onToggleReverse() },
                    )
                    onlyAuthor?.let { a ->
                        DropdownMenuItem(
                            text = { Text("取消作者过滤（$a）") },
                            onClick = { moreActionsExpanded = false; onClearAuthor() },
                        )
                    }
                    if (detail.posts.size > 5) {
                        DropdownMenuItem(
                            text = { Text("目录") },
                            onClick = { moreActionsExpanded = false; onOpenToc() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("跳楼") },
                        onClick = { moreActionsExpanded = false; onOpenJump() },
                    )
                    DropdownMenuItem(
                        text = { Text("搜索") },
                        onClick = { moreActionsExpanded = false; onOpenSearch() },
                    )
                    DropdownMenuItem(
                        text = { Text("举报") },
                        onClick = { moreActionsExpanded = false; onReport() },
                    )
                }
            }
        }
        // v0.4.2：评分 / 打赏卡片（数据来自电脑版页面补抓）
        detail.ratings?.let { ratings ->
            RatingsCard(
                ratings = ratings,
                onOpenUser = { uid, name -> onOpenUser(uid, name) },
            )
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

/** v0.4.12：帖子操作行的紧凑图标按钮（44dp 级别触控 + 图标 + 文字，选中态轻微弹跳） */
@Composable
private fun ThreadActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "actionActive",
    )
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
