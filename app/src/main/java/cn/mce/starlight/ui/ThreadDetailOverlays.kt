package cn.mce.starlight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.Post
import cn.mce.starlight.data.ThreadRatings

/** v0.4.26：需要密码才能查看的帖子输入框 */
@Composable
internal fun ThreadPasswordDialog(
    input: String,
    busy: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("该帖子需要密码") },
        text = {
            Column {
                Text("请输入帖子密码后查看内容")
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    singleLine = true,
                    label = { Text("帖子密码") },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && input.isNotBlank(),
                onClick = onSubmit,
            ) { Text(if (busy) "提交中" else "确定") }
        },
        dismissButton = null,
    )
}

/** v0.4.26：帖子目录弹窗 */
@Composable
internal fun ThreadTocDialog(
    posts: List<Post>,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("帖子目录（${posts.size} 楼）") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(posts.size, key = { i -> posts[i].pid }) { i ->
                    val post = posts[i]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onJump(i) }
                            .padding(vertical = 6.dp),
                    ) {
                        Text(
                            "${post.floorLabel ?: "楼主"} · ${post.author}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            post.contentText.replace("\n", " ").take(48),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

/** v0.4.26：@ 提及弹窗（本页楼层作者 + 最近私信联系人） */
@Composable
internal fun ThreadMentionDialog(
    authors: List<Post>,
    recent: List<PersonalClient.PmItem>,
    onPickAuthor: (Post) -> Unit,
    onPickRecentName: (String) -> Unit,
    onAtOnly: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择要 @ 的人") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (authors.isEmpty()) {
                    Text("本页还没有可 @ 的楼层作者", style = MaterialTheme.typography.bodySmall)
                }
                authors.forEach { post ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPickAuthor(post) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = post.author,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = post.floorLabel.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // v0.4.13：最近私信联系人（联系人面板不再只在本页作者里选）
                if (recent.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text(
                        "最近联系人",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    recent.forEach { pm ->
                        val name = pmPeerName(pm.title)
                        if (name.isNotBlank()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onPickRecentName(name) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAtOnly) { Text("只输入 @") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** v0.4.26：打赏/评分明细弹窗 */
@Composable
internal fun ThreadRewardListDialog(
    ratings: ThreadRatings?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打赏/评分明细") },
        text = {
            val entries = ratings?.entries.orEmpty()
            if (entries.isEmpty()) {
                Text("暂无明细")
            } else {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    entries.forEach { e ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyMedium)
                                e.reason?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                e.amount,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

/** v0.4.13：从私信会话标题里取对方名字（与发帖页 @ 面板一致） */
private fun pmPeerName(title: String): String {
    val t = title.trim()
    return when {
        t.startsWith("我对 ") && t.endsWith(" 说") -> t.removePrefix("我对 ").removeSuffix(" 说").trim()
        t.endsWith(" 对我说") -> t.removeSuffix(" 对我说").trim()
        else -> t
    }
}
