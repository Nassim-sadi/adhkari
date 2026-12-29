package com.ns.adhkari.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.logic.TasbihEngine
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.AppSettings
import com.ns.adhkari.model.ArabicFontChoice
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.QueuedOverlayPopup
import com.ns.adhkari.model.ReaderViewMode
import com.ns.adhkari.model.ReminderConfig
import com.ns.adhkari.model.ReminderSlot
import com.ns.adhkari.model.SnoozeEntry
import com.ns.adhkari.model.StreakRevertSnapshot
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.model.TasbihPreset
import com.ns.adhkari.model.TasbihState
import com.ns.adhkari.model.TasbihStep
import com.ns.adhkari.model.ThemeChoice
import com.ns.adhkari.model.VerseNumberStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.adhkariDataStore: DataStore<Preferences> by preferencesDataStore(name = "adhkari_prefs")

class LocalStorageService(private val context: Context) {

    private object Keys {
        val FONT_CHOICE = stringPreferencesKey("font_choice")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT_MULT = floatPreferencesKey("line_height_mult")
        val SHOW_TASHKEEL = booleanPreferencesKey("show_tashkeel")
        val VERSE_NUMBER_STYLE = stringPreferencesKey("verse_number_style")
        val SHOW_REFERENCES = booleanPreferencesKey("show_references")
        val TAP_ANYWHERE = booleanPreferencesKey("tap_anywhere")
        val AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
        val HAPTIC_ON_TAP = booleanPreferencesKey("haptic_on_tap")
        val COMPLETION_CHIME = booleanPreferencesKey("completion_chime")
        val STREAK_RULE = stringPreferencesKey("streak_rule")
        val THEME_CHOICE = stringPreferencesKey("theme_choice")
        val PREFERRED_VIEW_MODE = stringPreferencesKey("preferred_view_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val STREAK_CURRENT = intPreferencesKey("streak_current")
        val STREAK_BEST = intPreferencesKey("streak_best")
        val STREAK_LAST_ACTIVE = stringPreferencesKey("streak_last_active")
        val STREAK_LAST_DOUBLE = stringPreferencesKey("streak_last_double")
        val STREAK_ACTIVE_HISTORY_JSON = stringPreferencesKey("streak_active_history_json")
        val STREAK_DOUBLE_HISTORY_JSON = stringPreferencesKey("streak_double_history_json")
        val STREAK_REVERT_JSON = stringPreferencesKey("streak_revert_json")

        val PROGRESS_LOGICAL_DATE = stringPreferencesKey("progress_logical_date")
        val PROGRESS_MORNING_MAP = stringPreferencesKey("progress_morning_map")
        val PROGRESS_EVENING_MAP = stringPreferencesKey("progress_evening_map")
        val PROGRESS_MORNING_DONE = booleanPreferencesKey("progress_morning_done")
        val PROGRESS_EVENING_DONE = booleanPreferencesKey("progress_evening_done")
        val PROGRESS_MORNING_STREAK = booleanPreferencesKey("progress_morning_streak")
        val PROGRESS_EVENING_STREAK = booleanPreferencesKey("progress_evening_streak")

        val REMINDERS_JSON = stringPreferencesKey("reminders_json")
        val MINI_ROTATION_INDEX = intPreferencesKey("mini_rotation_index")
        val MINI_SHUFFLE_DECK_JSON = stringPreferencesKey("mini_shuffle_deck_json")
        val MINI_LAST_INDEX = intPreferencesKey("mini_last_index")
        val TASBIH_JSON = stringPreferencesKey("tasbih_json")
        val OVERLAY_QUEUE_JSON = stringPreferencesKey("overlay_queue_json")
        val OVERLAY_DRAIN_AT = stringPreferencesKey("overlay_drain_at_millis")
        val OVERLAY_RETRY_AT = longPreferencesKey("overlay_retry_at_millis")
        val OVERLAY_RETRY_COUNT = intPreferencesKey("overlay_retry_count")
    }

    companion object {
        private const val MAX_OVERLAY_QUEUE = 20
        private const val OVERLAY_QUEUE_MAX_AGE_MS = 12L * 60 * 60 * 1000
        private const val MAX_BACKUP_CHARS = 2 * 1024 * 1024
        const val OVERLAY_DRAIN_DELAY_MS = 3L * 60 * 1000

        internal data class MiniDeckStep(
            val chosen: Int,
            val remainingDeck: List<Int>
        )

        /**
         * Pops the next index from a shuffled non-repeating deck.
         * Reshuffles when empty or invalid for [listSize], and avoids repeating
         * [lastIndex] back-to-back across cycle boundaries when [listSize] > 1.
         */
        internal fun nextMiniDeckStep(
            listSize: Int,
            currentDeck: List<Int>,
            lastIndex: Int?,
            random: kotlin.random.Random = kotlin.random.Random.Default
        ): MiniDeckStep {
            if (listSize <= 0) return MiniDeckStep(0, emptyList())
            if (listSize == 1) return MiniDeckStep(0, emptyList())

            val validDeck = currentDeck.filter { it in 0 until listSize }.distinct()
            val deck = if (validDeck.isNotEmpty()) {
                validDeck.toMutableList()
            } else {
                val fresh = (0 until listSize).shuffled(random).toMutableList()
                if (lastIndex != null && fresh.first() == lastIndex) {
                    val swapIdx = 1 + random.nextInt(fresh.size - 1)
                    val tmp = fresh[0]
                    fresh[0] = fresh[swapIdx]
                    fresh[swapIdx] = tmp
                }
                fresh
            }

            val chosen = deck.removeAt(0)
            return MiniDeckStep(chosen = chosen, remainingDeck = deck)
        }
    }

