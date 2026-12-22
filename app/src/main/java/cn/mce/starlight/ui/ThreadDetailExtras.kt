package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Attachment
import cn.mce.starlight.data.SpecialKind
import cn.mce.starlight.data.SpecialThread

/** v0.4.26：帖子详情页的附加信息区（特殊帖卡片、非图片附件列表） */
@Composable
internal fun ThreadSpecialCard(
    special: SpecialThread,
    onOpenPage: (String, String) -> Unit,
) {
    val label = when (special.kind) {
        SpecialKind.Activity -> "活动报名"
        SpecialKind.Bounty -> "悬赏帖"
        SpecialKind.Trade -> "交易帖"
    }
    val action = when (special.kind) {
        SpecialKind.Activity -> "在网页中报名"
        SpecialKind.Bounty -> "在网页中查看/回答"
        SpecialKind.Trade -> "在网页中查看交易"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                RoundedCornerShape(12.dp),
            )
            .padding(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        special.lines.forEach { line ->
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        special.actionUrl?.let { url ->
            TextButton(onClick = { onOpenPage(url, label) }) { Text(action) }
        }
    }
}

@Composable
internal fun ThreadAttachmentList(
    attachments: List<Attachment>,
    downloadingUrl: String?,
    onDownload: (Attachment) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            "附件（${attachments.size}）",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        attachments.forEach { att ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = downloadingUrl == null) { onDownload(att) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📎", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        att.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    att.sizeText?.let { size ->
                        Text(
                            size,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    if (downloadingUrl == att.url) "下载中…" else "下载",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(top = 6.dp))
}
