package com.ns.adhkari

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.ns.adhkari.model.AppSettings
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.ReminderConfig
import com.ns.adhkari.model.SalatType
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.notifications.AdhkariNotifications
import com.ns.adhkari.notifications.OverlayPopupQueueManager
import com.ns.adhkari.notifications.PermissionHealthState
import com.ns.adhkari.ui.AdhkariUiState
import com.ns.adhkari.ui.AdhkariViewModel
import com.ns.adhkari.ui.CelebrationEvent
import com.ns.adhkari.ui.components.AdhkariTab
import com.ns.adhkari.ui.components.FloatingBottomNavBar
import com.ns.adhkari.ui.components.OnboardingOverlay
import com.ns.adhkari.ui.screens.HomeScreen
import com.ns.adhkari.ui.screens.MisbahaHomeCard
import com.ns.adhkari.ui.screens.MisbahaScreen
import com.ns.adhkari.ui.screens.PostPrayerSelectorScreen
import com.ns.adhkari.ui.screens.ReaderScreen
import com.ns.adhkari.ui.screens.RemindersScreen
import com.ns.adhkari.ui.screens.SettingsScreen
import com.ns.adhkari.ui.theme.AdhkariTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

object AdhkariRoutes {
    const val MAIN = "main"
    const val POST_PRAYER = "post_prayer"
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
            val themeChoiceFlow = remember(viewModel) {
                viewModel.uiState.map { it.settings.themeChoice }.distinctUntilChanged()
            }
            val themeChoice by themeChoiceFlow.collectAsStateWithLifecycle(
                initialValue = viewModel.uiState.value.settings.themeChoice
            )
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeChoice) {
                ThemeChoice.SYSTEM -> systemDark
                ThemeChoice.LIGHT -> false
                ThemeChoice.DARK, ThemeChoice.OLED_BLACK -> true
            }

            val lastAppliedDark = remember { arrayOfNulls<Boolean>(1) }
            SideEffect {
                if (lastAppliedDark[0] != isDark) {
                    lastAppliedDark[0] = isDark
                    val barStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                }
            }

            AdhkariTheme(themeChoice = themeChoice) {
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

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { OverlayPopupQueueManager.drainIfReady(applicationContext) }
        }
    }
}

@Immutable
private data class AppRootGateState(
    val isLoading: Boolean,
    val onboardingCompleted: Boolean,
    val onboardingHealth: PermissionHealthState?
)

@Composable
private fun AdhkariAppRoot(
    viewModel: AdhkariViewModel,
    pendingLaunchPeriodKey: String?,
    onConsumeLaunchPeriod: () -> Unit
) {
    val rootGateFlow = remember(viewModel) {
        viewModel.uiState.map { state ->
            AppRootGateState(
                isLoading = state.isLoading,
                onboardingCompleted = state.settings.onboardingCompleted,
                onboardingHealth = if (state.settings.onboardingCompleted) null else state.permissionHealth
            )
        }.distinctUntilChanged()
    }
    val rootGate by rootGateFlow.collectAsStateWithLifecycle(
        initialValue = viewModel.uiState.value.let { state ->
            AppRootGateState(
                isLoading = state.isLoading,
                onboardingCompleted = state.settings.onboardingCompleted,
                onboardingHealth = if (state.settings.onboardingCompleted) null else state.permissionHealth
            )
        }
    )
    val snackbarHostState = remember { SnackbarHostState() }
    var activeCelebration by remember { mutableStateOf<CelebrationEvent?>(null) }

    // Refresh Android system permission diagnostics whenever returning from System Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshPermissionHealth()
                    viewModel.refreshLogicalDayIfNeeded()
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.flushPendingWrites()
                }
                else -> Unit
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

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            rootGate.isLoading -> {
                // Keep a neutral background while persisted state loads to avoid flashing the main screen.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                )
            }

            !rootGate.onboardingCompleted -> {
                OnboardingOverlay(
                    permissionHealth = rootGate.onboardingHealth ?: PermissionHealthState(
                        notificationsGranted = true,
                        exactAlarmsAllowed = true,
                        batteryUnrestricted = true
                    ),
                    onPermissionResult = viewModel::refreshPermissionHealth,
                    onComplete = viewModel::completeOnboarding
                )
            }

            else -> {
                MainContent(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    activeCelebration = activeCelebration,
                    onSetCelebration = { activeCelebration = it },
                    pendingLaunchPeriodKey = pendingLaunchPeriodKey,
                    onConsumeLaunchPeriod = onConsumeLaunchPeriod
                )
            }
        }
    }
}

