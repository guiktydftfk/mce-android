package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import cn.mce.starlight.core.SearchHistory

/** v0.4.29：搜索历史条（点击重搜、单条删除、清空） */
@Composable
internal fun SearchHistoryBar(onPick: (String) -> Unit) {
    // v0.4.7：搜索历史支持单条删除 + 清空
    var hist by remember { mutableStateOf(SearchHistory.items()) }
    if (hist.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hist.forEach { h ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    h,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .clickable { onPick(h) }
                        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                )
                // v0.4.13：× 独立成 28dp 触控块并拉开间距，避免点删除时误触搜索
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            SearchHistory.remove(h)
                            hist = SearchHistory.items()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "×",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            "清空",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clickable { SearchHistory.clear() }
                .padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}
