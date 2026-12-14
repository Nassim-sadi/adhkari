package com.ns.adhkari

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.notifications.AdhkariNotifications
import com.ns.adhkari.ui.AdhkariViewModel
import com.ns.adhkari.ui.CelebrationEvent
import com.ns.adhkari.ui.components.AdhkariTab
import com.ns.adhkari.ui.components.FloatingBottomNavBar
import com.ns.adhkari.ui.components.OnboardingOverlay
import com.ns.adhkari.ui.screens.HomeScreen
import com.ns.adhkari.ui.screens.MisbahaScreen
import com.ns.adhkari.ui.screens.ReaderScreen
import com.ns.adhkari.ui.screens.RemindersScreen
import com.ns.adhkari.ui.screens.SettingsScreen
import com.ns.adhkari.ui.theme.AdhkariTheme
import kotlinx.coroutines.launch

object AdhkariRoutes {
    const val MAIN = "main"
    const val READER = "reader/{mode}"

    fun readerRoute(mode: String): String = "reader/$mode"
}

class MainActivity : ComponentActivity() {

    private val viewModel: AdhkariViewModel by viewModels()
    private var pendingLaunchPeriodKey by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingLaunchPeriodKey = intent?.getStringExtra(AdhkariNotifications.EXTRA_PERIOD)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (uiState.settings.themeChoice) {
                ThemeChoice.SYSTEM -> systemDark
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK, ThemeChoice.OLED_BLACK -> true
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            AdhkariTheme(themeChoice = uiState.settings.themeChoice) {
                AdhkariAppRoot(
                    viewModel = viewModel,
                    pendingLaunchPeriodKey = pendingLaunchPeriodKey,
                    onConsumeLaunchPeriod = { pendingLaunchPeriodKey = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val periodKey = intent.getStringExtra(AdhkariNotifications.EXTRA_PERIOD)
        if (periodKey != null) {
            pendingLaunchPeriodKey = periodKey
        }
    }
}

@Composable
private fun AdhkariAppRoot(
    viewModel: AdhkariViewModel,
    pendingLaunchPeriodKey: String?,
    onConsumeLaunchPeriod: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val isOnMainRoute = navBackStackEntry?.destination?.route == AdhkariRoutes.MAIN ||
        navBackStackEntry?.destination?.route == null

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeCelebration by remember { mutableStateOf<CelebrationEvent?>(null) }

    // Refresh Android system permission diagnostics whenever returning from System Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionHealth()
                viewModel.refreshLogicalDayIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.celebrationEvents.collect { celebration ->
            activeCelebration = celebration
        }
    }

    // Deep-link directly to Reader when launched from a Morning or Evening notification
    LaunchedEffect(pendingLaunchPeriodKey) {
        if (!pendingLaunchPeriodKey.isNullOrBlank()) {
            val targetPeriod = AdhkarPeriod.fromKey(pendingLaunchPeriodKey)
            navController.navigate(AdhkariRoutes.readerRoute(targetPeriod.key)) {
                launchSingleTop = true
            }
            onConsumeLaunchPeriod()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = AdhkariRoutes.MAIN
        ) {
            composable(AdhkariRoutes.MAIN) {
                val pagerState = rememberPagerState(initialPage = AdhkariTab.HOME.ordinal) {
                    AdhkariTab.entries.size
                }
                val coroutineScope = rememberCoroutineScope()
                val bottomNavReserve = 96.dp

                BackHandler(enabled = pagerState.currentPage != AdhkariTab.HOME.ordinal) {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(AdhkariTab.HOME.ordinal)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (AdhkariTab.entries[page]) {
                            AdhkariTab.HOME -> {
                                HomeScreen(
                                    uiState = uiState,
                                    onOpenReader = { period ->
                                        navController.navigate(AdhkariRoutes.readerRoute(period.key))
                                    },
                                    onOpenCategory = { category ->
                                        viewModel.startCategorySession(category)
                                        navController.navigate(AdhkariRoutes.readerRoute("cat_${category.key}"))
                                    },
                                    onOpenRecovery = {
                                        viewModel.startQuickRecovery()
                                        navController.navigate(AdhkariRoutes.readerRoute("recovery"))
                                    },
                                    onOpenMisbaha = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(AdhkariTab.MISBAHA.ordinal)
                                        }
                                    },
                                    onSnoozeMinutes = viewModel::snoozeSessionMinutes,
                                    onSnoozePickTime = viewModel::snoozeSessionAtTime,
                                    onCancelSnooze = viewModel::cancelSnooze,
                                    onPermissionResult = viewModel::refreshPermissionHealth,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }

                            AdhkariTab.MISBAHA -> {
                                MisbahaScreen(
                                    uiState = uiState,
                                    onTapTasbih = viewModel::tapTasbih,
                                    onUndoTap = viewModel::undoTasbihTap,
                                    onResetCurrent = viewModel::resetTasbihCurrent,
                                    onResetRounds = viewModel::resetTasbihRounds,
                                    onSelectPreset = viewModel::selectTasbihPreset,
                                    onSetTargetForSelected = viewModel::setTasbihTargetForActivePreset,
                                    onAddCustomPreset = viewModel::addCustomTasbihPreset,
                                    onUpdateCustomPreset = viewModel::updateCustomTasbihPreset,
                                    onDeleteCustomPreset = viewModel::deleteCustomTasbihPreset,
                                    onToggleHaptic = viewModel::setTasbihHapticEnabled,
                                    onBack = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(AdhkariTab.HOME.ordinal)
                                        }
                                    },
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }

                            AdhkariTab.REMINDERS -> {
                                RemindersScreen(
                                    uiState = uiState,
                                    onAddSlot = viewModel::addReminderSlot,
                                    onToggleSlot = viewModel::toggleReminderSlot,
                                    onUpdateSlotTime = viewModel::updateReminderSlotTime,
                                    onDeleteSlot = viewModel::deleteReminderSlot,
                                    onToggleSmartAutoCancel = viewModel::setSmartSameDayAutoCancel,
                                    onToggleMiniReminders = viewModel::setMiniRemindersEnabled,
                                    onAddMiniSlot = viewModel::addMiniSlot,
                                    onToggleMiniSlot = viewModel::toggleMiniSlot,
                                    onUpdateMiniSlotTime = viewModel::updateMiniSlotTime,
                                    onDeleteMiniSlot = viewModel::deleteMiniSlot,
                                    onToggleHourlyRandom = viewModel::setHourlyRandomEnabled,
                                    onHourlyIntervalChange = viewModel::setHourlyIntervalMinutes,
                                    onHourlyWindowChange = viewModel::setHourlyWindow,
                                    onToggleOverlayBubble = viewModel::requestToggleOverlayBubble,
                                    onTestFloatingBubble = viewModel::testFloatingBubbleNow,
                                    onCancelSnooze = viewModel::cancelSnooze,
                                    onTestNotification = viewModel::sendTestNotification,
                                    onTestMiniNotification = viewModel::sendRandomMiniNotification,
                                    onPermissionResult = viewModel::refreshPermissionHealth,
                                    onBack = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(AdhkariTab.HOME.ordinal)
                                        }
                                    },
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }

                            AdhkariTab.SETTINGS -> {
                                SettingsScreen(
                                    uiState = uiState,
                                    onFontChange = viewModel::setFontChoice,
                                    onFontSizeChange = viewModel::setFontSize,
                                    onLineHeightChange = viewModel::setLineHeight,
                                    onShowTashkeelChange = viewModel::setShowTashkeel,
                                    onShowReferencesChange = viewModel::setShowReferences,
                                    onTapAnywhereChange = viewModel::setTapAnywhere,
                                    onAutoAdvanceChange = viewModel::setAutoAdvance,
                                    onHapticChange = viewModel::setHapticOnTap,
                                    onChimeChange = viewModel::setCompletionChime,
                                    onStreakRuleChange = viewModel::setStreakRule,
                                    onThemeChange = viewModel::setThemeChoice,
                                    onPermissionResult = viewModel::refreshPermissionHealth,
                                    onExportBackup = viewModel::exportBackupToUri,
                                    onImportBackup = viewModel::importBackupFromUri,
                                    onBack = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(AdhkariTab.HOME.ordinal)
                                        }
                                    },
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }
                        }
                    }

                    FloatingBottomNavBar(
                        currentPage = pagerState.currentPage,
                        pageOffsetFraction = pagerState.currentPageOffsetFraction,
                        showRemindersAlertDot = !uiState.permissionHealth.notificationsGranted,
                        onSelectTab = { tab ->
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(tab.ordinal)
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            composable(
                route = AdhkariRoutes.READER,
                arguments = listOf(navArgument("mode") { type = NavType.StringType })
            ) { backStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: AdhkarPeriod.MORNING.key
                val isRecovery = mode == "recovery"
                val category = if (mode.startsWith("cat_")) {
                    AdhkarCategory.fromKey(mode.removePrefix("cat_"))
                } else null
                val period = if (isRecovery || category != null) null else AdhkarPeriod.fromKey(mode)

                ReaderScreen(
                    uiState = uiState,
                    period = period,
                    category = category,
                    isRecoveryMode = isRecovery,
                    activeCelebration = activeCelebration,
                    onDismissCelebration = {
                        activeCelebration = null
                        navController.popBackStack(AdhkariRoutes.MAIN, inclusive = false)
                    },
                    onTapItem = { item ->
                        when {
                            isRecovery -> viewModel.tapRecoveryDhikr(item)
                            category != null -> viewModel.tapCategoryDhikr(item)
                            period != null -> viewModel.tapDhikr(period, item)
                        }
                    },
                    onMarkItemDone = { item ->
                        if (period != null) viewModel.markDhikrDone(period, item)
                    },
                    onMarkRemainingDone = {
                        when {
                            category != null -> viewModel.markCategoryRemainingDone()
                            period != null -> viewModel.markRemainingDone(period)
                        }
                    },
                    onResetSession = {
                        when {
                            category != null -> viewModel.resetCategorySession()
                            period != null -> viewModel.resetSession(period)
                        }
                    },
                    onToggleViewMode = viewModel::setViewMode,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        if (!uiState.isLoading && !uiState.settings.onboardingCompleted) {
            OnboardingOverlay(
                permissionHealth = uiState.permissionHealth,
                onPermissionResult = viewModel::refreshPermissionHealth,
                onComplete = viewModel::completeOnboarding
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isOnMainRoute) 92.dp else 16.dp)
        )
    }
}

