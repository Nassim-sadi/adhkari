package com.ns.adhkari.logic

import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.CompanionMood
import com.ns.adhkari.model.CompanionStatus
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.DayActivity
import com.ns.adhkari.model.DayActivityLevel
import com.ns.adhkari.model.StreakRevertSnapshot
import com.ns.adhkari.model.StreakRule
import com.ns.adhkari.model.StreakState
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

/**
 * Pure domain state machine for streak calculation, 7-day progressive companion mood,
 * double-count protection, history/milestones, single-dhikr undo revert, and instant recovery.
 */
object StreakEngine {

    val MILESTONES = listOf(7, 30, 100)
    private const val MAX_HISTORY_DATES = 400

    private fun recordDate(existing: Set<String>, date: String): Set<String> {
        if (date in existing && existing.size <= MAX_HISTORY_DATES) return existing
        val updated = (existing + date).sortedDescending().take(MAX_HISTORY_DATES).toSet()
        return updated
    }

    fun earnedMilestones(bestStreak: Int): List<Int> = MILESTONES.filter { bestStreak >= it }

    fun nextMilestone(currentStreak: Int): Int? = MILESTONES.firstOrNull { currentStreak < it }

    fun lastSevenDays(
        streakState: StreakState,
        todayProgress: DailySessionProgress,
        todayLogicalDate: String
    ): List<DayActivity> {
        val inferredActive = if (
            streakState.activeHistoryDates.isEmpty() &&
            streakState.lastActiveLogicalDate != null &&
            streakState.currentStreak > 0
        ) {
            val backfillCount = streakState.currentStreak.coerceAtMost(7)
            (0 until backfillCount).map { daysBack ->
                DailyResetCalculator.previousLogicalDate(streakState.lastActiveLogicalDate, daysBack)
            }.toSet()
        } else {
            emptySet()
        }

        val activeDates = streakState.activeHistoryDates + inferredActive
        val doubleDates = streakState.doubleHistoryDates
        val bothDoneToday = todayProgress.logicalDate == todayLogicalDate &&
            todayProgress.morningCompleted && todayProgress.eveningCompleted

        return (6 downTo 0).map { daysBack ->
            val date = DailyResetCalculator.previousLogicalDate(todayLogicalDate, daysBack)
            val isToday = daysBack == 0
            val isDouble = date in doubleDates ||
                streakState.lastDoubleLogicalDate == date ||
                (isToday && bothDoneToday)
            val isActive = isDouble ||
                date in activeDates ||
                streakState.lastActiveLogicalDate == date
            val level = when {
                isDouble -> DayActivityLevel.DOUBLE
                isActive -> DayActivityLevel.ACTIVE
                else -> DayActivityLevel.NONE
            }
            DayActivity(
                logicalDate = date,
                labelAr = shortArabicWeekday(date),
                level = level,
                isToday = isToday
            )
        }
    }

    private fun shortArabicWeekday(logicalDate: String): String {
        val parts = logicalDate.split("-")
        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(
                parts.getOrNull(0)?.toIntOrNull() ?: 2026,
                (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1,
                parts.getOrNull(2)?.toIntOrNull() ?: 1,
                12, 0, 0
            )
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> "س"
            Calendar.SUNDAY -> "ح"
            Calendar.MONDAY -> "ن"
            Calendar.TUESDAY -> "ث"
            Calendar.WEDNESDAY -> "ر"
            Calendar.THURSDAY -> "خ"
            Calendar.FRIDAY -> "ج"
            else -> "•"
        }
    }

    fun canRevertSingleDhikr(
        snapshot: StreakRevertSnapshot?,
        sourceKey: String,
        todayLogicalDate: String,
        progress: DailySessionProgress,
        anyOtherItemDone: Boolean
    ): Boolean {
        if (snapshot == null) return false
        if (snapshot.todayLogicalDate != todayLogicalDate) return false
        if (snapshot.sourceKey != sourceKey) return false
        if (progress.logicalDate == todayLogicalDate && (progress.morningCompleted || progress.eveningCompleted)) {
            return false
        }
        return !anyOtherItemDone
    }

