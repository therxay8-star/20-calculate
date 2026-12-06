package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Difficulty
import com.example.model.MASTER_THRESHOLD
import com.example.model.MathProblemGenerator
import com.example.model.StudentProfile
import com.example.model.WrongQuestion
import com.example.ui.theme.ChalkGoldDeep
import com.example.ui.theme.ChalkGoldSoft
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.ChalkboardGreen
import com.example.ui.theme.CoralDeep
import com.example.ui.theme.CoralWrong
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MintCorrect
import com.example.ui.theme.MintDeep
import com.example.ui.theme.MintSoft
import com.example.ui.theme.PaperBg
import com.example.ui.theme.PaperLine
import com.example.ui.theme.PaperSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class WrongOpFilter(val label: String) {
    ALL("全部"),
    ADD("加法 +"),
    SUB("减法 −")
}

@Composable
fun WrongBookScreen(
    activeStudent: StudentProfile?,
    wrongItems: List<WrongQuestion>,
    onStartPractice: (List<WrongQuestion>, Difficulty) -> Unit,
    onDeleteItems: (List<String>) -> Unit,
    onClearAll: () -> Unit
) {
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var opFilter by remember { mutableStateOf(WrongOpFilter.ALL) }
    var sortByWrongCount by remember { mutableStateOf(true) }
    var showSmartDialog by remember { mutableStateOf(false) }
    var pendingPracticeQueue by remember { mutableStateOf<List<WrongQuestion>?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    val displayedItems = remember(wrongItems, opFilter, sortByWrongCount) {
        val filtered = when (opFilter) {
            WrongOpFilter.ALL -> wrongItems
            WrongOpFilter.ADD -> wrongItems.filter { it.opSym == "+" }
            WrongOpFilter.SUB -> wrongItems.filter { it.opSym != "+" }
        }
        if (sortByWrongCount) {
            filtered.sortedWith(
                compareByDescending<WrongQuestion> { it.wrongCount }.thenByDescending { it.lastWrongTs }
            )
        } else {
            filtered.sortedByDescending { it.lastWrongTs }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "错题本",
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary
                    )
                    Text(
                        text = "${activeStudent?.name ?: "默认学员"} · 复习答对 ${MASTER_THRESHOLD} 次自动掌握毕业",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                }

                if (wrongItems.isNotEmpty()) {
                    Surface(
                        color = if (selectMode) ChalkboardGreen else PaperSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.2.dp, PaperLine, RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                selectMode = !selectMode
                                selectedIds = emptySet()
                            }
                            .testTag("wb_select_toggle")
                    ) {
                        Text(
                            text = if (selectMode) "取消" else "多选",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectMode) ChalkWhite else ChalkboardGreen,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (wrongItems.isEmpty()) {
                Surface(
                    color = PaperSurface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, PaperLine, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 52.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MintCorrect,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "错题本干干净净！",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "继续保持！挑战中答错或超时的题目会自动收录到这里，支持智能选题和分批专项巩固。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // Filter & Sort Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WrongOpFilter.entries.forEach { f ->
                            val active = opFilter == f
                            Surface(
                                color = if (active) ChalkboardGreen else PaperSurface,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .border(1.dp, if (active) ChalkboardGreen else PaperLine, RoundedCornerShape(999.dp))
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { opFilter = f }
                            ) {
                                Text(
                                    text = f.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ChalkWhite else InkSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, PaperLine, RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { sortByWrongCount = !sortByWrongCount }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "切换排序",
                                tint = InkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (sortByWrongCount) "错次优先" else "最近优先",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前显示 ${displayedItems.size} / ${wrongItems.size} 道待巩固错题",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    if (selectMode && displayedItems.isNotEmpty()) {
                        val allSelected = displayedItems.all { it.id in selectedIds }
                        TextButton(
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else displayedItems.map { it.id }.toSet()
                            }
                        ) {
                            Text(
                                text = if (allSelected) "取消全选" else "全选当前",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChalkboardGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(displayedItems, key = { it.id }) { item ->
                        val isSelected = item.id in selectedIds
                        val dateText = remember(item.lastWrongTs) {
                            dateFormatter.format(Date(item.lastWrongTs))
                        }
                        val mentalHint = remember(item.id) {
                            MathProblemGenerator.mentalMathHint(item.toMathProblem())
                        }

                        Surface(
                            color = if (isSelected) MintSoft else PaperSurface,
                            shape = RoundedCornerShape(15.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 1.6.dp else 1.dp,
                                    color = if (isSelected) MintCorrect else PaperLine,
                                    shape = RoundedCornerShape(15.dp)
                                )
                                .clip(RoundedCornerShape(15.dp))
                                .clickable {
                                    if (selectMode) {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    } else {
                                        pendingPracticeQueue = listOf(item)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (selectMode) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) MintCorrect else PaperSurface)
                                            .border(
                                                1.8.dp,
                                                if (isSelected) MintCorrect else PaperLine,
                                                RoundedCornerShape(6.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "已选",
                                                tint = PaperSurface,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${item.a} ${item.opSym} ${item.b} = ?",
                                            fontFamily = FredokaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "(答案 ${item.answer})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = InkSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "答错 ${item.wrongCount} 次 · $dateText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary
                                        )
                                        // 3-dot mastery progress
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            repeat(MASTER_THRESHOLD) { step ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (step < item.correctStreak.toInt()) MintCorrect else PaperLine
                                                        )
                                                )
                                            }
                                            Text(
                                                text = "${item.correctStreak}/$MASTER_THRESHOLD",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (item.correctStreak > 0) MintDeep else InkSecondary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        color = ChalkGoldSoft,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lightbulb,
                                                contentDescription = null,
                                                tint = ChalkGoldDeep,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = mentalHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = InkPrimary
                                            )
                                        }
                                    }
                                }

                                if (!selectMode) {
                                    IconButton(
                                        onClick = { onDeleteItems(listOf(item.id)) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除错题",
                                            tint = CoralDeep
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                // Bottom sticky action bar
                Surface(
                    color = PaperBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {
                    if (!selectMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showSmartDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChalkboardGreen,
                                    contentColor = ChalkWhite
                                ),
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(50.dp)
                                    .testTag("wb_smart_pick_button")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("智能选题复习", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .height(50.dp)
                                    .testTag("wb_clear_all_button")
                            ) {
                                Text("清空", color = CoralDeep, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "已选 ${selectedIds.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkSecondary
                            )
                            OutlinedButton(
                                onClick = { showDeleteSelectedDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("删除所选", color = if (selectedIds.isNotEmpty()) CoralDeep else InkSecondary)
                            }
                            Button(
                                onClick = {
                                    val queue = wrongItems.filter { it.id in selectedIds }
                                    if (queue.isNotEmpty()) pendingPracticeQueue = queue
                                },
                                enabled = selectedIds.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChalkboardGreen,
                                    contentColor = ChalkWhite
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("开始练习", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSmartDialog) {
        SmartPickDialog(
            maxCount = wrongItems.size,
            onDismiss = { showSmartDialog = false },
            onConfirm = { count ->
                showSmartDialog = false
                val prioritized = wrongItems.sortedWith(
                    compareByDescending<WrongQuestion> { it.wrongCount }
                        .thenByDescending { it.lastWrongTs }
                ).take(count)
                pendingPracticeQueue = prioritized
            }
        )
    }

    pendingPracticeQueue?.let { queue ->
        WrongBookDifficultyDialog(
            questionCount = queue.size,
            onDismiss = { pendingPracticeQueue = null },
            onStart = { diff ->
                pendingPracticeQueue = null
                selectMode = false
                selectedIds = emptySet()
                onStartPractice(queue, diff)
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空整本错题本？") },
            text = { Text("确定要清空当前学员的全部 ${wrongItems.size} 道错题吗？此操作无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    }
                ) {
                    Text("确定清空", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            }
        )
    }

    if (showDeleteSelectedDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = { Text("删除所选错题？") },
            text = { Text("确定要删除已选中的 ${selectedIds.size} 道错题吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toRemove = selectedIds.toList()
                        showDeleteSelectedDialog = false
                        selectMode = false
                        selectedIds = emptySet()
                        onDeleteItems(toRemove)
                    }
                ) {
                    Text("删除", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SmartPickDialog(
    maxCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var countText by remember { mutableStateOf(minOf(10, maxCount).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🎯 智能选题复习") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "系统将优先挑选答错次数最多、最近最易错的题目进行强化训练。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = countText,
                    onValueChange = { raw -> countText = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("重做题数（共 $maxCount 道可选）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = countText.toIntOrNull()?.coerceIn(1, maxCount) ?: minOf(10, maxCount)
                    onConfirm(parsed)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ChalkboardGreen)
            ) {
                Text("下一步")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun WrongBookDifficultyDialog(
    questionCount: Int,
    onDismiss: () -> Unit,
    onStart: (Difficulty) -> Unit
) {
    var chosenDiff by remember { mutableStateOf(Difficulty.LOW) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择复习难度") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "即将强化复习 $questionCount 道错题",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
                DifficultySegmentedControl(
                    selected = chosenDiff,
                    onSelect = { chosenDiff = it },
                    lightStyle = true
                )
                Text(
                    text = chosenDiff.hintText,
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onStart(chosenDiff) },
                colors = ButtonDefaults.buttonColors(containerColor = ChalkboardGreen)
            ) {
                Text("开始练习")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
