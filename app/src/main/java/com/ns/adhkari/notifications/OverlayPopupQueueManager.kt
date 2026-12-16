package com.ns.adhkari.notifications

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.model.QueuedOverlayPopup

object OverlayPopupQueueManager {

    private const val REQ_CODE_OVERLAY_DRAIN = 4500

    fun isDeviceLockedOrNotInteractive(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val locked = km?.isKeyguardLocked ?: false
        val interactive = pm?.isInteractive ?: true
        return locked || !interactive
    }

    suspend fun enqueue(context: Context, popup: QueuedOverlayPopup) {
        val storage = LocalStorageService(context.applicationContext)
        storage.enqueueOverlayPopup(popup)
    }

    /**
     * Drain one queued popup if device is ready. If more remain, schedule next drain in 3 minutes.
     * Returns true if a popup was shown.
     */
    suspend fun drainIfReady(context: Context, forceShowNext: Boolean = false): Boolean {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        val queue = storage.peekOverlayQueue()
        if (queue.isEmpty()) {
            cancelDrainAlarm(appContext)
            storage.setOverlayDrainAtMillis(0L)
            return false
        }
        if (isDeviceLockedOrNotInteractive(appContext)) {
            // Wait for unlock trigger.
            return false
        }
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) {
            // Can't show overlay; keep queue for later (permission may be granted) but don't loop.
            cancelDrainAlarm(appContext)
            storage.setOverlayDrainAtMillis(0L)
            return false
        }

        val now = System.currentTimeMillis()
        val nextAt = storage.getOverlayDrainAtMillis()
        if (!forceShowNext && nextAt > now) {
            // Respect 3-minute spacing; ensure alarm exists.
            scheduleDrainAlarm(appContext, nextAt)
            return false
        }

        val next = storage.popNextOverlayPopup() ?: return false
        val settings = storage.getSettingsSnapshot()
        val shown = OverlayBubbleManager.showBubble(appContext, next.text, settings.fontChoice)
        if (!shown) {
            // Couldn't show now (rare race); put it back at front.
            storage.enqueueOverlayPopupFront(next)
            return false
        }

        val remaining = storage.peekOverlayQueue()
        if (remaining.isNotEmpty()) {
            val drainAt = System.currentTimeMillis() + LocalStorageService.OVERLAY_DRAIN_DELAY_MS
            storage.setOverlayDrainAtMillis(drainAt)
            scheduleDrainAlarm(appContext, drainAt)
        } else {
            storage.setOverlayDrainAtMillis(0L)
            cancelDrainAlarm(appContext)
        }
        return true
    }

    fun scheduleDrainAlarm(context: Context, triggerAtMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = drainPendingIntent(appContext)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    fun cancelDrainAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(drainPendingIntent(appContext))
    }

    private fun drainPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(AdhkariNotifications.EXTRA_KIND, AdhkariNotifications.KIND_OVERLAY_DRAIN)
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE_OVERLAY_DRAIN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
