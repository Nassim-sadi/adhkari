package com.ns.adhkari.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ns.adhkari.MainActivity
import com.ns.adhkari.R
import com.ns.adhkari.logic.DailyResetCalculator
import com.ns.adhkari.model.AdhkarPeriod
import com.ns.adhkari.model.DailySessionProgress
import com.ns.adhkari.model.ReminderConfig
import com.ns.adhkari.model.ReminderSlot
import com.ns.adhkari.model.SnoozeEntry
import java.util.Calendar

object AdhkariNotifications {

    const val CHANNEL_SESSIONS = "adhkari_sessions"
    const val CHANNEL_MINI = "adhkari_mini_headsup"

    const val EXTRA_PERIOD = "extra_period"
    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_SLOT_ID = "extra_slot_id"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    const val KIND_SESSION = "session"
    const val KIND_MINI = "mini"
    const val KIND_HOURLY_RANDOM = "hourly_random"
    const val KIND_SNOOZE = "snooze"
    const val KIND_OVERLAY_DRAIN = "overlay_drain"

    const val NOTIF_ID_MORNING = 501
    const val NOTIF_ID_EVENING = 502
    const val NOTIF_ID_MINI = 503

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val sessionChannel = NotificationChannel(
                CHANNEL_SESSIONS,
                "تنبيهات أذكار الصباح والمساء",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تذكيرات مواعيد أذكار الصباح والمساء مع أزرار الغفوة السريعة"
                enableVibration(true)
            }
            val miniChannel = NotificationChannel(
                CHANNEL_MINI,
                "أذكار وآيات متفرقة خلال اليوم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "لافتات تنبيهية علوية لأذكار وآيات قصيرة عشوائية خلال اليوم"
            }
            nm.createNotificationChannel(sessionChannel)
            nm.createNotificationChannel(miniChannel)
        }
    }

    fun showSessionNotification(
        context: Context,
        period: AdhkarPeriod
    ) {
        ensureChannels(context)
        val notifId = if (period == AdhkarPeriod.MORNING) NOTIF_ID_MORNING else NOTIF_ID_EVENING
        val title = if (period == AdhkarPeriod.MORNING) {
            "حان وقت أذكار الصباح"
        } else {
            "حان وقت أذكار المساء"
        }
        val body = if (period == AdhkarPeriod.MORNING) {
            "حصّن يومك وابدأ صباحك بذكر الله — اضغط للقراءة الآن."
        } else {
            "أمسينا وأمسى الملك لله — اضغط لإتمام ورد المساء."
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_PERIOD, period.key)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_SESSIONS)
            .setSmallIcon(R.drawable.ic_stat_adhkari)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "إغفاء 15د", buildSnoozeActionPendingIntent(context, period, 15, notifId, 1))
            .addAction(0, "إغفاء 30د", buildSnoozeActionPendingIntent(context, period, 30, notifId, 2))
            .addAction(0, "إغفاء ساعة", buildSnoozeActionPendingIntent(context, period, 60, notifId, 3))

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        }
    }

    fun showMiniDhikrNotification(context: Context, dhikrText: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            NOTIF_ID_MINI,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isVerse = dhikrText.contains("﴿")
        val builder = NotificationCompat.Builder(context, CHANNEL_MINI)
            .setSmallIcon(R.drawable.ic_stat_adhkari)
            .setContentTitle(if (isVerse) "آية وتدبّر" else "ذِكر عابر")
            .setContentText(dhikrText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(dhikrText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MINI, builder.build())
        }
    }

    fun cancelSessionNotification(context: Context, period: AdhkarPeriod) {
        val notifId = if (period == AdhkarPeriod.MORNING) NOTIF_ID_MORNING else NOTIF_ID_EVENING
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    private fun buildSnoozeActionPendingIntent(
        context: Context,
        period: AdhkarPeriod,
        minutes: Int,
        notifId: Int,
        actionIndex: Int
    ): PendingIntent {
        val intent = Intent(context, SnoozeActionReceiver::class.java).apply {
            putExtra(EXTRA_PERIOD, period.key)
            putExtra(EXTRA_SNOOZE_MINUTES, minutes)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val reqCode = (notifId * 10) + actionIndex
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object NotificationScheduler {

    internal const val MAX_SLOTS_PER_GROUP = 20
    private const val REQ_CODE_HOURLY_RANDOM = 3500
    private const val PREFS_ALARM_STATE = "adhkari_alarm_state"
    private const val KEY_HOURLY_TRIGGER_AT = "hourly_trigger_at"
    private const val KEY_HOURLY_SIGNATURE = "hourly_signature"

    fun syncAllAlarms(
        context: Context,
        config: ReminderConfig,
        progress: DailySessionProgress,
        forceRescheduleHourly: Boolean = false
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val todayLogical = DailyResetCalculator.logicalDateFor()

        // Cancel previous slot slots up to MAX_SLOTS_PER_GROUP to avoid orphan alarms when slots are deleted
        for (i in 0 until MAX_SLOTS_PER_GROUP) {
            cancelPending(alarmManager, context, 1000 + i)
            cancelPending(alarmManager, context, 2000 + i)
            cancelPending(alarmManager, context, 3000 + i)
        }
        cancelPending(alarmManager, context, REQ_CODE_HOURLY_RANDOM)

        config.morningSlots.forEachIndexed { index, slot ->
            if (slot.enabled && index < MAX_SLOTS_PER_GROUP) {
                val skipToday = config.smartSameDayAutoCancel &&
                    progress.logicalDate == todayLogical &&
                    progress.morningCompleted
                val triggerAt = nextSlotTriggerMillis(slot, skipTodayLogicalDate = if (skipToday) todayLogical else null)
                scheduleExactOrFallback(
                    alarmManager = alarmManager,
                    triggerAtMillis = triggerAt,
                    pendingIntent = buildSlotPendingIntent(
                        context = context,
                        requestCode = 1000 + index,
                        kind = AdhkariNotifications.KIND_SESSION,
                        period = AdhkarPeriod.MORNING,
                        slot = slot
                    )
                )
            }
        }

        config.eveningSlots.forEachIndexed { index, slot ->
            if (slot.enabled && index < MAX_SLOTS_PER_GROUP) {
                val skipToday = config.smartSameDayAutoCancel &&
                    progress.logicalDate == todayLogical &&
                    progress.eveningCompleted
                val triggerAt = nextSlotTriggerMillis(slot, skipTodayLogicalDate = if (skipToday) todayLogical else null)
                scheduleExactOrFallback(
                    alarmManager = alarmManager,
                    triggerAtMillis = triggerAt,
                    pendingIntent = buildSlotPendingIntent(
                        context = context,
                        requestCode = 2000 + index,
                        kind = AdhkariNotifications.KIND_SESSION,
                        period = AdhkarPeriod.EVENING,
                        slot = slot
                    )
                )
            }
        }

        if (config.miniRemindersEnabled) {
            config.miniReminderSlots.forEachIndexed { index, slot ->
                if (slot.enabled && index < MAX_SLOTS_PER_GROUP) {
                    val triggerAt = nextSlotTriggerMillis(slot, skipTodayLogicalDate = null)
                    scheduleExactOrFallback(
                        alarmManager = alarmManager,
                        triggerAtMillis = triggerAt,
                        pendingIntent = buildSlotPendingIntent(
                            context = context,
                            requestCode = 3000 + index,
                            kind = AdhkariNotifications.KIND_MINI,
                            period = null,
                            slot = slot
                        )
                    )
                }
            }
        }

        val now = System.currentTimeMillis()
        val alarmPrefs = context.applicationContext.getSharedPreferences(PREFS_ALARM_STATE, Context.MODE_PRIVATE)
        if (config.hourlyRandomEnabled) {
            val safeInterval = config.hourlyIntervalMinutes.coerceIn(15, 360)
            val signature = "$safeInterval:${config.hourlyStartHour}:${config.hourlyEndHour}"
            val storedAt = alarmPrefs.getLong(KEY_HOURLY_TRIGGER_AT, 0L)
            val storedSig = alarmPrefs.getString(KEY_HOURLY_SIGNATURE, null)
            val maxValidAt = now + 24L * 60 * 60 * 1000 + safeInterval * 60_000L
            val keepExisting = !forceRescheduleHourly &&
                storedSig == signature &&
                storedAt > now + 2_000L &&
                storedAt <= maxValidAt
            val nextHourly = if (keepExisting) {
                storedAt
            } else {
                nextHourlyTriggerMillis(
                    intervalMinutes = safeInterval,
                    startHour = config.hourlyStartHour,
                    endHour = config.hourlyEndHour,
                    nowMillis = now
                ).also { computed ->
                    alarmPrefs.edit()
                        .putLong(KEY_HOURLY_TRIGGER_AT, computed)
                        .putString(KEY_HOURLY_SIGNATURE, signature)
                        .apply()
                }
            }
            val hourlyIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(AdhkariNotifications.EXTRA_KIND, AdhkariNotifications.KIND_HOURLY_RANDOM)
            }
            val hourlyPending = PendingIntent.getBroadcast(
                context,
                REQ_CODE_HOURLY_RANDOM,
                hourlyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleExactOrFallback(alarmManager, nextHourly, hourlyPending)
        } else if (alarmPrefs.contains(KEY_HOURLY_TRIGGER_AT) || alarmPrefs.contains(KEY_HOURLY_SIGNATURE)) {
            alarmPrefs.edit()
                .remove(KEY_HOURLY_TRIGGER_AT)
                .remove(KEY_HOURLY_SIGNATURE)
                .apply()
        }

        // Schedule active persisted snoozes that are still in the future
        config.activeSnoozes
            .filter { it.triggerAtEpochMillis > now }
            .forEach { snooze ->
                scheduleSnoozeAlarm(context, snooze)
            }
    }

    fun scheduleSnoozeAlarm(context: Context, snooze: SnoozeEntry) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(AdhkariNotifications.EXTRA_KIND, AdhkariNotifications.KIND_SNOOZE)
            putExtra(AdhkariNotifications.EXTRA_PERIOD, snooze.period.key)
            putExtra(AdhkariNotifications.EXTRA_SLOT_ID, snooze.id)
        }
        val reqCode = snoozeRequestCode(snooze.period)
        val pending = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(alarmManager, snooze.triggerAtEpochMillis, pending)
    }

    fun cancelSnoozeAlarm(context: Context, snooze: SnoozeEntry) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelPending(alarmManager, context, snoozeRequestCode(snooze.period))
        // Also cancel any legacy hash-based snooze PendingIntent created before the fixed per-period ID.
        val legacyReqCode = 4000 + (snooze.period.ordinal * 100) + (snooze.id.hashCode() and 0x3F)
        cancelPending(alarmManager, context, legacyReqCode)
    }

    private fun snoozeRequestCode(period: AdhkarPeriod): Int = 4200 + period.ordinal

    fun nextSlotTriggerMillis(
        slot: ReminderSlot,
        skipTodayLogicalDate: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, slot.hour)
            set(Calendar.MINUTE, slot.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis + 2_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        if (skipTodayLogicalDate != null) {
            while (DailyResetCalculator.logicalDateFor(cal.timeInMillis) == skipTodayLogicalDate) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    fun nextHourlyTriggerMillis(
        intervalMinutes: Int,
        startHour: Int,
        endHour: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val safeInterval = intervalMinutes.coerceIn(15, 360)
        val rawStart = startHour.coerceIn(0, 23)
        val rawEnd = endHour.coerceIn(1, 24)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis + safeInterval * 60_000L
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (rawStart == 0 && rawEnd >= 24) {
            return cal.timeInMillis
        }
        val effectiveStart = if (rawEnd <= rawStart) 8 else rawStart
        val effectiveEnd = if (rawEnd <= rawStart) 22 else rawEnd
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour < effectiveStart) {
            cal.set(Calendar.HOUR_OF_DAY, effectiveStart)
            cal.set(Calendar.MINUTE, 0)
        } else if (hour >= effectiveEnd) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, effectiveStart)
            cal.set(Calendar.MINUTE, 0)
        }
        return cal.timeInMillis
    }

    private fun buildSlotPendingIntent(
        context: Context,
        requestCode: Int,
        kind: String,
        period: AdhkarPeriod?,
        slot: ReminderSlot
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(AdhkariNotifications.EXTRA_KIND, kind)
            if (period != null) putExtra(AdhkariNotifications.EXTRA_PERIOD, period.key)
            putExtra(AdhkariNotifications.EXTRA_SLOT_ID, slot.id)
            putExtra(AdhkariNotifications.EXTRA_HOUR, slot.hour)
            putExtra(AdhkariNotifications.EXTRA_MINUTE, slot.minute)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPending(alarmManager: AlarmManager, context: Context, requestCode: Int) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    internal fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }
}