    data class PersistedSnapshot(
        val settings: AppSettings,
        val streak: StreakState,
        val progress: DailySessionProgress,
        val reminders: ReminderConfig,
        val tasbih: TasbihState
    )

    private data class RawProgressSlice(
        val logicalDate: String?,
        val morningJson: String?,
        val eveningJson: String?,
        val morningDone: Boolean,
        val eveningDone: Boolean,
        val morningStreak: Boolean,
        val eveningStreak: Boolean
    )

    private fun readSettings(prefs: Preferences): AppSettings = AppSettings(
        fontChoice = ArabicFontChoice.fromId(prefs[Keys.FONT_CHOICE]),
        fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 22f,
        lineHeightMultiplier = prefs[Keys.LINE_HEIGHT_MULT] ?: 1.75f,
        showTashkeel = prefs[Keys.SHOW_TASHKEEL] ?: true,
        verseNumberStyle = VerseNumberStyle.fromId(prefs[Keys.VERSE_NUMBER_STYLE]),
        showReferences = prefs[Keys.SHOW_REFERENCES] ?: true,
        tapAnywhereToCount = prefs[Keys.TAP_ANYWHERE] ?: true,
        autoAdvanceOnComplete = prefs[Keys.AUTO_ADVANCE] ?: true,
        hapticOnTap = prefs[Keys.HAPTIC_ON_TAP] ?: true,
        completionChime = prefs[Keys.COMPLETION_CHIME] ?: true,
        streakRule = StreakRule.fromId(prefs[Keys.STREAK_RULE]),
        themeChoice = ThemeChoice.fromId(prefs[Keys.THEME_CHOICE]),
        preferredViewMode = ReaderViewMode.fromId(prefs[Keys.PREFERRED_VIEW_MODE]),
        onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
    )

    private fun readStreak(prefs: Preferences): StreakState = StreakState(
        currentStreak = prefs[Keys.STREAK_CURRENT] ?: 0,
        bestStreak = prefs[Keys.STREAK_BEST] ?: 0,
        lastActiveLogicalDate = prefs[Keys.STREAK_LAST_ACTIVE],
        lastDoubleLogicalDate = prefs[Keys.STREAK_LAST_DOUBLE],
        activeHistoryDates = decodeStringSet(prefs[Keys.STREAK_ACTIVE_HISTORY_JSON]),
        doubleHistoryDates = decodeStringSet(prefs[Keys.STREAK_DOUBLE_HISTORY_JSON])
    )

    private fun readRawProgress(prefs: Preferences): RawProgressSlice = RawProgressSlice(
        logicalDate = prefs[Keys.PROGRESS_LOGICAL_DATE],
        morningJson = prefs[Keys.PROGRESS_MORNING_MAP],
        eveningJson = prefs[Keys.PROGRESS_EVENING_MAP],
        morningDone = prefs[Keys.PROGRESS_MORNING_DONE] ?: false,
        eveningDone = prefs[Keys.PROGRESS_EVENING_DONE] ?: false,
        morningStreak = prefs[Keys.PROGRESS_MORNING_STREAK] ?: false,
        eveningStreak = prefs[Keys.PROGRESS_EVENING_STREAK] ?: false
    )

    private fun decodeProgressSlice(slice: RawProgressSlice, today: String): DailySessionProgress =
        if (slice.logicalDate != today) {
            DailySessionProgress(logicalDate = today)
        } else {
            DailySessionProgress(
                logicalDate = today,
                morningRemaining = decodeIntMap(slice.morningJson),
                eveningRemaining = decodeIntMap(slice.eveningJson),
                morningCompleted = slice.morningDone,
                eveningCompleted = slice.eveningDone,
                morningCountedForStreak = slice.morningStreak,
                eveningCountedForStreak = slice.eveningStreak
            )
        }

