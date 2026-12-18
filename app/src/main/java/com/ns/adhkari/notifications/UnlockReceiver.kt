package com.ns.adhkari.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_USER_PRESENT && action != Intent.ACTION_SCREEN_ON) return
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                OverlayPopupQueueManager.drainIfReady(appContext)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Failed handling $action broadcast", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "UnlockReceiver"
    }
}
