package cn.mce.starlight.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.runCatchingCancellable
import cn.mce.starlight.data.Boards
import cn.mce.starlight.data.ContentBlock
import cn.mce.starlight.data.Net
import cn.mce.starlight.data.ThreadDetail
import kotlinx.coroutines.launch

/** v0.4.26：帖子分享面板（文案 / 分享卡片 / 复制卡片图片 / 文字分享） */
@Composable
internal fun ThreadShareDialog(
    tid: Int,
    title: String,
    detail: ThreadDetail?,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageUrl = Net.BASE + "/forum.php?mod=viewthread&tid=" + tid
    val cardAuthor = detail?.posts?.firstOrNull()?.author ?: ""
    val cardBoard = detail?.fid?.let { fid ->
        Boards.all.firstOrNull { it.fid == fid }?.name
    } ?: ""
    val shareText = buildString {
        append(title)
        append("\n作者：").append(cardAuthor)
        if (cardBoard.isNotBlank()) append("\n来源：MCE 星光班 · ").append(cardBoard)
        append("\n").append(pageUrl)
    }
    val coverUrl = detail?.posts.orEmpty()
        .flatMap { p -> p.blocks.filterIsInstance<ContentBlock.Image>() }
        .firstOrNull()?.url

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分享帖子") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    shareText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatchingCancellable {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("帖子分享", shareText))
                }
                onDismiss()
                onToast("分享文案已复制")
            }) { Text("复制文案") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onDismiss()
                    // v0.4.7：带帖子首图的分享卡片（异步加载封面）
                    scope.launch {
                        val uri = runCatchingCancellable {
                            ShareCard.createWithCover(ctx, tid, title, cardAuthor, cardBoard, coverUrl)
                        }.getOrNull()
                        val send = if (uri != null) Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TEXT, shareText)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        } else Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatchingCancellable { ctx.startActivity(Intent.createChooser(send, "分享帖子")) }
                    }
                }) { Text("分享卡片") }
                TextButton(onClick = {
                    onDismiss()
                    // v0.4.7：复制卡片图片到剪贴板（部分应用可直接粘贴图片）
                    scope.launch {
                        val uri = runCatchingCancellable {
                            ShareCard.createWithCover(ctx, tid, title, cardAuthor, cardBoard, coverUrl)
                        }.getOrNull()
                        if (uri != null) {
                            runCatchingCancellable {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newUri(ctx.contentResolver, "帖子分享卡片", uri))
                            }
                            onToast("卡片图片已复制")
                        } else {
                            onToast("卡片生成失败")
                        }
                    }
                }) { Text("复制图片") }
                TextButton(onClick = {
                    onDismiss()
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    runCatchingCancellable { ctx.startActivity(Intent.createChooser(send, "分享帖子")) }
                }) { Text("文字分享") }
            }
        },
    )
}
