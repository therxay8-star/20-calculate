package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cloud.MathRepository
import com.example.data.cloud.authStateFlow
import com.example.data.cloud.performSignOut
import com.example.model.GameMode
import com.example.ui.AuthScreen
import com.example.ui.GameScreen
import com.example.ui.HomeScreen
import com.example.ui.ResultScreen
import com.example.ui.StatsScreen
import com.example.ui.SyncAndRosterScreen
import com.example.ui.WrongBookScreen
import com.example.ui.theme.ChalkGoldSoft
import com.example.ui.theme.ChalkboardGreen
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MathSprintTheme
import com.example.ui.theme.PaperSurface
import com.example.viewmodel.AppScreen
import com.example.viewmodel.MathSprintViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MathSprintTheme {
                MathSprintAppRoot()
            }
        }
    }
}

private data class NavTab(
    val screen: AppScreen,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val MAIN_TABS = listOf(
    NavTab(AppScreen.HOME, R.string.nav_home, Icons.Rounded.Bolt, Icons.Outlined.Bolt, "nav_home"),
    NavTab(AppScreen.STATS, R.string.nav_stats, Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_stats"),
    NavTab(AppScreen.WRONGBOOK, R.string.nav_wrongbook, Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_wrongbook"),
    NavTab(AppScreen.SYNC, R.string.nav_sync, Icons.Rounded.CloudSync, Icons.Outlined.CloudSync, "nav_sync")
)

@Composable
private fun MathSprintAppRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var guestModeEntered by rememberSaveable { mutableStateOf(false) }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                MainAppShell(
                    currentUserId = user.uid,
                    isSignedIn = true,
                    userDisplayName = user.displayName,
                    userEmail = user.email,
                    onSignedOut = { guestModeEntered = false }
                )
            }
        }
        guestModeEntered -> {
            key(MathRepository.LOCAL_GUEST_UID) {
                MainAppShell(
                    currentUserId = MathRepository.LOCAL_GUEST_UID,
                    isSignedIn = false,
                    userDisplayName = "本地学员",
                    userEmail = null,
                    onSignedOut = { guestModeEntered = false }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = { /* authStateFlow updates automatically */ },
                onSkipSignIn = { guestModeEntered = true }
            )
        }
    }
}

