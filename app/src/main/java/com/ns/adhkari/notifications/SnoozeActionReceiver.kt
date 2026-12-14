package com.ns.adhkari.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.SnoozeEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SnoozeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val period = AdhkarPeriod.fromKey(intent.getStringExtra(AdhkariNotifications.EXTRA_PERIOD))
        val minutes = intent.getIntExtra(AdhkariNotifications.EXTRA_SNOOZE_MINUTES, 15).coerceAtLeast(1)
        val notifId = intent.getIntExtra(
            AdhkariNotifications.EXTRA_NOTIFICATION_ID,
            if (period == AdhkarPeriod.MORNING) AdhkariNotifications.NOTIF_ID_MORNING else AdhkariNotifications.NOTIF_ID_EVENING
        )

        NotificationManagerCompat.from(appContext).cancel(notifId)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val storage = LocalStorageService(appContext)
                val config = storage.getReminderConfigSnapshot()
                val triggerAt = System.currentTimeMillis() + minutes * 60_000L
                val entry = SnoozeEntry(
                    id = "snooze_${period.key}_${System.currentTimeMillis()}",
                    period = period,
                    triggerAtEpochMillis = triggerAt
                )
                val updated = config.copy(
                    activeSnoozes = config.activeSnoozes.filterNot { it.period == period } + entry
                )
                storage.saveReminderConfig(updated)
                NotificationScheduler.scheduleSnoozeAlarm(appContext, entry)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
