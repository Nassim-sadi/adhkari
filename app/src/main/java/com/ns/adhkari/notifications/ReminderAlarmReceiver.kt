package com.ns.adhkari.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.model.AdhkarPeriod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val kind = intent.getStringExtra(AdhkariNotifications.EXTRA_KIND) ?: return pendingResult.finish()
        val periodKey = intent.getStringExtra(AdhkariNotifications.EXTRA_PERIOD)
        val slotId = intent.getStringExtra(AdhkariNotifications.EXTRA_SLOT_ID)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val storage = LocalStorageService(appContext)
                val config = storage.getReminderConfigSnapshot()
                val progress = storage.getProgressSnapshot()
                val todayLogical = DailyResetCalculator.logicalDateFor()

                when (kind) {
                    AdhkariNotifications.KIND_SESSION -> {
                        val period = AdhkarPeriod.fromKey(periodKey)
                        val alreadyDoneToday = progress.logicalDate == todayLogical &&
                            if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted

                        if (!(config.smartSameDayAutoCancel && alreadyDoneToday)) {
                            AdhkariNotifications.showSessionNotification(appContext, period)
                        }
                        // Reschedule all daily slots for the next occurrence
                        NotificationScheduler.syncAllAlarms(appContext, config, progress)
                    }
                    AdhkariNotifications.KIND_SNOOZE -> {
                        val period = AdhkarPeriod.fromKey(periodKey)
                        val alreadyDoneToday = progress.logicalDate == todayLogical &&
                            if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted

                        if (!(config.smartSameDayAutoCancel && alreadyDoneToday)) {
                            AdhkariNotifications.showSessionNotification(appContext, period)
                        }
                        val remainingSnoozes = config.activeSnoozes.filterNot { it.id == slotId }
                        storage.saveReminderConfig(config.copy(activeSnoozes = remainingSnoozes))
                    }
                    AdhkariNotifications.KIND_MINI,
                    AdhkariNotifications.KIND_HOURLY_RANDOM -> {
                        val shouldFire = if (kind == AdhkariNotifications.KIND_HOURLY_RANDOM) {
                            config.hourlyRandomEnabled
                        } else {
                            config.miniRemindersEnabled
                        }
                        if (shouldFire) {
                            val miniList = AdhkarRepository(appContext).getMiniAdhkar()
                            if (miniList.isNotEmpty()) {
                                val prevIdx = storage.nextMiniDhikrIndex(miniList.size)
                                val randomPool = miniList.indices.filter { it != prevIdx }.ifEmpty { miniList.indices.toList() }
                                val chosen = miniList[randomPool.random()]
                                val settings = storage.getSettingsSnapshot()
                                val shownOverlay = config.overlayBubbleEnabled &&
                                    OverlayBubbleManager.showBubble(appContext, chosen, settings.fontChoice)
                                if (!shownOverlay) {
                                    AdhkariNotifications.showMiniDhikrNotification(appContext, chosen)
                                }
                            }
                        }
                        NotificationScheduler.syncAllAlarms(appContext, config, progress)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