    fun evaluateCompanion(
        streakState: StreakState,
        todayProgress: DailySessionProgress,
        rule: StreakRule,
        todayLogicalDate: String
    ): CompanionStatus {
        val bothDoneToday = todayProgress.morningCompleted && todayProgress.eveningCompleted
        val anyDoneToday = todayProgress.morningCompleted || todayProgress.eveningCompleted

        val activeToday = when (rule) {
            StreakRule.ONE_DHIKR, StreakRule.ONE_SESSION -> anyDoneToday || streakState.lastActiveLogicalDate == todayLogicalDate
            StreakRule.BOTH_SESSIONS -> bothDoneToday || streakState.lastActiveLogicalDate == todayLogicalDate
        }

        if (activeToday) {
            return if (bothDoneToday || streakState.lastDoubleLogicalDate == todayLogicalDate) {
                CompanionStatus(
                    mood = CompanionMood.SUPER_FLAME,
                    daysMissed = 0,
                    isDoubleActiveToday = true,
                    headlineAr = "ما شاء الله! الشعلة المضاعفة مشتعلة",
                    subtitleAr = "أتممت أذكار الصباح والمساء اليوم، بارك الله في يومك.",
                    canStartQuickRecovery = false
                )
            } else {
                CompanionStatus(
                    mood = CompanionMood.HAPPY_FLAME,
                    daysMissed = 0,
                    isDoubleActiveToday = false,
                    headlineAr = "شعلتك متقدة اليوم",
                    subtitleAr = if (rule == StreakRule.BOTH_SESSIONS && !bothDoneToday) {
                        "أكملت جلسة واحدة، وبقيت الجلسة الثانية لإتمام اليوم."
                    } else if (!anyDoneToday) {
                        "واصل القراءة — أكمل الصباح والمساء معاً لإشعال الشعلة المضاعفة."
                    } else {
                        "حافظت على وردك اليوم، وأكمل الجلسة الثانية للشعلة المضاعفة."
                    },
                    canStartQuickRecovery = false
                )
            }
        }

        val lastActive = streakState.lastActiveLogicalDate
        if (lastActive == null) {
            return CompanionStatus(
                mood = CompanionMood.GRACE_EMBER,
                daysMissed = 0,
                isDoubleActiveToday = false,
                headlineAr = "ابدأ شعلتك الأولى اليوم",
                subtitleAr = "اقرأ أذكار الصباح أو المساء لإشعال سلسلة ذكرك.",
                canStartQuickRecovery = false
            )
        }

        val gapDays = DailyResetCalculator.daysBetween(lastActive, todayLogicalDate).coerceAtLeast(0)
        // gapDays == 1 means yesterday was active, so 0 full calendar days have been missed yet.
        val daysMissed = (gapDays - 1).coerceAtLeast(0)

        return when {
            daysMissed == 0 -> {
                if (rule == StreakRule.BOTH_SESSIONS && anyDoneToday) {
                    CompanionStatus(
                        mood = CompanionMood.HAPPY_FLAME,
                        daysMissed = 0,
                        isDoubleActiveToday = false,
                        headlineAr = "نصف الطريق اليوم",
                        subtitleAr = "أكملت جلسة واحدة، أتمّ الجلسة الثانية لحفظ السلسلة.",
                        canStartQuickRecovery = false
                    )
                } else {
                    CompanionStatus(
                        mood = CompanionMood.HAPPY_FLAME,
                        daysMissed = 0,
                        isDoubleActiveToday = false,
                        headlineAr = "يوم جديد بانتظار ذكرك",
                        subtitleAr = "سلسلتك متصلة من الأمس — أشعلها اليوم بوردك.",
                        canStartQuickRecovery = false
                    )
                }
            }
            daysMissed == 1 -> CompanionStatus(
                mood = CompanionMood.GRACE_EMBER,
                daysMissed = 1,
                isDoubleActiveToday = false,
                headlineAr = "جمرة خافتة — يوم سماح",
                subtitleAr = "فاتك يوم واحد؛ أكمل ورداً الآن لتشتعل من جديد!",
                canStartQuickRecovery = false
            )
            daysMissed in 2..3 -> CompanionStatus(
                mood = CompanionMood.SAD_SMOKE,
                daysMissed = daysMissed,
                isDoubleActiveToday = false,
                headlineAr = "الدخان يتصاعد منذ $daysMissed أيام",
                subtitleAr = "رفيقك مشتاق لذكرك؛ جلسة واحدة تعيد الابتسامة فوراً.",
                canStartQuickRecovery = false
            )
            daysMissed in 4..5 -> CompanionStatus(
                mood = CompanionMood.TEARY_ASH,
                daysMissed = daysMissed,
                isDoubleActiveToday = false,
                headlineAr = "رماد خافت منذ $daysMissed أيام",
                subtitleAr = "لا تيأس — ذكر واحد صادق يحيي الشعلة من جديد.",
                canStartQuickRecovery = false
            )
            else -> CompanionStatus(
                mood = CompanionMood.CRYING_COLD,
                daysMissed = daysMissed,
                isDoubleActiveToday = false,
                headlineAr = "الشعلة منطفئة منذ $daysMissed أيام",
                subtitleAr = "اضغط لبدء وضع الاستعادة السريع (3 أذكار فقط) لإحياء الشغف.",
                canStartQuickRecovery = true
            )
        }
    }