@Composable
private fun MainContent(
    viewModel: AdhkariViewModel,
    snackbarHostState: SnackbarHostState,
    activeCelebration: CelebrationEvent?,
    onSetCelebration: (CelebrationEvent?) -> Unit,
    pendingLaunchPeriodKey: String?,
    onConsumeLaunchPeriod: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isOnMainRoute = currentRoute == AdhkariRoutes.MAIN || currentRoute == null
    var notificationScrollTrigger by remember { mutableIntStateOf(0) }

    // Deep-link directly to Reader when launched from a Morning or Evening notification
    LaunchedEffect(pendingLaunchPeriodKey) {
        if (!pendingLaunchPeriodKey.isNullOrBlank()) {
            val targetPeriod = AdhkarPeriod.fromKey(pendingLaunchPeriodKey)
            val currentMode = navController.currentBackStackEntry?.arguments?.getString("mode")
            val isAlreadyOnTarget = currentRoute == AdhkariRoutes.READER && currentMode == targetPeriod.key
            navController.navigate(AdhkariRoutes.readerRoute(targetPeriod.key)) {
                launchSingleTop = true
            }
            if (isAlreadyOnTarget) {
                notificationScrollTrigger += 1
            }
            onConsumeLaunchPeriod()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = AdhkariRoutes.MAIN,
            enterTransition = {
                slideInHorizontally(
                    initialOffsetX = { fullWidth -> -fullWidth / 5 },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(220))
            },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { fullWidth -> fullWidth / 8 },
                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                )
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth / 8 },
                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                )
            },
            popExitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { fullWidth -> -fullWidth / 4 },
                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            composable(AdhkariRoutes.MAIN) {
                val pagerState = rememberPagerState(initialPage = AdhkariTab.HOME.ordinal) {
                    AdhkariTab.entries.size
                }
                val coroutineScope = rememberCoroutineScope()
                val bottomNavReserve = 96.dp

                val notificationsGrantedFlow = remember(viewModel) {
                    viewModel.uiState.map { it.permissionHealth.notificationsGranted }.distinctUntilChanged()
                }
                val notificationsGranted by notificationsGrantedFlow.collectAsStateWithLifecycle(
                    initialValue = viewModel.uiState.value.permissionHealth.notificationsGranted
                )

                val navigateToTab: (AdhkariTab) -> Unit = remember(pagerState, coroutineScope) {
                    { tab ->
                        val target = tab.ordinal
                        if (target != pagerState.currentPage) {
                            coroutineScope.launch {
                                if (abs(target - pagerState.currentPage) > 1) {
                                    pagerState.scrollToPage(target)
                                } else {
                                    pagerState.animateScrollToPage(target)
                                }
                            }
                        }
                    }
                }
                val goHome: () -> Unit = remember(navigateToTab) {
                    { navigateToTab(AdhkariTab.HOME) }
                }
                val goMisbaha: () -> Unit = remember(navigateToTab) {
                    { navigateToTab(AdhkariTab.MISBAHA) }
                }
                val onOpenReader: (AdhkarPeriod) -> Unit = remember(navController) {
                    { period ->
                        navController.navigate(AdhkariRoutes.readerRoute(period.key))
                    }
                }
                val onOpenCategory: (AdhkarCategory) -> Unit = remember(navController, viewModel) {
                    { category ->
                        if (category == AdhkarCategory.POST_PRAYER) {
                            navController.navigate(AdhkariRoutes.POST_PRAYER)
                        } else {
                            viewModel.startCategorySession(category)
                            navController.navigate(AdhkariRoutes.readerRoute("cat_${category.key}"))
                        }
                    }
                }
                val onOpenRecovery: () -> Unit = remember(navController, viewModel) {
                    {
                        viewModel.startQuickRecovery()
                        navController.navigate(AdhkariRoutes.readerRoute("recovery"))
                    }
                }

                PagerBackHandler(pagerState = pagerState, onBack = goHome)

                val misbahaCardSlot: @Composable () -> Unit = remember(viewModel, goMisbaha) {
                    { HomeMisbahaSummaryCard(viewModel = viewModel, onOpenMisbaha = goMisbaha) }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        key = { page -> AdhkariTab.entries[page].key },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (AdhkariTab.entries[page]) {
                            AdhkariTab.HOME -> {
                                val homeStateFlow = remember(viewModel) {
                                    viewModel.uiState.map { s -> homeSlice(s) }.distinctUntilChanged()
                                }
                                val homeState by homeStateFlow.collectAsStateWithLifecycle(
                                    initialValue = remember(viewModel) { homeSlice(viewModel.uiState.value) }
                                )
                                HomeScreen(
                                    uiState = homeState,
                                    onOpenReader = onOpenReader,
                                    onOpenCategory = onOpenCategory,
                                    onOpenRecovery = onOpenRecovery,
                                    onOpenMisbaha = goMisbaha,
                                    onSnoozeMinutes = viewModel::snoozeSessionMinutes,
                                    onSnoozePickTime = viewModel::snoozeSessionAtTime,
                                    onCancelSnooze = viewModel::cancelSnooze,
                                    onPermissionResult = viewModel::refreshPermissionHealth,
                                    bottomNavReserve = bottomNavReserve,
                                    misbahaCardContent = misbahaCardSlot
                                )
                            }

                            AdhkariTab.MISBAHA -> {
                                val misbahaStateFlow = remember(viewModel) {
                                    viewModel.uiState.map { s -> misbahaSlice(s) }.distinctUntilChanged()
                                }
                                val misbahaState by misbahaStateFlow.collectAsStateWithLifecycle(
                                    initialValue = remember(viewModel) { misbahaSlice(viewModel.uiState.value) }
                                )
                                val isMisbahaActive by remember(pagerState) {
                                    derivedStateOf { pagerState.settledPage == AdhkariTab.MISBAHA.ordinal }
                                }
                                MisbahaScreen(
                                    uiState = misbahaState,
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
                                    onBack = goHome,
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve,
                                    keepScreenOn = isMisbahaActive
                                )
                            }

                            AdhkariTab.REMINDERS -> {
                                val remindersStateFlow = remember(viewModel) {
                                    viewModel.uiState.map { s -> remindersSlice(s) }.distinctUntilChanged()
                                }
                                val remindersState by remindersStateFlow.collectAsStateWithLifecycle(
                                    initialValue = remember(viewModel) { remindersSlice(viewModel.uiState.value) }
                                )
                                RemindersScreen(
                                    uiState = remindersState,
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
                                    onBack = goHome,
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }

                            AdhkariTab.SETTINGS -> {
                                val settingsStateFlow = remember(viewModel) {
                                    viewModel.uiState.map { s -> settingsSlice(s) }.distinctUntilChanged()
                                }
                                val settingsState by settingsStateFlow.collectAsStateWithLifecycle(
                                    initialValue = remember(viewModel) { settingsSlice(viewModel.uiState.value) }
                                )
                                SettingsScreen(
                                    uiState = settingsState,
                                    onFontChange = viewModel::setFontChoice,
                                    onFontSizeChange = viewModel::setFontSize,
                                    onLineHeightChange = viewModel::setLineHeight,
                                    onShowTashkeelChange = viewModel::setShowTashkeel,
                                    onVerseNumberStyleChange = viewModel::setVerseNumberStyle,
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
                                    onBack = goHome,
                                    showBackButton = false,
                                    bottomNavReserve = bottomNavReserve
                                )
                            }
                        }
                    }

                    val currentPageProvider = remember(pagerState) { { pagerState.currentPage } }
                    val pageOffsetProvider = remember(pagerState) {
                        { pagerState.currentPage + pagerState.currentPageOffsetFraction }
                    }
                    FloatingBottomNavBar(
                        currentPageProvider = currentPageProvider,
                        pageOffsetProvider = pageOffsetProvider,
                        showRemindersAlertDot = !notificationsGranted,
                        onSelectTab = navigateToTab,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            composable(route = AdhkariRoutes.POST_PRAYER) {
                val salatCountsFlow = remember(viewModel) {
                    viewModel.uiState.map { s ->
                        s.salatItems.mapValues { it.value.size }
                    }.distinctUntilChanged()
                }
                val salatCounts by salatCountsFlow.collectAsStateWithLifecycle(
                    initialValue = remember(viewModel) {
                        viewModel.uiState.value.salatItems.mapValues { it.value.size }
                    }
                )
                val onSelectSalat: (SalatType) -> Unit = remember(navController, viewModel) {
                    { salat ->
                        viewModel.startSalatSession(salat)
                        navController.navigate(AdhkariRoutes.readerRoute("salat_${salat.key}"))
                    }
                }
                val onBackFromSalat = remember<() -> Unit>(navController) {
                    { navController.popBackStack() }
                }
                PostPrayerSelectorScreen(
                    salatCounts = salatCounts,
                    onSelectSalat = onSelectSalat,
                    onBack = onBackFromSalat
                )
            }

            composable(
                route = AdhkariRoutes.READER,
                arguments = listOf(navArgument("mode") { type = NavType.StringType })
            ) { backStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: AdhkarPeriod.MORNING.key
                val isRecovery = mode == "recovery"
                val salat = remember(mode) {
                    if (mode.startsWith("salat_")) {
                        SalatType.fromKey(mode.removePrefix("salat_"))
                    } else null
                }
                val category = remember(mode) {
                    if (mode.startsWith("cat_")) {
                        AdhkarCategory.fromKey(mode.removePrefix("cat_"))
                    } else null
                }
                val period = remember(mode, isRecovery, salat, category) {
                    if (isRecovery || salat != null || category != null) null else AdhkarPeriod.fromKey(mode)
                }

                val readerStateFlow = remember(viewModel, isRecovery, salat, category, period) {
                    viewModel.uiState.map { s ->
                        readerSlice(s, isRecovery = isRecovery, salat = salat, category = category, period = period)
                    }.distinctUntilChanged()
                }
                val readerState by readerStateFlow.collectAsStateWithLifecycle(
                    initialValue = remember(viewModel, isRecovery, salat, category, period) {
                        readerSlice(
                            viewModel.uiState.value,
                            isRecovery = isRecovery,
                            salat = salat,
                            category = category,
                            period = period
                        )
                    }
                )

                val onClearCelebration = remember<() -> Unit>(onSetCelebration) {
                    { onSetCelebration(null) }
                }
                val onDismissCelebration = remember<() -> Unit>(navController, onSetCelebration) {
                    {
                        onSetCelebration(null)
                        navController.popBackStack(AdhkariRoutes.MAIN, inclusive = false)
                    }
                }
                val onTapItem: (com.ns.adhkari.model.DhikrItem) -> Unit = remember(viewModel, isRecovery, salat, category, period) {
                    { item ->
                        when {
                            isRecovery -> viewModel.tapRecoveryDhikr(item)
                            salat != null -> viewModel.tapSalatDhikr(salat, item)
                            category != null -> viewModel.tapCategoryDhikr(category, item)
                            period != null -> viewModel.tapDhikr(period, item)
                        }
                    }
                }
                val onUndoItem: (com.ns.adhkari.model.DhikrItem) -> Unit = remember(viewModel, isRecovery, salat, category, period) {
                    { item ->
                        when {
                            isRecovery -> viewModel.undoRecoveryDhikr(item)
                            salat != null -> viewModel.undoSalatDhikr(salat, item)
                            category != null -> viewModel.undoCategoryDhikr(category, item)
                            period != null -> viewModel.undoDhikr(period, item)
                        }
                    }
                }
                val onMarkItemDone: (com.ns.adhkari.model.DhikrItem) -> Unit = remember(viewModel, salat, category, period) {
                    { item ->
                        when {
                            salat != null -> viewModel.markSalatDhikrDone(salat, item)
                            category != null -> viewModel.markCategoryDhikrDone(category, item)
                            period != null -> viewModel.markDhikrDone(period, item)
                        }
                    }
                }
                val onMarkRemainingDone: () -> Unit = remember(viewModel, salat, category, period) {
                    {
                        when {
                            salat != null -> viewModel.markSalatRemainingDone(salat)
                            category != null -> viewModel.markCategoryRemainingDone(category)
                            period != null -> viewModel.markRemainingDone(period)
                        }
                    }
                }
                val onResetSession: () -> Unit = remember(viewModel, salat, category, period) {
                    {
                        when {
                            salat != null -> viewModel.resetSalatSession(salat)
                            category != null -> viewModel.resetCategorySession(category)
                            period != null -> viewModel.resetSession(period)
                        }
                    }
                }
                val onBack = remember<() -> Unit>(navController) {
                    {
                        navController.popBackStack()
                    }
                }

                ReaderScreen(
                    uiState = readerState,
                    period = period,
                    category = category,
                    salat = salat,
                    isRecoveryMode = isRecovery,
                    activeCelebration = activeCelebration,
                    onDismissCelebration = onDismissCelebration,
                    onClearCelebration = onClearCelebration,
                    onTapItem = onTapItem,
                    onUndoItem = onUndoItem,
                    onMarkItemDone = onMarkItemDone,
                    onMarkRemainingDone = onMarkRemainingDone,
                    onResetSession = onResetSession,
                    onToggleViewMode = viewModel::setViewMode,
                    onBack = onBack,
                    scrollToIncompleteTrigger = notificationScrollTrigger
                )
            }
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

@Composable
private fun PagerBackHandler(
    pagerState: PagerState,
    onBack: () -> Unit
) {
    val isNotHome by remember(pagerState) {
        derivedStateOf { pagerState.currentPage != AdhkariTab.HOME.ordinal }
    }
    BackHandler(enabled = isNotHome, onBack = onBack)
}

@Immutable
private data class HomeMisbahaSummary(
    val activePhrase: String,
    val todayCount: Int,
    val totalAllTime: Long
)

@Composable
private fun HomeMisbahaSummaryCard(
    viewModel: AdhkariViewModel,
    onOpenMisbaha: () -> Unit
) {
    val summaryFlow = remember(viewModel) {
        viewModel.uiState.map { s ->
            HomeMisbahaSummary(
                activePhrase = s.tasbihState.activePreset.phraseAr,
                todayCount = s.tasbihState.todayCount,
                totalAllTime = s.tasbihState.totalAllTimeCount
            )
        }.distinctUntilChanged()
    }
    val summary by summaryFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) {
            val t = viewModel.uiState.value.tasbihState
            HomeMisbahaSummary(t.activePreset.phraseAr, t.todayCount, t.totalAllTimeCount)
        }
    )
    MisbahaHomeCard(
        activePhrase = summary.activePhrase,
        todayCount = summary.todayCount,
        totalAllTime = summary.totalAllTime,
        onOpenMisbaha = onOpenMisbaha
    )
}

private fun homeSlice(s: AdhkariUiState): AdhkariUiState = AdhkariUiState(
    isLoading = false,
    logicalDate = "",
    morningItems = s.morningItems,
    eveningItems = s.eveningItems,
    categoryCounts = s.categoryCounts,
    streakState = s.streakState,
    effectiveStreak = s.effectiveStreak,
    lastSevenDays = s.lastSevenDays,
    progress = DailySessionProgress(""),
    companionStatus = s.companionStatus,
    morningStatus = s.morningStatus,
    eveningStatus = s.eveningStatus,
    morningProgressFraction = s.morningProgressFraction,
    eveningProgressFraction = s.eveningProgressFraction,
    morningMinutesLeft = s.morningMinutesLeft,
    eveningMinutesLeft = s.eveningMinutesLeft,
    reminderConfig = ReminderConfig(activeSnoozes = s.reminderConfig.activeSnoozes),
    permissionHealth = PermissionHealthState(
        notificationsGranted = s.permissionHealth.notificationsGranted,
        exactAlarmsAllowed = true,
        batteryUnrestricted = true
    )
)

private fun misbahaSlice(s: AdhkariUiState): AdhkariUiState = AdhkariUiState(
    isLoading = false,
    logicalDate = "",
    progress = DailySessionProgress(""),
    settings = AppSettings(fontChoice = s.settings.fontChoice),
    tasbihState = s.tasbihState
)

private fun remindersSlice(s: AdhkariUiState): AdhkariUiState = AdhkariUiState(
    isLoading = false,
    logicalDate = "",
    progress = DailySessionProgress(""),
    reminderConfig = s.reminderConfig,
    permissionHealth = s.permissionHealth
)

private fun settingsSlice(s: AdhkariUiState): AdhkariUiState = AdhkariUiState(
    isLoading = false,
    logicalDate = "",
    progress = DailySessionProgress(""),
    settings = s.settings,
    permissionHealth = s.permissionHealth
)

private fun readerSlice(
    s: AdhkariUiState,
    isRecovery: Boolean,
    salat: SalatType?,
    category: AdhkarCategory?,
    period: AdhkarPeriod?
): AdhkariUiState = when {
    isRecovery -> AdhkariUiState(
        isLoading = false,
        logicalDate = "",
        recoveryItems = s.recoveryItems,
        recoveryRemaining = s.recoveryRemaining,
        settings = s.settings,
        progress = DailySessionProgress("")
    )
    salat != null -> AdhkariUiState(
        isLoading = false,
        logicalDate = "",
        salatItems = s.salatItems,
        salatRemaining = if (s.activeSalat == salat) s.salatRemaining else emptyMap(),
        settings = s.settings,
        progress = DailySessionProgress("")
    )
    category != null -> AdhkariUiState(
        isLoading = false,
        logicalDate = "",
        categoryItems = s.categoryItems,
        categoryRemaining = if (s.activeCategory == category) s.categoryRemaining else emptyMap(),
        settings = s.settings,
        progress = DailySessionProgress("")
    )
    period == AdhkarPeriod.EVENING -> AdhkariUiState(
        isLoading = false,
        logicalDate = "",
        eveningItems = s.eveningItems,
        settings = s.settings,
        progress = DailySessionProgress(
            logicalDate = "",
            eveningRemaining = s.progress.eveningRemaining,
            eveningCompleted = s.progress.eveningCompleted
        )
    )
    else -> AdhkariUiState(
        isLoading = false,
        logicalDate = "",
        morningItems = s.morningItems,
        settings = s.settings,
        progress = DailySessionProgress(
            logicalDate = "",
            morningRemaining = s.progress.morningRemaining,
            morningCompleted = s.progress.morningCompleted
        )
    )
}

