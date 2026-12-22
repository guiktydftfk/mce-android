package cn.mce.starlight.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ThreadRatings

/** v0.4.26：帖子详情楼层列表（帖子详情可复用的 LazyListScope 片段） */
internal fun LazyListScope.threadPostItems(
    posts: List<Post>,
    replyCount: Int,
    postRatings: Map<Int, ThreadRatings> = emptyMap(),
    onReply: (Post) -> Unit,
    onOpenUser: (Post) -> Unit,
    onImageClick: (String) -> Unit,
    onOpenActions: (Post) -> Unit,
    onRate: (Post) -> Unit,
) {
    itemsIndexed(posts, key = { _, post -> post.pid }) { idx, post ->
        PostItem(
            post = post,
            showReplyHeader = !post.isOp && idx > 0 && posts[idx - 1].isOp,
            replyCount = replyCount,
            onReply = { onReply(post) },
            onOpenUser = { onOpenUser(post) },
            onImageClick = onImageClick,
            onLongPress = { onOpenActions(post) },
            // v0.4.12：显式「更多」入口（旧版只靠长按，发现不了）
            onMore = { onOpenActions(post) },
            onRate = { onRate(post) },
            ratings = postRatings[post.pid],
        )
        HorizontalDivider(
            Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}