    /**
     * Effective streak visible to the user (0 if gap broke the streak).
     * Preserves the streak across yesterday (gapDays == 1) and the 1-day grace window
     * (gapDays == 2, matching [CompanionMood.GRACE_EMBER]).
     */
    fun effectiveStreakCount(
        streakState: StreakState,
        todayLogicalDate: String
    ): Int {
        val lastActive = streakState.lastActiveLogicalDate ?: return 0
        val gapDays = DailyResetCalculator.daysBetween(lastActive, todayLogicalDate)
        return if (gapDays <= 2) streakState.currentStreak else 0
    }

    data class CompletionOutcome(
        val updatedStreak: StreakState,
        val updatedProgress: DailySessionProgress,
        val streakIncremented: Boolean
    )

    fun onSessionCompleted(
        streakState: StreakState,
        progress: DailySessionProgress,
        period: AdhkarPeriod,
        rule: StreakRule,
        todayLogicalDate: String
    ): CompletionOutcome {
        val normalizedProgress = if (progress.logicalDate == todayLogicalDate) {
            progress
        } else {
            DailySessionProgress(logicalDate = todayLogicalDate)
        }

        val updatedProgress = when (period) {
            AdhkarPeriod.MORNING -> normalizedProgress.copy(morningCompleted = true)
            AdhkarPeriod.EVENING -> normalizedProgress.copy(eveningCompleted = true)
        }

        val alreadyActiveToday = streakState.lastActiveLogicalDate == todayLogicalDate
        val bothDone = updatedProgress.morningCompleted && updatedProgress.eveningCompleted

        val qualifiesForDay = when (rule) {
            StreakRule.ONE_DHIKR, StreakRule.ONE_SESSION -> updatedProgress.morningCompleted || updatedProgress.eveningCompleted
            StreakRule.BOTH_SESSIONS -> bothDone
        }

        if (!qualifiesForDay) {
            return CompletionOutcome(streakState, updatedProgress, streakIncremented = false)
        }

        val newDoubleDate = if (bothDone) todayLogicalDate else streakState.lastDoubleLogicalDate
        val nextDoubleHistory = if (bothDone) {
            recordDate(streakState.doubleHistoryDates, todayLogicalDate)
        } else {
            streakState.doubleHistoryDates
        }
        val nextActiveHistory = recordDate(streakState.activeHistoryDates, todayLogicalDate)

        if (alreadyActiveToday) {
            return CompletionOutcome(
                updatedStreak = streakState.copy(
                    lastDoubleLogicalDate = newDoubleDate,
                    activeHistoryDates = nextActiveHistory,
                    doubleHistoryDates = nextDoubleHistory
                ),
                updatedProgress = updatedProgress.copy(
                    morningCountedForStreak = updatedProgress.morningCompleted,
                    eveningCountedForStreak = updatedProgress.eveningCompleted
                ),
                streakIncremented = false
            )
        }

        val gapDays = streakState.lastActiveLogicalDate?.let {
            DailyResetCalculator.daysBetween(it, todayLogicalDate)
        }
        if (gapDays != null && gapDays < 0) {
            return CompletionOutcome(
                updatedStreak = streakState,
                updatedProgress = updatedProgress,
                streakIncremented = false
            )
        }
        val newCount = if (gapDays != null && gapDays in 1..2 && streakState.currentStreak > 0) {
            streakState.currentStreak + 1
        } else {
            1
        }

        val newStreak = StreakState(
            currentStreak = newCount,
            bestStreak = max(streakState.bestStreak, newCount),
            lastActiveLogicalDate = todayLogicalDate,
            lastDoubleLogicalDate = newDoubleDate,
            activeHistoryDates = nextActiveHistory,
            doubleHistoryDates = nextDoubleHistory
        )

        return CompletionOutcome(
            updatedStreak = newStreak,
            updatedProgress = updatedProgress.copy(
                morningCountedForStreak = updatedProgress.morningCompleted,
                eveningCountedForStreak = updatedProgress.eveningCompleted
            ),
            streakIncremented = true
        )
    }

