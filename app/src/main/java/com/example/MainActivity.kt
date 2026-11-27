package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.SupportAiViewModel
import com.example.ai.SupportAssistantHelper
import com.example.ai.SupportUiState
import com.example.ai.configureAppCheck
import com.example.audio.VozLibroPlaybackService
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.billing.DonationUiState
import com.example.billing.SupportDonationManager
import com.example.data.local.VozLibroDatabase
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.remote.VozLibroRepository
import com.example.i18n.AppLanguageManager
import com.example.security.SecurityMaintenanceManager
import com.example.ui.DeviceMediaBridge
import com.example.ui.MainViewModel
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.PayPalSupportDialog
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.SettingsAboutMenuButton
import com.example.ui.components.SupportCenterDialog
import com.example.ui.components.SupportVoluntaryDialog
import com.example.ui.components.openExternalBrowserUrl
import com.example.ui.screens.AccessibilityProfileScreen
import com.example.ui.screens.BookDetailScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.DisplayComfortManager
import com.example.ui.theme.DisplayComfortState
import com.example.ui.theme.VozLibroTheme
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object VozLibroRoutes {
    const val LIBRARY = "library"
    const val EXPLORE = "explore"
    const val SCANNER = "scanner"
    const val ACCESSIBILITY = "accessibility"
    const val BOOK_DETAIL = "book_detail/{bookId}"
    const val PLAYER = "player"

    fun bookDetail(bookId: String): String = "book_detail/$bookId"
}

