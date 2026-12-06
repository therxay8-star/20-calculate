package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChallengeRecord
import com.example.model.Difficulty
import com.example.model.StudentProfile
import com.example.ui.theme.ChalkGold
import com.example.ui.theme.ChalkGoldDeep
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.ChalkboardGreen
import com.example.ui.theme.CoralDeep
import com.example.ui.theme.CoralWrong
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MintCorrect
import com.example.ui.theme.MintDeep
import com.example.ui.theme.PaperBg
import com.example.ui.theme.PaperLine
import com.example.ui.theme.PaperSurface

@Composable
fun StatsScreen(
    isSignedIn: Boolean,
    activeStudent: StudentProfile?,
    records: List<ChallengeRecord>,
    onClearRecords: () -> Unit,
    onReportCopied: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showClearDialog by remember { mutableStateOf(false) }

    val totalGames = records.size
    val totalCorrect = remember(records) { records.sumOf { it.correctCount } }
    val totalWrong = remember(records) { records.sumOf { it.wrongCount } }
    val totalQ = totalCorrect + totalWrong
    val overallAcc = if (totalQ > 0) ((totalCorrect * 100.0) / totalQ).toInt() else 0
    val bestScore = remember(records) { records.maxOfOrNull { it.score } ?: 0L }
    val bestCombo = remember(records) { records.maxOfOrNull { it.maxCombo } ?: 0L }
    val avgTimeSec = remember(records) {
        val valid = records.filter { it.avgTimeMs > 0L }
        if (valid.isEmpty()) 0.0 else valid.map { it.avgTimeMs }.average() / 1000.0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "我的成绩",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = "当前学员：${activeStudent?.name ?: "默认学员"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                    if (records.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    val studentName = activeStudent?.name ?: "默认学员"
                                    val studentGrade = activeStudent?.grade.orEmpty()
                                    val report = buildString {
                                        appendLine("【口算速算20 成绩单】")
                                        appendLine("学员：$studentName${if (studentGrade.isNotBlank()) "（$studentGrade）" else ""}")
                                        appendLine("累计挑战：$totalGames 场 · 共 $totalQ 题")
                                        appendLine("总体正确率：$overallAcc% · 最高分：$bestScore 分")
                                        appendLine("最佳连击：$bestCombo 题 · 平均用时：${if (avgTimeSec > 0.0) String.format("%.1fs/题", avgTimeSec) else "--"}")
                                    }.trim()
                                    clipboard.setText(AnnotatedString(report))
                                    onReportCopied("成绩单已复制到剪贴板，可直接粘贴发送给家长或老师")
                                },
                                modifier = Modifier.testTag("stats_copy_report_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "复制成绩单",
                                    tint = ChalkboardGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("复制报告", color = ChalkboardGreen, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { showClearDialog = true },
                                modifier = Modifier.testTag("stats_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "清除成绩",
                                    tint = CoralDeep,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("清空", color = CoralDeep, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (records.isEmpty()) {
                item {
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
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QueryStats,
                                contentDescription = null,
                                tint = InkSecondary.copy(alpha = 0.45f),
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "还没有挑战记录",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "完成一场 20 以内口算挑战，这里会为你绘制正确率分布与近期分数趋势图。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // Dark Chalkboard KPI Summary
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        SummaryDarkBox("总场次", "$totalGames", Modifier.weight(1f))
                        SummaryDarkBox("总体正确率", "$overallAcc%", Modifier.weight(1f))
                        SummaryDarkBox("最高分", "$bestScore", Modifier.weight(1f))
                    }
                }

                // Secondary metrics strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Surface(
                            color = PaperSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.2.dp, PaperLine, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("最佳连击", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                Text(
                                    text = "$bestCombo 题",
                                    fontFamily = FredokaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = ChalkGoldDeep
                                )
                            }
                        }
                        Surface(
                            color = PaperSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.2.dp, PaperLine, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("平均用时", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                Text(
                                    text = if (avgTimeSec > 0.0) String.format("%.1fs", avgTimeSec) else "--",
                                    fontFamily = FredokaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = InkPrimary
                                )
                            }
                        }
                    }
                }

                // Donut Chart Card
                item {
                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, PaperLine, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "整体答题分布",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(22.dp)
                            ) {
                                val correctSweep = if (totalQ > 0) (totalCorrect.toFloat() / totalQ.toFloat()) * 360f else 0f
                                Box(
                                    modifier = Modifier.size(116.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stroke = 18.dp.toPx()
                                        drawArc(
                                            color = CoralWrong,
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = stroke)
                                        )
                                        drawArc(
                                            color = MintCorrect,
                                            startAngle = -90f,
                                            sweepAngle = correctSweep,
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "$overallAcc%",
                                            fontFamily = FredokaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 22.sp,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "正确率",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    LegendRow(color = MintCorrect, label = "累计答对", value = "$totalCorrect 题")
                                    LegendRow(color = CoralWrong, label = "累计答错", value = "$totalWrong 题")
                                    LegendRow(color = ChalkboardGreen, label = "总答题量", value = "$totalQ 题")
                                }
                            }
                        }
                    }
                }

                // Trend Bar Chart Card (last 10 games chronological)
                item {
                    val recent = remember(records) { records.take(10).reversed() }
                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, PaperLine, RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "近期成绩趋势",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = "最近 ${recent.size} 场",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            ScoreTrendBarChart(recent = recent)
                        }
                    }
                }

                // Difficulty Breakdown Card
                item {
                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, PaperLine, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "各难度掌握度",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Difficulty.entries.forEach { diff ->
                                val diffRecords = records.filter { it.difficulty == diff.id }
                                val avgScore = if (diffRecords.isEmpty()) 0 else diffRecords.map { it.score }.average().toInt()
                                val barColor = when {
                                    diffRecords.isEmpty() -> PaperLine
                                    avgScore >= 90 -> MintCorrect
                                    avgScore >= 60 -> ChalkGold
                                    else -> CoralWrong
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${diff.label}（${diffRecords.size} 场）",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = if (diffRecords.isEmpty()) "暂无记录" else "均分 $avgScore 分",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = InkSecondary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (avgScore / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(99.dp)),
                                        color = barColor,
                                        trackColor = PaperLine
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = ChalkGoldDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "历史挑战记录",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                }

                items(records.take(40), key = { it.id }) { rec ->
                    val diff = Difficulty.fromId(rec.difficulty)
                    val scoreColor = when {
                        rec.score >= 90 -> MintDeep
                        rec.score >= 60 -> ChalkGoldDeep
                        else -> CoralDeep
                    }
                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(15.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, PaperLine, RoundedCornerShape(15.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.dateLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = buildString {
                                        append(diff.label)
                                        append(" · 正确率 ")
                                        append(rec.accuracy)
                                        append("%")
                                        if (rec.maxCombo >= 3) append(" · ${rec.maxCombo}连击")
                                        if (rec.avgTimeMs > 0) append(String.format(" · %.1fs/题", rec.avgTimeMs / 1000.0))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            Text(
                                text = "${rec.score}",
                                fontFamily = FredokaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = scoreColor
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空历史成绩？") },
            text = {
                Text(
                    if (isSignedIn) {
                        "确定要清除「${activeStudent?.name ?: "当前学员"}」的全部挑战成绩吗？云端对应成绩也会一并清除。"
                    } else {
                        "确定要清除「${activeStudent?.name ?: "当前学员"}」的全部本地挑战成绩吗？此操作无法撤销。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearRecords()
                    }
                ) {
                    Text("确定清除", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SummaryDarkBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = ChalkboardGreen,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                color = ChalkGold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ChalkWhite.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        Text(
            text = value,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = InkPrimary
        )
    }
}

@Composable
private fun ScoreTrendBarChart(recent: List<ChallengeRecord>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            recent.forEachIndexed { idx, rec ->
                val barColor = when {
                    rec.score >= 90 -> MintCorrect
                    rec.score >= 60 -> ChalkGold
                    else -> CoralWrong
                }
                val fraction = (rec.score.toFloat() / 100f).coerceIn(0.06f, 1f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${rec.score}",
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = InkPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Canvas(
                        modifier = Modifier
                            .width(20.dp)
                            .height(84.dp)
                    ) {
                        val barH = size.height * fraction
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(0f, size.height - barH),
                            size = Size(size.width, barH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "#${idx + 1}",
                        fontFamily = FredokaFontFamily,
                        fontSize = 10.sp,
                        color = InkSecondary
                    )
                }
            }
        }
    }
}
