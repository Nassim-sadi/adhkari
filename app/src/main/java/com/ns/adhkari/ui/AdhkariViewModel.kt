package com.ns.adhkari.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.logic.SessionTracker
import com.ns.adhkari.logic.StreakEngine
import com.ns.adhkari.logic.TasbihEngine
import com.ns.adhkari.model.AdhkarCategory
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.AppSettings
import com.ns.adhkari.model.ArabicFontChoice
import com.ns.adhkari.model.CompanionMood
import com.ns.adhkari.model.CompanionStatus
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.DayActivity
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.ReaderViewMode
import com.ns.adhkari.model.ReminderConfig
import com.ns.adhkari.model.ReminderSlot
import com.ns.adhkari.model.SalatType
import com.ns.adhkari.model.SessionStatus
import com.ns.adhkari.model.SnoozeEntry
import com.ns.adhkari.model.StreakRevertSnapshot
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.model.TasbihState
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.model.VerseNumberStyle
import com.ns.adhkari.notifications.AdhkariNotifications
import com.ns.adhkari.notifications.NotificationScheduler
import com.ns.adhkari.notifications.OverlayBubbleManager
import com.ns.adhkari.notifications.OverlayPopupQueueManager
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.notifications.PermissionHealthState
import com.ns.adhkari.widget.AdhkariWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class AdhkariUiState(
    val isLoading: Boolean = true,
    val logicalDate: String = DailyResetCalculator.logicalDateFor(),
    val morningItems: List<DhikrItem> = emptyList(),
    val eveningItems: List<DhikrItem> = emptyList(),
    val recoveryItems: List<DhikrItem> = emptyList(),
    val categoryItems: Map<AdhkarCategory, List<DhikrItem>> = emptyMap(),
    val categoryCounts: Map<AdhkarCategory, Int> = emptyMap(),
    val activeCategory: AdhkarCategory? = null,
    val categoryRemaining: Map<String, Int> = emptyMap(),
    val salatItems: Map<SalatType, List<DhikrItem>> = emptyMap(),
    val activeSalat: SalatType? = null,
    val salatRemaining: Map<String, Int> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val streakState: StreakState = StreakState(),
    val effectiveStreak: Int = 0,
    val lastSevenDays: List<DayActivity> = emptyList(),
    val progress: DailySessionProgress = DailySessionProgress(DailyResetCalculator.logicalDateFor()),
    val companionStatus: CompanionStatus = CompanionStatus(
        mood = CompanionMood.GRACE_EMBER,
        daysMissed = 0,
        isDoubleActiveToday = false,
        headlineAr = "ابدأ شعلتك الأولى اليوم",
        subtitleAr = "اقرأ أذكار الصباح أو المساء لإشعال سلسلة ذكرك.",
        canStartQuickRecovery = false
    ),
    val morningStatus: SessionStatus = SessionStatus.PENDING,
    val eveningStatus: SessionStatus = SessionStatus.PENDING,
    val morningProgressFraction: Float = 0f,
    val eveningProgressFraction: Float = 0f,
    val morningMinutesLeft: Int = 0,
    val eveningMinutesLeft: Int = 0,
    val reminderConfig: ReminderConfig = ReminderConfig(),
    val permissionHealth: PermissionHealthState = PermissionHealthState(
        notificationsGranted = true,
        exactAlarmsAllowed = true,
        batteryUnrestricted = true
    ),
    val recoveryRemaining: Map<String, Int> = emptyMap(),
    val tasbihState: TasbihState = TasbihState()
)

@Immutable
data class CelebrationEvent(
    val titleAr: String,
    val subtitleAr: String,
    val streakCount: Int,
    val isDoubleToday: Boolean
)

class AdhkariViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = AdhkarRepository(appContext)
    private val storage = LocalStorageService(appContext)

    private val _uiState = MutableStateFlow(AdhkariUiState())
    val uiState: StateFlow<AdhkariUiState> = _uiState.asStateFlow()

    private val _celebrationEvents = MutableSharedFlow<CelebrationEvent>()
    val celebrationEvents: SharedFlow<CelebrationEvent> = _celebrationEvents.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val logicalDayRefreshTick = MutableStateFlow(0)

    private val progressWriteMutex = Mutex()
    private val reminderWriteMutex = Mutex()
    private val tasbihWriteMutex = Mutex()
    private val settingsWriteMutex = Mutex()
    private val pendingProgressWrites = AtomicInteger(0)
    private val pendingReminderWrites = AtomicInteger(0)
    private val pendingTasbihWrites = AtomicInteger(0)
    private val pendingSettingsWrites = AtomicInteger(0)
    private val hasUnflushedTasbih = AtomicBoolean(false)
    private var tasbihPersistJob: Job? = null
    private var widgetUpdateJob: Job? = null
    private var alarmSyncJob: Job? = null

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }
    private val hasVibrator: Boolean by lazy {
        runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
    }

    @Volatile
    private var pendingEnableOverlayAfterGrant = false

    @Volatile
    private var singleDhikrRevertSnapshot: StreakRevertSnapshot? = null

    init {
        loadAndObserve()
    }

    private fun loadAndObserve() {
        viewModelScope.launch(Dispatchers.IO) {
            val morning = repository.getItemsForPeriod(AdhkarPeriod.MORNING)
            val evening = repository.getItemsForPeriod(AdhkarPeriod.EVENING)
            val recovery = repository.getRecoveryItems()
            val categories = AdhkarCategory.entries.associateWith { repository.getItemsForCategory(it) }
            val categoryCounts = categories.mapValues { entry -> entry.value.size }
            val salats = SalatType.entries.associateWith { repository.getItemsForSalat(it) }
            val initialRecoveryRemaining = SessionTracker.buildInitialRemainingMap(recovery)
            val health = PermissionHealthHelper.checkHealth(appContext)
            singleDhikrRevertSnapshot = storage.getStreakRevertSnapshot()

            var itemsLoaded = false
            var startupSideEffectsScheduled = false

            combine(storage.allDataFlow, logicalDayRefreshTick) { snapshot, _ ->
                snapshot
            }.collect { snapshot ->
                val today = DailyResetCalculator.logicalDateFor()
                _uiState.update { current ->
                    val base = if (!itemsLoaded) {
                        current.copy(
                            morningItems = morning,
                            eveningItems = evening,
                            recoveryItems = recovery,
                            categoryItems = categories,
                            categoryCounts = categoryCounts,
                            salatItems = salats,
                            recoveryRemaining = current.recoveryRemaining.ifEmpty { initialRecoveryRemaining },
                            permissionHealth = health
                        )
                    } else {
                        current
                    }
                    val effectiveSettings = if (pendingSettingsWrites.get() > 0) base.settings else snapshot.settings
                    val rawProgress = if (pendingProgressWrites.get() > 0) base.progress else snapshot.progress
                    val effectiveStreak = if (pendingProgressWrites.get() > 0) base.streakState else snapshot.streak
                    val effectiveReminders = if (pendingReminderWrites.get() > 0 || pendingProgressWrites.get() > 0) {
                        base.reminderConfig
                    } else {
                        snapshot.reminders
                    }
                    val rawTasbih = if (hasUnflushedTasbih.get() || pendingTasbihWrites.get() > 0) {
                        base.tasbihState
                    } else {
                        snapshot.tasbih
                    }

                    val normalizedProgress = if (rawProgress.logicalDate == today) {
                        rawProgress
                    } else {
                        DailySessionProgress(logicalDate = today)
                    }
                    val normalizedTasbih = TasbihEngine.normalizeForToday(rawTasbih, today)

                    buildUpdatedUiState(
                        base = base,
                        morning = morning,
                        evening = evening,
                        today = today,
                        settings = effectiveSettings,
                        streak = effectiveStreak,
                        progress = normalizedProgress,
                        reminders = effectiveReminders,
                        tasbih = normalizedTasbih
                    )
                }
                itemsLoaded = true

                if (!startupSideEffectsScheduled) {
                    startupSideEffectsScheduled = true
                    launch {
                        AdhkariNotifications.ensureChannels(appContext)
                        var latest = _uiState.value
                        if (!health.overlayAllowed && latest.reminderConfig.overlayBubbleEnabled) {
                            val reconciled = storage.updateReminderConfig { it.copy(overlayBubbleEnabled = false) }
                            OverlayPopupQueueManager.clearPending(appContext)
                            _uiState.update { it.copy(reminderConfig = reconciled) }
                            latest = _uiState.value
                        }
                        NotificationScheduler.syncAllAlarms(appContext, latest.reminderConfig, latest.progress)
                        AdhkariWidget.requestUpdate(appContext)
                    }
                }
            }
        }
    }

    private fun buildUpdatedUiState(
        base: AdhkariUiState,
        morning: List<DhikrItem>,
        evening: List<DhikrItem>,
        today: String,
        settings: AppSettings,
        streak: StreakState,
        progress: DailySessionProgress,
        reminders: ReminderConfig,
        tasbih: TasbihState
    ): AdhkariUiState {
        val companion = StreakEngine.evaluateCompanion(
            streakState = streak,
            todayProgress = progress,
            rule = settings.streakRule,
            todayLogicalDate = today
        )
        val effectiveStreak = StreakEngine.effectiveStreakCount(streak, today)
        val lastSevenDays = StreakEngine.lastSevenDays(streak, progress, today)
        val morningStatus = SessionTracker.sessionStatus(
            morning,
            progress.morningRemaining,
            progress.morningCompleted
        )
        val eveningStatus = SessionTracker.sessionStatus(
            evening,
            progress.eveningRemaining,
            progress.eveningCompleted
        )

        return base.copy(
            isLoading = false,
            logicalDate = today,
            settings = settings,
            streakState = streak,
            effectiveStreak = effectiveStreak,
            lastSevenDays = lastSevenDays,
            progress = progress,
            companionStatus = companion,
            morningStatus = morningStatus,
            eveningStatus = eveningStatus,
            morningProgressFraction = SessionTracker.progressFraction(
                morning,
                progress.morningRemaining,
                progress.morningCompleted
            ),
            eveningProgressFraction = SessionTracker.progressFraction(
                evening,
                progress.eveningRemaining,
                progress.eveningCompleted
            ),
            morningMinutesLeft = SessionTracker.estimatedMinutesRemaining(
                morning,
                progress.morningRemaining,
                progress.morningCompleted
            ),
            eveningMinutesLeft = SessionTracker.estimatedMinutesRemaining(
                evening,
                progress.eveningRemaining,
                progress.eveningCompleted
            ),
            reminderConfig = reminders,
            tasbihState = tasbih
        )
    }

    fun refreshPermissionHealth() {
        viewModelScope.launch(Dispatchers.IO) {
            val health = PermissionHealthHelper.checkHealth(appContext)
            _uiState.update { current ->
                if (current.permissionHealth == health) current else current.copy(permissionHealth = health)
            }
            if (pendingEnableOverlayAfterGrant && health.overlayAllowed) {
                pendingEnableOverlayAfterGrant = false
                updateReminders { it.copy(overlayBubbleEnabled = true, hourlyRandomEnabled = true) }
            } else if (!health.overlayAllowed && _uiState.value.reminderConfig.overlayBubbleEnabled) {
                updateReminders { it.copy(overlayBubbleEnabled = false) }
                OverlayPopupQueueManager.clearPending(appContext)
            }
        }
    }

    fun refreshLogicalDayIfNeeded() {
        val today = DailyResetCalculator.logicalDateFor()
        if (today != _uiState.value.logicalDate) {
            logicalDayRefreshTick.value += 1
            viewModelScope.launch(Dispatchers.IO) {
                val config = storage.getReminderConfigSnapshot()
                val progress = storage.getProgressSnapshot()
                NotificationScheduler.syncAllAlarms(appContext, config, progress)
                AdhkariWidget.requestUpdate(appContext)
            }
        }
    }

    fun tapDhikr(period: AdhkarPeriod, item: DhikrItem) {
        applySessionMutation(period) { items, map ->
            SessionTracker.decrementItem(item, map)
        }
    }

    fun markDhikrDone(period: AdhkarPeriod, item: DhikrItem) {
        applySessionMutation(period) { _, map ->
            SessionTracker.markItemDone(item, map)
        }
    }

    fun markRemainingDone(period: AdhkarPeriod) {
        applySessionMutation(period) { items, map ->
            SessionTracker.markAllRemainingDone(items, map)
        }
    }

    private fun hasAnyOtherCompletedDhikr(
        state: AdhkariUiState,
        progress: DailySessionProgress,
        excludeSourceKey: String
    ): Boolean {
        state.morningItems.forEach { item ->
            if ("${AdhkarPeriod.MORNING.key}:${item.id}" != excludeSourceKey &&
                (progress.morningCompleted || SessionTracker.remainingFor(item, progress.morningRemaining) == 0)
            ) {
                return true
            }
        }
        state.eveningItems.forEach { item ->
            if ("${AdhkarPeriod.EVENING.key}:${item.id}" != excludeSourceKey &&
                (progress.eveningCompleted || SessionTracker.remainingFor(item, progress.eveningRemaining) == 0)
            ) {
                return true
            }
        }
        state.activeCategory?.let { cat ->
            state.categoryItems[cat].orEmpty().forEach { item ->
                if ("cat:${cat.key}:${item.id}" != excludeSourceKey &&
                    SessionTracker.remainingFor(item, state.categoryRemaining) == 0
                ) {
                    return true
                }
            }
        }
        state.activeSalat?.let { salat ->
            state.salatItems[salat].orEmpty().forEach { item ->
                if ("salat:${salat.key}:${item.id}" != excludeSourceKey &&
                    SessionTracker.remainingFor(item, state.salatRemaining) == 0
                ) {
                    return true
                }
            }
        }
        return false
    }

    fun undoDhikr(period: AdhkarPeriod, item: DhikrItem) {
        val today = DailyResetCalculator.logicalDateFor()
        val sourceKey = "${period.key}:${item.id}"
        var updatedProgressToSave: DailySessionProgress? = null
        var revertedStreakToSave: StreakState? = null

        pendingProgressWrites.incrementAndGet()
        _uiState.update { state ->
            updatedProgressToSave = null
            revertedStreakToSave = null
            val progress = normalizedProgressForToday(state.progress, today)
            val items = if (period == AdhkarPeriod.MORNING) state.morningItems else state.eveningItems
            val wasComplete = if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted
            val baseMap = if (wasComplete) {
                items.associate { it.id to 0 }
            } else {
                if (period == AdhkarPeriod.MORNING) progress.morningRemaining else progress.eveningRemaining
            }
            val updatedMap = SessionTracker.incrementItem(item, baseMap)
            if (updatedMap == baseMap && !wasComplete) {
                return@update state
            }
            val nextProgress = when (period) {
                AdhkarPeriod.MORNING -> progress.copy(
                    morningRemaining = updatedMap,
                    morningCompleted = if (wasComplete && updatedMap != baseMap) false else progress.morningCompleted
                )
                AdhkarPeriod.EVENING -> progress.copy(
                    eveningRemaining = updatedMap,
                    eveningCompleted = if (wasComplete && updatedMap != baseMap) false else progress.eveningCompleted
                )
            }
            if (nextProgress == progress) {
                return@update state
            }
            val uncompletedItem = SessionTracker.remainingFor(item, baseMap) == 0 &&
                SessionTracker.remainingFor(item, updatedMap) > 0
            val nextStreak = if (
                uncompletedItem &&
                StreakEngine.canRevertSingleDhikr(
                    snapshot = singleDhikrRevertSnapshot,
                    sourceKey = sourceKey,
                    todayLogicalDate = today,
                    progress = nextProgress,
                    anyOtherItemDone = hasAnyOtherCompletedDhikr(state, nextProgress, sourceKey)
                )
            ) {
                val restored = singleDhikrRevertSnapshot!!.previousStreak
                revertedStreakToSave = restored
                restored
            } else {
                state.streakState
            }
            updatedProgressToSave = nextProgress
            buildUpdatedUiState(
                base = state,
                morning = state.morningItems,
                evening = state.eveningItems,
                today = today,
                settings = state.settings,
                streak = nextStreak,
                progress = nextProgress,
                reminders = state.reminderConfig,
                tasbih = state.tasbihState
            )
        }

        if (updatedProgressToSave == null) {
            pendingProgressWrites.decrementAndGet()
            return
        }
        val didRevert = revertedStreakToSave != null
        if (didRevert) {
            singleDhikrRevertSnapshot = null
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                progressWriteMutex.withLock {
                    storage.saveProgress(_uiState.value.progress)
                    if (didRevert) {
                        storage.saveStreak(_uiState.value.streakState)
                        storage.saveStreakRevertSnapshot(null)
                    }
                }
                scheduleAlarmSync()
                scheduleWidgetUpdate(immediate = true)
                if (didRevert) {
                    _snackbarEvents.emit("تم التراجع عن ذِكر اليوم — أُعيد ضبط الشعلة.")
                }
            } finally {
                pendingProgressWrites.decrementAndGet()
            }
        }
    }

    private fun applySessionMutation(
        period: AdhkarPeriod,
        mutateMap: (List<DhikrItem>, Map<String, Int>) -> Map<String, Int>
    ) {
        val today = DailyResetCalculator.logicalDateFor()
        var completedNowOutcome: StreakEngine.CompletionOutcome? = null
        var singleDhikrLitStreak = false
        var newRevertSnapshot: StreakRevertSnapshot? = null
        var shouldClearRevertSnapshot = false
        var updatedProgressToSave: DailySessionProgress? = null
        var updatedConfigToSave: ReminderConfig? = null
        var removedSnoozes: List<SnoozeEntry> = emptyList()

        pendingProgressWrites.incrementAndGet()
        _uiState.update { state ->
            completedNowOutcome = null
            singleDhikrLitStreak = false
            newRevertSnapshot = null
            shouldClearRevertSnapshot = false
            updatedProgressToSave = null
            updatedConfigToSave = null
            removedSnoozes = emptyList()

            val progress = normalizedProgressForToday(state.progress, today)
            val items = if (period == AdhkarPeriod.MORNING) state.morningItems else state.eveningItems
            val map = if (period == AdhkarPeriod.MORNING) progress.morningRemaining else progress.eveningRemaining
            val updatedMap = mutateMap(items, map)
            if (updatedMap == map) {
                return@update state
            }

            val wasComplete = if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted
            val isNowComplete = SessionTracker.isSessionComplete(items, updatedMap, wasComplete)
            val finishedItemsNow = items.filter { item ->
                SessionTracker.remainingFor(item, map) > 0 && SessionTracker.remainingFor(item, updatedMap) == 0
            }
            var nextProgress = when (period) {
                AdhkarPeriod.MORNING -> progress.copy(morningRemaining = updatedMap)
                AdhkarPeriod.EVENING -> progress.copy(eveningRemaining = updatedMap)
            }
            var nextStreak = state.streakState
            var nextConfig = state.reminderConfig

            if (isNowComplete && !wasComplete) {
                val outcome = StreakEngine.onSessionCompleted(
                    streakState = state.streakState,
                    progress = nextProgress,
                    period = period,
                    rule = state.settings.streakRule,
                    todayLogicalDate = today
                )
                nextProgress = outcome.updatedProgress
                nextStreak = outcome.updatedStreak
                removedSnoozes = state.reminderConfig.activeSnoozes.filter { it.period == period }
                nextConfig = state.reminderConfig.copy(
                    activeSnoozes = state.reminderConfig.activeSnoozes.filterNot { it.period == period }
                )
                completedNowOutcome = outcome
                updatedConfigToSave = nextConfig
                if (singleDhikrRevertSnapshot != null) {
                    shouldClearRevertSnapshot = true
                }
            } else if (finishedItemsNow.isNotEmpty()) {
                val litStreak = StreakEngine.onAnyDhikrCompleted(
                    streakState = state.streakState,
                    rule = state.settings.streakRule,
                    todayLogicalDate = today
                )
                if (litStreak != null) {
                    nextStreak = litStreak
                    singleDhikrLitStreak = true
                    if (finishedItemsNow.size == 1 && !hasAnyOtherCompletedDhikr(state, nextProgress, "${period.key}:${finishedItemsNow.first().id}")) {
                        newRevertSnapshot = StreakRevertSnapshot(
                            todayLogicalDate = today,
                            sourceKey = "${period.key}:${finishedItemsNow.first().id}",
                            previousStreak = state.streakState
                        )
                    } else if (singleDhikrRevertSnapshot != null) {
                        shouldClearRevertSnapshot = true
                    }
                } else if (singleDhikrRevertSnapshot != null) {
                    shouldClearRevertSnapshot = true
                }
            }
            updatedProgressToSave = nextProgress

            buildUpdatedUiState(
                base = state,
                morning = state.morningItems,
                evening = state.eveningItems,
                today = today,
                settings = state.settings,
                streak = nextStreak,
                progress = nextProgress,
                reminders = nextConfig,
                tasbih = state.tasbihState
            )
        }

        val progressSnapshot = updatedProgressToSave
        if (progressSnapshot == null) {
            pendingProgressWrites.decrementAndGet()
            return
        }

        val outcome = completedNowOutcome
        val litSingle = singleDhikrLitStreak
        val revertToSave = newRevertSnapshot
        val clearRevert = shouldClearRevertSnapshot
        if (revertToSave != null) {
            singleDhikrRevertSnapshot = revertToSave
        } else if (clearRevert) {
            singleDhikrRevertSnapshot = null
        }
        val configSnapshot = updatedConfigToSave
        val snoozesToCancel = removedSnoozes
        if (configSnapshot != null) {
            pendingReminderWrites.incrementAndGet()
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                progressWriteMutex.withLock {
                    storage.saveProgress(_uiState.value.progress)
                    if (outcome != null && configSnapshot != null) {
                        storage.saveStreak(_uiState.value.streakState)
                        if (clearRevert) {
                            storage.saveStreakRevertSnapshot(null)
                        }
                        AdhkariNotifications.cancelSessionNotification(appContext, period)
                        snoozesToCancel.forEach { NotificationScheduler.cancelSnoozeAlarm(appContext, it) }
                        reminderWriteMutex.withLock {
                            storage.updateReminderConfig { cfg ->
                                cfg.copy(activeSnoozes = cfg.activeSnoozes.filterNot { it.period == period })
                            }
                        }
                        scheduleAlarmSync(immediate = true)
                    } else if (litSingle) {
                        storage.saveStreak(_uiState.value.streakState)
                        if (revertToSave != null) {
                            storage.saveStreakRevertSnapshot(revertToSave)
                        } else if (clearRevert) {
                            storage.saveStreakRevertSnapshot(null)
                        }
                    } else if (clearRevert) {
                        storage.saveStreakRevertSnapshot(null)
                    }
                }
                scheduleWidgetUpdate(immediate = outcome != null || litSingle)
                if (outcome != null) {
                    playChimeIfEnabled()
                    val doubleToday = progressSnapshot.morningCompleted && progressSnapshot.eveningCompleted
                    _celebrationEvents.emit(
                        CelebrationEvent(
                            titleAr = "تقبل الله طاعتك! أتممت ${period.titleAr}",
                            subtitleAr = if (doubleToday) {
                                "أكملت الصباح والمساء اليوم — الشعلة المضاعفة في أوج تألقها!"
                            } else {
                                "بارك الله فيك، أكمل الجلسة الثانية لإشعال الشعلة المضاعفة."
                            },
                            streakCount = outcome.updatedStreak.currentStreak,
                            isDoubleToday = doubleToday
                        )
                    )
                } else if (litSingle) {
                    _snackbarEvents.emit("اشتعلت شعلتك اليوم! أكمل الصباح والمساء لإشعال الشعلة المضاعفة.")
                }
            } finally {
                if (configSnapshot != null) {
                    pendingReminderWrites.decrementAndGet()
                }
                pendingProgressWrites.decrementAndGet()
            }
        }
    }

    fun resetSession(period: AdhkarPeriod) {
        val today = DailyResetCalculator.logicalDateFor()
        pendingProgressWrites.incrementAndGet()
        _uiState.update { state ->
            val progress = normalizedProgressForToday(state.progress, today)
            val updated = when (period) {
                AdhkarPeriod.MORNING -> progress.copy(
                    morningRemaining = emptyMap(),
                    morningCompleted = false
                )
                AdhkarPeriod.EVENING -> progress.copy(
                    eveningRemaining = emptyMap(),
                    eveningCompleted = false
                )
            }
            buildUpdatedUiState(
                base = state,
                morning = state.morningItems,
                evening = state.eveningItems,
                today = today,
                settings = state.settings,
                streak = state.streakState,
                progress = updated,
                reminders = state.reminderConfig,
                tasbih = state.tasbihState
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                progressWriteMutex.withLock {
                    storage.saveProgress(_uiState.value.progress)
                }
                scheduleAlarmSync()
                scheduleWidgetUpdate(immediate = true)
                _snackbarEvents.emit("تمت إعادة ضبط ${period.titleAr}")
            } finally {
                pendingProgressWrites.decrementAndGet()
            }
        }
    }

    fun startCategorySession(category: AdhkarCategory) {
        _uiState.update { state ->
            val items = state.categoryItems[category].orEmpty()
            state.copy(
                activeCategory = category,
                categoryRemaining = SessionTracker.buildInitialRemainingMap(items)
            )
        }
    }

    fun tapCategoryDhikr(category: AdhkarCategory, item: DhikrItem) {
        applyCategoryMutation(category) { SessionTracker.decrementItem(item, it) }
    }

    fun markCategoryDhikrDone(category: AdhkarCategory, item: DhikrItem) {
        applyCategoryMutation(category) { SessionTracker.markItemDone(item, it) }
    }

    fun undoCategoryDhikr(category: AdhkarCategory, item: DhikrItem) {
        val today = DailyResetCalculator.logicalDateFor()
        val sourceKey = "cat:${category.key}:${item.id}"
        var revertedStreakToSave: StreakState? = null
        _uiState.update { state ->
            revertedStreakToSave = null
            val baseMap = if (state.activeCategory == category) state.categoryRemaining else emptyMap()
            val updatedMap = SessionTracker.incrementItem(item, baseMap)
            if (updatedMap == baseMap) return@update state
            val progress = normalizedProgressForToday(state.progress, today)
            val uncompletedItem = SessionTracker.remainingFor(item, baseMap) == 0 &&
                SessionTracker.remainingFor(item, updatedMap) > 0
            val nextStateBase = state.copy(activeCategory = category, categoryRemaining = updatedMap)
            if (
                uncompletedItem &&
                StreakEngine.canRevertSingleDhikr(
                    snapshot = singleDhikrRevertSnapshot,
                    sourceKey = sourceKey,
                    todayLogicalDate = today,
                    progress = progress,
                    anyOtherItemDone = hasAnyOtherCompletedDhikr(nextStateBase, progress, sourceKey)
                )
            ) {
                val restored = singleDhikrRevertSnapshot!!.previousStreak
                revertedStreakToSave = restored
                buildUpdatedUiState(
                    base = nextStateBase,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = restored,
                    progress = progress,
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else {
                nextStateBase
            }
        }
        if (revertedStreakToSave != null) {
            singleDhikrRevertSnapshot = null
            persistStreakRevert()
        }
    }

    private fun persistSingleDhikrStreak(
        announce: Boolean,
        revertSnapshotToSave: StreakRevertSnapshot? = null,
        clearRevertSnapshot: Boolean = false
    ) {
        pendingProgressWrites.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                progressWriteMutex.withLock {
                    storage.saveStreak(_uiState.value.streakState)
                    if (revertSnapshotToSave != null) {
                        storage.saveStreakRevertSnapshot(revertSnapshotToSave)
                    } else if (clearRevertSnapshot) {
                        storage.saveStreakRevertSnapshot(null)
                    }
                }
                scheduleWidgetUpdate(immediate = true)
                if (announce) {
                    _snackbarEvents.emit("اشتعلت شعلتك اليوم! أكمل الصباح والمساء لإشعال الشعلة المضاعفة.")
                }
            } finally {
                pendingProgressWrites.decrementAndGet()
            }
        }
    }

    private fun clearRevertSnapshotAsync() {
        if (singleDhikrRevertSnapshot == null) return
        singleDhikrRevertSnapshot = null
        viewModelScope.launch(Dispatchers.IO) {
            progressWriteMutex.withLock {
                storage.saveStreakRevertSnapshot(null)
            }
        }
    }

    private fun persistStreakRevert() {
        pendingProgressWrites.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                progressWriteMutex.withLock {
                    storage.saveStreak(_uiState.value.streakState)
                    storage.saveStreakRevertSnapshot(null)
                }
                scheduleWidgetUpdate(immediate = true)
                _snackbarEvents.emit("تم التراجع عن ذِكر اليوم — أُعيد ضبط الشعلة.")
            } finally {
                pendingProgressWrites.decrementAndGet()
            }
        }
    }

    private fun applyCategoryMutation(
        category: AdhkarCategory,
        mutateMap: (Map<String, Int>) -> Map<String, Int>
    ) {
        val today = DailyResetCalculator.logicalDateFor()
        var completedNow = false
        var streakCount = 0
        var litSingle = false
        var newRevertSnapshot: StreakRevertSnapshot? = null
        var shouldClearRevert = false
        _uiState.update { state ->
            completedNow = false
            litSingle = false
            newRevertSnapshot = null
            shouldClearRevert = false
            val items = state.categoryItems[category].orEmpty()
            if (items.isEmpty()) return@update state
            val baseMap = if (state.activeCategory == category) state.categoryRemaining else emptyMap()
            val updatedMap = mutateMap(baseMap)
            if (updatedMap == baseMap) return@update state
            val wasComplete = SessionTracker.isSessionComplete(items, baseMap, alreadyMarkedComplete = false)
            val isNowComplete = SessionTracker.isSessionComplete(items, updatedMap, alreadyMarkedComplete = false)
            val finishedItemsNow = items.filter { item ->
                SessionTracker.remainingFor(item, baseMap) > 0 && SessionTracker.remainingFor(item, updatedMap) == 0
            }
            completedNow = isNowComplete && !wasComplete
            val litStreak = if (finishedItemsNow.isNotEmpty()) {
                StreakEngine.onAnyDhikrCompleted(state.streakState, state.settings.streakRule, today)
            } else null
            val nextStreak = litStreak ?: state.streakState
            litSingle = litStreak != null
            val progress = normalizedProgressForToday(state.progress, today)
            if (finishedItemsNow.isNotEmpty()) {
                if (litStreak != null && finishedItemsNow.size == 1 && !completedNow) {
                    val sourceKey = "cat:${category.key}:${finishedItemsNow.first().id}"
                    if (!hasAnyOtherCompletedDhikr(state, progress, sourceKey)) {
                        newRevertSnapshot = StreakRevertSnapshot(
                            todayLogicalDate = today,
                            sourceKey = sourceKey,
                            previousStreak = state.streakState
                        )
                    } else if (singleDhikrRevertSnapshot != null) {
                        shouldClearRevert = true
                    }
                } else if (singleDhikrRevertSnapshot != null) {
                    shouldClearRevert = true
                }
            }
            val updatedBase = if (litStreak != null) {
                buildUpdatedUiState(
                    base = state,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = nextStreak,
                    progress = progress,
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else state
            streakCount = updatedBase.effectiveStreak
            updatedBase.copy(activeCategory = category, categoryRemaining = updatedMap)
        }
        val revertToSave = newRevertSnapshot
        val clearRevert = shouldClearRevert
        if (revertToSave != null) {
            singleDhikrRevertSnapshot = revertToSave
        } else if (clearRevert) {
            singleDhikrRevertSnapshot = null
        }
        if (litSingle) {
            persistSingleDhikrStreak(
                announce = !completedNow,
                revertSnapshotToSave = revertToSave,
                clearRevertSnapshot = clearRevert
            )
        } else if (clearRevert) {
            viewModelScope.launch(Dispatchers.IO) {
                progressWriteMutex.withLock {
                    storage.saveStreakRevertSnapshot(null)
                }
            }
        }
        if (completedNow) {
            playChimeIfEnabled()
            viewModelScope.launch {
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "تقبل الله! أتممت ${category.titleAr}",
                        subtitleAr = "بارك الله فيك وكتب لك أجر الذكر وحفظك بحفظه.",
                        streakCount = streakCount,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    fun markCategoryRemainingDone(category: AdhkarCategory) {
        val today = DailyResetCalculator.logicalDateFor()
        var completedNow = false
        var streakCount = 0
        var litSingle = false
        var shouldClearRevert = false
        _uiState.update { state ->
            completedNow = false
            litSingle = false
            shouldClearRevert = false
            val items = state.categoryItems[category].orEmpty()
            if (items.isEmpty()) return@update state
            val baseMap = if (state.activeCategory == category) state.categoryRemaining else emptyMap()
            val wasComplete = SessionTracker.isSessionComplete(items, baseMap, alreadyMarkedComplete = false)
            val updatedMap = SessionTracker.markAllRemainingDone(items, baseMap)
            if (updatedMap == baseMap && state.activeCategory == category) return@update state
            completedNow = !wasComplete
            val litStreak = if (completedNow) {
                StreakEngine.onAnyDhikrCompleted(state.streakState, state.settings.streakRule, today)
            } else null
            litSingle = litStreak != null
            if (completedNow && singleDhikrRevertSnapshot != null) {
                shouldClearRevert = true
            }
            val updatedBase = if (litStreak != null) {
                buildUpdatedUiState(
                    base = state,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = litStreak,
                    progress = normalizedProgressForToday(state.progress, today),
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else state
            streakCount = updatedBase.effectiveStreak
            updatedBase.copy(activeCategory = category, categoryRemaining = updatedMap)
        }
        if (shouldClearRevert) {
            singleDhikrRevertSnapshot = null
        }
        if (litSingle) {
            persistSingleDhikrStreak(announce = false, clearRevertSnapshot = shouldClearRevert)
        } else if (shouldClearRevert) {
            viewModelScope.launch(Dispatchers.IO) {
                progressWriteMutex.withLock {
                    storage.saveStreakRevertSnapshot(null)
                }
            }
        }
        if (completedNow) {
            playChimeIfEnabled()
            viewModelScope.launch {
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "تقبل الله! أتممت ${category.titleAr}",
                        subtitleAr = "بارك الله فيك وكتب لك أجر الذكر وحفظك بحفظه.",
                        streakCount = streakCount,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    fun resetCategorySession(category: AdhkarCategory) {
        _uiState.update { state ->
            val items = state.categoryItems[category].orEmpty()
            state.copy(
                activeCategory = category,
                categoryRemaining = SessionTracker.buildInitialRemainingMap(items)
            )
        }
        viewModelScope.launch {
            _snackbarEvents.emit("تمت إعادة ضبط ${category.titleAr}")
        }
    }

    fun startSalatSession(salat: SalatType) {
        _uiState.update { state ->
            val items = state.salatItems[salat].orEmpty()
            state.copy(
                activeSalat = salat,
                salatRemaining = SessionTracker.buildInitialRemainingMap(items)
            )
        }
    }

    fun tapSalatDhikr(salat: SalatType, item: DhikrItem) {
        applySalatMutation(salat) { SessionTracker.decrementItem(item, it) }
    }

    fun markSalatDhikrDone(salat: SalatType, item: DhikrItem) {
        applySalatMutation(salat) { SessionTracker.markItemDone(item, it) }
    }

    fun undoSalatDhikr(salat: SalatType, item: DhikrItem) {
        val today = DailyResetCalculator.logicalDateFor()
        val sourceKey = "salat:${salat.key}:${item.id}"
        var revertedStreakToSave: StreakState? = null
        _uiState.update { state ->
            revertedStreakToSave = null
            val baseMap = if (state.activeSalat == salat) state.salatRemaining else emptyMap()
            val updatedMap = SessionTracker.incrementItem(item, baseMap)
            if (updatedMap == baseMap) return@update state
            val progress = normalizedProgressForToday(state.progress, today)
            val uncompletedItem = SessionTracker.remainingFor(item, baseMap) == 0 &&
                SessionTracker.remainingFor(item, updatedMap) > 0
            val nextStateBase = state.copy(activeSalat = salat, salatRemaining = updatedMap)
            if (
                uncompletedItem &&
                StreakEngine.canRevertSingleDhikr(
                    snapshot = singleDhikrRevertSnapshot,
                    sourceKey = sourceKey,
                    todayLogicalDate = today,
                    progress = progress,
                    anyOtherItemDone = hasAnyOtherCompletedDhikr(nextStateBase, progress, sourceKey)
                )
            ) {
                val restored = singleDhikrRevertSnapshot!!.previousStreak
                revertedStreakToSave = restored
                buildUpdatedUiState(
                    base = nextStateBase,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = restored,
                    progress = progress,
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else {
                nextStateBase
            }
        }
        if (revertedStreakToSave != null) {
            singleDhikrRevertSnapshot = null
            persistStreakRevert()
        }
    }

    private fun applySalatMutation(
        salat: SalatType,
        mutateMap: (Map<String, Int>) -> Map<String, Int>
    ) {
        val today = DailyResetCalculator.logicalDateFor()
        var completedNow = false
        var streakCount = 0
        var litSingle = false
        var newRevertSnapshot: StreakRevertSnapshot? = null
        var shouldClearRevert = false
        _uiState.update { state ->
            completedNow = false
            litSingle = false
            newRevertSnapshot = null
            shouldClearRevert = false
            val items = state.salatItems[salat].orEmpty()
            if (items.isEmpty()) return@update state
            val baseMap = if (state.activeSalat == salat) state.salatRemaining else emptyMap()
            val updatedMap = mutateMap(baseMap)
            if (updatedMap == baseMap) return@update state
            val wasComplete = SessionTracker.isSessionComplete(items, baseMap, alreadyMarkedComplete = false)
            val isNowComplete = SessionTracker.isSessionComplete(items, updatedMap, alreadyMarkedComplete = false)
            val finishedItemsNow = items.filter { item ->
                SessionTracker.remainingFor(item, baseMap) > 0 && SessionTracker.remainingFor(item, updatedMap) == 0
            }
            completedNow = isNowComplete && !wasComplete
            val litStreak = if (finishedItemsNow.isNotEmpty()) {
                StreakEngine.onAnyDhikrCompleted(state.streakState, state.settings.streakRule, today)
            } else null
            val nextStreak = litStreak ?: state.streakState
            litSingle = litStreak != null
            val progress = normalizedProgressForToday(state.progress, today)
            if (finishedItemsNow.isNotEmpty()) {
                if (litStreak != null && finishedItemsNow.size == 1 && !completedNow) {
                    val sourceKey = "salat:${salat.key}:${finishedItemsNow.first().id}"
                    if (!hasAnyOtherCompletedDhikr(state, progress, sourceKey)) {
                        newRevertSnapshot = StreakRevertSnapshot(
                            todayLogicalDate = today,
                            sourceKey = sourceKey,
                            previousStreak = state.streakState
                        )
                    } else if (singleDhikrRevertSnapshot != null) {
                        shouldClearRevert = true
                    }
                } else if (singleDhikrRevertSnapshot != null) {
                    shouldClearRevert = true
                }
            }
            val updatedBase = if (litStreak != null) {
                buildUpdatedUiState(
                    base = state,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = nextStreak,
                    progress = progress,
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else state
            streakCount = updatedBase.effectiveStreak
            updatedBase.copy(activeSalat = salat, salatRemaining = updatedMap)
        }
        val revertToSave = newRevertSnapshot
        val clearRevert = shouldClearRevert
        if (revertToSave != null) {
            singleDhikrRevertSnapshot = revertToSave
        } else if (clearRevert) {
            singleDhikrRevertSnapshot = null
        }
        if (litSingle) {
            persistSingleDhikrStreak(
                announce = !completedNow,
                revertSnapshotToSave = revertToSave,
                clearRevertSnapshot = clearRevert
            )
        } else if (clearRevert) {
            viewModelScope.launch(Dispatchers.IO) {
                progressWriteMutex.withLock {
                    storage.saveStreakRevertSnapshot(null)
                }
            }
        }
        if (completedNow) {
            playChimeIfEnabled()
            viewModelScope.launch {
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "تقبل الله! أتممت أذكار بعد ${salat.titleAr}",
                        subtitleAr = "بارك الله فيك وتقبل صلاتك وكتب لك أجر الذكر.",
                        streakCount = streakCount,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    fun markSalatRemainingDone(salat: SalatType) {
        val today = DailyResetCalculator.logicalDateFor()
        var completedNow = false
        var streakCount = 0
        var litSingle = false
        var shouldClearRevert = false
        _uiState.update { state ->
            completedNow = false
            litSingle = false
            shouldClearRevert = false
            val items = state.salatItems[salat].orEmpty()
            if (items.isEmpty()) return@update state
            val baseMap = if (state.activeSalat == salat) state.salatRemaining else emptyMap()
            val wasComplete = SessionTracker.isSessionComplete(items, baseMap, alreadyMarkedComplete = false)
            val updatedMap = SessionTracker.markAllRemainingDone(items, baseMap)
            if (updatedMap == baseMap && state.activeSalat == salat) return@update state
            completedNow = !wasComplete
            val litStreak = if (completedNow) {
                StreakEngine.onAnyDhikrCompleted(state.streakState, state.settings.streakRule, today)
            } else null
            litSingle = litStreak != null
            if (completedNow && singleDhikrRevertSnapshot != null) {
                shouldClearRevert = true
            }
            val updatedBase = if (litStreak != null) {
                buildUpdatedUiState(
                    base = state,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = litStreak,
                    progress = normalizedProgressForToday(state.progress, today),
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else state
            streakCount = updatedBase.effectiveStreak
            updatedBase.copy(activeSalat = salat, salatRemaining = updatedMap)
        }
        if (shouldClearRevert) {
            singleDhikrRevertSnapshot = null
        }
        if (litSingle) {
            persistSingleDhikrStreak(announce = false, clearRevertSnapshot = shouldClearRevert)
        } else if (shouldClearRevert) {
            viewModelScope.launch(Dispatchers.IO) {
                progressWriteMutex.withLock {
                    storage.saveStreakRevertSnapshot(null)
                }
            }
        }
        if (completedNow) {
            playChimeIfEnabled()
            viewModelScope.launch {
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "تقبل الله! أتممت أذكار بعد ${salat.titleAr}",
                        subtitleAr = "بارك الله فيك وتقبل صلاتك وكتب لك أجر الذكر.",
                        streakCount = streakCount,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    fun resetSalatSession(salat: SalatType) {
        _uiState.update { state ->
            val items = state.salatItems[salat].orEmpty()
            state.copy(
                activeSalat = salat,
                salatRemaining = SessionTracker.buildInitialRemainingMap(items)
            )
        }
        viewModelScope.launch {
            _snackbarEvents.emit("تمت إعادة ضبط أذكار بعد ${salat.titleAr}")
        }
    }

    fun startQuickRecovery() {
        _uiState.update { state ->
            state.copy(recoveryRemaining = SessionTracker.buildInitialRemainingMap(state.recoveryItems))
        }
    }

    fun tapRecoveryDhikr(item: DhikrItem) {
        var completedNow = false
        var updatedStreak: StreakState? = null
        val today = DailyResetCalculator.logicalDateFor()
        pendingProgressWrites.incrementAndGet()
        _uiState.update { state ->
            completedNow = false
            updatedStreak = null
            if (state.recoveryItems.isEmpty()) return@update state
            val updatedMap = SessionTracker.decrementItem(item, state.recoveryRemaining)
            if (updatedMap == state.recoveryRemaining) return@update state
            val wasComplete = SessionTracker.isSessionComplete(
                state.recoveryItems,
                state.recoveryRemaining,
                alreadyMarkedComplete = false
            )
            val isNowComplete = SessionTracker.isSessionComplete(
                state.recoveryItems,
                updatedMap,
                alreadyMarkedComplete = false
            )
            if (isNowComplete && !wasComplete) {
                val nextStreak = StreakEngine.onQuickRecoveryCompleted(state.streakState, today)
                completedNow = true
                updatedStreak = nextStreak
                buildUpdatedUiState(
                    base = state.copy(recoveryRemaining = updatedMap),
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = nextStreak,
                    progress = normalizedProgressForToday(state.progress, today),
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else {
                state.copy(recoveryRemaining = updatedMap)
            }
        }
        val finalStreak = updatedStreak
        if (completedNow && finalStreak != null) {
            val hadRevert = singleDhikrRevertSnapshot != null
            singleDhikrRevertSnapshot = null
            playChimeIfEnabled()
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    progressWriteMutex.withLock {
                        storage.saveStreak(_uiState.value.streakState)
                        if (hadRevert) {
                            storage.saveStreakRevertSnapshot(null)
                        }
                    }
                    scheduleWidgetUpdate(immediate = true)
                    _celebrationEvents.emit(
                        CelebrationEvent(
                            titleAr = "أحسنت! عادت الشعلة للحياة",
                            subtitleAr = "تم إحياء سلسلة ذكرك بوضع الاستعادة السريع.",
                            streakCount = finalStreak.currentStreak,
                            isDoubleToday = false
                        )
                    )
                } finally {
                    pendingProgressWrites.decrementAndGet()
                }
            }
        } else {
            pendingProgressWrites.decrementAndGet()
        }
    }

    fun undoRecoveryDhikr(item: DhikrItem) {
        val today = DailyResetCalculator.logicalDateFor()
        val sourceKey = "recovery:${item.id}"
        var revertedStreakToSave: StreakState? = null
        _uiState.update { state ->
            revertedStreakToSave = null
            val baseMap = state.recoveryRemaining
            val updatedMap = SessionTracker.incrementItem(item, baseMap)
            if (updatedMap == baseMap) return@update state
            val progress = normalizedProgressForToday(state.progress, today)
            val uncompletedItem = SessionTracker.remainingFor(item, baseMap) == 0 &&
                SessionTracker.remainingFor(item, updatedMap) > 0
            val nextStateBase = state.copy(recoveryRemaining = updatedMap)
            if (
                uncompletedItem &&
                StreakEngine.canRevertSingleDhikr(
                    snapshot = singleDhikrRevertSnapshot,
                    sourceKey = sourceKey,
                    todayLogicalDate = today,
                    progress = progress,
                    anyOtherItemDone = hasAnyOtherCompletedDhikr(nextStateBase, progress, sourceKey)
                )
            ) {
                val restored = singleDhikrRevertSnapshot!!.previousStreak
                revertedStreakToSave = restored
                buildUpdatedUiState(
                    base = nextStateBase,
                    morning = state.morningItems,
                    evening = state.eveningItems,
                    today = today,
                    settings = state.settings,
                    streak = restored,
                    progress = progress,
                    reminders = state.reminderConfig,
                    tasbih = state.tasbihState
                )
            } else {
                nextStateBase
            }
        }
        if (revertedStreakToSave != null) {
            singleDhikrRevertSnapshot = null
            persistStreakRevert()
        }
    }

    fun snoozeSessionMinutes(period: AdhkarPeriod, minutes: Int) {
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        scheduleSnoozeAt(period, triggerAt, "تمت جدولة غفوة ${period.titleAr} لمدة $minutes دقيقة")
    }

    fun snoozeSessionAtTime(period: AdhkarPeriod, hour: Int, minute: Int) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val timeText = String.format(Locale.US, "%02d:%02d", hour, minute)
        scheduleSnoozeAt(period, cal.timeInMillis, "تمت جدولة غفوة ${period.titleAr} الساعة $timeText")
    }

    private fun scheduleSnoozeAt(period: AdhkarPeriod, triggerAtMillis: Long, feedbackMsg: String) {
        val entry = SnoozeEntry(
            id = "snooze_${period.key}_${UUID.randomUUID().toString().take(6)}",
            period = period,
            triggerAtEpochMillis = triggerAtMillis
        )
        var replacedSnoozes: List<SnoozeEntry> = emptyList()
        pendingReminderWrites.incrementAndGet()
        _uiState.update { state ->
            replacedSnoozes = state.reminderConfig.activeSnoozes.filter { it.period == period }
            val updated = state.reminderConfig.copy(
                activeSnoozes = state.reminderConfig.activeSnoozes.filterNot { it.period == period } + entry
            )
            state.copy(reminderConfig = updated)
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                reminderWriteMutex.withLock {
                    replacedSnoozes.forEach { NotificationScheduler.cancelSnoozeAlarm(appContext, it) }
                    storage.updateReminderConfig { cfg ->
                        cfg.copy(activeSnoozes = cfg.activeSnoozes.filterNot { it.period == period } + entry)
                    }
                    NotificationScheduler.scheduleSnoozeAlarm(appContext, entry)
                }
                _snackbarEvents.emit(feedbackMsg)
            } finally {
                pendingReminderWrites.decrementAndGet()
            }
        }
    }

    fun cancelSnooze(snooze: SnoozeEntry) {
        pendingReminderWrites.incrementAndGet()
        _uiState.update { state ->
            val updated = state.reminderConfig.copy(
                activeSnoozes = state.reminderConfig.activeSnoozes.filterNot { it.id == snooze.id }
            )
            state.copy(reminderConfig = updated)
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                reminderWriteMutex.withLock {
                    NotificationScheduler.cancelSnoozeAlarm(appContext, snooze)
                    storage.updateReminderConfig { cfg ->
                        cfg.copy(activeSnoozes = cfg.activeSnoozes.filterNot { it.id == snooze.id })
                    }
                }
                _snackbarEvents.emit("تم إلغاء الغفوة")
            } finally {
                pendingReminderWrites.decrementAndGet()
            }
        }
    }

    // Reminder Management
    fun addReminderSlot(isMorning: Boolean, hour: Int, minute: Int) {
        val currentSlots = _uiState.value.reminderConfig.let { if (isMorning) it.morningSlots else it.eveningSlots }
        if (currentSlots.size >= NotificationScheduler.MAX_SLOTS_PER_GROUP) {
            viewModelScope.launch {
                _snackbarEvents.emit("الحد الأقصى ${NotificationScheduler.MAX_SLOTS_PER_GROUP} تنبيهاً في هذه المجموعة")
            }
            return
        }
        val slot = ReminderSlot(
            id = "${if (isMorning) "m" else "e"}_${UUID.randomUUID().toString().take(6)}",
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true
        )
        updateReminders { cfg ->
            val existing = if (isMorning) cfg.morningSlots else cfg.eveningSlots
            if (existing.size >= NotificationScheduler.MAX_SLOTS_PER_GROUP || existing.any { it.id == slot.id }) {
                return@updateReminders cfg
            }
            if (isMorning) {
                cfg.copy(morningSlots = (cfg.morningSlots + slot).sortedBy { it.hour * 60 + it.minute })
            } else {
                cfg.copy(eveningSlots = (cfg.eveningSlots + slot).sortedBy { it.hour * 60 + it.minute })
            }
        }
    }

    fun toggleReminderSlot(isMorning: Boolean, slotId: String) {
        updateReminders { cfg ->
            if (isMorning) {
                cfg.copy(morningSlots = cfg.morningSlots.map { if (it.id == slotId) it.copy(enabled = !it.enabled) else it })
            } else {
                cfg.copy(eveningSlots = cfg.eveningSlots.map { if (it.id == slotId) it.copy(enabled = !it.enabled) else it })
            }
        }
    }

    fun updateReminderSlotTime(isMorning: Boolean, slotId: String, hour: Int, minute: Int) {
        updateReminders { cfg ->
            if (isMorning) {
                cfg.copy(
                    morningSlots = cfg.morningSlots
                        .map { if (it.id == slotId) it.copy(hour = hour, minute = minute) else it }
                        .sortedBy { it.hour * 60 + it.minute }
                )
            } else {
                cfg.copy(
                    eveningSlots = cfg.eveningSlots
                        .map { if (it.id == slotId) it.copy(hour = hour, minute = minute) else it }
                        .sortedBy { it.hour * 60 + it.minute }
                )
            }
        }
    }

    fun deleteReminderSlot(isMorning: Boolean, slotId: String) {
        updateReminders { cfg ->
            if (isMorning) {
                cfg.copy(morningSlots = cfg.morningSlots.filterNot { it.id == slotId })
            } else {
                cfg.copy(eveningSlots = cfg.eveningSlots.filterNot { it.id == slotId })
            }
        }
    }

    fun setSmartSameDayAutoCancel(enabled: Boolean) {
        updateReminders { it.copy(smartSameDayAutoCancel = enabled) }
    }

    fun setMiniRemindersEnabled(enabled: Boolean) {
        updateReminders { it.copy(miniRemindersEnabled = enabled) }
    }

    fun addMiniSlot(hour: Int, minute: Int) {
        if (_uiState.value.reminderConfig.miniReminderSlots.size >= NotificationScheduler.MAX_SLOTS_PER_GROUP) {
            viewModelScope.launch {
                _snackbarEvents.emit("الحد الأقصى ${NotificationScheduler.MAX_SLOTS_PER_GROUP} تنبيهاً في هذه المجموعة")
            }
            return
        }
        val slot = ReminderSlot(
            id = "d_${UUID.randomUUID().toString().take(6)}",
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true
        )
        updateReminders { cfg ->
            if (cfg.miniReminderSlots.size >= NotificationScheduler.MAX_SLOTS_PER_GROUP ||
                cfg.miniReminderSlots.any { it.id == slot.id }
            ) {
                return@updateReminders cfg
            }
            cfg.copy(miniReminderSlots = (cfg.miniReminderSlots + slot).sortedBy { it.hour * 60 + it.minute })
        }
    }

    fun toggleMiniSlot(slotId: String) {
        updateReminders { cfg ->
            cfg.copy(miniReminderSlots = cfg.miniReminderSlots.map { if (it.id == slotId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun updateMiniSlotTime(slotId: String, hour: Int, minute: Int) {
        updateReminders { cfg ->
            cfg.copy(
                miniReminderSlots = cfg.miniReminderSlots
                    .map { if (it.id == slotId) it.copy(hour = hour, minute = minute) else it }
                    .sortedBy { it.hour * 60 + it.minute }
            )
        }
    }

    fun deleteMiniSlot(slotId: String) {
        updateReminders { cfg ->
            cfg.copy(miniReminderSlots = cfg.miniReminderSlots.filterNot { it.id == slotId })
        }
    }

    fun setHourlyRandomEnabled(enabled: Boolean) {
        updateReminders { it.copy(hourlyRandomEnabled = enabled) }
    }

    fun setHourlyIntervalMinutes(minutes: Int) {
        updateReminders { it.copy(hourlyIntervalMinutes = minutes.coerceIn(15, 360)) }
    }

    fun setHourlyWindow(startHour: Int, endHour: Int) {
        val safeStart = startHour.coerceIn(0, 23)
        val safeEnd = endHour.coerceIn(1, 24)
        if (safeEnd <= safeStart) return
        updateReminders { it.copy(hourlyStartHour = safeStart, hourlyEndHour = safeEnd) }
    }

    /**
     * Returns true if toggled immediately, or false if SYSTEM_ALERT_WINDOW must be granted first.
     */
    fun requestToggleOverlayBubble(enabled: Boolean): Boolean {
        if (!enabled) {
            pendingEnableOverlayAfterGrant = false
            OverlayBubbleManager.dismiss(appContext)
            updateReminders { it.copy(overlayBubbleEnabled = false) }
            viewModelScope.launch(Dispatchers.IO) {
                OverlayPopupQueueManager.clearPending(appContext)
            }
            return true
        }
        return if (PermissionHealthHelper.canDrawOverlays(appContext)) {
            pendingEnableOverlayAfterGrant = false
            updateReminders { it.copy(overlayBubbleEnabled = true) }
            true
        } else {
            pendingEnableOverlayAfterGrant = true
            false
        }
    }

    fun testFloatingBubbleNow(): Boolean {
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) {
            pendingEnableOverlayAfterGrant = true
            return false
        }
        viewModelScope.launch(Dispatchers.IO) {
            val miniList = repository.getMiniAdhkar()
            if (miniList.isNotEmpty()) {
                val nextIdx = storage.nextMiniDhikrIndex(miniList.size)
                val currentSettings = _uiState.value.settings
                val chosen = currentSettings.verseNumberStyle.formatVerseMarkers(miniList[nextIdx])
                val shown = OverlayBubbleManager.showBubbleAsync(
                    appContext,
                    chosen,
                    currentSettings.fontChoice
                )
                if (!shown) {
                    _snackbarEvents.emit("تعذر عرض الفقاعة؛ تحقق من إذن الظهور فوق التطبيقات وإعدادات النوافذ المنبثقة")
                }
            }
        }
        return true
    }

    fun sendTestNotification(period: AdhkarPeriod) {
        AdhkariNotifications.showSessionNotification(appContext, period)
    }

    fun sendRandomMiniNotification() {
        viewModelScope.launch(Dispatchers.IO) {
            val miniList = repository.getMiniAdhkar()
            if (miniList.isNotEmpty()) {
                val nextIdx = storage.nextMiniDhikrIndex(miniList.size)
                val chosen = _uiState.value.settings.verseNumberStyle.formatVerseMarkers(miniList[nextIdx])
                AdhkariNotifications.showMiniDhikrNotification(appContext, chosen)
            }
        }
    }

    private fun scheduleAlarmSync(immediate: Boolean = false) {
        alarmSyncJob?.cancel()
        alarmSyncJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(250)
            }
            val latest = _uiState.value
            NotificationScheduler.syncAllAlarms(appContext, latest.reminderConfig, latest.progress)
        }
    }

    private fun updateReminders(transform: (ReminderConfig) -> ReminderConfig) {
        pendingReminderWrites.incrementAndGet()
        _uiState.update { state ->
            state.copy(reminderConfig = transform(state.reminderConfig))
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                reminderWriteMutex.withLock {
                    storage.updateReminderConfig(transform)
                }
                scheduleAlarmSync()
            } finally {
                pendingReminderWrites.decrementAndGet()
            }
        }
    }

    // Settings Actions
    fun setFontChoice(choice: ArabicFontChoice) = updateSetting { it.copy(fontChoice = choice) }
    fun setFontSize(sizeSp: Float) = updateSetting { it.copy(fontSizeSp = sizeSp) }
    fun setLineHeight(mult: Float) = updateSetting { it.copy(lineHeightMultiplier = mult) }
    fun setShowTashkeel(show: Boolean) = updateSetting { it.copy(showTashkeel = show) }
    fun setVerseNumberStyle(style: VerseNumberStyle) = updateSetting { it.copy(verseNumberStyle = style) }
    fun setShowReferences(show: Boolean) = updateSetting { it.copy(showReferences = show) }
    fun setTapAnywhere(enabled: Boolean) = updateSetting { it.copy(tapAnywhereToCount = enabled) }
    fun setAutoAdvance(enabled: Boolean) = updateSetting { it.copy(autoAdvanceOnComplete = enabled) }
    fun setHapticOnTap(enabled: Boolean) {
        updateSetting { it.copy(hapticOnTap = enabled) }
        _uiState.update { state ->
            state.copy(tasbihState = state.tasbihState.copy(hapticEnabled = enabled))
        }
        saveTasbihAsync()
    }
    fun setCompletionChime(enabled: Boolean) = updateSetting { it.copy(completionChime = enabled) }
    fun setStreakRule(rule: StreakRule) = updateSetting { it.copy(streakRule = rule) }
    fun setThemeChoice(theme: ThemeChoice) = updateSetting { it.copy(themeChoice = theme) }
    fun setViewMode(mode: ReaderViewMode) = updateSetting { it.copy(preferredViewMode = mode) }
    fun completeOnboarding() = updateSetting { it.copy(onboardingCompleted = true) }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = storage.exportBackupJson()
                appContext.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("تعذر فتح ملف التصدير")
            }.onSuccess {
                _snackbarEvents.emit("تم تصدير النسخة الاحتياطية بنجاح")
            }.onFailure {
                _snackbarEvents.emit("تعذر تصدير النسخة الاحتياطية")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: error("تعذر قراءة الملف")
                tasbihPersistJob?.cancel()
                hasUnflushedTasbih.set(false)
                tasbihWriteMutex.withLock {
                    storage.importBackupJson(raw).getOrThrow()
                }
                var config = storage.getReminderConfigSnapshot()
                if (config.overlayBubbleEnabled && !PermissionHealthHelper.canDrawOverlays(appContext)) {
                    config = storage.updateReminderConfig { it.copy(overlayBubbleEnabled = false) }
                    OverlayPopupQueueManager.clearPending(appContext)
                }
                val progress = storage.getProgressSnapshot()
                NotificationScheduler.syncAllAlarms(
                    context = appContext,
                    config = config,
                    progress = progress,
                    forceRescheduleHourly = true
                )
                AdhkariWidget.requestUpdate(appContext, immediate = true)
            }.onSuccess {
                _snackbarEvents.emit("تمت استعادة النسخة الاحتياطية بنجاح")
            }.onFailure {
                _snackbarEvents.emit("ملف النسخة الاحتياطية غير صالح")
            }
        }
    }

    private fun updateSetting(transform: (AppSettings) -> AppSettings) {
        pendingSettingsWrites.incrementAndGet()
        _uiState.update { state ->
            val updatedSettings = transform(state.settings)
            buildUpdatedUiState(
                base = state,
                morning = state.morningItems,
                evening = state.eveningItems,
                today = state.logicalDate,
                settings = updatedSettings,
                streak = state.streakState,
                progress = state.progress,
                reminders = state.reminderConfig,
                tasbih = state.tasbihState
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                settingsWriteMutex.withLock {
                    storage.updateSettings { _uiState.value.settings }
                }
            } finally {
                pendingSettingsWrites.decrementAndGet()
            }
        }
    }

    private fun normalizedProgressForToday(
        current: DailySessionProgress,
        today: String
    ): DailySessionProgress = if (current.logicalDate == today) current else DailySessionProgress(logicalDate = today)

    fun flushPendingWrites() {
        if (hasUnflushedTasbih.get()) {
            saveTasbihAsync(updateWidget = true, immediate = true)
        } else if (widgetUpdateJob?.isActive == true) {
            scheduleWidgetUpdate(immediate = true)
        }
        if (alarmSyncJob?.isActive == true) {
            scheduleAlarmSync(immediate = true)
        }
    }

    private fun scheduleWidgetUpdate(immediate: Boolean = false) {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(450)
            }
            AdhkariWidget.requestUpdate(appContext, immediate = immediate)
        }
    }

    private fun saveTasbihAsync(updateWidget: Boolean = false, immediate: Boolean = true) {
        hasUnflushedTasbih.set(true)
        tasbihPersistJob?.cancel()
        tasbihPersistJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(350)
            }
            withContext(NonCancellable) {
                pendingTasbihWrites.incrementAndGet()
                try {
                    tasbihWriteMutex.withLock {
                        val snapshot = _uiState.value.tasbihState
                        storage.saveTasbihState(snapshot)
                        if (_uiState.value.tasbihState == snapshot) {
                            hasUnflushedTasbih.set(false)
                        }
                    }
                    if (updateWidget) {
                        scheduleWidgetUpdate(immediate = immediate)
                    }
                } finally {
                    pendingTasbihWrites.decrementAndGet()
                }
            }
        }
    }

    // Misbaha (Tasbih) Counter Actions
    fun tapTasbih() {
        val today = DailyResetCalculator.logicalDateFor()
        var hapticEnabled = false
        var completedRoundNow = false
        var stageCompletedNow = false
        var targetCount = 0
        var litStreakNow = false
        _uiState.update { state ->
            litStreakNow = false
            val outcome = TasbihEngine.onTap(state.tasbihState, today)
            hapticEnabled = outcome.updatedState.hapticEnabled
            completedRoundNow = outcome.completedRoundNow
            stageCompletedNow = outcome.stageCompletedNow
            targetCount = outcome.updatedState.activePreset.targetCount
            if (completedRoundNow) {
                val litStreak = StreakEngine.onAnyDhikrCompleted(
                    streakState = state.streakState,
                    rule = state.settings.streakRule,
                    todayLogicalDate = today
                )
                if (litStreak != null) {
                    litStreakNow = true
                    buildUpdatedUiState(
                        base = state.copy(tasbihState = outcome.updatedState),
                        morning = state.morningItems,
                        evening = state.eveningItems,
                        today = today,
                        settings = state.settings,
                        streak = litStreak,
                        progress = normalizedProgressForToday(state.progress, today),
                        reminders = state.reminderConfig,
                        tasbih = outcome.updatedState
                    )
                } else {
                    state.copy(tasbihState = outcome.updatedState)
                }
            } else {
                state.copy(tasbihState = outcome.updatedState)
            }
        }
        if (hapticEnabled) {
            triggerTasbihVibration(
                isMilestone = completedRoundNow,
                isStageTransition = stageCompletedNow
            )
        }
        if (completedRoundNow) {
            playChimeIfEnabled()
        }
        if (litStreakNow) {
            singleDhikrRevertSnapshot = null
            persistSingleDhikrStreak(announce = false, clearRevertSnapshot = true)
            saveTasbihAsync(updateWidget = false, immediate = true)
            viewModelScope.launch {
                _snackbarEvents.emit("تقبل الله! أتممت دورة ($targetCount) واشتعلت شعلتك اليوم!")
            }
        } else {
            if (completedRoundNow) {
                clearRevertSnapshotAsync()
            }
            saveTasbihAsync(
                updateWidget = true,
                immediate = completedRoundNow || stageCompletedNow
            )
            if (completedRoundNow) {
                viewModelScope.launch {
                    _snackbarEvents.emit("تقبل الله! أتممت دورة ($targetCount)")
                }
            }
        }
    }

    fun undoTasbihTap() {
        val today = DailyResetCalculator.logicalDateFor()
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onUndo(state.tasbihState, today))
        }
        saveTasbihAsync(updateWidget = true)
    }

    fun resetTasbihCurrent() {
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onResetCurrent(state.tasbihState))
        }
        saveTasbihAsync(updateWidget = true)
    }

    fun resetTasbihRounds() {
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onResetRounds(state.tasbihState))
        }
        saveTasbihAsync(updateWidget = true)
        viewModelScope.launch {
            _snackbarEvents.emit("تمت إعادة ضبط عداد الدورات")
        }
    }

    fun selectTasbihPreset(presetId: String) {
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onSelectPreset(state.tasbihState, presetId))
        }
        saveTasbihAsync()
    }

    fun setTasbihTargetForActivePreset(targetCount: Int) {
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onSetTargetForActivePreset(state.tasbihState, targetCount))
        }
        saveTasbihAsync()
    }

    fun addCustomTasbihPreset(phraseAr: String, subtitleAr: String, targetCount: Int) {
        _uiState.update { state ->
            state.copy(
                tasbihState = TasbihEngine.onAddCustomPreset(state.tasbihState, phraseAr, subtitleAr, targetCount)
            )
        }
        saveTasbihAsync()
        viewModelScope.launch {
            _snackbarEvents.emit("تمت إضافة الذكر المخصص")
        }
    }

    fun updateCustomTasbihPreset(presetId: String, phraseAr: String, subtitleAr: String, targetCount: Int) {
        _uiState.update { state ->
            state.copy(
                tasbihState = TasbihEngine.onUpdateCustomPreset(
                    state.tasbihState,
                    presetId,
                    phraseAr,
                    subtitleAr,
                    targetCount
                )
            )
        }
        saveTasbihAsync()
        viewModelScope.launch {
            _snackbarEvents.emit("تم تحديث الذكر المخصص")
        }
    }

    fun deleteCustomTasbihPreset(presetId: String) {
        _uiState.update { state ->
            state.copy(tasbihState = TasbihEngine.onDeleteCustomPreset(state.tasbihState, presetId))
        }
        saveTasbihAsync()
        viewModelScope.launch {
            _snackbarEvents.emit("تم حذف الذكر المخصص")
        }
    }

    fun setTasbihHapticEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(tasbihState = state.tasbihState.copy(hapticEnabled = enabled))
        }
        saveTasbihAsync()
        updateSetting { it.copy(hapticOnTap = enabled) }
    }

    private fun triggerTasbihVibration(
        isMilestone: Boolean,
        isStageTransition: Boolean = false
    ) {
        if (!hasVibrator) return
        val deviceVibrator = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = when {
                    isMilestone -> TasbihVibrationEffects.milestone
                    isStageTransition -> TasbihVibrationEffects.stage
                    else -> TasbihVibrationEffects.tick
                }
                deviceVibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                when {
                    isMilestone -> deviceVibrator.vibrate(LEGACY_MILESTONE_TIMINGS, -1)
                    isStageTransition -> deviceVibrator.vibrate(LEGACY_STAGE_TIMINGS, -1)
                    else -> deviceVibrator.vibrate(18)
                }
            }
        }
    }

    private fun playChimeIfEnabled() {
        if (!_uiState.value.settings.completionChime) return
        viewModelScope.launch(Dispatchers.IO) {
            val toneGen = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55) }.getOrNull() ?: return@launch
            try {
                runCatching { toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 260) }
                delay(350)
            } finally {
                runCatching { toneGen.release() }
            }
        }
    }

    private companion object {
        val LEGACY_MILESTONE_TIMINGS = longArrayOf(0, 45, 55, 75)
        val LEGACY_STAGE_TIMINGS = longArrayOf(0, 32, 45, 32)
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private object TasbihVibrationEffects {
    val tick: VibrationEffect = VibrationEffect.createOneShot(18, 120)
    val stage: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 32, 45, 32),
        intArrayOf(0, 175, 0, 175),
        -1
    )
    val milestone: VibrationEffect = VibrationEffect.createWaveform(
        longArrayOf(0, 45, 55, 75),
        intArrayOf(0, 210, 0, 255),
        -1
    )
}
