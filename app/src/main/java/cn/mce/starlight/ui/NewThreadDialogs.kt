package cn.mce.starlight.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.Draft
import cn.mce.starlight.data.PersonalClient

/** v0.4.27：发现未完成草稿时的二选一弹窗 */
@Composable
internal fun NewThreadRestoreDraftDialog(
    draft: Draft,
    onContinue: () -> Unit,
    onNewBlank: () -> Unit,
    onDismiss: () -> Unit,
) {
    val preview = draft.title.trim().ifBlank { draft.content.trim() }.replace('\n', ' ').take(40)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现未完成的草稿") },
        text = {
            Text("「$preview」\n要继续编辑这份草稿，还是新建一篇空白帖子？")
        },
        confirmButton = {
            TextButton(onClick = onContinue) { Text("继续编辑") }
        },
        dismissButton = {
            TextButton(onClick = onNewBlank) { Text("新建空白") }
        },
    )
}

/** v0.4.27：插入视频地址弹窗 */
@Composable
internal fun NewThreadVideoDialog(
    videoUrl: String,
    onVideoUrlChange: (String) -> Unit,
    onInsert: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("插入视频") },
        text = {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Text(
                    "填入视频页面地址（B 站 / 腾讯视频 / 优酷等），发布后由论坛播放器解析。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = onVideoUrlChange,
                    label = { Text("视频地址") },
                    placeholder = { Text("https://www.bilibili.com/video/BV…") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onInsert(videoUrl.trim()) }) { Text("插入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** v0.4.27：删除图片二次确认 */
@Composable
internal fun NewThreadDeleteImageDialog(
    item: ComposeImage,
    onDelete: (ComposeImage) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除图片") },
        text = {
            Text(
                if (item.aid != null) "删除后会把正文里对应的图片标记一起去掉。"
                else "移除这张上传失败的图片。",
            )
        },
        confirmButton = {
            TextButton(onClick = { onDelete(item) }) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** v0.4.27：退出编辑页前的存草稿确认 */
@Composable
internal fun NewThreadExitConfirmDialog(
    onSaveDraftAndExit: () -> Unit,
    onExitWithoutSaving: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("要存入草稿箱吗？") },
        text = { Text("退出后未发布的标题、正文和图片会丢失。可以先存到草稿箱，之后在「抽屉 → 草稿箱」里继续编辑。") },
        confirmButton = {
            TextButton(onClick = onSaveDraftAndExit) { Text("存草稿并退出") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onExitWithoutSaving) {
                    Text("直接退出", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

/** v0.4.27：发帖页“提醒谁看”/@ 联系人弹窗 */
@Composable
internal fun NewThreadMentionDialog(
    contacts: List<PersonalClient.PmItem>,
    loading: Boolean,
    onPickName: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("提醒谁看") },
        text = {
            when {
                loading -> Text("正在加载最近联系人…", style = MaterialTheme.typography.bodySmall)
                contacts.isEmpty() ->
                    Text("没有最近私信联系人，可直接在正文里输入 @用户名", style = MaterialTheme.typography.bodySmall)
                else -> Column(
                    Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    contacts.forEach { pm ->
                        val name = pmPeerName(pm.title)
                        if (name.isNotBlank()) {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPickName(name) }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

/** 从私信会话标题里取对方名字（"我对 X 说" / "X 对我说"） */
private fun pmPeerName(title: String): String {
    val t = title.trim()
    return when {
        t.startsWith("我对 ") && t.endsWith(" 说") -> t.removePrefix("我对 ").removeSuffix(" 说").trim()
        t.endsWith(" 对我说") -> t.removeSuffix(" 对我说").trim()
        else -> t
    }
}
