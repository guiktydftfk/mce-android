package cn.mce.starlight.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.mce.starlight.data.Boards

/** v0.4.29：搜索高级筛选面板（作者 / 版块 / 时间 / 排序） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchAdvancedPanel(
    author: String,
    onAuthorChange: (String) -> Unit,
    boardIndex: Int,
    onBoardIndexChange: (Int) -> Unit,
    daysIndex: Int,
    onDaysIndexChange: (Int) -> Unit,
    orderIndex: Int,
    onOrderIndexChange: (Int) -> Unit,
    dayOptions: List<Pair<Int?, String>>,
    orderOptions: List<Pair<String, String>>,
) {
    var boardExpanded by remember { mutableStateOf(false) }
    var daysExpanded by remember { mutableStateOf(false) }
    var orderExpanded by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedTextField(
            value = author,
            onValueChange = onAuthorChange,
            label = { Text("作者（可选）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        ExposedDropdownMenuBox(
            expanded = boardExpanded,
            onExpandedChange = { boardExpanded = !boardExpanded },
        ) {
            OutlinedTextField(
                value = if (boardIndex >= 0) Boards.all[boardIndex].name else "全部版块",
                onValueChange = {},
                readOnly = true,
                label = { Text("版块") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = boardExpanded)
                },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = boardExpanded,
                onDismissRequest = { boardExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("全部版块") },
                    onClick = { onBoardIndexChange(-1); boardExpanded = false },
                )
                Boards.all.forEachIndexed { index, board ->
                    DropdownMenuItem(
                        text = { Text(board.name) },
                        onClick = { onBoardIndexChange(index); boardExpanded = false },
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(
                expanded = daysExpanded,
                onExpandedChange = { daysExpanded = !daysExpanded },
                modifier = Modifier.weight(1f),
            ) {
                OutlinedTextField(
                    value = dayOptions[daysIndex].second,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("时间") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = daysExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = daysExpanded,
                    onDismissRequest = { daysExpanded = false },
                ) {
                    dayOptions.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = { Text(option.second) },
                            onClick = { onDaysIndexChange(index); daysExpanded = false },
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = orderExpanded,
                onExpandedChange = { orderExpanded = !orderExpanded },
                modifier = Modifier.weight(1f),
            ) {
                OutlinedTextField(
                    value = orderOptions[orderIndex].second,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("排序") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = orderExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = orderExpanded,
                    onDismissRequest = { orderExpanded = false },
                ) {
                    orderOptions.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = { Text(option.second) },
                            onClick = { onOrderIndexChange(index); orderExpanded = false },
                        )
                    }
                }
            }
        }
    }
}
