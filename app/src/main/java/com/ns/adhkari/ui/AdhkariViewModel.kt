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
import com.ns.adhkari.model.DhikrItem
import com.ns.adhkari.model.ReaderViewMode
import com.ns.adhkari.model.ReminderConfig
import com.ns.adhkari.model.ReminderSlot
import com.ns.adhkari.model.SessionStatus
import com.ns.adhkari.model.SnoozeEntry
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.model.TasbihState
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.notifications.AdhkariNotifications
import com.ns.adhkari.notifications.NotificationScheduler
import com.ns.adhkari.notifications.OverlayBubbleManager
import com.ns.adhkari.notifications.PermissionHealthHelper
import com.ns.adhkari.notifications.PermissionHealthState
import com.ns.adhkari.widget.AdhkariWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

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
    val settings: AppSettings = AppSettings(),
    val streakState: StreakState = StreakState(),
    val effectiveStreak: Int = 0,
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

    @Volatile
    private var pendingEnableOverlayAfterGrant = false

    init {
        AdhkariNotifications.ensureChannels(appContext)
        loadAndObserve()
    }

    private fun loadAndObserve() {
        viewModelScope.launch(Dispatchers.IO) {
            val morning = repository.getItemsForPeriod(AdhkarPeriod.MORNING)
            val evening = repository.getItemsForPeriod(AdhkarPeriod.EVENING)
            val recovery = repository.getRecoveryItems()
            val categories = AdhkarCategory.entries.associateWith { repository.getItemsForCategory(it) }
            val health = PermissionHealthHelper.checkHealth(appContext)

            _uiState.update {
                it.copy(
                    morningItems = morning,
                    eveningItems = evening,
                    recoveryItems = recovery,
                    categoryItems = categories,
                    categoryCounts = categories.mapValues { entry -> entry.value.size },
                    recoveryRemaining = SessionTracker.buildInitialRemainingMap(recovery),
                    permissionHealth = health
                )
            }

            // Sync alarms on startup with current persisted state
            val initialConfig = storage.getReminderConfigSnapshot()
            val initialProgress = storage.getProgressSnapshot()
            NotificationScheduler.syncAllAlarms(appContext, initialConfig, initialProgress)
            AdhkariWidget.requestUpdate(appContext)

            combine(
                combine(
                    storage.settingsFlow,
                    storage.streakFlow,
                    storage.progressFlow,
                    storage.reminderConfigFlow,
                    storage.tasbihFlow
                ) { settings, streak, progress, reminders, tasbih ->
                    Triple(settings, streak, Triple(progress, reminders, tasbih))
                },
                logicalDayRefreshTick
            ) { (settings, streak, triple), _ ->
                val (progress, reminders, tasbih) = triple
                val today = DailyResetCalculator.logicalDateFor()
                val normalizedProgress = if (progress.logicalDate == today) {
                    progress
                } else {
                    DailySessionProgress(logicalDate = today)
                }
                val normalizedTasbih = TasbihEngine.normalizeForToday(tasbih, today)

                val companion = StreakEngine.evaluateCompanion(
                    streakState = streak,
                    todayProgress = normalizedProgress,
                    rule = settings.streakRule,
                    todayLogicalDate = today
                )

                val effectiveStreak = StreakEngine.effectiveStreakCount(streak, today)
                val morningStatus = SessionTracker.sessionStatus(
                    morning,
                    normalizedProgress.morningRemaining,
                    normalizedProgress.morningCompleted
                )
                val eveningStatus = SessionTracker.sessionStatus(
                    evening,
                    normalizedProgress.eveningRemaining,
                    normalizedProgress.eveningCompleted
                )

                _uiState.value.copy(
                    isLoading = false,
                    logicalDate = today,
                    settings = settings,
                    streakState = streak,
                    effectiveStreak = effectiveStreak,
                    progress = normalizedProgress,
                    companionStatus = companion,
                    morningStatus = morningStatus,
                    eveningStatus = eveningStatus,
                    morningProgressFraction = SessionTracker.progressFraction(
                        morning,
                        normalizedProgress.morningRemaining,
                        normalizedProgress.morningCompleted
                    ),
                    eveningProgressFraction = SessionTracker.progressFraction(
                        evening,
                        normalizedProgress.eveningRemaining,
                        normalizedProgress.eveningCompleted
                    ),
                    morningMinutesLeft = SessionTracker.estimatedMinutesRemaining(
                        morning,
                        normalizedProgress.morningRemaining,
                        normalizedProgress.morningCompleted
                    ),
                    eveningMinutesLeft = SessionTracker.estimatedMinutesRemaining(
                        evening,
                        normalizedProgress.eveningRemaining,
                        normalizedProgress.eveningCompleted
                    ),
                    reminderConfig = reminders,
                    tasbihState = normalizedTasbih
                )
            }.collect { nextState ->
                _uiState.value = nextState
            }
        }
    }

    fun refreshPermissionHealth() {
        val health = PermissionHealthHelper.checkHealth(appContext)
        _uiState.update { it.copy(permissionHealth = health) }
        if (pendingEnableOverlayAfterGrant && health.overlayAllowed) {
            pendingEnableOverlayAfterGrant = false
            updateReminders { it.copy(overlayBubbleEnabled = true, hourlyRandomEnabled = true) }
        } else if (!health.overlayAllowed && _uiState.value.reminderConfig.overlayBubbleEnabled) {
            updateReminders { it.copy(overlayBubbleEnabled = false) }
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
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val today = DailyResetCalculator.logicalDateFor()
            val progress = normalizedProgressForToday(state.progress, today)
            val items = if (period == AdhkarPeriod.MORNING) state.morningItems else state.eveningItems
            val map = if (period == AdhkarPeriod.MORNING) progress.morningRemaining else progress.eveningRemaining

            val updatedMap = SessionTracker.decrementItem(item, map)
            applyUpdatedSessionMap(period, items, updatedMap, progress, today)
        }
    }

    fun markDhikrDone(period: AdhkarPeriod, item: DhikrItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val today = DailyResetCalculator.logicalDateFor()
            val progress = normalizedProgressForToday(state.progress, today)
            val items = if (period == AdhkarPeriod.MORNING) state.morningItems else state.eveningItems
            val map = if (period == AdhkarPeriod.MORNING) progress.morningRemaining else progress.eveningRemaining

            val updatedMap = SessionTracker.markItemDone(item, map)
            applyUpdatedSessionMap(period, items, updatedMap, progress, today)
        }
    }

    fun markRemainingDone(period: AdhkarPeriod) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val today = DailyResetCalculator.logicalDateFor()
            val progress = normalizedProgressForToday(state.progress, today)
            val items = if (period == AdhkarPeriod.MORNING) state.morningItems else state.eveningItems
            val map = if (period == AdhkarPeriod.MORNING) progress.morningRemaining else progress.eveningRemaining

            val updatedMap = SessionTracker.markAllRemainingDone(items, map)
            applyUpdatedSessionMap(period, items, updatedMap, progress, today)
        }
    }

    fun resetSession(period: AdhkarPeriod) {
        viewModelScope.launch(Dispatchers.IO) {
            val today = DailyResetCalculator.logicalDateFor()
            val progress = normalizedProgressForToday(_uiState.value.progress, today)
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
            storage.saveProgress(updated)
            NotificationScheduler.syncAllAlarms(appContext, _uiState.value.reminderConfig, updated)
            AdhkariWidget.requestUpdate(appContext)
            _snackbarEvents.emit("تمت إعادة ضبط ${period.titleAr}")
        }
    }

    fun startCategorySession(category: AdhkarCategory) {
        val items = _uiState.value.categoryItems[category].orEmpty()
        _uiState.update {
            it.copy(
                activeCategory = category,
                categoryRemaining = SessionTracker.buildInitialRemainingMap(items)
            )
        }
    }

    fun tapCategoryDhikr(item: DhikrItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val cat = state.activeCategory ?: return@launch
            val items = state.categoryItems[cat].orEmpty()
            val updatedMap = SessionTracker.decrementItem(item, state.categoryRemaining)
            _uiState.update { it.copy(categoryRemaining = updatedMap) }
            if (SessionTracker.isSessionComplete(items, updatedMap, alreadyMarkedComplete = false)) {
                playChimeIfEnabled()
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "تقبل الله! أتممت ${cat.titleAr}",
                        subtitleAr = "بارك الله فيك وكتب لك أجر الذكر وحفظك بحفظه.",
                        streakCount = state.effectiveStreak,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    fun markCategoryRemainingDone() {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val cat = state.activeCategory ?: return@launch
            val items = state.categoryItems[cat].orEmpty()
            val updatedMap = SessionTracker.markAllRemainingDone(items, state.categoryRemaining)
            _uiState.update { it.copy(categoryRemaining = updatedMap) }
            playChimeIfEnabled()
            _celebrationEvents.emit(
                CelebrationEvent(
                    titleAr = "تقبل الله! أتممت ${cat.titleAr}",
                    subtitleAr = "بارك الله فيك وكتب لك أجر الذكر وحفظك بحفظه.",
                    streakCount = state.effectiveStreak,
                    isDoubleToday = false
                )
            )
        }
    }

    fun resetCategorySession() {
        val state = _uiState.value
        val cat = state.activeCategory ?: return
        val items = state.categoryItems[cat].orEmpty()
        _uiState.update {
            it.copy(categoryRemaining = SessionTracker.buildInitialRemainingMap(items))
        }
        viewModelScope.launch {
            _snackbarEvents.emit("تمت إعادة ضبط ${cat.titleAr}")
        }
    }

    fun startQuickRecovery() {
        val recovery = _uiState.value.recoveryItems
        _uiState.update {
            it.copy(recoveryRemaining = SessionTracker.buildInitialRemainingMap(recovery))
        }
    }

    fun tapRecoveryDhikr(item: DhikrItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val updatedMap = SessionTracker.decrementItem(item, state.recoveryRemaining)
            _uiState.update { it.copy(recoveryRemaining = updatedMap) }

            if (SessionTracker.isSessionComplete(state.recoveryItems, updatedMap, alreadyMarkedComplete = false)) {
                val today = DailyResetCalculator.logicalDateFor()
                val newStreak = StreakEngine.onQuickRecoveryCompleted(state.streakState, today)
                storage.saveStreak(newStreak)
                AdhkariWidget.requestUpdate(appContext)
                playChimeIfEnabled()
                _celebrationEvents.emit(
                    CelebrationEvent(
                        titleAr = "أحسنت! عادت الشعلة للحياة",
                        subtitleAr = "تم إحياء سلسلة ذكرك بوضع الاستعادة السريع.",
                        streakCount = newStreak.currentStreak,
                        isDoubleToday = false
                    )
                )
            }
        }
    }

    private suspend fun applyUpdatedSessionMap(
        period: AdhkarPeriod,
        items: List<DhikrItem>,
        updatedMap: Map<String, Int>,
        progress: DailySessionProgress,
        today: String
    ) {
        val wasComplete = if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted
        val isNowComplete = SessionTracker.isSessionComplete(items, updatedMap, wasComplete)

        var nextProgress = when (period) {
            AdhkarPeriod.MORNING -> progress.copy(morningRemaining = updatedMap)
            AdhkarPeriod.EVENING -> progress.copy(eveningRemaining = updatedMap)
        }

        if (isNowComplete && !wasComplete) {
            val outcome = StreakEngine.onSessionCompleted(
                streakState = _uiState.value.streakState,
                progress = nextProgress,
                period = period,
                rule = _uiState.value.settings.streakRule,
                todayLogicalDate = today
            )
            nextProgress = outcome.updatedProgress
            storage.saveProgress(nextProgress)
            storage.saveStreak(outcome.updatedStreak)

            // Clear active notification and snooze for this period and sync smart auto-cancel
            AdhkariNotifications.cancelSessionNotification(appContext, period)
            val currentConfig = _uiState.value.reminderConfig
            val snoozesToCancel = currentConfig.activeSnoozes.filter { it.period == period }
            snoozesToCancel.forEach { NotificationScheduler.cancelSnoozeAlarm(appContext, it) }
            val updatedConfig = currentConfig.copy(
                activeSnoozes = currentConfig.activeSnoozes.filterNot { it.period == period }
            )
            storage.saveReminderConfig(updatedConfig)
            NotificationScheduler.syncAllAlarms(appContext, updatedConfig, nextProgress)
            AdhkariWidget.requestUpdate(appContext)

            playChimeIfEnabled()
            val doubleToday = nextProgress.morningCompleted && nextProgress.eveningCompleted
            _celebrationEvents.emit(
                CelebrationEvent(
                    titleAr = "تقبل الله طاعتك! أتممت ${period.titleAr}",
                    subtitleAr = if (doubleToday) {
                        "أكملت الصباح والمساء اليوم — شعلتك في أوج تألقها!"
                    } else {
                        "بارك الله فيك، استمر على وردك اليومي."
                    },
                    streakCount = outcome.updatedStreak.currentStreak,
                    isDoubleToday = doubleToday
                )
            )
        } else {
            storage.saveProgress(nextProgress)
            AdhkariWidget.requestUpdate(appContext)
        }
    }

    fun snoozeSessionMinutes(period: AdhkarPeriod, minutes: Int) {
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        scheduleSnoozeAt(period, triggerAt, "تم تأجيل تنبيه ${period.titleAr} لمدة $minutes دقيقة")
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
        val timeText = String.format("%02d:%02d", hour, minute)
        scheduleSnoozeAt(period, cal.timeInMillis, "تم تحديد تذكير ${period.titleAr} الساعة $timeText")
    }

    private fun scheduleSnoozeAt(period: AdhkarPeriod, triggerAtMillis: Long, feedbackMsg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value.reminderConfig
            current.activeSnoozes
                .filter { it.period == period }
                .forEach { NotificationScheduler.cancelSnoozeAlarm(appContext, it) }

            val entry = SnoozeEntry(
                id = "snooze_${period.key}_${UUID.randomUUID().toString().take(6)}",
                period = period,
                triggerAtEpochMillis = triggerAtMillis
            )
            val updated = current.copy(
                activeSnoozes = current.activeSnoozes.filterNot { it.period == period } + entry
            )
            storage.saveReminderConfig(updated)
            NotificationScheduler.scheduleSnoozeAlarm(appContext, entry)
            _snackbarEvents.emit(feedbackMsg)
        }
    }

    fun cancelSnooze(snooze: SnoozeEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            NotificationScheduler.cancelSnoozeAlarm(appContext, snooze)
            val current = _uiState.value.reminderConfig
            val updated = current.copy(
                activeSnoozes = current.activeSnoozes.filterNot { it.id == snooze.id }
            )
            storage.saveReminderConfig(updated)
            _snackbarEvents.emit("تم إلغاء الغفوة")
        }
    }

    // Reminder Management
    fun addReminderSlot(isMorning: Boolean, hour: Int, minute: Int) {
        updateReminders { cfg ->
            val slot = ReminderSlot(
                id = "${if (isMorning) "m" else "e"}_${UUID.randomUUID().toString().take(6)}",
                hour = hour,
                minute = minute,
                enabled = true
            )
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
        updateReminders { cfg ->
            val slot = ReminderSlot(
                id = "d_${UUID.randomUUID().toString().take(6)}",
                hour = hour,
                minute = minute,
                enabled = true
            )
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
        updateReminders { it.copy(hourlyStartHour = startHour, hourlyEndHour = endHour) }
    }

    /**
     * Returns true if toggled immediately, or false if SYSTEM_ALERT_WINDOW must be granted first.
     */
    fun requestToggleOverlayBubble(enabled: Boolean): Boolean {
        if (!enabled) {
            pendingEnableOverlayAfterGrant = false
            OverlayBubbleManager.dismiss(appContext)
            updateReminders { it.copy(overlayBubbleEnabled = false) }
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
                val prevIdx = storage.nextMiniDhikrIndex(miniList.size)
                val pool = miniList.indices.filter { it != prevIdx }.ifEmpty { miniList.indices.toList() }
                val chosen = miniList[pool.random()]
                OverlayBubbleManager.showBubble(appContext, chosen, _uiState.value.settings.fontChoice)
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
                val prevIdx = storage.nextMiniDhikrIndex(miniList.size)
                val pool = miniList.indices.filter { it != prevIdx }.ifEmpty { miniList.indices.toList() }
                AdhkariNotifications.showMiniDhikrNotification(appContext, miniList[pool.random()])
            }
        }
    }

    private fun updateReminders(transform: (ReminderConfig) -> ReminderConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = transform(_uiState.value.reminderConfig)
            storage.saveReminderConfig(updated)
            NotificationScheduler.syncAllAlarms(appContext, updated, _uiState.value.progress)
        }
    }

    // Settings Actions
    fun setFontChoice(choice: ArabicFontChoice) = updateSetting { it.copy(fontChoice = choice) }
    fun setFontSize(sizeSp: Float) = updateSetting { it.copy(fontSizeSp = sizeSp) }
    fun setLineHeight(mult: Float) = updateSetting { it.copy(lineHeightMultiplier = mult) }
    fun setShowTashkeel(show: Boolean) = updateSetting { it.copy(showTashkeel = show) }
    fun setShowReferences(show: Boolean) = updateSetting { it.copy(showReferences = show) }
    fun setTapAnywhere(enabled: Boolean) = updateSetting { it.copy(tapAnywhereToCount = enabled) }
    fun setAutoAdvance(enabled: Boolean) = updateSetting { it.copy(autoAdvanceOnComplete = enabled) }
    fun setHapticOnTap(enabled: Boolean) = updateSetting { it.copy(hapticOnTap = enabled) }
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
                storage.importBackupJson(raw).getOrThrow()
                val config = storage.getReminderConfigSnapshot()
                val progress = storage.getProgressSnapshot()
                NotificationScheduler.syncAllAlarms(appContext, config, progress)
                AdhkariWidget.requestUpdate(appContext)
            }.onSuccess {
                _snackbarEvents.emit("تمت استعادة النسخة الاحتياطية بنجاح")
            }.onFailure {
                _snackbarEvents.emit("ملف النسخة الاحتياطية غير صالح")
            }
        }
    }

    private fun updateSetting(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.updateSettings(transform)
        }
    }

    private fun normalizedProgressForToday(
        current: DailySessionProgress,
        today: String
    ): DailySessionProgress = if (current.logicalDate == today) current else DailySessionProgress(logicalDate = today)

    // Misbaha (Tasbih) Counter Actions
    fun tapTasbih() {
        val current = _uiState.value.tasbihState
        val today = DailyResetCalculator.logicalDateFor()
        val outcome = TasbihEngine.onTap(current, today)
        _uiState.update { it.copy(tasbihState = outcome.updatedState) }
        if (outcome.updatedState.hapticEnabled) {
            triggerTasbihVibration(
                isMilestone = outcome.completedRoundNow,
                isStageTransition = outcome.stageCompletedNow
            )
        }
        if (outcome.completedRoundNow) {
            playChimeIfEnabled()
        }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(outcome.updatedState)
            AdhkariWidget.requestUpdate(appContext)
            if (outcome.completedRoundNow) {
                val target = outcome.updatedState.activePreset.targetCount
                _snackbarEvents.emit("تقبل الله! أتممت دورة ($target)")
            }
        }
    }

    fun undoTasbihTap() {
        val today = DailyResetCalculator.logicalDateFor()
        val updated = TasbihEngine.onUndo(_uiState.value.tasbihState, today)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            AdhkariWidget.requestUpdate(appContext)
        }
    }

    fun resetTasbihCurrent() {
        val updated = TasbihEngine.onResetCurrent(_uiState.value.tasbihState)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            AdhkariWidget.requestUpdate(appContext)
        }
    }

    fun resetTasbihRounds() {
        val updated = TasbihEngine.onResetRounds(_uiState.value.tasbihState)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            AdhkariWidget.requestUpdate(appContext)
            _snackbarEvents.emit("تمت إعادة ضبط عداد الدورات")
        }
    }

    fun selectTasbihPreset(presetId: String) {
        val updated = TasbihEngine.onSelectPreset(_uiState.value.tasbihState, presetId)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
        }
    }

    fun setTasbihTargetForActivePreset(targetCount: Int) {
        val updated = TasbihEngine.onSetTargetForActivePreset(_uiState.value.tasbihState, targetCount)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
        }
    }

    fun addCustomTasbihPreset(phraseAr: String, subtitleAr: String, targetCount: Int) {
        val updated = TasbihEngine.onAddCustomPreset(_uiState.value.tasbihState, phraseAr, subtitleAr, targetCount)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            _snackbarEvents.emit("تمت إضافة الذكر المخصص")
        }
    }

    fun updateCustomTasbihPreset(presetId: String, phraseAr: String, subtitleAr: String, targetCount: Int) {
        val updated = TasbihEngine.onUpdateCustomPreset(_uiState.value.tasbihState, presetId, phraseAr, subtitleAr, targetCount)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            _snackbarEvents.emit("تم تحديث الذكر المخصص")
        }
    }

    fun deleteCustomTasbihPreset(presetId: String) {
        val updated = TasbihEngine.onDeleteCustomPreset(_uiState.value.tasbihState, presetId)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
            _snackbarEvents.emit("تم حذف الذكر المخصص")
        }
    }

    fun setTasbihHapticEnabled(enabled: Boolean) {
        val updated = _uiState.value.tasbihState.copy(hapticEnabled = enabled)
        _uiState.update { it.copy(tasbihState = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveTasbihState(updated)
        }
    }

    private fun triggerTasbihVibration(
        isMilestone: Boolean,
        isStageTransition: Boolean = false
    ) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                when {
                    isMilestone -> {
                        val timings = longArrayOf(0, 45, 55, 75)
                        val amplitudes = intArrayOf(0, 210, 0, 255)
                        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    }
                    isStageTransition -> {
                        val timings = longArrayOf(0, 32, 45, 32)
                        val amplitudes = intArrayOf(0, 175, 0, 175)
                        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    }
                    else -> {
                        vibrator.vibrate(VibrationEffect.createOneShot(18, 120))
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                when {
                    isMilestone -> vibrator.vibrate(longArrayOf(0, 45, 55, 75), -1)
                    isStageTransition -> vibrator.vibrate(longArrayOf(0, 32, 45, 32), -1)
                    else -> vibrator.vibrate(18)
                }
            }
        }
    }

    private fun playChimeIfEnabled() {
        if (!_uiState.value.settings.completionChime) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
                toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 260)
                kotlinx.coroutines.delay(350)
                toneGen.release()
            }
        }
    }
}