    fun onQuickRecoveryCompleted(
        streakState: StreakState,
        todayLogicalDate: String
    ): StreakState {
        if (streakState.lastActiveLogicalDate == todayLogicalDate) {
            return streakState
        }
        val gapDays = streakState.lastActiveLogicalDate?.let {
            DailyResetCalculator.daysBetween(it, todayLogicalDate)
        }
        if (gapDays != null && gapDays <= 0) {
            return streakState
        }
        val newCount = if (gapDays != null && gapDays in 1..2 && streakState.currentStreak > 0) {
            streakState.currentStreak + 1
        } else {
            1
        }
        return streakState.copy(
            currentStreak = newCount,
            bestStreak = max(streakState.bestStreak, newCount),
            lastActiveLogicalDate = todayLogicalDate,
            activeHistoryDates = recordDate(streakState.activeHistoryDates, todayLogicalDate)
        )
    }

    /**
     * Lights today's flame when any single dhikr item is completed under [StreakRule.ONE_DHIKR].
     * Returns the updated [StreakState] if the streak incremented today, or null if no change.
     */
    fun onAnyDhikrCompleted(
        streakState: StreakState,
        rule: StreakRule,
        todayLogicalDate: String
    ): StreakState? {
        if (rule != StreakRule.ONE_DHIKR) return null
        if (streakState.lastActiveLogicalDate == todayLogicalDate) return null
        val gapDays = streakState.lastActiveLogicalDate?.let {
            DailyResetCalculator.daysBetween(it, todayLogicalDate)
        }
        if (gapDays != null && gapDays < 0) return null
        val newCount = if (gapDays != null && gapDays in 1..2 && streakState.currentStreak > 0) {
            streakState.currentStreak + 1
        } else {
            1
        }
        return streakState.copy(
            currentStreak = newCount,
            bestStreak = max(streakState.bestStreak, newCount),
            lastActiveLogicalDate = todayLogicalDate,
            activeHistoryDates = recordDate(streakState.activeHistoryDates, todayLogicalDate)
        )
    }
}
