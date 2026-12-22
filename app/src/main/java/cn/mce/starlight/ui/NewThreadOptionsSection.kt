package cn.mce.starlight.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.DiagStats

/** v0.4.27：发帖页可见性/附加选项的纯值对象（状态仍由 NewThreadScreen 持有） */
internal data class NewThreadOptionValues(
    val hiddenReplies: Boolean = false,
    val noticeAuthor: Boolean = true,
    val orderType: Boolean = false,
    val useSign: Boolean = true,
    val disableSmiley: Boolean = false,
    val parseUrlOff: Boolean = false,
    val creditTimes: String = "",
    val creditValue: String = "",
)

/** v0.4.27：发帖页可见性与附加选项折叠区 */
@Composable
internal fun NewThreadOptionsSection(
    values: NewThreadOptionValues,
    onChange: (NewThreadOptionValues) -> Unit,
) {
    var showOptions by remember { mutableStateOf(false) }
    val optionSummary = NewThreadLogic.optionSummary(
        hiddenReplies = values.hiddenReplies,
        noticeAuthor = values.noticeAuthor,
        orderType = values.orderType,
        useSign = values.useSign,
        disableSmiley = values.disableSmiley,
        parseUrlOff = values.parseUrlOff,
        creditTimes = values.creditTimes,
        creditValue = values.creditValue,
    )
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(tween(150))
            .semantics { stateDescription = if (showOptions) "已展开" else "已收起" }
            .clickable {
                showOptions = !showOptions
                DiagStats.recordCompose(if (showOptions) "options_expand" else "options_collapse")
            },
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "可见性与附加选项",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(if (showOptions) "▲" else "▼", color = MaterialTheme.colorScheme.primary)
            }
            if (!showOptions) {
                Text(
                    optionSummary.ifBlank { "默认设置" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    if (showOptions) {
        Column(
            Modifier.fillMaxWidth().animateContentSize(tween(150)),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // v0.4.8：可见性与附加选项（Discuz 阅读权限由论坛设置控制，这里映射可用的可见性开关）
            Text(
                "可见性（阅读权限由论坛控制）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            OptionRow("回帖仅作者可见", values.hiddenReplies) {
                onChange(values.copy(hiddenReplies = it))
            }
            Text(
                "开启后，其他用户看不到本主题的回帖内容",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
            OptionRow("接收回复通知", values.noticeAuthor) {
                onChange(values.copy(noticeAuthor = it))
            }
            Text(
                "有人回复本主题时通过站内提醒通知你",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
            Text(
                "其它选项",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
            OptionRow("回帖倒序排列", values.orderType) {
                onChange(values.copy(orderType = it))
            }
            OptionRow("使用个人签名", values.useSign) {
                onChange(values.copy(useSign = it))
            }
            OptionRow("禁用表情", values.disableSmiley) {
                onChange(values.copy(disableSmiley = it))
            }
            OptionRow("禁用链接识别", values.parseUrlOff) {
                onChange(values.copy(parseUrlOff = it))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("回帖奖励", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(8.dp))
                OutlinedTextField(
                    value = values.creditTimes,
                    onValueChange = { onChange(values.copy(creditTimes = it)) },
                    label = { Text("次数") },
                    singleLine = true,
                    modifier = Modifier.size(width = 90.dp, height = 56.dp),
                )
                Spacer(Modifier.size(6.dp))
                OutlinedTextField(
                    value = values.creditValue,
                    onValueChange = { onChange(values.copy(creditValue = it)) },
                    label = { Text("每次值") },
                    singleLine = true,
                    modifier = Modifier.size(width = 90.dp, height = 56.dp),
                )
            }
        }
    }
}