    /**
     * Single DataStore subscription that only re-parses JSON strings whose raw value changed,
     * avoiding 5 separate collectors and redundant JSON decoding on every write.
     */
    val allDataFlow: Flow<PersistedSnapshot> = flow {
        var lastRawProgress: RawProgressSlice? = null
        var lastProgressDate: String? = null
        var cachedProgress: DailySessionProgress? = null

        var hasReminders = false
        var lastRemindersRaw: String? = null
        var cachedReminders = ReminderConfig()

        var hasTasbih = false
        var lastTasbihRaw: String? = null
        var lastTasbihDate: String? = null
        var cachedTasbih = TasbihState()

        context.adhkariDataStore.data.collect { prefs ->
            val today = DailyResetCalculator.logicalDateFor()
            val settings = readSettings(prefs)
            val streak = readStreak(prefs)

            val rawProgress = readRawProgress(prefs)
            val progress = if (cachedProgress != null && rawProgress == lastRawProgress && lastProgressDate == today) {
                cachedProgress!!
            } else {
                decodeProgressSlice(rawProgress, today).also {
                    lastRawProgress = rawProgress
                    lastProgressDate = today
                    cachedProgress = it
                }
            }

            val remindersRaw = prefs[Keys.REMINDERS_JSON]
            val reminders = if (hasReminders && remindersRaw == lastRemindersRaw) {
                cachedReminders
            } else {
                decodeReminderConfig(remindersRaw).also {
                    hasReminders = true
                    lastRemindersRaw = remindersRaw
                    cachedReminders = it
                }
            }

            val tasbihRaw = prefs[Keys.TASBIH_JSON]
            val tasbih = if (hasTasbih && tasbihRaw == lastTasbihRaw && lastTasbihDate == today) {
                cachedTasbih
            } else {
                decodeTasbihState(tasbihRaw).also {
                    hasTasbih = true
                    lastTasbihRaw = tasbihRaw
                    lastTasbihDate = today
                    cachedTasbih = it
                }
            }

            emit(
                PersistedSnapshot(
                    settings = settings,
                    streak = streak,
                    progress = progress,
                    reminders = reminders,
                    tasbih = tasbih
                )
            )
        }
    }.distinctUntilChanged()

    val settingsFlow: Flow<AppSettings> = context.adhkariDataStore.data
        .map { readSettings(it) }
        .distinctUntilChanged()

    val streakFlow: Flow<StreakState> = context.adhkariDataStore.data
        .map { readStreak(it) }
        .distinctUntilChanged()

    val progressFlow: Flow<DailySessionProgress> = context.adhkariDataStore.data
        .map { readRawProgress(it) }
        .distinctUntilChanged()
        .map { slice -> decodeProgressSlice(slice, DailyResetCalculator.logicalDateFor()) }
        .distinctUntilChanged()

    val reminderConfigFlow: Flow<ReminderConfig> = context.adhkariDataStore.data
        .map { prefs -> prefs[Keys.REMINDERS_JSON] }
        .distinctUntilChanged()
        .map { raw -> decodeReminderConfig(raw) }
        .distinctUntilChanged()

    val tasbihFlow: Flow<TasbihState> = context.adhkariDataStore.data
        .map { prefs -> prefs[Keys.TASBIH_JSON] }
        .distinctUntilChanged()
        .map { raw -> decodeTasbihState(raw) }
        .distinctUntilChanged()

    suspend fun getReminderConfigSnapshot(): ReminderConfig = reminderConfigFlow.first()

    suspend fun getTasbihSnapshot(): TasbihState = tasbihFlow.first()

    suspend fun getProgressSnapshot(): DailySessionProgress = progressFlow.first()

    suspend fun getStreakSnapshot(): StreakState = streakFlow.first()

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.adhkariDataStore.edit { prefs ->
            val updated = transform(readSettings(prefs))
            writeSettings(prefs, updated)
        }
    }

    private fun writeSettings(prefs: MutablePreferences, updated: AppSettings) {
        prefs[Keys.FONT_CHOICE] = updated.fontChoice.id
        prefs[Keys.FONT_SIZE_SP] = updated.fontSizeSp
        prefs[Keys.LINE_HEIGHT_MULT] = updated.lineHeightMultiplier
        prefs[Keys.SHOW_TASHKEEL] = updated.showTashkeel
        prefs[Keys.VERSE_NUMBER_STYLE] = updated.verseNumberStyle.id
        prefs[Keys.SHOW_REFERENCES] = updated.showReferences
        prefs[Keys.TAP_ANYWHERE] = updated.tapAnywhereToCount
        prefs[Keys.AUTO_ADVANCE] = updated.autoAdvanceOnComplete
        prefs[Keys.HAPTIC_ON_TAP] = updated.hapticOnTap
        prefs[Keys.COMPLETION_CHIME] = updated.completionChime
        prefs[Keys.STREAK_RULE] = updated.streakRule.id
        prefs[Keys.THEME_CHOICE] = updated.themeChoice.id
        prefs[Keys.PREFERRED_VIEW_MODE] = updated.preferredViewMode.id
        prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
    }

    suspend fun saveProgress(progress: DailySessionProgress) {
        context.adhkariDataStore.edit { prefs ->
            prefs[Keys.PROGRESS_LOGICAL_DATE] = progress.logicalDate
            prefs[Keys.PROGRESS_MORNING_MAP] = encodeIntMap(progress.morningRemaining)
            prefs[Keys.PROGRESS_EVENING_MAP] = encodeIntMap(progress.eveningRemaining)
            prefs[Keys.PROGRESS_MORNING_DONE] = progress.morningCompleted
            prefs[Keys.PROGRESS_EVENING_DONE] = progress.eveningCompleted
            prefs[Keys.PROGRESS_MORNING_STREAK] = progress.morningCountedForStreak
            prefs[Keys.PROGRESS_EVENING_STREAK] = progress.eveningCountedForStreak
        }
    }

    suspend fun saveStreak(streak: StreakState) {
        context.adhkariDataStore.edit { prefs ->
            writeStreak(prefs, streak)
        }
    }

