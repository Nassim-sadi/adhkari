package com.ns.adhkari.notifications

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.ns.adhkari.data.LocalStorageService
import com.ns.adhkari.model.QueuedOverlayPopup
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object OverlayPopupQueueManager {

    private const val REQ_CODE_OVERLAY_DRAIN = 4500
    private val LOCKED_RETRY_DELAYS_MS = longArrayOf(
        5L * 60 * 1000,
        10L * 60 * 1000,
        20L * 60 * 1000,
        30L * 60 * 1000
    )
    private val FULLSCREEN_RETRY_DELAYS_MS = longArrayOf(
        2L * 60 * 1000,
        5L * 60 * 1000,
        10L * 60 * 1000,
        15L * 60 * 1000
    )

    private val drainMutex = Mutex()
    private val receiverLock = Any()
    private var dynamicUnlockReceiver: UnlockReceiver? = null

    internal fun computeLockedRetryDelayMs(retryCount: Int): Long =
        LOCKED_RETRY_DELAYS_MS[retryCount.coerceIn(0, LOCKED_RETRY_DELAYS_MS.lastIndex)]

    internal fun computeFullscreenRetryDelayMs(retryCount: Int): Long =
        FULLSCREEN_RETRY_DELAYS_MS[retryCount.coerceIn(0, FULLSCREEN_RETRY_DELAYS_MS.lastIndex)]

    fun isDeviceLockedOrNotInteractive(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val locked = km?.isKeyguardLocked ?: false
        val interactive = pm?.isInteractive ?: true
        return locked || !interactive
    }

    /**
     * Dynamically register/unregister [UnlockReceiver] on the application context.
     * Android 8+ (API 26+) does not deliver implicit [Intent.ACTION_USER_PRESENT] broadcasts
     * to manifest-declared receivers, so keeping a runtime receiver active only while items
     * are pending ensures immediate unlock delivery without wasting battery when idle.
     */
    fun syncUnlockReceiver(context: Context, shouldListen: Boolean) {
        val appContext = context.applicationContext
        synchronized(receiverLock) {
            if (shouldListen && dynamicUnlockReceiver == null) {
                val receiver = UnlockReceiver()
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_USER_PRESENT)
                    addAction(Intent.ACTION_SCREEN_ON)
                }
                runCatching {
                    ContextCompat.registerReceiver(
                        appContext,
                        receiver,
                        filter,
                        ContextCompat.RECEIVER_EXPORTED
                    )
                    dynamicUnlockReceiver = receiver
                }
            } else if (!shouldListen && dynamicUnlockReceiver != null) {
                val existing = dynamicUnlockReceiver
                dynamicUnlockReceiver = null
                runCatching { appContext.unregisterReceiver(existing) }
            }
        }
    }

    /**
     * Handles an incoming mini/hourly dhikr when overlays are enabled and permitted.
     * Returns true if handled by the overlay pipeline (shown now, queued for unlock/spacing,
     * or delivered via fallback notification when WindowManager rejected addView), or false
     * if overlays are disabled/unpermitted so the caller should post a normal notification.
     */
    suspend fun handleIncomingPopup(context: Context, popup: QueuedOverlayPopup): Boolean {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        val config = storage.getReminderConfigSnapshot()
        if (!config.overlayBubbleEnabled || !PermissionHealthHelper.canDrawOverlays(appContext)) {
            return false
        }
        drainMutex.withLock {
            storage.enqueueOverlayPopup(popup)
            drainLocked(
                appContext = appContext,
                storage = storage,
                forceShowNext = false,
                forceRescheduleAlarm = false
            )
        }
        return true
    }

    suspend fun enqueue(context: Context, popup: QueuedOverlayPopup) {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        drainMutex.withLock {
            storage.enqueueOverlayPopup(popup)
        }
    }

    /**
     * Drain one queued popup if overlays are enabled and the device is unlocked/ready.
     * If more remain, schedule the next drain after [LocalStorageService.OVERLAY_DRAIN_DELAY_MS].
     * While locked, keeps the dynamic unlock receiver registered and schedules a bounded
     * backoff retry alarm so popups still arrive even if the OS kills the process while locked.
     * Returns true if an overlay bubble was actually displayed.
     */
    suspend fun drainIfReady(
        context: Context,
        forceShowNext: Boolean = false,
        forceRescheduleAlarm: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        return drainMutex.withLock {
            drainLocked(appContext, storage, forceShowNext, forceRescheduleAlarm)
        }
    }

    suspend fun clearPending(context: Context) {
        val appContext = context.applicationContext
        val storage = LocalStorageService(appContext)
        drainMutex.withLock {
            storage.clearOverlayQueueAndState()
            cancelDrainAlarm(appContext)
            syncUnlockReceiver(appContext, shouldListen = false)
        }
    }

    private suspend fun drainLocked(
        appContext: Context,
        storage: LocalStorageService,
        forceShowNext: Boolean,
        forceRescheduleAlarm: Boolean
    ): Boolean {
        val config = storage.getReminderConfigSnapshot()
        val canDraw = PermissionHealthHelper.canDrawOverlays(appContext)
        if (!config.overlayBubbleEnabled || !canDraw) {
            cancelDrainAlarm(appContext)
            storage.setOverlayRetryState(0L, 0)
            if (!config.overlayBubbleEnabled) {
                storage.setOverlayDrainAtMillis(0L)
            }
            syncUnlockReceiver(appContext, shouldListen = false)
            return false
        }

        val queue = storage.peekOverlayQueue()
        val now = System.currentTimeMillis()
        if (queue.isEmpty()) {
            cancelDrainAlarm(appContext)
            storage.setOverlayRetryState(0L, 0)
            if (storage.getOverlayDrainAtMillis() <= now) {
                storage.setOverlayDrainAtMillis(0L)
            }
            syncUnlockReceiver(appContext, shouldListen = false)
            return false
        }

        if (isDeviceLockedOrNotInteractive(appContext)) {
            schedulePendingRetryLocked(
                appContext = appContext,
                storage = storage,
                now = now,
                forceRescheduleAlarm = forceRescheduleAlarm,
                maxRetryIndex = LOCKED_RETRY_DELAYS_MS.lastIndex,
                delayProvider = ::computeLockedRetryDelayMs
            )
            return false
        }

        if (!forceShowNext && OverlayBubbleManager.isFullscreenActiveAsync(appContext)) {
            schedulePendingRetryLocked(
                appContext = appContext,
                storage = storage,
                now = now,
                forceRescheduleAlarm = forceRescheduleAlarm,
                maxRetryIndex = FULLSCREEN_RETRY_DELAYS_MS.lastIndex,
                delayProvider = ::computeFullscreenRetryDelayMs
            )
            return false
        }

        // Device is unlocked, interactive, and not fullscreen; clear retry backoff.
        storage.setOverlayRetryState(0L, 0)

        val rawNextAt = storage.getOverlayDrainAtMillis()
        val maxValidDrainAt = now + LocalStorageService.OVERLAY_DRAIN_DELAY_MS + 60_000L
        val nextAt = if (rawNextAt > maxValidDrainAt) {
            storage.setOverlayDrainAtMillis(0L)
            0L
        } else {
            rawNextAt
        }
        if (!forceShowNext && nextAt > now + 1_000L) {
            // Respect 3-minute spacing between bubbles; keep unlock listener in case screen turns off.
            syncUnlockReceiver(appContext, shouldListen = true)
            scheduleDrainAlarm(appContext, nextAt)
            return false
        }

        val next = storage.popNextOverlayPopup() ?: run {
            cancelDrainAlarm(appContext)
            syncUnlockReceiver(appContext, shouldListen = false)
            return false
        }

        val settings = storage.getSettingsSnapshot()
        val formattedText = settings.verseNumberStyle.formatVerseMarkers(next.text)
        val shown = OverlayBubbleManager.showBubbleAsync(appContext, formattedText, settings.fontChoice)
        if (!shown) {
            if (isDeviceLockedOrNotInteractive(appContext)) {
                // Screen locked right before addView ran; put it back at the front for unlock.
                storage.enqueueOverlayPopupFront(next)
                syncUnlockReceiver(appContext, shouldListen = true)
                val nextRetryAt = System.currentTimeMillis() + computeLockedRetryDelayMs(0)
                storage.setOverlayRetryState(nextRetryAt, 1)
                scheduleDrainAlarm(appContext, nextRetryAt)
                return false
            }
            // Unlocked and permitted, yet WindowManager rejected addView (e.g., OEM background popup block).
            AdhkariNotifications.showMiniDhikrNotification(appContext, formattedText)
        }

        val nextDrainAt = System.currentTimeMillis() + LocalStorageService.OVERLAY_DRAIN_DELAY_MS
        storage.setOverlayDrainAtMillis(nextDrainAt)

        val remaining = storage.peekOverlayQueue()
        if (remaining.isNotEmpty()) {
            syncUnlockReceiver(appContext, shouldListen = true)
            scheduleDrainAlarm(appContext, nextDrainAt)
        } else {
            cancelDrainAlarm(appContext)
            syncUnlockReceiver(appContext, shouldListen = false)
        }
        return shown
    }

    private suspend fun schedulePendingRetryLocked(
        appContext: Context,
        storage: LocalStorageService,
        now: Long,
        forceRescheduleAlarm: Boolean,
        maxRetryIndex: Int,
        delayProvider: (Int) -> Long
    ) {
        syncUnlockReceiver(appContext, shouldListen = true)
        val (rawRetryAt, rawRetryCount) = storage.getOverlayRetryState()
        val maxValidRetryAt = now + LOCKED_RETRY_DELAYS_MS.last() + 60_000L
        val retryAt = if (rawRetryAt > maxValidRetryAt) 0L else rawRetryAt
        val retryCount = if (rawRetryAt > maxValidRetryAt) 0 else rawRetryCount
        if (retryAt <= now + 1_000L) {
            val delayMs = delayProvider(retryCount)
            val nextRetryAt = now + delayMs
            val nextRetryCount = (retryCount + 1).coerceAtMost(maxRetryIndex)
            storage.setOverlayRetryState(nextRetryAt, nextRetryCount)
            scheduleDrainAlarm(appContext, nextRetryAt)
        } else if (forceRescheduleAlarm) {
            scheduleDrainAlarm(appContext, retryAt)
        }
    }

    fun scheduleDrainAlarm(context: Context, triggerAtMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        NotificationScheduler.scheduleExactOrFallback(
            alarmManager = alarmManager,
            triggerAtMillis = triggerAtMillis,
            pendingIntent = drainPendingIntent(appContext)
        )
    }

    fun cancelDrainAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            putExtra(AdhkariNotifications.EXTRA_KIND, AdhkariNotifications.KIND_OVERLAY_DRAIN)
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            REQ_CODE_OVERLAY_DRAIN,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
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
