package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.AdhkarPeriod
import com.example.model.ThemeChoice
import com.example.notifications.AdhkariNotifications
import com.example.ui.AdhkariViewModel
import com.example.ui.CelebrationEvent
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MisbahaScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AdhkariTheme

object AdhkariRoutes {
    const val HOME = "home"
    const val READER = "reader/{mode}"
    const val MISBAHA = "misbaha"
    const val REMINDERS = "reminders"
    const val SETTINGS = "settings"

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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeCelebration by remember { mutableStateOf<CelebrationEvent?>(null) }

    // Refresh Android system permission diagnostics whenever returning from System Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionHealth()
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

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = AdhkariRoutes.HOME
            ) {
                composable(AdhkariRoutes.HOME) {
                    HomeScreen(
                        uiState = uiState,
                        onOpenReader = { period ->
                            navController.navigate(AdhkariRoutes.readerRoute(period.key))
                        },
                        onOpenRecovery = {
                            viewModel.startQuickRecovery()
                            navController.navigate(AdhkariRoutes.readerRoute("recovery"))
                        },
                        onOpenMisbaha = {
                            navController.navigate(AdhkariRoutes.MISBAHA)
                        },
                        onOpenReminders = {
                            navController.navigate(AdhkariRoutes.REMINDERS)
                        },
                        onOpenSettings = {
                            navController.navigate(AdhkariRoutes.SETTINGS)
                        },
                        onSnoozeMinutes = viewModel::snoozeSessionMinutes,
                        onSnoozePickTime = viewModel::snoozeSessionAtTime,
                        onCancelSnooze = viewModel::cancelSnooze,
                        onPermissionResult = viewModel::refreshPermissionHealth
                    )
                }

                composable(
                    route = AdhkariRoutes.READER,
                    arguments = listOf(navArgument("mode") { type = NavType.StringType })
                ) { backStackEntry ->
                    val mode = backStackEntry.arguments?.getString("mode") ?: AdhkarPeriod.MORNING.key
                    val isRecovery = mode == "recovery"
                    val period = if (isRecovery) null else AdhkarPeriod.fromKey(mode)

                    ReaderScreen(
                        uiState = uiState,
                        period = period,
                        isRecoveryMode = isRecovery,
                        activeCelebration = activeCelebration,
                        onDismissCelebration = {
                            activeCelebration = null
                            navController.popBackStack(AdhkariRoutes.HOME, inclusive = false)
                        },
                        onTapItem = { item ->
                            if (isRecovery) {
                                viewModel.tapRecoveryDhikr(item)
                            } else if (period != null) {
                                viewModel.tapDhikr(period, item)
                            }
                        },
                        onMarkItemDone = { item ->
                            if (period != null) viewModel.markDhikrDone(period, item)
                        },
                        onMarkRemainingDone = {
                            if (period != null) viewModel.markRemainingDone(period)
                        },
                        onResetSession = {
                            if (period != null) viewModel.resetSession(period)
                        },
                        onToggleViewMode = viewModel::setViewMode,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(AdhkariRoutes.MISBAHA) {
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
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(AdhkariRoutes.REMINDERS) {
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
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(AdhkariRoutes.SETTINGS) {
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
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
