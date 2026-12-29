package com.ns.adhkari.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ns.adhkari.MainActivity
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.logic.SessionTracker
import com.ns.adhkari.logic.StreakEngine
import com.ns.adhkari.logic.TasbihEngine
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.StreakState
import com.ns.adhkari.notifications.AdhkariNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AdhkariWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AdhkariWidget()
}

class IncrementTasbihWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        val today = DailyResetCalculator.logicalDateFor()
        var completedRoundNow = false
        storage.updateTasbihState { current ->
            val outcome = TasbihEngine.onTap(current, today)
            completedRoundNow = outcome.completedRoundNow
            outcome.updatedState
        }
        if (completedRoundNow) {
            val rule = storage.getSettingsSnapshot().streakRule
            val streak = storage.getStreakSnapshot()
            val updatedStreak = StreakEngine.onAnyDhikrCompleted(streak, rule, today)
            if (updatedStreak != null) {
                storage.saveStreak(updatedStreak)
            }
            storage.saveStreakRevertSnapshot(null)
        }
        AdhkariWidget.refreshNowIfInstalled(appContext)
    }
}

class AdhkariWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        val repo = AdhkarRepository(appContext)

        val today = DailyResetCalculator.logicalDateFor()
        recordRenderedLogicalDate(appContext, today)
        val progress = storage.getProgressSnapshot()
        val streak = storage.getStreakSnapshot()
        val tasbih = TasbihEngine.normalizeForToday(storage.getTasbihSnapshot(), today)

        val morningItems = repo.getItemsForPeriod(AdhkarPeriod.MORNING)
        val eveningItems = repo.getItemsForPeriod(AdhkarPeriod.EVENING)

        val morningDone = progress.logicalDate == today && progress.morningCompleted
        val eveningDone = progress.logicalDate == today && progress.eveningCompleted
        val morningFraction = SessionTracker.progressFraction(
            morningItems,
            if (progress.logicalDate == today) progress.morningRemaining else emptyMap(),
            morningDone
        )
        val eveningFraction = SessionTracker.progressFraction(
            eveningItems,
            if (progress.logicalDate == today) progress.eveningRemaining else emptyMap(),
            eveningDone
        )
        val effectiveStreak = StreakEngine.effectiveStreakCount(streak, today)
        val isDoubleToday = (morningDone && eveningDone) || streak.lastDoubleLogicalDate == today
        val activePreset = tasbih.activePreset

        provideContent {
            GlanceTheme {
                AdhkariWidgetContent(
                    context = appContext,
                    effectiveStreak = effectiveStreak,
                    isDoubleToday = isDoubleToday,
                    morningDone = morningDone,
                    eveningDone = eveningDone,
                    morningPercent = (morningFraction * 100).toInt(),
                    eveningPercent = (eveningFraction * 100).toInt(),
                    tasbihToday = tasbih.todayCount,
                    tasbihCurrent = tasbih.currentCount,
                    tasbihTarget = activePreset.targetCount
                )
            }
        }
    }

    @Composable
    private fun AdhkariWidgetContent(
        context: Context,
        effectiveStreak: Int,
        isDoubleToday: Boolean,
        morningDone: Boolean,
        eveningDone: Boolean,
        morningPercent: Int,
        eveningPercent: Int,
        tasbihToday: Int,
        tasbihCurrent: Int,
        tasbihTarget: Int
    ) {
        val bgColor = ColorProvider(day = Color(0xFFFAF6EE), night = Color(0xFF0D1514))
        val cardColor = ColorProvider(day = Color(0xFFFFFDF8), night = Color(0xFF15211F))
        val primaryColor = ColorProvider(day = Color(0xFF0E4D45), night = Color(0xFF5EEAD4))
        val onPrimaryColor = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF042923))
        val textColor = ColorProvider(day = Color(0xFF1A1D1B), night = Color(0xFFF3EFE6))
        val mutedTextColor = ColorProvider(day = Color(0xFF5A625C), night = Color(0xFF9FB0AA))
        val doneBg = ColorProvider(day = Color(0xFFDCFCE7), night = Color(0xFF0F3B20))
        val doneText = ColorProvider(day = Color(0xFF16A34A), night = Color(0xFF4ADE80))
        val goldBg = ColorProvider(day = Color(0xFFFFE8C2), night = Color(0xFF473108))
        val goldText = ColorProvider(day = Color(0xFF78350F), night = Color(0xFFFDE68A))

        val doubleGoldBg = ColorProvider(day = Color(0xFFFDE68A), night = Color(0xFF713F12))
        val doubleGoldText = ColorProvider(day = Color(0xFF78350F), night = Color(0xFFFEF08A))

        val morningIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AdhkariNotifications.EXTRA_PERIOD, AdhkarPeriod.MORNING.key)
        }
        val eveningIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AdhkariNotifications.EXTRA_PERIOD, AdhkarPeriod.EVENING.key)
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bgColor)
                .cornerRadius(20.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Header: App Name & Streak (+ Double Flame pill)
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "أذكاري",
                    style = TextStyle(
                        color = primaryColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                if (isDoubleToday) {
                    Box(
                        modifier = GlanceModifier
                            .background(doubleGoldBg)
                            .cornerRadius(12.dp)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "✦ مضاعفة",
                            style = TextStyle(
                                color = doubleGoldText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(4.dp))
                }
                Box(
                    modifier = GlanceModifier
                        .background(if (isDoubleToday) doubleGoldBg else goldBg)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = StreakState.formatDaysAr(effectiveStreak),
                        style = TextStyle(
                            color = if (isDoubleToday) doubleGoldText else goldText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Morning & Evening Quick Launch Pills
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(if (morningDone) doneBg else cardColor)
                        .cornerRadius(14.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .clickable(actionStartActivity(morningIntent))
                ) {
                    Column {
                        Text(
                            text = "الصباح",
                            style = TextStyle(
                                color = if (morningDone) doneText else textColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (morningDone) "مكتملة ✓" else "$morningPercent%",
                            style = TextStyle(
                                color = if (morningDone) doneText else mutedTextColor,
                                fontSize = 11.sp
                            )
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(if (eveningDone) doneBg else cardColor)
                        .cornerRadius(14.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .clickable(actionStartActivity(eveningIntent))
                ) {
                    Column {
                        Text(
                            text = "المساء",
                            style = TextStyle(
                                color = if (eveningDone) doneText else textColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (eveningDone) "مكتملة ✓" else "$eveningPercent%",
                            style = TextStyle(
                                color = if (eveningDone) doneText else mutedTextColor,
                                fontSize = 11.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Quick Tasbih Counter Row
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(cardColor)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "المسبحة: $tasbihCurrent" + if (tasbihTarget > 0) "/$tasbihTarget" else "",
                        style = TextStyle(
                            color = textColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "اليوم: $tasbihToday",
                        style = TextStyle(
                            color = mutedTextColor,
                            fontSize = 10.sp
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                Button(
                    text = "+1 تسبيحة",
                    onClick = actionRunCallback<IncrementTasbihWidgetAction>(),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = primaryColor,
                        contentColor = onPrimaryColor
                    )
                )
            }
        }
    }

    companion object {
        private const val PREFS_ALARM_STATE = "adhkari_alarm_state"
        private const val KEY_WIDGET_LOGICAL_DATE = "widget_logical_date"
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile
        private var pendingUpdateJob: Job? = null

        fun requestUpdate(context: Context, immediate: Boolean = false) {
            val appContext = context.applicationContext
            pendingUpdateJob?.cancel()
            pendingUpdateJob = widgetScope.launch {
                if (!immediate) {
                    delay(600)
                }
                refreshNowIfInstalled(appContext)
            }
        }

        suspend fun refreshNowIfInstalled(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                val ids = GlanceAppWidgetManager(appContext).getGlanceIds(AdhkariWidget::class.java)
                if (ids.isNotEmpty()) {
                    AdhkariWidget().updateAll(appContext)
                }
            }
        }

        suspend fun refreshIfLogicalDayChanged(context: Context, todayLogical: String) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_ALARM_STATE, Context.MODE_PRIVATE)
            if (prefs.getString(KEY_WIDGET_LOGICAL_DATE, null) == todayLogical) return
            refreshNowIfInstalled(appContext)
        }

        private fun recordRenderedLogicalDate(context: Context, todayLogical: String) {
            val prefs = context.getSharedPreferences(PREFS_ALARM_STATE, Context.MODE_PRIVATE)
            if (prefs.getString(KEY_WIDGET_LOGICAL_DATE, null) != todayLogical) {
                prefs.edit().putString(KEY_WIDGET_LOGICAL_DATE, todayLogical).apply()
            }
        }
    }
}
