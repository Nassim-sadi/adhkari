package com.ns.adhkari.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.QueuedOverlayPopup
import com.ns.adhkari.widget.AdhkariWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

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
                        AdhkariWidget.refreshIfLogicalDayChanged(appContext, todayLogical)
                    }
                    AdhkariNotifications.KIND_SNOOZE -> {
                        val period = AdhkarPeriod.fromKey(periodKey)
                        val alreadyDoneToday = progress.logicalDate == todayLogical &&
                            if (period == AdhkarPeriod.MORNING) progress.morningCompleted else progress.eveningCompleted

                        if (!(config.smartSameDayAutoCancel && alreadyDoneToday)) {
                            AdhkariNotifications.showSessionNotification(appContext, period)
                        }
                        storage.updateReminderConfig { current ->
                            current.copy(activeSnoozes = current.activeSnoozes.filterNot { it.id == slotId })
                        }
                        AdhkariWidget.refreshIfLogicalDayChanged(appContext, todayLogical)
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
                                val nextIdx = storage.nextMiniDhikrIndex(miniList.size)
                                val verseStyle = storage.getSettingsSnapshot().verseNumberStyle
                                val chosen = verseStyle.formatVerseMarkers(miniList[nextIdx])
                                val popup = QueuedOverlayPopup(
                                    id = UUID.randomUUID().toString(),
                                    text = chosen,
                                    kind = kind,
                                    createdAtEpochMillis = System.currentTimeMillis()
                                )
                                val handledAsOverlay = OverlayPopupQueueManager.handleIncomingPopup(appContext, popup)
                                if (!handledAsOverlay) {
                                    AdhkariNotifications.showMiniDhikrNotification(appContext, chosen)
                                }
                            }
                        }
                        NotificationScheduler.syncAllAlarms(
                            context = appContext,
                            config = config,
                            progress = progress,
                            forceRescheduleHourly = kind == AdhkariNotifications.KIND_HOURLY_RANDOM
                        )
                        AdhkariWidget.refreshIfLogicalDayChanged(appContext, todayLogical)
                    }
                    AdhkariNotifications.KIND_OVERLAY_DRAIN -> {
                        OverlayPopupQueueManager.drainIfReady(appContext)
                    }
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Failed handling reminder alarm kind=$kind", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReminderAlarmReceiver"
    }
}
