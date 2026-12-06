package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppSettings
import com.example.model.ChallengeRecord
import com.example.model.Difficulty
import com.example.model.StudentProfile
import com.example.model.SyncState
import com.example.ui.theme.ChalkGold
import com.example.ui.theme.ChalkMuted
import com.example.ui.theme.ChalkWhite
import com.example.ui.theme.ChalkboardDeep
import com.example.ui.theme.ChalkboardElevated
import com.example.ui.theme.ChalkboardGreen
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.MintCorrect
import com.example.ui.theme.StudentAvatarColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    isSignedIn: Boolean,
    students: List<StudentProfile>,
    activeStudent: StudentProfile?,
    records: List<ChallengeRecord>,
    wrongCount: Int,
    selectedDifficulty: Difficulty,
    settings: AppSettings,
    syncState: SyncState,
    onSelectStudent: (String) -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onStartChallenge: () -> Unit,
    onQuickSync: () -> Unit,
    onOpenSyncCenter: () -> Unit,
    onOpenWrongBook: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleAutoSubmit: (Boolean) -> Unit,
    onToggleStrictCarryBorrow: (Boolean) -> Unit,
    onUpdateQuestionCount: (Int) -> Unit
) {
    var studentMenuExpanded by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }

    val bestScore = remember(records) { records.maxOfOrNull { it.score } ?: 0L }
    val lastScore = remember(records) { records.firstOrNull()?.score }
    val (todayQuestions, streakDays) = remember(records) { computeDailyGoalAndStreak(records) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ChalkboardGreen, ChalkboardDeep)
                )
            )
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Student Selector + Sound + Quick Cloud Sync
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    val avatarColor = StudentAvatarColors[
                        ((activeStudent?.avatarIndex ?: 0L).toInt()).coerceIn(0, StudentAvatarColors.lastIndex)
                    ]
                    Surface(
                        color = ChalkWhite.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, ChalkWhite.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { studentMenuExpanded = true }
                            .testTag("student_switcher_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(avatarColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeStudent?.name?.take(1) ?: "学",
                                    color = ChalkboardDeep,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Column {
                                Text(
                                    text = activeStudent?.name ?: "默认学员",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ChalkWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val gradeText = activeStudent?.grade.orEmpty()
                                if (gradeText.isNotBlank()) {
                                    Text(
                                        text = gradeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChalkMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "切换学员",
                                tint = ChalkWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = studentMenuExpanded,
                        onDismissRequest = { studentMenuExpanded = false }
                    ) {
                        students.forEach { stu ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stu.name,
                                            fontWeight = if (stu.id == activeStudent?.id) FontWeight.Bold else FontWeight.Normal
                                        )
                                        if (stu.grade.isNotBlank()) {
                                            Text(
                                                text = "· ${stu.grade}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    studentMenuExpanded = false
                                    onSelectStudent(stu.id)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "管理云端学员名单与同步…",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            onClick = {
                                studentMenuExpanded = false
                                onOpenSyncCenter()
                            }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { onToggleSound(!settings.soundEnabled) },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ChalkWhite.copy(alpha = 0.08f))
                            .testTag("sound_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (settings.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            tint = if (settings.soundEnabled) ChalkWhite else ChalkMuted
                        )
                    }

                    Surface(
                        color = ChalkWhite.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .border(1.dp, ChalkWhite.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = syncState !is SyncState.Syncing) { onQuickSync() }
                            .testTag("home_quick_sync_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (syncState is SyncState.Syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = ChalkGold,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (syncState is SyncState.Success) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                    contentDescription = stringResource(R.string.cd_sync),
                                    tint = if (syncState is SyncState.Success) MintCorrect else ChalkGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = when {
                                    !isSignedIn -> "登录同步"
                                    syncState is SyncState.Syncing -> "同步中"
                                    else -> "同步"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = ChalkWhite
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Chalkboard Hero
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    width = 1.3.dp,
                    color = ChalkGold.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(999.dp)
                )
            ) {
                Text(
                    text = if (settings.strictCarryBorrowOnly) "进位加法 · 退位减法专项" else "20以内综合速算挑战",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChalkGold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "20",
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 58.sp,
                    lineHeight = 58.sp,
                    color = ChalkGold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "以内",
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    lineHeight = 44.sp,
                    color = ChalkWhite,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Text(
                text = "加减法挑战",
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 38.sp,
                lineHeight = 44.sp,
                color = ChalkWhite
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "共 ${settings.questionCount} 道精选口算题，答对越多分数越高，难度越高限时越紧凑，准备好了吗？",
                style = MaterialTheme.typography.bodyMedium,
                color = ChalkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 310.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Equation chips
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EquationSampleChip("7 + 8 = ?")
                EquationSampleChip("15 − 6 = ?")
                EquationSampleChip("9 + 6 = ?")
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Cloud & Student progress pill
            Surface(
                color = ChalkWhite.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChalkWhite.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HomeStatPill(label = "已挑战", value = "${records.size} 场")
                    HomeStatPill(label = "最高分", value = if (records.isEmpty()) "--" else "$bestScore")
                    HomeStatPill(label = "今日练题", value = "$todayQuestions 题")
                    HomeStatPill(label = "连续打卡", value = "${streakDays} 天")
                }
            }

            if (wrongCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = ChalkGold.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChalkGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenWrongBook() }
                        .testTag("home_wrongbook_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = ChalkGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "当前有 $wrongCount 道待巩固错题",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChalkWhite
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "去复习",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChalkGold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = ChalkGold,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else if (lastScore != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = ChalkGold,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "上次得分 $lastScore 分 · 错题本已全部清零",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChalkMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Difficulty Selector Track
            DifficultySegmentedControl(
                selected = selectedDifficulty,
                onSelect = onSelectDifficulty
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = selectedDifficulty.hintText,
                style = MaterialTheme.typography.labelMedium,
                color = ChalkMuted
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Practice Settings expandable card
            Surface(
                color = ChalkWhite.copy(alpha = 0.07f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChalkWhite.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showConfigSheet = !showConfigSheet }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = ChalkGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "练习偏好：${settings.questionCount}题 · ${if (settings.autoSubmitEnabled) "自动提交" else "手动确认"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChalkWhite
                            )
                        }
                        Text(
                            text = if (showConfigSheet) "收起" else "调整",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChalkGold
                        )
                    }

                    AnimatedVisibility(visible = showConfigSheet) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            // Question count chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("每场题量", style = MaterialTheme.typography.bodyMedium, color = ChalkMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(10, 20, 30).forEach { cnt ->
                                        val active = settings.questionCount == cnt
                                        Surface(
                                            color = if (active) ChalkGold else ChalkWhite.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onUpdateQuestionCount(cnt) }
                                        ) {
                                            Text(
                                                text = "${cnt}题",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (active) ChalkboardDeep else ChalkWhite,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("自动提交答案", style = MaterialTheme.typography.bodyMedium, color = ChalkWhite)
                                    Text("输满答案位数立即判定，提速抢答", style = MaterialTheme.typography.labelSmall, color = ChalkMuted)
                                }
                                Switch(
                                    checked = settings.autoSubmitEnabled,
                                    onCheckedChange = onToggleAutoSubmit,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ChalkboardDeep,
                                        checkedTrackColor = ChalkGold
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("纯进退位强化题库", style = MaterialTheme.typography.bodyMedium, color = ChalkWhite)
                                    Text("关闭后加入常规 20 以内混合题", style = MaterialTheme.typography.labelSmall, color = ChalkMuted)
                                }
                                Switch(
                                    checked = settings.strictCarryBorrowOnly,
                                    onCheckedChange = onToggleStrictCarryBorrow,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ChalkboardDeep,
                                        checkedTrackColor = ChalkGold
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Start Challenge CTA
            Button(
                onClick = onStartChallenge,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChalkGold,
                    contentColor = ChalkboardDeep
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("start_challenge_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_start_challenge),
                    fontFamily = FredokaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun EquationSampleChip(text: String) {
    Surface(
        color = ChalkWhite.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, ChalkWhite.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
    ) {
        Text(
            text = text,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            color = ChalkWhite.copy(alpha = 0.9f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun HomeStatPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = ChalkGold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ChalkMuted
        )
    }
}

@Composable
fun DifficultySegmentedControl(
    selected: Difficulty,
    onSelect: (Difficulty) -> Unit,
    lightStyle: Boolean = false
) {
    val trackColor = if (lightStyle) MaterialTheme.colorScheme.background else Color.Black.copy(alpha = 0.26f)
    val activeBg = if (lightStyle) ChalkboardGreen else ChalkGold
    val activeText = if (lightStyle) ChalkWhite else ChalkboardDeep
    val inactiveText = if (lightStyle) MaterialTheme.colorScheme.onSurfaceVariant else ChalkWhite.copy(alpha = 0.65f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .border(
                width = if (lightStyle) 1.dp else 0.dp,
                color = if (lightStyle) MaterialTheme.colorScheme.outline else Color.Transparent,
                shape = RoundedCornerShape(999.dp)
            )
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Difficulty.entries.forEach { diff ->
            val isSelected = diff == selected
            val bg by animateColorAsState(if (isSelected) activeBg else Color.Transparent, label = "diffBg")
            val fg by animateColorAsState(if (isSelected) activeText else inactiveText, label = "diffFg")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .clickable { onSelect(diff) }
                    .testTag("diff_opt_${diff.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = diff.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = fg
                )
            }
        }
    }
}

private fun computeDailyGoalAndStreak(records: List<ChallengeRecord>): Pair<Long, Int> {
    if (records.isEmpty()) return 0L to 0
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val todayStr = fmt.format(Date())
    val todayQuestions = records
        .filter { it.dateLabel == todayStr }
        .sumOf { it.totalQuestions }

    val playedDates = records.mapNotNull { it.dateLabel.takeIf { d -> d.length >= 10 } }.toSet()
    val cal = Calendar.getInstance()
    if (todayStr !in playedDates) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    var streak = 0
    while (fmt.format(cal.time) in playedDates && streak < 365) {
        streak++
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return todayQuestions to streak
}
