package cn.mce.starlight.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import cn.mce.starlight.core.MessageCenter
import cn.mce.starlight.core.runCatchingCancellable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.PersonalClient
import cn.mce.starlight.data.ThreadSummary
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/** 我的主题：草稿与已发布主题分组展示（v0.3.7） */
@Composable
fun MyThreadsScreen(
    onMenu: () -> Unit,
    onOpenDraftBox: () -> Unit = {},
    onOpenDraft: (Long) -> Unit = {},
    onOpenThread: (Int, String) -> Unit,
    reloadKey: Int = 0,
) {
    Box(Modifier.fillMaxSize()) {
        PagedThreadList(
            resetKey = reloadKey,
            // v0.4.7：记住「我的主题」滚动位置
            listStateKey = "my_threads",
            // v0.4.11：复用已加载分页，打开主题再回来不丢位置
            stateCacheKey = "my_threads_$reloadKey",
            topPadding = topPadding() + 64.dp,
            horizontalPadding = 14.dp,
            showDivider = true,
            emptyText = "还没有发过主题",
            loader = { page -> PersonalClient.loadMyThreads(page) },
            onOpenThread = { thread -> onOpenThread(thread.id, thread.title) },
            header = {
                // v0.3.7：草稿与已发布分区展示，草稿始终有独立分组标题（空草稿也显示 0）
                val drafts = cn.mce.starlight.core.DraftStore.drafts
                SectionHeader(
                    title = "草稿",
                    count = drafts.size,
                    hint = if (drafts.isEmpty()) "未发布 · 仅存本机" else "未发布 · 仅存本机",
                )
                if (drafts.isEmpty()) {
                    Text(
                        "还没有草稿。在发帖页点「存草稿」会保存到本机。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                } else {
                    drafts.take(3).forEach { draft ->
                        DraftListItem(
                            draft = draft,
                            onOpen = { onOpenDraft(draft.id) },
                            compact = true,
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDraftBox() }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (drafts.size > 3) "查看全部 ${drafts.size} 份草稿" else "打开草稿箱",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.weight(1f))
                        Text("›", color = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SectionHeader(title = "已发布主题", hint = "来自论坛")
            },
        )
        ImmersiveTopBar(title = "我的主题", modifier = Modifier.align(Alignment.TopStart), onMenu = onMenu)
    }
}
