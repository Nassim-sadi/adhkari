package com.ns.adhkari.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ns.adhkari.data.LocalStorageService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val storage = LocalStorageService(appContext)
                val config = storage.getReminderConfigSnapshot()
                val progress = storage.getProgressSnapshot()
                NotificationScheduler.syncAllAlarms(appContext, config, progress)
                OverlayPopupQueueManager.drainIfReady(appContext, forceShowNext = true)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
