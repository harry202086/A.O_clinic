package com.aoclinic

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.isSystemInDarkTheme
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.DarkAppColors
import com.aoclinic.ui.theme.v2.LightAppColors
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.DarkAoColors
import com.aoclinic.ui.theme.v2.LightAoColors
import com.aoclinic.ui.theme.v2.LocalAoColors
import com.aoclinic.ui.theme.v2.ThemeMode
import com.aoclinic.ui.theme.v2.LocalThemeMode
import com.aoclinic.ui.theme.v2.LocalThemeModeSetter
import com.aoclinic.ui.theme.v2.UiPrefs
import com.aoclinic.ui.theme.v2.resolveIsArabic
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.CompositionLocalProvider
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import android.app.Activity
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.aoclinic.ui.components.v2.SystemBarIcons
import com.aoclinic.ui.components.rememberLogoutHandler
import com.aoclinic.system.NotificationHelper
import com.aoclinic.system.UserRole
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.ui.nav.AppNavGraph
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.screens.LockScreen
import com.aoclinic.ui.screens.ClinicOnboardingScreen
import com.aoclinic.ui.screens.EmailVerificationScreen
import com.aoclinic.ui.theme.*
import com.aoclinic.data.sync.SyncUiState
import com.aoclinic.system.SyncStatus
import com.aoclinic.ui.components.SyncStatusBanner
import com.aoclinic.ui.components.SyncStateIndicator
import com.aoclinic.ui.components.toIndicator
import com.aoclinic.ui.components.v2.AoBottomBar
import com.aoclinic.ui.components.v2.BottomBarItem
import com.aoclinic.ui.nav.shellTabs
import com.aoclinic.ui.nav.isTabRoute
import com.aoclinic.ui.components.GlobalLoadingState
import com.aoclinic.ui.components.SessionErrorState
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.SecurityManager
import com.aoclinic.system.LegacyMediaMigrator
import com.aoclinic.system.BackupSecretStore
import com.aoclinic.system.BackupAutoWorker
import androidx.work.WorkManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var security: SecurityManager
    @Inject lateinit var auth: AuthManager
    @Inject lateinit var syncManager: com.aoclinic.system.SyncManager
    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var legacyMediaMigrator: LegacyMediaMigrator
    @Inject lateinit var backupSecretStore: BackupSecretStore

    private val isUnlocked = mutableStateOf(false)
    private val lastInteraction = mutableLongStateOf(System.currentTimeMillis())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                isUnlocked.value = false
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInteraction.longValue = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        syncManager.onAppForeground()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        
        NotificationHelper.createNotificationChannel(this)
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        requestIgnoreBatteryOptimizations()
        checkAndRequestPermissions()

        setContent {
            val nav = rememberNavController()
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val customDrawerContent = remember { mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null) }

            val unlocked by isUnlocked
            val session by sessionManager.session.collectAsState()
            val context = LocalContext.current
            val uiPrefs = remember { UiPrefs(context) }
            var appLanguage by remember { mutableStateOf(uiPrefs.language) }
            val setAppLanguage: (AppLanguage) -> Unit = remember {
                { lang ->
                    appLanguage = lang
                    uiPrefs.language = lang
                }
            }
            var themeMode by remember { mutableStateOf(uiPrefs.themeMode) }
            val setThemeMode: (ThemeMode) -> Unit = remember {
                { mode ->
                    themeMode = mode
                    uiPrefs.themeMode = mode
                }
            }
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }
            val appColors = if (isDark) DarkAppColors else LightAppColors
            val aoColors = if (isDark) DarkAoColors else LightAoColors
            val configuration = androidx.compose.ui.platform.LocalConfiguration.current
            val deviceLanguage = configuration.locales[0].language
            val isArabic = resolveIsArabic(appLanguage, deviceLanguage)
            val appStrings = if (isArabic) ArabicStrings else EnglishStrings
            val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

            var previousClinicId by remember { mutableStateOf(session.activeClinicId) }

            LaunchedEffect(session.activeClinicId) {
                if (previousClinicId.isNotBlank() && session.activeClinicId.isNotBlank() && previousClinicId != session.activeClinicId) {
                    val dest = if (session.role == UserRole.ASSISTANT || session.role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    try {
                        nav.navigate(dest) {
                            popUpTo(0) { inclusive = true }
                        }
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Failed to navigate on clinic switch", e)
                    }
                }
                previousClinicId = session.activeClinicId
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()

            LaunchedEffect(lifecycleState) {
                if (lifecycleState == Lifecycle.State.RESUMED && auth.isLoggedIn) {
                    auth.startProfileSync()
                }
            }

            AOClinicTheme(isArabic = isArabic, isDark = isDark) {
                CompositionLocalProvider(
                    LocalStrings provides appStrings,
                    LocalLayoutDirection provides layoutDirection,
                    LocalAppColors provides appColors,
                    LocalAoColors provides aoColors,
                    LocalAppLanguage provides appLanguage,
                    LocalLanguageSetter provides setAppLanguage,
                    LocalThemeMode provides themeMode,
                    LocalThemeModeSetter provides setThemeMode
                ) {
                    val logoutHandler = rememberLogoutHandler { scope.launch { auth.logout() } }
                    val lockEnabled by produceState<Boolean?>(initialValue = null) {
                        security.lockEnabledFlow.collect { value = it }
                    }
                    val isLoggedIn = auth.isLoggedIn
                    val lockDurationMs by security.lockDurationFlow.collectAsState(initial = 5 * 60 * 1000L)

                    LaunchedEffect(unlocked, lockEnabled, isLoggedIn) {
                        if (lockEnabled == true && unlocked && isLoggedIn) {
                            while (true) {
                                delay(30_000L)
                                val elapsed = System.currentTimeMillis() - lastInteraction.longValue
                                if (elapsed >= lockDurationMs) {
                                    isUnlocked.value = false
                                    break
                                }
                            }
                        }
                    }

                    if (lockEnabled == null) {
                        Box(modifier = Modifier.fillMaxSize().background(LocalAppColors.current.background))
                    } else if (lockEnabled == true && !unlocked && isLoggedIn) {
                        LockScreen(
                            onUnlocked = { isUnlocked.value = true },
                            onSignOut = {
                                isUnlocked.value = false
                                scope.launch { auth.logout() }
                            }
                        )
                    } else {
                        // Canonical Session Integration: Root Fail-Closed and State Gating
                        when (session.sessionState) {
                            SessionState.AUTHENTICATING,
                            SessionState.IDENTITY_READY,
                            SessionState.RESOLVING_SESSION,
                            SessionState.SWITCHING_CLINIC -> {
                                GlobalLoadingState(message = "Verifying canonical session...")
                            }
                            SessionState.ONBOARDING_REQUIRED -> {
                                ClinicOnboardingScreen(
                                    onLogout = logoutHandler
                                )
                            }
                            SessionState.EMAIL_VERIFICATION_REQUIRED -> {
                                EmailVerificationScreen(
                                    onCheckVerification = {
                                        val firebaseUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                                        if (firebaseUser != null) {
                                            sessionManager.resolveSession(firebaseUser.uid, firebaseUser.email ?: "")
                                        }
                                    },
                                    onLogout = logoutHandler
                                )
                            }
                            SessionState.SESSION_ERROR -> {
                                SessionErrorState(
                                    message = "Session resolution failed or membership unverified.",
                                    onRetry = {
                                        sessionManager.retryResolve()
                                    }
                                )
                            }
                            SessionState.SIGNED_OUT -> {
                                val navBackStackEntry by nav.currentBackStackEntryAsState()
                                val currentRoute = navBackStackEntry?.destination?.route
                                val appColors = LocalAppColors.current

                                Scaffold(
                                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                                    containerColor = appColors.background,
                                    contentWindowInsets = WindowInsets.systemBars
                                ) { innerPadding ->
                                    AppNavGraph(
                                        navController = nav,
                                        authManager = auth,
                                        sessionManager = sessionManager,
                                        drawerState = drawerState,
                                        setCustomDrawer = { content -> customDrawerContent.value = content },
                                        modifier = Modifier.fillMaxSize().padding(innerPadding)
                                    )
                                }
                            }
                            SessionState.SESSION_READY -> {
                                if (!session.isAuthorized) {
                                    SessionErrorState(
                                        message = "Active clinic membership is not active or unauthorized.",
                                        onRetry = {
                                            sessionManager.retryResolve()
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) {
                                        if (com.aoclinic.BuildConfig.APPLICATION_ID == "com.aoclinic" && !legacyMediaMigrator.isMigrated()) {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                try {
                                                    legacyMediaMigrator.migrate()
                                                } catch (e: Exception) {
                                                    android.util.Log.e("MainActivity", "Legacy media migration failed", e)
                                                }
                                            }
                                        }

                                        if (backupSecretStore.isAutoBackupV2Enabled() && backupSecretStore.hasPassword() && backupSecretStore.getTreeUri() != null) {
                                            BackupAutoWorker.scheduleDaily(this@MainActivity)
                                        } else {
                                            WorkManager.getInstance(this@MainActivity).cancelUniqueWork(BackupAutoWorker.WORK_NAME)
                                        }
                                        WorkManager.getInstance(this@MainActivity).cancelUniqueWork("auto_backup")
                                    }

                                    val navBackStackEntry by nav.currentBackStackEntryAsState()
                                    val currentRoute = navBackStackEntry?.destination?.route

                                    val role = session.role
                                    val tabRoutes = shellTabs(role).map { it.route }
                                    val showBottomBar = isLoggedIn && isTabRoute(currentRoute, tabRoutes + Routes.MORE)

                                    val convertedRoutes = listOf(Routes.DASHBOARD, Routes.MORE)
                                    val cleanRoute = currentRoute?.substringBefore("?")
                                    val isConverted = cleanRoute in convertedRoutes

                                    val appColors = LocalAppColors.current
                                    val barColor = if (isConverted) appColors.background else LocalAppColors.current.background
                                    val navBarColor = if (showBottomBar) appColors.surface else barColor

                                    val view = LocalView.current
                                    SideEffect {
                                        val window = (view.context as? Activity)?.window
                                        window?.let {
                                            it.statusBarColor = barColor.toArgb()
                                            it.navigationBarColor = navBarColor.toArgb()
                                        }
                                    }
                                    SystemBarIcons(barColor = barColor, navBarColor = navBarColor)

                                    val strings = LocalStrings.current
                                    val moreStrings = strings.moreV2
                                    val bottomBarItems = shellTabs(role).map { tab ->
                                        val label = when (tab.labelKey) {
                                            "home" -> moreStrings.tab_home
                                            "appointments" -> moreStrings.tab_appointments
                                            "schedule" -> moreStrings.tab_appointments
                                            "patients" -> moreStrings.tab_patients
                                            "my_patients" -> moreStrings.tab_patients
                                            "accounts" -> moreStrings.tab_accounts
                                            "collect" -> moreStrings.tab_accounts
                                            "more" -> moreStrings.tab_more
                                            else -> tab.labelKey
                                        }
                                        BottomBarItem(route = tab.route, icon = tab.icon, label = label)
                                    }

                                    var bottomBarHeight by remember { mutableStateOf(0.dp) }
                                    val density = LocalDensity.current
                                    val syncState by syncManager.uiState.collectAsState(initial = SyncUiState(SyncStatus.SYNCED, 0))
                                    val indicator = syncState.toIndicator()

                                    Scaffold(
                                        modifier = Modifier.fillMaxSize(),
                                        containerColor = if (isConverted) appColors.background else LocalAppColors.current.background,
                                        contentWindowInsets = WindowInsets.systemBars,
                                        bottomBar = {
                                            if (showBottomBar) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(appColors.surface)
                                                        .onGloballyPositioned { coordinates ->
                                                            bottomBarHeight = with(density) { coordinates.size.height.toDp() }
                                                        }
                                                ) {
                                                    AoBottomBar(
                                                        items = bottomBarItems,
                                                        currentRoute = currentRoute ?: "",
                                                        onItemSelected = { item ->
                                                            if (currentRoute != item.route) {
                                                                nav.navigate(item.route) {
                                                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                                                    launchSingleTop = true
                                                                    restoreState = true
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier.navigationBarsPadding()
                                                    )
                                                }
                                            }
                                        }
                                    ) { innerPadding ->
                                        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                            if (indicator != null) {
                                                val reviewCount = if (indicator == SyncStateIndicator.NEEDS_ATTENTION) syncState.reviewableCount else 0
                                                val bannerClick: (() -> Unit)? = if (indicator == SyncStateIndicator.NEEDS_ATTENTION) {
                                                    { nav.navigate(Routes.SYNC_REVIEW) }
                                                } else null
                                                SyncStatusBanner(
                                                    state = indicator,
                                                    pendingCount = syncState.pendingCount,
                                                    reviewCount = reviewCount,
                                                    onClick = bannerClick
                                                )
                                            }
                                            AppNavGraph(
                                                navController = nav,
                                                authManager = auth,
                                                sessionManager = sessionManager,
                                                drawerState = drawerState,
                                                setCustomDrawer = { _ -> },
                                                bottomBarHeight = bottomBarHeight,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.VIBRATE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.SCHEDULE_EXACT_ALARM)
        }

        val toRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (toRequest.isNotEmpty()) {
            permissionLauncher.launch(toRequest.toTypedArray())
        }
    }

    private fun requestIgnoreBatteryOptimizations() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) {}
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(screenOffReceiver) } catch (e: Exception) {}
    }
}

data class DrawerItem(val label: String, val icon: ImageVector, val route: String)

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.SYSTEM }
val LocalLanguageSetter = staticCompositionLocalOf<(AppLanguage) -> Unit> { {} }