@Composable
private fun MainAppShell(
    currentUserId: String,
    isSignedIn: Boolean,
    userDisplayName: String?,
    userEmail: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MathSprintViewModel = viewModel(
        key = "${currentUserId}_$isSignedIn",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val repo = MathRepository(app)
                MathSprintViewModel(
                    repository = repo,
                    currentUserId = currentUserId,
                    isSignedIn = isSignedIn,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val selectedDifficulty by viewModel.selectedDifficulty.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    val activeStudent by viewModel.activeStudent.collectAsStateWithLifecycle()
    val activeRecords by viewModel.activeRecords.collectAsStateWithLifecycle()
    val activeWrongItems by viewModel.activeWrongItems.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val transferState by viewModel.transferState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    // Secondary tab BackHandler returns cleanly to Home
    if (currentScreen == AppScreen.STATS || currentScreen == AppScreen.WRONGBOOK || currentScreen == AppScreen.SYNC) {
        BackHandler { viewModel.navigateTo(AppScreen.HOME) }
    }

    val showChrome = currentScreen != AppScreen.GAME && currentScreen != AppScreen.RESULT
    val wrongCount = activeWrongItems.size

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        containerColor = PaperSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        MAIN_TABS.forEach { tab ->
                            val selected = currentScreen == tab.screen
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.screen) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        wrongCount = wrongCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ChalkboardGreen,
                                    selectedTextColor = ChalkboardGreen,
                                    indicatorColor = ChalkGoldSoft,
                                    unselectedIconColor = InkSecondary,
                                    unselectedTextColor = InkSecondary
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(containerColor = PaperSurface) {
                        MAIN_TABS.forEach { tab ->
                            val selected = currentScreen == tab.screen
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.screen) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        wrongCount = wrongCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentScreen) {
                        AppScreen.HOME -> HomeScreen(
                            isSignedIn = isSignedIn,
                            students = students,
                            activeStudent = activeStudent,
                            records = activeRecords,
                            wrongCount = wrongCount,
                            selectedDifficulty = selectedDifficulty,
                            settings = settings,
                            syncState = syncState,
                            onSelectStudent = viewModel::selectStudent,
                            onSelectDifficulty = viewModel::selectDifficulty,
                            onStartChallenge = viewModel::startNormalChallenge,
                            onQuickSync = { viewModel.triggerCloudSync(silent = false) },
                            onOpenSyncCenter = { viewModel.navigateTo(AppScreen.SYNC) },
                            onOpenWrongBook = { viewModel.navigateTo(AppScreen.WRONGBOOK) },
                            onToggleSound = viewModel::toggleSound,
                            onToggleAutoSubmit = viewModel::toggleAutoSubmit,
                            onToggleStrictCarryBorrow = viewModel::toggleStrictCarryBorrow,
                            onUpdateQuestionCount = viewModel::updateQuestionCount
                        )

                        AppScreen.GAME -> GameScreen(
                            gameState = gameState,
                            onDigit = viewModel::onKeypadDigit,
                            onDelete = viewModel::onKeypadDelete,
                            onSubmit = viewModel::submitCurrentAnswer,
                            onTogglePause = viewModel::togglePause,
                            onAutoPause = viewModel::pauseIfRunning,
                            onAbandon = viewModel::abandonGame
                        )

                        AppScreen.RESULT -> ResultScreen(
                            gameState = gameState,
                            onRetry = viewModel::restartCurrentSession,
                            onPracticeMistakes = viewModel::practiceSessionMistakes,
                            onViewStatsOrWrongBook = {
                                if (gameState.mode == GameMode.WRONGBOOK) {
                                    viewModel.navigateTo(AppScreen.WRONGBOOK)
                                } else {
                                    viewModel.navigateTo(AppScreen.STATS)
                                }
                            },
                            onGoHome = { viewModel.navigateTo(AppScreen.HOME) }
                        )

                        AppScreen.STATS -> StatsScreen(
                            isSignedIn = isSignedIn,
                            activeStudent = activeStudent,
                            records = activeRecords,
                            onClearRecords = viewModel::clearActiveStudentRecords,
                            onReportCopied = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )

                        AppScreen.WRONGBOOK -> WrongBookScreen(
                            activeStudent = activeStudent,
                            wrongItems = activeWrongItems,
                            onStartPractice = viewModel::startWrongBookPractice,
                            onDeleteItems = viewModel::deleteWrongItems,
                            onClearAll = viewModel::clearActiveWrongBook
                        )

                        AppScreen.SYNC -> SyncAndRosterScreen(
                            isSignedIn = isSignedIn,
                            userEmail = viewModel.userEmail,
                            lastSyncMs = settings.lastSyncMs,
                            syncState = syncState,
                            students = students,
                            activeStudent = activeStudent,
                            transferState = transferState,
                            onSyncNow = { viewModel.triggerCloudSync(silent = false) },
                            onSignOut = {
                                performSignOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut
                                )
                            },
                            onSelectStudent = viewModel::selectStudent,
                            onAddStudent = viewModel::addStudent,
                            onUpdateStudent = viewModel::updateStudent,
                            onDeleteStudent = viewModel::deleteStudent,
                            onTransferTextChange = viewModel::updateTransferText,
                            onExportCopy = viewModel::generateLocalExportCode,
                            onImportTransfer = viewModel::importFromTransferBox
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: NavTab,
    selected: Boolean,
    wrongCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab.screen == AppScreen.WRONGBOOK && wrongCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (wrongCount > 99) "99+" else wrongCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
