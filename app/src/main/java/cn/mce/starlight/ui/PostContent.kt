@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.mce.starlight.ui

import cn.mce.starlight.core.runCatchingCancellable

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import cn.mce.starlight.data.HiddenKind
import cn.mce.starlight.data.MediaKind
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cn.mce.starlight.data.TextKind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.HttpForumRepository
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ContentBlock
import cn.mce.starlight.data.PollData
import cn.mce.starlight.data.PostActions
import cn.mce.starlight.data.RateClient
import cn.mce.starlight.data.SmileyClient
import cn.mce.starlight.data.ThreadDetail
import cn.mce.starlight.data.ThreadRatings
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v0.4.9-beta2：在 Initial 阶段（父 → 子）自己检测长按。
 *
 * 楼层正文用的是 `ClickableText`，它会在 Main 阶段把长按事件吃掉，
 * 外层卡片的 `combinedClickable(onLongClick=…)` 永远收不到 —— 表现就是「正文上长按没反应，
 * 只有点空白处才偶尔能弹出楼层菜单」。这里抢在子级之前计时：按住超过系统长按时长且没有移动就触发，
 * 触发后把这次按下的剩余事件吞掉，避免松手时正文里的链接再被点一次。
 */
private fun Modifier.longPressEarly(onLongPress: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val held: Boolean? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: return@withTimeoutOrNull false
                // 抬起 或 移动（滚动）都说明不是长按
                if (change.changedToUpIgnoreConsumed()) return@withTimeoutOrNull false
                if (change.position != change.previousPosition) return@withTimeoutOrNull false
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        if (held == null) {
            onLongPress()
            var up = false
            while (!up) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                up = event.changes.all { it.changedToUpIgnoreConsumed() }
            }
        }
    }
}

/** v0.4.30：楼层自己的评分记录；此前只有帖级汇总，评论评分在楼层上看不见 */
@Composable
private fun PostRatingsBlock(ratings: ThreadRatings) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "评分",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${ratings.count} 人 · 赞赏值 ${ratings.total}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ratings.entries.forEach { entry ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    entry.amount,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                entry.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Spacer(Modifier.width(6.dp))
                    Text(
                        reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 「全部回复 · N」分节标题：放在主题帖和第一条回复之间，把「主题」和「评论」明确切开。
 */
@Composable
private fun ReplySectionHeader(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (count > 0) "全部回复 · $count" else "全部回复",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}

@Composable
internal fun PostItem(
    post: Post,
    onReply: () -> Unit,
    onRate: () -> Unit,
    onOpenUser: () -> Unit,
    // v0.4.2：点击正文图片 → 全屏大图
    onImageClick: (String) -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    /** v0.4.12：楼层右上角显式「更多」入口（不再只靠长按） */
    onMore: (() -> Unit)? = null,
    // 「全部回复」分节标题：只在第一条回复上方显示一次
    showReplyHeader: Boolean = false,
    replyCount: Int = 0,
    /** v0.4.30：该楼层自己的评分记录（来自电脑版 dl#ratelog_PID） */
    ratings: ThreadRatings? = null,
) {
    val isOp = post.isOp
    // v0.4.7：帖子正文字号独立缩放（设置 → 外观 → 帖子正文字号）
    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val postScale = cn.mce.starlight.core.SettingsStore.threadFontScale
    // 主帖字号略大一点，和回复拉开层次
    val opAccent = MaterialTheme.colorScheme.primary
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides
            androidx.compose.ui.unit.Density(
                baseDensity.density,
                baseDensity.fontScale * postScale * (if (isOp) 1.06f else 1f),
            ),
    ) {
    if (showReplyHeader) {
        ReplySectionHeader(replyCount)
    }
    // 主帖：主题色容器底 + 左侧主色竖条 + 描边；回复：中性浅底 —— 让「主题帖」和「评论」一眼能分开
    val cardShape = RoundedCornerShape(if (isOp) 18.dp else 14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = if (isOp) 6.dp else 4.dp)
            .clip(cardShape)
            .background(
                // v0.4.12：主帖不再整卡染主题色（深色像棕褐滤镜/浅色像米黄纸张），回归中性底，
                // 主帖层次改由左侧主色竖条 + 描边 + 「正文」徽章承担
                if (isOp) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            )
            .then(
                if (isOp) Modifier
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), cardShape)
                    .drawBehind {
                        drawRect(
                            color = opAccent,
                            topLeft = androidx.compose.ui.geometry.Offset.Zero,
                            size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height),
                        )
                    }
                else Modifier,
            )
            .then(
                if (onLongPress == null) Modifier
                else Modifier
                    .longPressEarly(onLongPress)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
            ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isOp) 16.dp else 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
        ) {
        // v0.3.8 楼层头部：头像、楼层徽标 + 时间（单行省略），评分/回复移到楼层底部
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(if (isOp) 44.dp else 36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClickLabel = "查看用户主页", onClick = onOpenUser),
            ) {
                val url = post.avatarUrl
                if (!url.isNullOrBlank()) {
                    AsyncImage(
                        model = url,
                        contentDescription = "用户头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable(onClickLabel = "查看用户主页", onClick = onOpenUser)) {
                Text(
                    post.author,
                    style = if (isOp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isOp) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isOp) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    post.dateText?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // v0.3.9：楼层号统一右对齐（1楼/2楼…）
                    Spacer(Modifier.weight(1f))
                    if (isOp) {
                        // 主帖：实心主题色徽标，和回复的浅色楼层号明显区分
                        Text(
                            "正文",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    } else {
                        post.floorLabel?.let { floor ->
                            Text(
                                floor,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        RoundedCornerShape(4.dp),
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            // v0.4.12：显式「更多」按钮（长按仍是快捷方式）
            onMore?.let {
                IconButton(
                    onClick = it,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "楼层操作",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // v0.3.8 正文：块间留白、正文行距加宽、彩色文字/引用块还原
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            post.blocks.forEach { block ->
                when (block) {
                    is ContentBlock.Text -> PostTextBlock(block)
                    is ContentBlock.Hidden -> PostHiddenBlock(block)
                    is ContentBlock.Media -> PostMediaBlock(block)
                    is ContentBlock.Table -> PostTableBlock(block)
                    is ContentBlock.Image -> if (block.url.contains("/smiley/")) {
                        // 正文表情（小红龙等）：按原尺寸小图显示，不要拉满整行
                        AsyncImage(
                            model = block.url,
                            contentDescription = "查看图片",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(30.dp),
                        )
                    } else AsyncImage(
                        model = block.url,
                        contentDescription = "查看图片",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            // v0.4.12：原来上限 380dp，竖版截图会被压成约 45% 宽的小图；
                            // 改成约 2/3 屏高，竖图能占满大部分内容宽度
                            .heightIn(
                                max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.68f).dp,
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onImageClick(block.url) },
                    )
                }
            }
        }
        ratings?.let { PostRatingsBlock(it) }
        // 操作按钮放楼层底部右侧，头部只保留「谁 / 何时 / 几楼」
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!post.isOp) {
                TextButton(onClick = onRate) { Text("评分", style = MaterialTheme.typography.labelSmall) }
            }
            TextButton(onClick = onReply) { Text("回复", style = MaterialTheme.typography.labelSmall) }
        }
    }
    }
}
    }

