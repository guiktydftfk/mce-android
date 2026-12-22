package cn.mce.starlight.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** v0.4.27：发帖页图片九宫格（进度 / 失败重试 / 删除 / 点击大图） */
@Composable
internal fun NewThreadImageGrid(
    images: List<ComposeImage>,
    onPreview: (ComposeImage) -> Unit,
    onRetry: (ComposeImage) -> Unit,
    onDelete: (ComposeImage) -> Unit,
) {
    if (images.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        images.chunked(3).forEach { rowItems ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { item ->
                    Box(
                        Modifier
                            .size(88.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onPreview(item) },
                    ) {
                        if (item.uri != Uri.EMPTY) {
                            AsyncImage(
                                model = item.uri,
                                contentDescription = "已选图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                "已上传",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        if (item.uploading) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (item.progress in 1..99) "${item.progress}%" else "上传中…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        }
                        if (item.failed) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "上传失败",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                    TextButton(onClick = { onRetry(item) }) { Text("重试") }
                                }
                            }
                        }
                        Text(
                            "×",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .background(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { onDelete(item) }
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                if (rowItems.size < 3) {
                    repeat(3 - rowItems.size) { Spacer(Modifier.size(88.dp)) }
                }
            }
        }
        images.lastOrNull { it.failed }?.error?.let { err ->
            Text(
                "图片上传失败：$err",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