    private fun writeStreak(prefs: MutablePreferences, streak: StreakState) {
        prefs[Keys.STREAK_CURRENT] = streak.currentStreak
        prefs[Keys.STREAK_BEST] = streak.bestStreak
        if (streak.lastActiveLogicalDate != null) {
            prefs[Keys.STREAK_LAST_ACTIVE] = streak.lastActiveLogicalDate
        } else {
            prefs.remove(Keys.STREAK_LAST_ACTIVE)
        }
        if (streak.lastDoubleLogicalDate != null) {
            prefs[Keys.STREAK_LAST_DOUBLE] = streak.lastDoubleLogicalDate
        } else {
            prefs.remove(Keys.STREAK_LAST_DOUBLE)
        }
        prefs[Keys.STREAK_ACTIVE_HISTORY_JSON] = encodeStringSet(streak.activeHistoryDates)
        prefs[Keys.STREAK_DOUBLE_HISTORY_JSON] = encodeStringSet(streak.doubleHistoryDates)
    }

    suspend fun getStreakRevertSnapshot(): StreakRevertSnapshot? =
        decodeStreakRevert(context.adhkariDataStore.data.first()[Keys.STREAK_REVERT_JSON])

    suspend fun saveStreakRevertSnapshot(snapshot: StreakRevertSnapshot?) {
        context.adhkariDataStore.edit { prefs ->
            if (snapshot == null) {
                prefs.remove(Keys.STREAK_REVERT_JSON)
            } else {
                prefs[Keys.STREAK_REVERT_JSON] = encodeStreakRevert(snapshot)
            }
        }
    }

    private fun encodeStringSet(items: Set<String>): String {
        val arr = JSONArray()
        items.sortedDescending().forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeStringSet(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(json)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun encodeStreakRevert(snapshot: StreakRevertSnapshot): String {
        val prev = snapshot.previousStreak
        return JSONObject().apply {
            put("todayLogicalDate", snapshot.todayLogicalDate)
            put("sourceKey", snapshot.sourceKey)
            put("currentStreak", prev.currentStreak)
            put("bestStreak", prev.bestStreak)
            prev.lastActiveLogicalDate?.let { put("lastActiveLogicalDate", it) }
            prev.lastDoubleLogicalDate?.let { put("lastDoubleLogicalDate", it) }
            put("activeHistoryDates", JSONArray(prev.activeHistoryDates.sortedDescending()))
            put("doubleHistoryDates", JSONArray(prev.doubleHistoryDates.sortedDescending()))
        }.toString()
    }

    private fun decodeStreakRevert(json: String?): StreakRevertSnapshot? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            val today = obj.optString("todayLogicalDate")
            val sourceKey = obj.optString("sourceKey")
            if (today.isBlank() || sourceKey.isBlank()) return null
            val activeArr = obj.optJSONArray("activeHistoryDates")
            val doubleArr = obj.optJSONArray("doubleHistoryDates")
            StreakRevertSnapshot(
                todayLogicalDate = today,
                sourceKey = sourceKey,
                previousStreak = StreakState(
                    currentStreak = obj.optInt("currentStreak", 0),
                    bestStreak = obj.optInt("bestStreak", 0),
                    lastActiveLogicalDate = obj.optString("lastActiveLogicalDate").ifBlank { null },
                    lastDoubleLogicalDate = obj.optString("lastDoubleLogicalDate").ifBlank { null },
                    activeHistoryDates = decodeStringSet(activeArr?.toString()),
                    doubleHistoryDates = decodeStringSet(doubleArr?.toString())
                )
            )
        }.getOrNull()
    }

    suspend fun saveReminderConfig(config: ReminderConfig) {
        context.adhkariDataStore.edit { prefs ->
            prefs[Keys.REMINDERS_JSON] = encodeReminderConfig(config)
        }
    }

    suspend fun updateReminderConfig(transform: (ReminderConfig) -> ReminderConfig): ReminderConfig {
        lateinit var result: ReminderConfig
        context.adhkariDataStore.edit { prefs ->
            val current = decodeReminderConfig(prefs[Keys.REMINDERS_JSON])
            result = transform(current)
            prefs[Keys.REMINDERS_JSON] = encodeReminderConfig(result)
        }
        return result
    }

    suspend fun saveTasbihState(state: TasbihState) {
        context.adhkariDataStore.edit { prefs ->
            prefs[Keys.TASBIH_JSON] = encodeTasbihState(state)
        }
    }

    suspend fun updateTasbihState(transform: (TasbihState) -> TasbihState): TasbihState {
        lateinit var result: TasbihState
        context.adhkariDataStore.edit { prefs ->
            val current = decodeTasbihState(prefs[Keys.TASBIH_JSON])
            result = transform(current)
            prefs[Keys.TASBIH_JSON] = encodeTasbihState(result)
        }
        return result
    }

    suspend fun nextMiniDhikrIndex(listSize: Int): Int {
        if (listSize <= 0) return 0
        var chosen = 0
        context.adhkariDataStore.edit { prefs ->
            val currentDeck = decodeIntList(prefs[Keys.MINI_SHUFFLE_DECK_JSON])
            val lastIndex = prefs[Keys.MINI_LAST_INDEX]
            val step = nextMiniDeckStep(listSize, currentDeck, lastIndex)
            chosen = step.chosen
            prefs[Keys.MINI_SHUFFLE_DECK_JSON] = encodeIntList(step.remainingDeck)
            prefs[Keys.MINI_LAST_INDEX] = step.chosen
            prefs.remove(Keys.MINI_ROTATION_INDEX)
        }
        return chosen
    }

