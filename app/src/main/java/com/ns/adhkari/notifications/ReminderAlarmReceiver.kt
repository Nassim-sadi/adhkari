package com.ns.adhkari.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.QueuedOverlayPopup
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
                                val nextIdx = storage.nextMiniDhikrIndex(miniList.size)
                                val chosen = miniList[nextIdx]
                                val settings = storage.getSettingsSnapshot()
                                if (config.overlayBubbleEnabled && PermissionHealthHelper.canDrawOverlays(appContext)) {
                                    val popup = QueuedOverlayPopup(
                                        id = UUID.randomUUID().toString(),
                                        text = chosen,
                                        kind = kind,
                                        createdAtEpochMillis = System.currentTimeMillis()
                                    )
                                    val now = System.currentTimeMillis()
                                    val drainAt = storage.getOverlayDrainAtMillis()
                                    val hasQueued = storage.peekOverlayQueue().isNotEmpty()
                                    val locked = OverlayPopupQueueManager.isDeviceLockedOrNotInteractive(appContext)
                                    val canShowNow = !locked && (!hasQueued || drainAt <= 0L) && drainAt <= now
                                    if (canShowNow) {
                                        val shown = OverlayBubbleManager.showBubble(appContext, chosen, settings.fontChoice)
                                        if (shown) {
                                            val nextDrain = System.currentTimeMillis() + LocalStorageService.OVERLAY_DRAIN_DELAY_MS
                                            storage.setOverlayDrainAtMillis(nextDrain)
                                            if (storage.peekOverlayQueue().isNotEmpty()) {
                                                OverlayPopupQueueManager.scheduleDrainAlarm(appContext, nextDrain)
                                            }
                                        } else {
                                            storage.enqueueOverlayPopup(popup)
                                        }
                                    } else {
                                        storage.enqueueOverlayPopup(popup)
                                        if (!locked) {
                                            // Device unlocked but we're spacing/queue exists: schedule drain if needed.
                                            val target = if (drainAt > now) drainAt else now
                                            storage.setOverlayDrainAtMillis(target)
                                            OverlayPopupQueueManager.scheduleDrainAlarm(appContext, target)
                                        }
                                        // If locked, UnlockReceiver/MainActivity will drain immediately on unlock.
                                    }
                                } else {
                                    AdhkariNotifications.showMiniDhikrNotification(appContext, chosen)
                                }
                            }
                        }
                        NotificationScheduler.syncAllAlarms(appContext, config, progress)
                    }
                    AdhkariNotifications.KIND_OVERLAY_DRAIN -> {
                        OverlayPopupQueueManager.drainIfReady(appContext, forceShowNext = false)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
