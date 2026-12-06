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
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.R
import com.example.data.cloud.onGoogleSignInClicked
import com.example.model.StudentProfile
import com.example.model.SyncState
import com.example.ui.theme.ChalkGold
import com.example.ui.theme.ChalkMuted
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
import com.example.ui.theme.StudentAvatarColors
import com.example.viewmodel.TransferUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncAndRosterScreen(
    isSignedIn: Boolean,
    userEmail: String?,
    lastSyncMs: Long,
    syncState: SyncState,
    students: List<StudentProfile>,
    activeStudent: StudentProfile?,
    transferState: TransferUiState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onSelectStudent: (String) -> Unit,
    onAddStudent: (String, String, Long) -> Unit,
    onUpdateStudent: (String, String, String, Long) -> Unit,
    onDeleteStudent: (String) -> Unit,
    onTransferTextChange: (String) -> Unit,
    onExportCopy: (onCopy: (String) -> Unit) -> Unit,
    onImportTransfer: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<StudentProfile?>(null) }
    var deletingStudent by remember { mutableStateOf<StudentProfile?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    val timeFormatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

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
                Text(
                    text = "云端学员与数据同步",
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary
                )
                Text(
                    text = "固定云端学员名单 · 一键多设备同步 · 本地数据码离线导入导出",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
            }

            // 1. Cloud Account & One-Tap Sync Card (or Guest Sign-In Prompt)
            item {
                Surface(
                    color = ChalkboardGreen,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        if (!isSignedIn) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(ChalkGold.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = ChalkGold,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "当前为离线本地模式",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ChalkWhite
                                    )
                                    Text(
                                        text = "未登录也可正常练习、管理本机学员与导入导出数据",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChalkMuted
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "登录后，本机已有的学员名单、历史成绩与错题本将自动合并并同步到云端，在另一台设备登录同一 Google 账号即可直接关联。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ChalkMuted
                            )

                            if (signInError != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = signInError!!,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ChalkGold
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    signInError = null
                                    isSigningIn = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = { isSigningIn = false },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            signInError = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = { isSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChalkGold,
                                    contentColor = ChalkboardDeep
                                ),
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sync_screen_google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = ChalkboardDeep,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("正在登录…", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("登录 Google 账号并同步", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(ChalkGold.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudDone,
                                            contentDescription = null,
                                            tint = ChalkGold,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "已登录云端账号",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ChalkMuted
                                        )
                                        Text(
                                            text = userEmail ?: "Google 云端账号",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ChalkWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showSignOutConfirm = true },
                                    modifier = Modifier.testTag("sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = stringResource(R.string.action_sign_out),
                                        tint = ChalkMuted
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            val syncHint = when (syncState) {
                                is SyncState.Syncing -> "正在与云端固定学员名单双向合并…"
                                is SyncState.Success -> syncState.message
                                is SyncState.Error -> "上次同步遇到问题：${syncState.message}"
                                SyncState.Idle -> {
                                    if (lastSyncMs > 0L) "上次同步：${timeFormatter.format(Date(lastSyncMs))}"
                                    else "在另一台设备登录同一 Google 账号即可自动关联全部学员记录"
                                }
                            }
                            Text(
                                text = syncHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (syncState is SyncState.Error) ChalkGold else ChalkMuted
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = onSyncNow,
                                enabled = syncState !is SyncState.Syncing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChalkGold,
                                    contentColor = ChalkboardDeep
                                ),
                                shape = RoundedCornerShape(15.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sync_now_button")
                            ) {
                                if (syncState is SyncState.Syncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = ChalkboardDeep,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("正在同步云端名单…", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_sync_now),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Fixed Cloud Student Roster Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = ChalkboardGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "云端固定学员名单 (${students.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                    }
                    Surface(
                        color = ChalkboardGreen,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showAddDialog = true }
                            .testTag("add_student_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_add_student),
                                tint = ChalkWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "添加学员",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChalkWhite
                            )
                        }
                    }
                }
            }

            items(students, key = { it.id }) { stu ->
                val isActive = stu.id == activeStudent?.id
                val avatarColor = StudentAvatarColors[stu.avatarIndex.toInt().coerceIn(0, StudentAvatarColors.lastIndex)]
                Surface(
                    color = if (isActive) MintSoft else PaperSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isActive) 1.6.dp else 1.dp,
                            color = if (isActive) MintCorrect else PaperLine,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectStudent(stu.id) }
                        .testTag("student_card_${stu.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(avatarColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stu.name.take(1),
                                color = ChalkboardDeep,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stu.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isActive) {
                                    Surface(color = MintCorrect, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            text = "当前",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PaperSurface,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = buildString {
                                    if (stu.grade.isNotBlank()) append("${stu.grade} · ")
                                    append("${stu.totalGames} 场挑战 · 最高 ${stu.bestScore} 分")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary
                            )
                        }

                        IconButton(
                            onClick = { editingStudent = stu },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑学员",
                                tint = InkSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        if (students.size > 1) {
                            IconButton(
                                onClick = { deletingStudent = stu },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除学员",
                                    tint = CoralDeep,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Local Export & Paste Import Transfer Box
            item {
                Surface(
                    color = PaperSurface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, PaperLine, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = ChalkboardGreen,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "本地数据导出与粘贴导入",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "每台设备都支持离线导出数据码：点击下方「生成并复制」得到完整数据；到另一台设备在同一个文本框粘贴内容后点击「解析并导入」，学员名单、成绩与错题本将立即关联并合并到新设备。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = transferState.textContent,
                            onValueChange = onTransferTextChange,
                            label = { Text("本地导出 / 粘贴导入数据框（MS20:...）") },
                            placeholder = { Text("在此查看导出的数据码，或粘贴来自其他设备的数据码…") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_data_input")
                        )

                        if (transferState.statusMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = if (transferState.isError) CoralSoft else MintSoft,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!transferState.isError) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MintDeep,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = transferState.statusMessage,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (transferState.isError) CoralDeep else MintDeep
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onExportCopy { exportedCode ->
                                        clipboard.setText(AnnotatedString(exportedCode))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChalkboardGreen,
                                    contentColor = ChalkWhite
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_copy_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("生成并复制", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    if (transferState.textContent.isBlank()) {
                                        val clipText = clipboard.getText()?.text.orEmpty()
                                        if (clipText.isNotBlank()) {
                                            onTransferTextChange(clipText)
                                        }
                                    } else {
                                        onImportTransfer()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_data_button")
                            ) {
                                Icon(Icons.Rounded.ContentPasteGo, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (transferState.textContent.isBlank()) "从剪贴板粘贴" else "解析并导入",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (transferState.textContent.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "口算速算20 数据同步码")
                                            putExtra(Intent.EXTRA_TEXT, transferState.textContent)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "发送数据码到另一台设备"))
                                    },
                                    modifier = Modifier.testTag("share_transfer_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "分享数据码",
                                        tint = ChalkboardGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("分享给其他设备", style = MaterialTheme.typography.labelMedium, color = ChalkboardGreen)
                                }
                                TextButton(onClick = { onTransferTextChange("") }) {
                                    Text("清空文本框", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "口算速算20 · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showAddDialog) {
        StudentEditorDialog(
            title = "添加云端学员",
            initialName = "",
            initialGrade = "",
            initialAvatar = (students.size % StudentAvatarColors.size).toLong(),
            onDismiss = { showAddDialog = false },
            onSave = { name, grade, avatar ->
                showAddDialog = false
                onAddStudent(name, grade, avatar)
            }
        )
    }

    editingStudent?.let { stu ->
        StudentEditorDialog(
            title = "编辑学员资料",
            initialName = stu.name,
            initialGrade = stu.grade,
            initialAvatar = stu.avatarIndex,
            onDismiss = { editingStudent = null },
            onSave = { name, grade, avatar ->
                editingStudent = null
                onUpdateStudent(stu.id, name, grade, avatar)
            }
        )
    }

    deletingStudent?.let { stu ->
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text("删除学员「${stu.name}」？") },
            text = { Text("该学员在本机与云端对应的成绩与错题记录也会一并删除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingStudent = null
                        onDeleteStudent(stu.id)
                    }
                ) {
                    Text("确定删除", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStudent = null }) { Text("取消") }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("退出当前云端账号？") },
            text = { Text("退出前建议先点击一次「立即同步」，确保最新挑战记录已上传至云端固定名单。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    }
                ) {
                    Text("退出登录", color = CoralWrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun StudentEditorDialog(
    title: String,
    initialName: String,
    initialGrade: String,
    initialAvatar: Long,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var grade by remember { mutableStateOf(initialGrade) }
    var avatarIndex by remember { mutableLongStateOf(initialAvatar) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("学员姓名（必填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = grade,
                    onValueChange = { grade = it.take(20) },
                    label = { Text("班级 / 年级备注（选填，如一年级2班）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("选择头像颜色", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StudentAvatarColors.forEachIndexed { idx, color ->
                        val selected = avatarIndex == idx.toLong()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) ChalkboardGreen else color,
                                    shape = CircleShape
                                )
                                .clickable { avatarIndex = idx.toLong() }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, grade, avatarIndex) },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ChalkboardGreen)
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
