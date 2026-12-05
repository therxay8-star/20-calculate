package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.GameMode
import com.example.ui.theme.ChalkGold
import com.example.ui.theme.ChalkGoldDeep
import com.example.ui.theme.ChalkGoldSoft
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.ChalkboardDeep
import com.example.ui.theme.ChalkboardGreen
import com.example.ui.theme.CoralDeep
import com.example.ui.theme.CoralSoft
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
import com.example.viewmodel.AnswerFeedback
import com.example.viewmodel.GameUiState

@Composable
fun GameScreen(
    gameState: GameUiState,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    onTogglePause: () -> Unit,
    onAbandon: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showExitConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (!gameState.isPaused) onTogglePause()
        showExitConfirm = true
    }

    val timerFraction = gameState.timerFraction
    val ringColor by animateColorAsState(
        targetValue = when {
            timerFraction > 0.5f -> MintCorrect
            timerFraction > 0.22f -> ChalkGold
            else -> CoralWrong
        },
        animationSpec = tween(200),
        label = "ringColor"
    )
    val cardBgColor by animateColorAsState(
        targetValue = when (gameState.feedback) {
            AnswerFeedback.CORRECT -> MintCorrect
            AnswerFeedback.WRONG, AnswerFeedback.TIMEOUT -> CoralWrong
            AnswerFeedback.NONE -> ChalkboardGreen
        },
        animationSpec = tween(180),
        label = "eqCardBg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top HUD
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!gameState.isPaused) onTogglePause()
                            showExitConfirm = true
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(PaperSurface)
                            .border(1.dp, PaperLine, RoundedCornerShape(13.dp))
                            .testTag("game_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "退出挑战",
                            tint = InkPrimary
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "第 ${(gameState.currentIndex + 1).coerceAtMost(gameState.totalQuestions)} / ${gameState.totalQuestions} 题",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkSecondary
                            )
                            Text(
                                text = gameState.difficulty.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = InkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { gameState.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = MintCorrect,
                            trackColor = PaperLine
                        )
                    }

                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(PaperSurface)
                            .border(1.dp, PaperLine, RoundedCornerShape(13.dp))
                            .testTag("game_pause_button")
                    ) {
                        Icon(
                            imageVector = if (gameState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.cd_pause),
                            tint = InkPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = ChalkboardGreen,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "✓ ${gameState.correctCount}   ✗ ${gameState.wrongCount}",
                            fontFamily = FredokaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = ChalkWhite,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    if (gameState.combo >= 2) {
                        Surface(
                            color = ChalkGoldSoft,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, ChalkGold, RoundedCornerShape(999.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = ChalkGoldDeep,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${gameState.combo} 连击",
                                    fontFamily = FredokaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = ChalkGoldDeep
                                )
                            }
                        }
                    } else if (gameState.graduatedLastItem) {
                        Surface(
                            color = MintSoft,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, MintCorrect, RoundedCornerShape(999.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.School,
                                    contentDescription = null,
                                    tint = MintDeep,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "已掌握毕业！",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MintDeep
                                )
                            }
                        }
                    } else {
                        val secLeft = (gameState.remainingMs / 1000.0)
                        Text(
                            text = String.format("%.1fs", secLeft),
                            fontFamily = FredokaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = ringColor
                        )
                    }
                }
            }

            // Center Countdown Ring + Chalkboard Equation Circle
            Box(
                modifier = Modifier.size(236.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 14.dp.toPx()
                    drawArc(
                        color = PaperLine,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * timerFraction,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(182.dp)
                        .clip(CircleShape)
                        .background(cardBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    val problem = gameState.currentProblem
                    when {
                        gameState.isPaused -> {
                            Text(
                                text = "已暂停",
                                fontFamily = FredokaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
                                color = ChalkWhite
                            )
                        }
                        problem == null -> Unit
                        gameState.feedback == AnswerFeedback.WRONG || gameState.feedback == AnswerFeedback.TIMEOUT -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (gameState.feedback == AnswerFeedback.TIMEOUT) "时间到" else "正确答案",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ChalkWhite.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${problem.displayEquation} = ${problem.answer}",
                                    fontFamily = FredokaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 28.sp,
                                    color = ChalkWhite
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = problem.displayEquation,
                                fontFamily = FredokaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 42.sp,
                                color = ChalkWhite
                            )
                        }
                    }
                }
            }

            // Answer display + Tactile Keypad
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = PaperSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(58.dp)
                        .border(
                            width = 2.dp,
                            color = when (gameState.feedback) {
                                AnswerFeedback.CORRECT -> MintCorrect
                                AnswerFeedback.WRONG, AnswerFeedback.TIMEOUT -> CoralWrong
                                AnswerFeedback.NONE -> PaperLine
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val hasInput = gameState.inputStr.isNotEmpty()
                        Text(
                            text = if (hasInput) gameState.inputStr else "输入答案",
                            fontFamily = FredokaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (hasInput) 32.sp else 20.sp,
                            letterSpacing = 2.sp,
                            color = if (hasInput) InkPrimary else InkSecondary.copy(alpha = 0.45f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("del", "0", "ok")
                )

                Column(
                    modifier = Modifier.fillMaxWidth(0.92f),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rows.forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            rowKeys.forEach { key ->
                                KeypadButton(
                                    key = key,
                                    enabled = !gameState.isLocked && !gameState.isPaused,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (key) {
                                            "del" -> onDelete()
                                            "ok" -> onSubmit()
                                            else -> onDigit(key)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = {
                showExitConfirm = false
                if (gameState.isPaused) onTogglePause()
            },
            title = { Text("退出当前挑战？") },
            text = { Text("当前进度不会被记入成绩单，确定要返回首页吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        onAbandon()
                    }
                ) {
                    Text("确定退出", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        if (gameState.isPaused) onTogglePause()
                    }
                ) {
                    Text("继续答题")
                }
            }
        )
    }
}

@Composable
private fun KeypadButton(
    key: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when (key) {
        "ok" -> MintCorrect
        "del" -> CoralSoft
        else -> PaperSurface
    }
    val borderColor = when (key) {
        "ok" -> MintDeep
        "del" -> CoralWrong.copy(alpha = 0.35f)
        else -> PaperLine
    }
    val contentColor = when (key) {
        "ok" -> PaperSurface
        "del" -> CoralDeep
        else -> InkPrimary
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(15.dp),
        modifier = modifier
            .height(58.dp)
            .border(1.5.dp, borderColor, RoundedCornerShape(15.dp))
            .clip(RoundedCornerShape(15.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("keypad_$key")
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (key) {
                "del" -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "删除一位",
                    tint = contentColor,
                    modifier = Modifier.size(24.dp)
                )
                "ok" -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "提交答案",
                    tint = contentColor,
                    modifier = Modifier.size(28.dp)
                )
                else -> Text(
                    text = key,
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun ResultScreen(
    gameState: GameUiState,
    onRetry: () -> Unit,
    onViewStatsOrWrongBook: () -> Unit,
    onGoHome: () -> Unit
) {
    BackHandler { onGoHome() }

    val score = gameState.finalScore
    val animatedSweep by animateFloatAsState(
        targetValue = (score / 100f) * 360f,
        animationSpec = tween(700),
        label = "scoreSweep"
    )
    val praiseText = when {
        score == 100 -> "满分大师 · 无懈可击！"
        score >= 90 -> "口算小天才 · 非常出色！"
        score >= 75 -> "稳步提升 · 继续加油！"
        else -> "多加练习 · 错题本已收录"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (gameState.mode == GameMode.WRONGBOOK) "错题复习完成" else "挑战完成",
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSecondary,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.size(164.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 12.dp.toPx()
                        drawArc(
                            color = PaperLine,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = if (score >= 90) MintCorrect else if (score >= 60) ChalkGold else CoralWrong,
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(134.dp)
                            .clip(CircleShape)
                            .background(ChalkboardGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$score",
                                fontFamily = FredokaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 46.sp,
                                color = ChalkWhite
                            )
                            Text(
                                text = "满分 100",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChalkGold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = praiseText,
                    style = MaterialTheme.typography.titleMedium,
                    color = ChalkboardGreen,
                    textAlign = TextAlign.Center
                )

                if (gameState.graduatedCount > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(color = MintSoft, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = "🎓 本次复习共有 ${gameState.graduatedCount} 道错题成功掌握毕业！",
                            style = MaterialTheme.typography.labelMedium,
                            color = MintDeep,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 4 KPI Boxes
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultStatBox("答对", "${gameState.correctCount}", MintDeep, Modifier.weight(1f))
                    ResultStatBox("答错", "${gameState.wrongCount}", CoralDeep, Modifier.weight(1f))
                    ResultStatBox("最高连击", "${gameState.maxCombo}", ChalkGoldDeep, Modifier.weight(1f))
                    ResultStatBox(
                        "平均用时",
                        String.format("%.1fs", gameState.avgResponseMs / 1000.0),
                        InkPrimary,
                        Modifier.weight(1f)
                    )
                }
            }

            // Primary Action Buttons
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChalkboardGreen,
                            contentColor = ChalkWhite
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("result_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (gameState.mode == GameMode.WRONGBOOK) "再练一次" else "再来一次",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onViewStatsOrWrongBook,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("result_secondary_button")
                        ) {
                            Text(
                                text = if (gameState.mode == GameMode.WRONGBOOK) "返回错题本" else "查看成绩",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onGoHome,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("result_home_button")
                        ) {
                            Text("返回首页", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Per-Question Review Section
            if (gameState.questionResults.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "本场答题复盘",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = "共 ${gameState.questionResults.size} 题",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                    }
                }

                itemsIndexed(gameState.questionResults) { idx, qr ->
                    Surface(
                        color = PaperSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (qr.isCorrect) PaperLine else CoralWrong.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(if (qr.isCorrect) MintSoft else CoralSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontFamily = FredokaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (qr.isCorrect) MintDeep else CoralDeep
                                    )
                                }
                                Text(
                                    text = "${qr.problem.displayEquation} = ${qr.problem.answer}",
                                    fontFamily = FredokaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = InkPrimary
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = when {
                                        qr.isCorrect -> "✓ 答对"
                                        qr.userAnswer == null -> "✗ 超时"
                                        else -> "✗ 填了 ${qr.userAnswer}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (qr.isCorrect) MintDeep else CoralDeep
                                )
                                Text(
                                    text = String.format("%.1fs", qr.timeSpentMs / 1000.0),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ResultStatBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = PaperSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.2.dp, PaperLine, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = valueColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
        }
    }
}