    private fun encodeIntList(items: List<Int>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeIntList(json: String?): List<Int> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getInt(i))
                }
            }
        }.getOrDefault(emptyList())
    }

    // ── Overlay popup queue (locked-screen deferral) ───────────────────────────

    suspend fun enqueueOverlayPopup(popup: QueuedOverlayPopup) {
        context.adhkariDataStore.edit { prefs ->
            val queue = decodeOverlayQueue(prefs[Keys.OVERLAY_QUEUE_JSON]).toMutableList()
            queue.add(popup)
            val now = System.currentTimeMillis()
            val trimmed = queue
                .filter { now - it.createdAtEpochMillis <= OVERLAY_QUEUE_MAX_AGE_MS }
                .takeLast(MAX_OVERLAY_QUEUE)
            prefs[Keys.OVERLAY_QUEUE_JSON] = encodeOverlayQueue(trimmed)
        }
    }

    suspend fun enqueueOverlayPopupFront(popup: QueuedOverlayPopup) {
        context.adhkariDataStore.edit { prefs ->
            val queue = decodeOverlayQueue(prefs[Keys.OVERLAY_QUEUE_JSON]).toMutableList()
            queue.add(0, popup)
            val now = System.currentTimeMillis()
            val trimmed = queue
                .filter { now - it.createdAtEpochMillis <= OVERLAY_QUEUE_MAX_AGE_MS }
                .takeLast(MAX_OVERLAY_QUEUE)
            prefs[Keys.OVERLAY_QUEUE_JSON] = encodeOverlayQueue(trimmed)
        }
    }

    suspend fun peekOverlayQueue(): List<QueuedOverlayPopup> {
        val prefs = context.adhkariDataStore.data.first()
        val raw = prefs[Keys.OVERLAY_QUEUE_JSON] ?: return emptyList()
        val now = System.currentTimeMillis()
        val decoded = decodeOverlayQueue(raw)
        val cleaned = decoded
            .filter { now - it.createdAtEpochMillis <= OVERLAY_QUEUE_MAX_AGE_MS }
            .takeLast(MAX_OVERLAY_QUEUE)
        if (cleaned.size != decoded.size) {
            context.adhkariDataStore.edit { it[Keys.OVERLAY_QUEUE_JSON] = encodeOverlayQueue(cleaned) }
        }
        return cleaned
    }

    suspend fun popNextOverlayPopup(): QueuedOverlayPopup? {
        var next: QueuedOverlayPopup? = null
        context.adhkariDataStore.edit { prefs ->
            val raw = prefs[Keys.OVERLAY_QUEUE_JSON] ?: return@edit
            val now = System.currentTimeMillis()
            val decoded = decodeOverlayQueue(raw)
            val queue = decoded
                .filter { now - it.createdAtEpochMillis <= OVERLAY_QUEUE_MAX_AGE_MS }
                .takeLast(MAX_OVERLAY_QUEUE)
                .toMutableList()
            if (queue.isEmpty()) {
                if (decoded.isNotEmpty()) {
                    prefs[Keys.OVERLAY_QUEUE_JSON] = encodeOverlayQueue(emptyList())
                }
                return@edit
            }
            next = queue.removeAt(0)
            prefs[Keys.OVERLAY_QUEUE_JSON] = encodeOverlayQueue(queue)
        }
        return next
    }

    suspend fun getOverlayDrainAtMillis(): Long {
        val prefs = context.adhkariDataStore.data.first()
        return prefs[Keys.OVERLAY_DRAIN_AT]?.toLongOrNull() ?: 0L
    }

    suspend fun setOverlayDrainAtMillis(value: Long) {
        context.adhkariDataStore.edit { prefs ->
            if (value <= 0L) prefs.remove(Keys.OVERLAY_DRAIN_AT) else prefs[Keys.OVERLAY_DRAIN_AT] = value.toString()
        }
    }

    suspend fun getOverlayRetryState(): Pair<Long, Int> {
        val prefs = context.adhkariDataStore.data.first()
        val retryAt = prefs[Keys.OVERLAY_RETRY_AT] ?: 0L
        val retryCount = prefs[Keys.OVERLAY_RETRY_COUNT] ?: 0
        return retryAt to retryCount
    }

    suspend fun setOverlayRetryState(retryAtMillis: Long, retryCount: Int) {
        context.adhkariDataStore.edit { prefs ->
            if (retryAtMillis <= 0L) {
                prefs.remove(Keys.OVERLAY_RETRY_AT)
            } else {
                prefs[Keys.OVERLAY_RETRY_AT] = retryAtMillis
            }
            if (retryCount <= 0) {
                prefs.remove(Keys.OVERLAY_RETRY_COUNT)
            } else {
                prefs[Keys.OVERLAY_RETRY_COUNT] = retryCount
            }
        }
    }

    suspend fun clearOverlayQueueAndState() {
        context.adhkariDataStore.edit { prefs ->
            prefs.remove(Keys.OVERLAY_QUEUE_JSON)
            prefs.remove(Keys.OVERLAY_DRAIN_AT)
            prefs.remove(Keys.OVERLAY_RETRY_AT)
            prefs.remove(Keys.OVERLAY_RETRY_COUNT)
        }
    }

    private fun encodeOverlayQueue(items: List<com.ns.adhkari.model.QueuedOverlayPopup>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("kind", item.kind)
                    put("createdAtEpochMillis", item.createdAtEpochMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeOverlayQueue(json: String?): List<com.ns.adhkari.model.QueuedOverlayPopup> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        com.ns.adhkari.model.QueuedOverlayPopup(
                            id = obj.optString("id"),
                            text = obj.optString("text"),
                            kind = obj.optString("kind"),
                            createdAtEpochMillis = obj.optLong("createdAtEpochMillis", 0L)
                        )
                    )
                }
            }.filter { it.id.isNotBlank() && it.text.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    suspend fun exportBackupJson(): String {
        val snapshot = allDataFlow.first()
        val settings = snapshot.settings
        val streak = snapshot.streak
        val reminders = snapshot.reminders
        val tasbih = snapshot.tasbih

        val root = JSONObject()
        root.put("backupVersion", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())

        root.put(
            "settings",
            JSONObject().apply {
                put("fontChoice", settings.fontChoice.id)
                put("fontSizeSp", settings.fontSizeSp.toDouble())
                put("lineHeightMultiplier", settings.lineHeightMultiplier.toDouble())
                put("showTashkeel", settings.showTashkeel)
                put("verseNumberStyle", settings.verseNumberStyle.id)
                put("showReferences", settings.showReferences)
                put("tapAnywhereToCount", settings.tapAnywhereToCount)
                put("autoAdvanceOnComplete", settings.autoAdvanceOnComplete)
                put("hapticOnTap", settings.hapticOnTap)
                put("completionChime", settings.completionChime)
                put("streakRule", settings.streakRule.id)
                put("themeChoice", settings.themeChoice.id)
                put("preferredViewMode", settings.preferredViewMode.id)
                put("onboardingCompleted", settings.onboardingCompleted)
            }
        )
        root.put(
            "streak",
            JSONObject().apply {
                put("currentStreak", streak.currentStreak)
                put("bestStreak", streak.bestStreak)
                streak.lastActiveLogicalDate?.let { put("lastActiveLogicalDate", it) }
                streak.lastDoubleLogicalDate?.let { put("lastDoubleLogicalDate", it) }
                put("activeHistoryDates", JSONArray(streak.activeHistoryDates.sortedDescending()))
                put("doubleHistoryDates", JSONArray(streak.doubleHistoryDates.sortedDescending()))
            }
        )
        root.put("reminders", JSONObject(encodeReminderConfig(reminders)))
        root.put("tasbih", JSONObject(encodeTasbihState(tasbih)))
        return root.toString(2)
    }

    suspend fun importBackupJson(rawJson: String): Result<Unit> = runCatching {
        require(rawJson.length <= MAX_BACKUP_CHARS) { "ملف النسخة الاحتياطية كبير جداً" }
        val root = JSONObject(rawJson)
        val hasSettings = root.has("settings")
        val hasStreak = root.has("streak")
        val hasReminders = root.has("reminders")
        val hasTasbih = root.has("tasbih")
        require(hasSettings || hasStreak || hasReminders || hasTasbih) {
            "ملف النسخة الاحتياطية غير صالح"
        }

        // Validate and parse all present sections strictly before committing any change.
        val settingsObj = if (hasSettings) root.getJSONObject("settings") else null
        val parsedStreak = if (hasStreak) {
            val st = root.getJSONObject("streak")
            val current = st.optInt("currentStreak", 0).coerceAtLeast(0)
            val best = maxOf(st.optInt("bestStreak", 0).coerceAtLeast(0), current)
            StreakState(
                currentStreak = current,
                bestStreak = best,
                lastActiveLogicalDate = st.optString("lastActiveLogicalDate").ifBlank { null },
                lastDoubleLogicalDate = st.optString("lastDoubleLogicalDate").ifBlank { null },
                activeHistoryDates = decodeStringSet(st.optJSONArray("activeHistoryDates")?.toString()),
                doubleHistoryDates = decodeStringSet(st.optJSONArray("doubleHistoryDates")?.toString())
            )
        } else null
        val parsedReminders = if (hasReminders) {
            parseReminderConfig(root.getJSONObject("reminders"))
        } else null
        val parsedTasbih = if (hasTasbih) {
            parseTasbihState(root.getJSONObject("tasbih"), DailyResetCalculator.logicalDateFor())
        } else null

        context.adhkariDataStore.edit { prefs ->
            if (settingsObj != null) {
                val current = readSettings(prefs)
                val updated = current.copy(
                    fontChoice = ArabicFontChoice.fromId(settingsObj.optString("fontChoice", current.fontChoice.id)),
                    fontSizeSp = settingsObj.optDouble("fontSizeSp", current.fontSizeSp.toDouble()).toFloat().coerceIn(16f, 34f),
                    lineHeightMultiplier = settingsObj.optDouble("lineHeightMultiplier", current.lineHeightMultiplier.toDouble()).toFloat().coerceIn(1.35f, 2.25f),
                    showTashkeel = settingsObj.optBoolean("showTashkeel", current.showTashkeel),
                    verseNumberStyle = VerseNumberStyle.fromId(settingsObj.optString("verseNumberStyle", current.verseNumberStyle.id)),
                    showReferences = settingsObj.optBoolean("showReferences", current.showReferences),
                    tapAnywhereToCount = settingsObj.optBoolean("tapAnywhereToCount", current.tapAnywhereToCount),
                    autoAdvanceOnComplete = settingsObj.optBoolean("autoAdvanceOnComplete", current.autoAdvanceOnComplete),
                    hapticOnTap = settingsObj.optBoolean("hapticOnTap", current.hapticOnTap),
                    completionChime = settingsObj.optBoolean("completionChime", current.completionChime),
                    streakRule = StreakRule.fromId(settingsObj.optString("streakRule", current.streakRule.id)),
                    themeChoice = ThemeChoice.fromId(settingsObj.optString("themeChoice", current.themeChoice.id)),
                    preferredViewMode = ReaderViewMode.fromId(settingsObj.optString("preferredViewMode", current.preferredViewMode.id)),
                    onboardingCompleted = true
                )
                writeSettings(prefs, updated)
            }
            if (parsedStreak != null) {
                writeStreak(prefs, parsedStreak)
            }
            if (parsedReminders != null) {
                prefs[Keys.REMINDERS_JSON] = encodeReminderConfig(parsedReminders)
            }
            if (parsedTasbih != null) {
                prefs[Keys.TASBIH_JSON] = encodeTasbihState(parsedTasbih)
            }
        }
    }

    private fun encodeIntMap(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeIntMap(json: String?): Map<String, Int> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.getInt(key))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeReminderConfig(config: ReminderConfig): String {
        val root = JSONObject()
        root.put("morningSlots", encodeSlots(config.morningSlots))
        root.put("eveningSlots", encodeSlots(config.eveningSlots))
        root.put("smartSameDayAutoCancel", config.smartSameDayAutoCancel)
        root.put("miniRemindersEnabled", config.miniRemindersEnabled)
        root.put("miniReminderSlots", encodeSlots(config.miniReminderSlots))
        root.put("hourlyRandomEnabled", config.hourlyRandomEnabled)
        root.put("hourlyIntervalMinutes", config.hourlyIntervalMinutes)
        root.put("hourlyStartHour", config.hourlyStartHour)
        root.put("hourlyEndHour", config.hourlyEndHour)
        root.put("overlayBubbleEnabled", config.overlayBubbleEnabled)
        val snoozeArr = JSONArray()
        config.activeSnoozes.forEach { snooze ->
            snoozeArr.put(
                JSONObject().apply {
                    put("id", snooze.id)
                    put("period", snooze.period.key)
                    put("triggerAtEpochMillis", snooze.triggerAtEpochMillis)
                }
            )
        }
        root.put("activeSnoozes", snoozeArr)
        return root.toString()
    }

    private fun decodeReminderConfig(json: String?): ReminderConfig {
        if (json.isNullOrBlank()) return ReminderConfig()
        return runCatching { parseReminderConfig(JSONObject(json)) }.getOrDefault(ReminderConfig())
    }

    private fun parseReminderConfig(root: JSONObject): ReminderConfig {
        val now = System.currentTimeMillis()
        val snoozes = buildList {
            val arr = root.optJSONArray("activeSnoozes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val triggerAt = obj.getLong("triggerAtEpochMillis")
                    if (triggerAt > now - 60_000L) {
                        add(
                            SnoozeEntry(
                                id = obj.getString("id"),
                                period = AdhkarPeriod.fromKey(obj.optString("period")),
                                triggerAtEpochMillis = triggerAt
                            )
                        )
                    }
                }
            }
        }
        val rawStart = root.optInt("hourlyStartHour", 8).coerceIn(0, 23)
        val rawEnd = root.optInt("hourlyEndHour", 22).coerceIn(1, 24)
        val (hourlyStart, hourlyEnd) = when {
            rawStart == 0 && rawEnd >= 24 -> 0 to 24
            rawEnd <= rawStart -> 8 to 22
            else -> rawStart to rawEnd
        }
        return ReminderConfig(
            morningSlots = decodeSlots(root.optJSONArray("morningSlots"))
                ?: ReminderConfig.defaultMorningSlots(),
            eveningSlots = decodeSlots(root.optJSONArray("eveningSlots"))
                ?: ReminderConfig.defaultEveningSlots(),
            smartSameDayAutoCancel = root.optBoolean("smartSameDayAutoCancel", true),
            miniRemindersEnabled = root.optBoolean("miniRemindersEnabled", true),
            miniReminderSlots = decodeSlots(root.optJSONArray("miniReminderSlots"))
                ?: ReminderConfig.defaultMiniSlots(),
            hourlyRandomEnabled = root.optBoolean("hourlyRandomEnabled", true),
            hourlyIntervalMinutes = root.optInt("hourlyIntervalMinutes", 60).coerceIn(15, 360),
            hourlyStartHour = hourlyStart,
            hourlyEndHour = hourlyEnd,
            overlayBubbleEnabled = root.optBoolean("overlayBubbleEnabled", false),
            activeSnoozes = snoozes.distinctBy { it.id }
        )
    }

    private fun encodeSlots(slots: List<ReminderSlot>): JSONArray =
        JSONArray().apply {
            slots.forEach { slot ->
                put(
                    JSONObject().apply {
                        put("id", slot.id)
                        put("hour", slot.hour)
                        put("minute", slot.minute)
                        put("enabled", slot.enabled)
                    }
                )
            }
        }

    private fun decodeSlots(arr: JSONArray?): List<ReminderSlot>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    ReminderSlot(
                        id = obj.getString("id"),
                        hour = obj.getInt("hour").coerceIn(0, 23),
                        minute = obj.getInt("minute").coerceIn(0, 59),
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
        }.distinctBy { it.id }
    }

    private fun encodeTasbihState(state: TasbihState): String {
        val root = JSONObject()
        root.put("selectedPresetId", state.selectedPresetId)
        root.put("currentCount", state.currentCount)
        root.put("completedRounds", state.completedRounds)
        root.put("todayCount", state.todayCount)
        root.put("totalAllTimeCount", state.totalAllTimeCount)
        root.put("todayLogicalDate", state.todayLogicalDate)
        root.put("hapticEnabled", state.hapticEnabled)
        val presetsArr = JSONArray()
        state.presets.forEach { preset ->
            presetsArr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("phraseAr", preset.phraseAr)
                    put("subtitleAr", preset.subtitleAr)
                    put("targetCount", preset.targetCount)
                    put("isCustom", preset.isCustom)
                    if (preset.sequenceSteps.isNotEmpty()) {
                        val stepsArr = JSONArray()
                        preset.sequenceSteps.forEach { step ->
                            stepsArr.put(
                                JSONObject().apply {
                                    put("phraseAr", step.phraseAr)
                                    put("shortLabelAr", step.shortLabelAr)
                                    put("count", step.count)
                                }
                            )
                        }
                        put("sequenceSteps", stepsArr)
                    }
                }
            )
        }
        root.put("presets", presetsArr)
        return root.toString()
    }

    private fun decodeTasbihState(json: String?): TasbihState {
        val today = DailyResetCalculator.logicalDateFor()
        if (json.isNullOrBlank()) {
            return TasbihState(todayLogicalDate = today)
        }
        return runCatching { parseTasbihState(JSONObject(json), today) }
            .getOrDefault(TasbihState(todayLogicalDate = today))
    }

    private fun parseTasbihState(root: JSONObject, today: String): TasbihState {
        val arr = root.optJSONArray("presets")
        val decodedPresets = if (arr != null && arr.length() > 0) {
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    if (id == TasbihState.POST_PRAYER_SEQUENCE_ID) {
                        add(TasbihState.postPrayerPreset())
                        continue
                    }
                    val phrase = obj.optString("phraseAr").trim()
                    if (phrase.isNotEmpty()) {
                        val stepsArr = obj.optJSONArray("sequenceSteps")
                        val steps = if (stepsArr != null) {
                            buildList {
                                for (s in 0 until stepsArr.length()) {
                                    val sObj = stepsArr.getJSONObject(s)
                                    add(
                                        TasbihStep(
                                            phraseAr = sObj.getString("phraseAr"),
                                            shortLabelAr = sObj.optString("shortLabelAr", ""),
                                            count = sObj.getInt("count").coerceAtLeast(1)
                                        )
                                    )
                                }
                            }
                        } else emptyList()
                        add(
                            TasbihPreset(
                                id = id,
                                phraseAr = phrase,
                                subtitleAr = obj.optString("subtitleAr", ""),
                                targetCount = obj.optInt("targetCount", 33).coerceIn(0, 100_000),
                                isCustom = obj.optBoolean("isCustom", false),
                                sequenceSteps = steps
                            )
                        )
                    }
                }
            }
        } else {
            TasbihState.defaultPresets()
        }.let { list ->
            val unique = list.distinctBy { it.id }
            if (unique.any { it.id == TasbihState.POST_PRAYER_SEQUENCE_ID }) {
                unique
            } else {
                listOf(TasbihState.postPrayerPreset()) + unique
            }
        }

        val storedDate = root.optString("todayLogicalDate", "")
        val selectedId = root.optString("selectedPresetId", decodedPresets.first().id)
        val resolvedSelected = if (decodedPresets.any { it.id == selectedId }) selectedId else decodedPresets.first().id

        val rawState = TasbihState(
            presets = decodedPresets,
            selectedPresetId = resolvedSelected,
            currentCount = root.optInt("currentCount", 0).coerceAtLeast(0),
            completedRounds = root.optInt("completedRounds", 0).coerceAtLeast(0),
            todayCount = root.optInt("todayCount", 0).coerceAtLeast(0),
            totalAllTimeCount = root.optLong("totalAllTimeCount", 0L).coerceAtLeast(0L),
            todayLogicalDate = storedDate,
            hapticEnabled = root.optBoolean("hapticEnabled", true)
        )
        return TasbihEngine.normalizeForToday(rawState, today)
    }
}
