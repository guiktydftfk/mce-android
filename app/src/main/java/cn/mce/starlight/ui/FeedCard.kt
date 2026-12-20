package cn.mce.starlight.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.R
import cn.mce.starlight.core.SettingsStore
import cn.mce.starlight.data.ThreadSummary
import coil.compose.AsyncImage

/**
 * 信息流卡片（首页与各板块列表共用）。
 * 结构：头像 + 作者 + 分类标签 + 时间 / 标题 / 摘要 / 大图 / 回复数 + 版块
 * 注意：不使用卡片底色，只在内容间留白（视觉分层靠间距与图片）。
 */
/** v0.4.6：卡片 meta 只显示时间；回复/阅读统一放到底部一行（v0.4.12） */
private fun metaLabel(thread: ThreadSummary): String {
    val raw = thread.metaText ?: ""
    return raw
        .replace(Regex("""\d+\s*回复"""), "")
        .replace(Regex("""\d+\s*阅读"""), "")
        .replace(Regex("""\s*/\s*$"""), "")
        .replace(Regex("""/\s*/"""), "/")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trimEnd('/')
        .trim()
}
@Composable
fun FeedCard(
    thread: ThreadSummary,
    modifier: Modifier = Modifier,
    showBoard: Boolean = true,
    /**
     * 缩略图 URL（v0.3.7 起由列表层统一管理：滚动停止后再批量抓取，命中后写入列表级 map）。
     * null = 还没抓过；"" = 抓过但该帖没有图。
     */
    thumbUrl: String? = null,
    onThumbLoaded: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    // v0.4.13：按压反馈（轻微缩小）
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(120),
        label = "feedCardPress",
    )
    // v0.4.1：与帖子详情一致的卡片化（圆角 + 浅底色 + 卡片间距），不再靠纯留白分层
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .iosGlass(16),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClickLabel = "打开帖子",
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                val avatar = thread.avatarUrl
                if (!avatar.isNullOrBlank()) {
                    AsyncImage(model = avatar, contentDescription = "作者头像", modifier = Modifier.fillMaxSize())
                }
            }
            Text(thread.author ?: "匿名", style = MaterialTheme.typography.labelMedium)
            // v0.4.12：分类标签与底部分板块 tag 重复时只保留底部的
            thread.typeLabel?.takeIf { it != thread.forumName }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                metaLabel(thread),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = cn.mce.starlight.core.HtmlText.decode(thread.title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        thread.summary?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 缩略图：URL 由列表层在滚动停止后统一抓取（见 PagedThreadList），这里只负责渲染。
        // v0.3.9 低数据流量模式：开启后整卡不渲染配图（列表层同时不再抓取缩略图）。
        if (!SettingsStore.lowDataMode && !thumbUrl.isNullOrBlank()) {
            // v0.4.4：请求对象只在 URL 变化时重建（旧实现每次重组都 new 一个 ImageRequest）
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val thumbRequest = androidx.compose.runtime.remember(thumbUrl, ctx) {
                coil.request.ImageRequest.Builder(ctx)
                    .data(thumbUrl)
                    .size(720)
                    .crossfade(false)
                    .memoryCacheKey(thumbUrl)
                    .build()
            }
            // v0.4.9：首屏图片门控需要知道缩略图何时加载完成
            var reported by androidx.compose.runtime.remember(thumbUrl) {
                androidx.compose.runtime.mutableStateOf(false)
            }
            AsyncImage(
                model = thumbRequest,
                contentDescription = "帖子配图",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(10.dp)),
                onState = { st ->
                    if (!reported && st is coil.compose.AsyncImagePainter.State.Success) {
                        reported = true
                        onThumbLoaded?.invoke()
                    }
                },
            )
        }
        // v0.4.12：footer 统一「回复 N · 阅读 N」（无数据显 -），避免卡片间忽有忽无、层次跳动
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_comment),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                thread.replies?.let { "回复 $it" } ?: "回复 -",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(R.drawable.ic_eye),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                thread.views?.takeIf { it > 0 }?.let { "阅读 $it" } ?: "阅读 -",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (showBoard) {
                thread.forumName?.let {
                    Text(
                        "#$it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
    }
}

/** 列表分割用细线（可选） */
@Composable
fun CardDivider() {
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth(0.92f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}