private data class TopNavItem(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_NAV_ITEMS = listOf(
    TopNavItem(
        route = VozLibroRoutes.LIBRARY,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Rounded.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories,
        testTag = "nav_library"
    ),
    TopNavItem(
        route = VozLibroRoutes.EXPLORE,
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_explore"
    ),
    TopNavItem(
        route = VozLibroRoutes.SCANNER,
        labelRes = R.string.nav_scanner,
        selectedIcon = Icons.Rounded.DocumentScanner,
        unselectedIcon = Icons.Outlined.DocumentScanner,
        testTag = "nav_scanner"
    ),
    TopNavItem(
        route = VozLibroRoutes.ACCESSIBILITY,
        labelRes = R.string.nav_accessibility,
        selectedIcon = Icons.Rounded.AccessibilityNew,
        unselectedIcon = Icons.Outlined.AccessibilityNew,
        testTag = "nav_accessibility"
    )
)

class MainActivity : AppCompatActivity() {

    private var appUpdateManager: AppUpdateManager? = null
    private var updateDownloadedState = mutableStateOf(false)
    private var openPlayerFromNotification = mutableStateOf(false)
    private lateinit var supportDonationManager: SupportDonationManager

    private val updateFlowLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            Log.d(TAG, "Play in-app update flow closed with resultCode=${result.resultCode}")
        }
    }

    private val installStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            updateDownloadedState.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(VozLibroPlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerFromNotification.value = true
        }

        // Schedule 30-day automatic security & Play Store update verification
        SecurityMaintenanceManager.scheduleMonthlyAudit(this)
        lifecycleScope.launch {
            SecurityMaintenanceManager.runAuditIfDueOrFirstLaunch(this@MainActivity)
        }

        supportDonationManager = SupportDonationManager(applicationContext)
        appUpdateManager = runCatching { AppUpdateManagerFactory.create(this) }.getOrNull()
        appUpdateManager?.registerListener(installStateListener)
        checkForPlayUpdate(userInitiated = false)

        setContent {
            val donationUiState by supportDonationManager.uiState.collectAsStateWithLifecycle()
            VozLibroApp(
                playUpdateDownloaded = updateDownloadedState.value,
                openPlayerFromNotification = openPlayerFromNotification.value,
                onConsumeOpenPlayerFromNotification = { openPlayerFromNotification.value = false },
                donationUiState = donationUiState,
                onConnectSupportBilling = { supportDonationManager.connectAndLoadTiers() },
                onSelectSupportTier = { productId -> supportDonationManager.selectTier(productId) },
                onLaunchSupportDonation = { productId ->
                    supportDonationManager.launchDonationFlow(this@MainActivity, productId)
                },
                onClearSupportFeedback = { supportDonationManager.clearFeedback() },
                onCheckPlayUpdate = { checkForPlayUpdate(userInitiated = true) },
                onCompletePlayUpdate = { completePlayUpdate() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(VozLibroPlaybackService.EXTRA_OPEN_PLAYER, false)) {
            openPlayerFromNotification.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        supportDonationManager.onResumeRefresh()
        val manager = appUpdateManager ?: return
        runCatching {
            manager.appUpdateInfo.addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    updateDownloadedState.value = true
                } else if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                    runCatching {
                        manager.startUpdateFlowForResult(
                            info,
                            updateFlowLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        supportDonationManager.release()
        runCatching { appUpdateManager?.unregisterListener(installStateListener) }
    }

    private fun checkForPlayUpdate(userInitiated: Boolean) {
        val manager = appUpdateManager ?: return
        lifecycleScope.launch {
            val auditState = runCatching {
                SecurityMaintenanceManager.observeAuditState(this@MainActivity).first()
            }.getOrNull()
            if (!userInitiated && auditState?.autoMonthlyUpdateEnabled == false) {
                return@launch
            }
            runCatching {
                manager.appUpdateInfo.addOnSuccessListener { info ->
                    if (info.installStatus() == InstallStatus.DOWNLOADED) {
                        updateDownloadedState.value = true
                        return@addOnSuccessListener
                    }
                    if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                        val isUrgentOrStale = (info.clientVersionStalenessDays() ?: 0) >= 30 ||
                            info.updatePriority() >= 4
                        val updateType = if (isUrgentOrStale && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            AppUpdateType.IMMEDIATE
                        } else if (info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                            AppUpdateType.FLEXIBLE
                        } else {
                            null
                        }
                        if (updateType != null && (userInitiated || isUrgentOrStale || updateType == AppUpdateType.FLEXIBLE)) {
                            runCatching {
                                manager.startUpdateFlowForResult(
                                    info,
                                    updateFlowLauncher,
                                    AppUpdateOptions.newBuilder(updateType).build()
                                )
                            }
                        }
                    }
                }.addOnFailureListener { err ->
                    Log.d(TAG, "Play Store update check skipped: ${err.message}")
                }
            }
        }
    }

    private fun completePlayUpdate() {
        runCatching { appUpdateManager?.completeUpdate() }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}

@Composable
fun VozLibroApp(
    playUpdateDownloaded: Boolean = false,
    openPlayerFromNotification: Boolean = false,
    onConsumeOpenPlayerFromNotification: () -> Unit = {},
    donationUiState: DonationUiState = DonationUiState(),
    onConnectSupportBilling: () -> Unit = {},
    onSelectSupportTier: (String) -> Unit = {},
    onLaunchSupportDonation: (String) -> Unit = {},
    onClearSupportFeedback: () -> Unit = {},
    onCheckPlayUpdate: () -> Unit = {},
    onCompletePlayUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var preAuthThemeMode by remember { mutableStateOf(ThemeMode.DARK) }
    var isCheckingSession by remember { mutableStateOf(currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            isCheckingSession = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    isCheckingSession = false
                },
                onUnauthenticated = {
                    isCheckingSession = false
                },
                scope = scope
            )
        } else {
            isCheckingSession = false
        }
    }

    val user = currentUser
    val readerFallback = stringResource(R.string.common_reader_fallback)
    val supportAiViewModel: SupportAiViewModel = viewModel()
    val supportAiUiState by supportAiViewModel.uiState.collectAsStateWithLifecycle()
    val preAuthDisplayComfort by DisplayComfortManager.observe(context)
        .collectAsStateWithLifecycle(initialValue = DisplayComfortState())

    var showPayPalDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAiSupportDialog by remember { mutableStateOf(false) }

    val aiEmptyFallback = stringResource(R.string.support_ai_empty_error)
    val aiTimeoutError = stringResource(R.string.support_ai_timeout_error)
    val aiGenericError = stringResource(R.string.support_ai_generic_error)
    val aiPiiBlocked = stringResource(R.string.support_ai_pii_blocked)
    val sendAiQuestion: (String) -> Unit = { question ->
        supportAiViewModel.sendQuestion(
            question = question,
            emptyResponseFallback = aiEmptyFallback,
            timeoutErrorMessage = aiTimeoutError,
            genericErrorPrefix = aiGenericError,
            piiBlockedMessage = aiPiiBlocked
        )
    }

    if (user == null) {
        VozLibroTheme(themeMode = preAuthThemeMode, displayComfort = preAuthDisplayComfort) {
            AuthScreen(
                currentThemeMode = preAuthThemeMode,
                isCheckingSession = isCheckingSession,
                onToggleDarkMode = {
                    preAuthThemeMode = if (preAuthThemeMode == ThemeMode.LIGHT) {
                        ThemeMode.DARK
                    } else {
                        ThemeMode.LIGHT
                    }
                },
                onToggleHighContrast = {
                    preAuthThemeMode = if (preAuthThemeMode == ThemeMode.HIGH_CONTRAST) {
                        ThemeMode.DARK
                    } else {
                        ThemeMode.HIGH_CONTRAST
                    }
                },
                onOpenSupportDeveloper = { showPayPalDialog = true },
                onOpenPrivacyPolicy = { showPrivacyDialog = true },
                onOpenAiSupport = { showAiSupportDialog = true },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )

            GlobalSupportAndPolicyModals(
                showPayPalDialog = showPayPalDialog,
                showPrivacyDialog = showPrivacyDialog,
                showAiSupportDialog = showAiSupportDialog,
                supportAiUiState = supportAiUiState,
                onDismissPayPal = { showPayPalDialog = false },
                onDismissPrivacy = { showPrivacyDialog = false },
                onDismissAiSupport = { showAiSupportDialog = false },
                onSendAiQuestion = sendAiQuestion,
                onResetAiConversation = { supportAiViewModel.resetConversation() },
                onNotice = {}
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: MainViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val offlineDao = VozLibroDatabase.getInstance(app).offlineChapterDao()
                        val repository = VozLibroRepository(db = db, offlineDao = offlineDao)
                        val mediaBridge = DeviceMediaBridge(app)
                        MainViewModel(
                            repository = repository,
                            mediaBridge = mediaBridge,
                            currentUserId = uid,
                            initialDisplayName = user.displayName ?: app.getString(R.string.common_reader_fallback),
                            initialEmail = user.email
                        )
                    }
                }
            )

            AuthenticatedAppShell(
                viewModel = viewModel,
                userDisplayName = user.displayName ?: readerFallback,
                userEmail = user.email,
                playUpdateDownloaded = playUpdateDownloaded,
                openPlayerFromNotification = openPlayerFromNotification,
                onConsumeOpenPlayerFromNotification = onConsumeOpenPlayerFromNotification,
                donationUiState = donationUiState,
                showPayPalDialog = showPayPalDialog,
                showPrivacyDialog = showPrivacyDialog,
                showAiSupportDialog = showAiSupportDialog,
                supportAiUiState = supportAiUiState,
                onOpenSupportDeveloper = { showPayPalDialog = true },
                onDismissPayPal = { showPayPalDialog = false },
                onOpenPrivacyPolicy = { showPrivacyDialog = true },
                onDismissPrivacy = { showPrivacyDialog = false },
                onOpenAiSupport = { showAiSupportDialog = true },
                onDismissAiSupport = { showAiSupportDialog = false },
                onSendAiQuestion = sendAiQuestion,
                onResetAiConversation = { supportAiViewModel.resetConversation() },
                onConnectSupportBilling = onConnectSupportBilling,
                onSelectSupportTier = onSelectSupportTier,
                onLaunchSupportDonation = onLaunchSupportDonation,
                onClearSupportFeedback = onClearSupportFeedback,
                onCheckPlayUpdate = onCheckPlayUpdate,
                onCompletePlayUpdate = onCompletePlayUpdate,
                onSwitchGoogleAccount = {
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            currentUser = Firebase.auth.currentUser
                        },
                        onAuthError = { msg ->
                            viewModel.announceIfEnabled(msg)
                        },
                        scope = scope
                    )
                },
                onSignOutRequested = {
                    viewModel.prepareSignOut()
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    viewModel: MainViewModel,
    userDisplayName: String,
    userEmail: String?,
    playUpdateDownloaded: Boolean,
    openPlayerFromNotification: Boolean,
    onConsumeOpenPlayerFromNotification: () -> Unit,
    donationUiState: DonationUiState,
    showPayPalDialog: Boolean,
    showPrivacyDialog: Boolean,
    showAiSupportDialog: Boolean,
    supportAiUiState: SupportUiState,
    onOpenSupportDeveloper: () -> Unit,
    onDismissPayPal: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onDismissPrivacy: () -> Unit,
    onOpenAiSupport: () -> Unit,
    onDismissAiSupport: () -> Unit,
    onSendAiQuestion: (String) -> Unit,
    onResetAiConversation: () -> Unit,
    onConnectSupportBilling: () -> Unit,
    onSelectSupportTier: (String) -> Unit,
    onLaunchSupportDonation: (String) -> Unit,
    onClearSupportFeedback: () -> Unit,
    onCheckPlayUpdate: () -> Unit,
    onCompletePlayUpdate: () -> Unit,
    onSwitchGoogleAccount: () -> Unit,
    onSignOutRequested: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val booksState by viewModel.booksState.collectAsStateWithLifecycle()
    val offlineChapters by viewModel.offlineChapters.collectAsStateWithLifecycle()
    val chaptersState by viewModel.selectedBookChapters.collectAsStateWithLifecycle()
    val bookmarksState by viewModel.selectedBookBookmarks.collectAsStateWithLifecycle()
    val activePlayerBookmarks by viewModel.activePlayerBookmarks.collectAsStateWithLifecycle()
    val downloadingIds by viewModel.downloadingChapterIds.collectAsStateWithLifecycle()
    val downloadProgressByChapterId by viewModel.downloadProgressByChapterId.collectAsStateWithLifecycle()
    val ocrState by viewModel.ocrState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isBusySaving by viewModel.isBusySaving.collectAsStateWithLifecycle()
    val securityAuditState by viewModel.securityAuditState.collectAsStateWithLifecycle()
    val displayComfortState by viewModel.displayComfortState.collectAsStateWithLifecycle()

    val activeTheme = userProfile?.resolvedThemeMode() ?: ThemeMode.DARK
    val textScale = (userProfile?.textScale ?: 1.0).toFloat()
    val hapticsEnabled = userProfile?.hapticFeedback ?: true

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    var showSupportDialog by remember { mutableStateOf(false) }

    val notificationPermissionDeniedNote = stringResource(R.string.msg_notification_permission_denied_note)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(notificationPermissionDeniedNote)
            }
        }
    }
    val ensureNotificationPermission = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    LaunchedEffect(openPlayerFromNotification) {
        if (openPlayerFromNotification) {
            navController.navigate(VozLibroRoutes.PLAYER) {
                launchSingleTop = true
            }
            onConsumeOpenPlayerFromNotification()
        }
    }

    LaunchedEffect(userProfile?.preferredLanguage) {
        val preferred = userProfile?.preferredLanguage
        if (!preferred.isNullOrBlank()) {
            AppLanguageManager.applyLanguage(preferred)
        }
    }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val updateReadyMsg = stringResource(R.string.msg_play_update_downloaded)
    val updateRestartLabel = stringResource(R.string.msg_play_update_restart)
    LaunchedEffect(playUpdateDownloaded) {
        if (playUpdateDownloaded) {
            val result = snackbarHostState.showSnackbar(
                message = updateReadyMsg,
                actionLabel = updateRestartLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onCompletePlayUpdate()
            }
        }
    }

    val userBooks = (booksState as? UiState.Success)?.data.orEmpty()
    val showTopChrome = currentRoute in listOf(
        VozLibroRoutes.LIBRARY,
        VozLibroRoutes.EXPLORE,
        VozLibroRoutes.SCANNER,
        VozLibroRoutes.ACCESSIBILITY
    )
    val showMiniPlayer = playerState.currentBook != null && currentRoute != VozLibroRoutes.PLAYER

    VozLibroTheme(
        themeMode = activeTheme,
        textScale = textScale,
        displayComfort = displayComfortState
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (showTopChrome) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            actions = {
                                val eyeCareOnMsg = stringResource(R.string.msg_eyecare_enabled)
                                val eyeCareOffMsg = stringResource(R.string.msg_eyecare_disabled)
                                IconButton(
                                    onClick = {
                                        val next = !displayComfortState.eyeCareFilterEnabled
                                        viewModel.setEyeCareFilterEnabled(next)
                                        viewModel.announceIfEnabled(if (next) eyeCareOnMsg else eyeCareOffMsg)
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topbar_eyecare_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RemoveRedEye,
                                        contentDescription = if (displayComfortState.eyeCareFilterEnabled) {
                                            stringResource(R.string.eyecare_disable_cd)
                                        } else {
                                            stringResource(R.string.eyecare_enable_cd)
                                        },
                                        tint = if (displayComfortState.eyeCareFilterEnabled) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = onOpenAiSupport,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("topbar_ai_support_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SupportAgent,
                                        contentDescription = stringResource(R.string.menu_ai_support),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                SettingsAboutMenuButton(
                                    onSupportDeveloper = onOpenSupportDeveloper,
                                    onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                                    onOpenAiSupport = onOpenAiSupport
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                titleContentColor = MaterialTheme.colorScheme.primary
                            ),
                            windowInsets = WindowInsets.statusBars
                        )
                    }
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            if (showMiniPlayer) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    hapticsEnabled = hapticsEnabled,
                                    onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                                    onForwardParagraph = { viewModel.playerManager.forwardParagraph() },
                                    onOpenPlayer = {
                                        navController.navigate(VozLibroRoutes.PLAYER) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            if (showTopChrome) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    windowInsets = WindowInsets(0, 0, 0, 0)
                                ) {
                                    TOP_NAV_ITEMS.forEach { item ->
                                        val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                            it.route == item.route
                                        } == true
                                        val itemLabel = stringResource(item.labelRes)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(item.route) {
                                                    popUpTo(navController.graph.findStartDestination().id) {
                                                        saveState = true
                                                    }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = itemLabel
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = itemLabel,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag(item.testTag)
                                        )
                                    }
                                }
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
                    if (useNavigationRail && showTopChrome) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            TOP_NAV_ITEMS.forEach { item ->
                                val selected = navBackStackEntry?.destination?.hierarchy?.any {
                                    it.route == item.route
                                } == true
                                val itemLabel = stringResource(item.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = itemLabel
                                        )
                                    },
                                    label = { Text(itemLabel) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                NavHost(
                                    navController = navController,
                                    startDestination = VozLibroRoutes.LIBRARY
                                ) {
                                    composable(VozLibroRoutes.LIBRARY) {
                                        LibraryScreen(
                                            booksState = booksState,
                                            offlineChapters = offlineChapters,
                                            themeMode = activeTheme,
                                            hapticsEnabled = hapticsEnabled,
                                            userDisplayName = userProfile?.displayName?.ifBlank { userDisplayName } ?: userDisplayName,
                                            userEmail = userEmail,
                                            onSwitchGoogleAccount = onSwitchGoogleAccount,
                                            onSignOut = onSignOutRequested,
                                            onToggleDarkMode = {
                                                val next = if (activeTheme == ThemeMode.LIGHT) {
                                                    ThemeMode.DARK
                                                } else {
                                                    ThemeMode.LIGHT
                                                }
                                                viewModel.updatePreferences(themeMode = next)
                                            },
                                            onToggleHighContrast = {
                                                val next = if (activeTheme == ThemeMode.HIGH_CONTRAST) {
                                                    ThemeMode.DARK
                                                } else {
                                                    ThemeMode.HIGH_CONTRAST
                                                }
                                                viewModel.updatePreferences(themeMode = next)
                                            },
                                            onToggleFavorite = { book ->
                                                viewModel.toggleFavorite(book)
                                            },
                                            onOpenBook = { book ->
                                                viewModel.selectBook(book.id)
                                                navController.navigate(VozLibroRoutes.bookDetail(book.id))
                                            },
                                            onPlayBook = { book ->
                                                ensureNotificationPermission()
                                                viewModel.playBook(book) {
                                                    navController.navigate(VozLibroRoutes.PLAYER)
                                                }
                                            },
                                            onGoToExplore = {
                                                navController.navigate(VozLibroRoutes.EXPLORE) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onGoToScanner = {
                                                navController.navigate(VozLibroRoutes.SCANNER) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    }

                                    composable(VozLibroRoutes.EXPLORE) {
                                        ExploreScreen(
                                            userBooks = userBooks,
                                            isBusySaving = isBusySaving,
                                            hapticsEnabled = hapticsEnabled,
                                            onImportBook = { catalogBook ->
                                                viewModel.importCatalogBook(catalogBook) { bookId ->
                                                    viewModel.selectBook(bookId)
                                                    navController.navigate(VozLibroRoutes.bookDetail(bookId))
                                                }
                                            },
                                            onOpenExistingBook = { book ->
                                                viewModel.selectBook(book.id)
                                                navController.navigate(VozLibroRoutes.bookDetail(book.id))
                                            },
                                            onOpenSupportDialog = {
                                                onConnectSupportBilling()
                                                showSupportDialog = true
                                            }
                                        )
                                    }

                                    composable(VozLibroRoutes.SCANNER) {
                                        ScannerScreen(
                                            ocrState = ocrState,
                                            existingBooks = userBooks,
                                            isBusySaving = isBusySaving,
                                            hapticsEnabled = hapticsEnabled,
                                            onCreateCameraUri = { viewModel.createCameraCaptureUri() },
                                            onImageCaptured = { uri -> viewModel.processBookImage(uri) },
                                            onResetOcr = { viewModel.resetOcrState() },
                                            onListenPreview = { title, text ->
                                                ensureNotificationPermission()
                                                viewModel.playerManager.playPreviewText(
                                                    title = title,
                                                    text = text,
                                                    language = userProfile?.preferredLanguage ?: AppLanguageManager.currentLanguageCode()
                                                )
                                                navController.navigate(VozLibroRoutes.PLAYER)
                                            },
                                            onSaveAsNewBook = { title, author, chapterTitle, text, category, tags, playNow ->
                                                if (playNow) ensureNotificationPermission()
                                                viewModel.saveScannedAsNewBook(
                                                    title = title,
                                                    author = author,
                                                    chapterTitle = chapterTitle,
                                                    text = text,
                                                    category = category,
                                                    tags = tags,
                                                    playImmediately = playNow
                                                ) { bookId ->
                                                    viewModel.selectBook(bookId)
                                                    if (playNow) {
                                                        navController.navigate(VozLibroRoutes.PLAYER)
                                                    } else {
                                                        navController.navigate(VozLibroRoutes.bookDetail(bookId))
                                                    }
                                                }
                                            },
                                            onAppendToBook = { book, chapterTitle, text ->
                                                viewModel.appendScannedToBook(book, chapterTitle, text) {
                                                    viewModel.selectBook(book.id)
                                                    navController.navigate(VozLibroRoutes.bookDetail(book.id))
                                                }
                                            }
                                        )
                                    }

                                    composable(VozLibroRoutes.ACCESSIBILITY) {
                                        AccessibilityProfileScreen(
                                            userProfile = userProfile,
                                            userEmail = userEmail,
                                            offlineChapters = offlineChapters,
                                            securityAuditState = securityAuditState,
                                            displayComfortState = displayComfortState,
                                            onUpdatePreferences = { speed, pitch, theme, scale, haptic, spoken, lang ->
                                                viewModel.updatePreferences(
                                                    playbackSpeed = speed,
                                                    voicePitch = pitch,
                                                    themeMode = theme,
                                                    textScale = scale,
                                                    hapticFeedback = haptic,
                                                    spokenFeedback = spoken,
                                                    preferredLanguage = lang
                                                )
                                            },
                                            onToggleHdVision = { viewModel.setHdVisionEnabled(it) },
                                            onToggleEyeCare = { viewModel.setEyeCareFilterEnabled(it) },
                                            onWarmthChange = { viewModel.setEyeCareWarmth(it) },
                                            onAntiGlareChange = { viewModel.setEyeCareAntiGlare(it) },
                                            onToggleAutoMonthlyUpdate = { enabled ->
                                                viewModel.setAutoMonthlyUpdateEnabled(enabled)
                                            },
                                            onRunSecurityAndUpdateCheck = {
                                                viewModel.runSecurityAndUpdateCheck()
                                                onCheckPlayUpdate()
                                            },
                                            onInstallDownloadedUpdate = onCompletePlayUpdate,
                                            onClearOfflineDownloads = { viewModel.clearAllOfflineDownloads() },
                                            onOpenSupportDialog = {
                                                onConnectSupportBilling()
                                                showSupportDialog = true
                                            },
                                            onOpenAiSupport = onOpenAiSupport,
                                            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                                            onSignOut = onSignOutRequested
                                        )
                                    }

                                    composable(
                                        route = VozLibroRoutes.BOOK_DETAIL,
                                        arguments = listOf(navArgument("bookId") { type = NavType.StringType })
                                    ) { backStackEntry ->
                                        val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
                                        LaunchedEffect(bookId) {
                                            if (bookId.isNotBlank()) viewModel.selectBook(bookId)
                                        }
                                        val book = userBooks.firstOrNull { it.id == bookId }
                                        BookDetailScreen(
                                            book = book,
                                            chaptersState = chaptersState,
                                            bookmarksState = bookmarksState,
                                            offlineChapters = offlineChapters,
                                            downloadingChapterIds = downloadingIds,
                                            downloadProgressByChapterId = downloadProgressByChapterId,
                                            hapticsEnabled = hapticsEnabled,
                                            onBack = { navController.popBackStack() },
                                            onToggleFavorite = { targetBook ->
                                                viewModel.toggleFavorite(targetBook)
                                            },
                                            onUpdateOrganization = { targetBookId, cat, tags ->
                                                viewModel.updateBookOrganization(targetBookId, cat, tags)
                                            },
                                            onPlayBook = { targetBook, chIndex ->
                                                ensureNotificationPermission()
                                                viewModel.playBook(targetBook, chIndex) {
                                                    navController.navigate(VozLibroRoutes.PLAYER)
                                                }
                                            },
                                            onPlayFromBookmark = { targetBook, chIndex, pIndex ->
                                                ensureNotificationPermission()
                                                viewModel.playBook(targetBook, chIndex, pIndex) {
                                                    navController.navigate(VozLibroRoutes.PLAYER)
                                                }
                                            },
                                            onDeleteBookmark = { targetBookId, bookmarkId ->
                                                viewModel.deleteBookmark(targetBookId, bookmarkId)
                                            },
                                            onDownloadChapter = { targetBook, chapter ->
                                                viewModel.downloadChapterOffline(targetBook, chapter)
                                            },
                                            onCancelDownload = { chapterId ->
                                                viewModel.cancelChapterDownload(chapterId)
                                            },
                                            onDownloadAll = { targetBook, chapters ->
                                                viewModel.downloadAllChaptersOffline(targetBook, chapters)
                                            },
                                            onRemoveOfflineChapter = { chId ->
                                                viewModel.removeOfflineChapter(chId)
                                            },
                                            onEditChapter = { bId, cId, title, content ->
                                                viewModel.updateChapterText(bId, cId, title, content)
                                            },
                                            onDeleteBook = { targetBook ->
                                                viewModel.deleteBook(targetBook) {
                                                    navController.popBackStack()
                                                }
                                            }
                                        )
                                    }

                                    composable(VozLibroRoutes.PLAYER) {
                                        val eyeCareOnMsg = stringResource(R.string.msg_eyecare_enabled)
                                        val eyeCareOffMsg = stringResource(R.string.msg_eyecare_disabled)
                                        PlayerScreen(
                                            playerState = playerState,
                                            bookmarks = activePlayerBookmarks,
                                            hapticsEnabled = hapticsEnabled,
                                            eyeCareEnabled = displayComfortState.eyeCareFilterEnabled,
                                            onToggleEyeCare = {
                                                val next = !displayComfortState.eyeCareFilterEnabled
                                                viewModel.setEyeCareFilterEnabled(next)
                                                viewModel.announceIfEnabled(if (next) eyeCareOnMsg else eyeCareOffMsg)
                                            },
                                            onBack = { navController.popBackStack() },
                                            onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                                            onRewindParagraph = { viewModel.playerManager.rewindParagraph() },
                                            onForwardParagraph = { viewModel.playerManager.forwardParagraph() },
                                            onPreviousChapter = { viewModel.playerManager.previousChapter() },
                                            onNextChapter = { viewModel.playerManager.nextChapter() },
                                            onSelectChapter = { idx -> viewModel.playerManager.switchChapter(idx) },
                                            onSeekParagraph = { idx -> viewModel.playerManager.seekToParagraph(idx) },
                                            onSeekToMs = { posMs -> viewModel.playerManager.seekToMs(posMs) },
                                            onChangeSpeed = { speed ->
                                                viewModel.playerManager.setPlaybackSpeed(speed)
                                                viewModel.updatePreferences(playbackSpeed = speed)
                                            },
                                            onChangePitch = { pitch ->
                                                viewModel.playerManager.setVoicePitch(pitch)
                                                viewModel.updatePreferences(voicePitch = pitch)
                                            },
                                            onSetSleepTimer = { mins -> viewModel.playerManager.setSleepTimer(mins) },
                                            onSetSleepAtEndOfChapter = { viewModel.playerManager.setSleepAtEndOfChapter() },
                                            onAddBookmark = { note -> viewModel.addPlayerBookmark(note) },
                                            onDeleteBookmark = { targetBookId, bookmarkId ->
                                                viewModel.deleteBookmark(targetBookId, bookmarkId)
                                            },
                                            onJumpToBookmark = { chIdx, pIdx ->
                                                if (chIdx == playerState.currentChapterIndex) {
                                                    viewModel.playerManager.seekToParagraph(pIdx)
                                                } else {
                                                    viewModel.playerManager.switchChapter(chIdx, pIdx)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            if (useNavigationRail && showMiniPlayer) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    hapticsEnabled = hapticsEnabled,
                                    onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                                    onForwardParagraph = { viewModel.playerManager.forwardParagraph() },
                                    onOpenPlayer = {
                                        navController.navigate(VozLibroRoutes.PLAYER) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showSupportDialog) {
                SupportVoluntaryDialog(
                    uiState = donationUiState,
                    hapticsEnabled = hapticsEnabled,
                    onSelectTier = onSelectSupportTier,
                    onConfirmDonation = onLaunchSupportDonation,
                    onDismiss = {
                        onClearSupportFeedback()
                        showSupportDialog = false
                    }
                )
            }

            GlobalSupportAndPolicyModals(
                showPayPalDialog = showPayPalDialog,
                showPrivacyDialog = showPrivacyDialog,
                showAiSupportDialog = showAiSupportDialog,
                supportAiUiState = supportAiUiState,
                onDismissPayPal = onDismissPayPal,
                onDismissPrivacy = onDismissPrivacy,
                onDismissAiSupport = onDismissAiSupport,
                onSendAiQuestion = onSendAiQuestion,
                onResetAiConversation = onResetAiConversation,
                onNotice = { msg -> viewModel.announceIfEnabled(msg) }
            )
        }
    }
}

@Composable
private fun GlobalSupportAndPolicyModals(
    showPayPalDialog: Boolean,
    showPrivacyDialog: Boolean,
    showAiSupportDialog: Boolean,
    supportAiUiState: SupportUiState,
    onDismissPayPal: () -> Unit,
    onDismissPrivacy: () -> Unit,
    onDismissAiSupport: () -> Unit,
    onSendAiQuestion: (String) -> Unit,
    onResetAiConversation: () -> Unit,
    onNotice: (String) -> Unit
) {
    val context = LocalContext.current
    val browserErrorMsg = stringResource(R.string.paypal_browser_unavailable)

    if (showPayPalDialog) {
        PayPalSupportDialog(
            onContinueToPayPal = {
                onDismissPayPal()
                openExternalBrowserUrl(
                    context = context,
                    url = SupportAssistantHelper.PAYPAL_URL,
                    onError = { onNotice(browserErrorMsg) }
                )
            },
            onDismiss = onDismissPayPal
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = onDismissPrivacy)
    }

    if (showAiSupportDialog) {
        SupportCenterDialog(
            uiState = supportAiUiState,
            onSendQuestion = onSendAiQuestion,
            onResetConversation = onResetAiConversation,
            onContactDeveloperNotice = onNotice,
            onDismiss = onDismissAiSupport
        )
    }
}
