package com.example.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ScheduleDay
import com.example.data.TeachingSchedule
import java.util.Calendar

object JournalReminderScheduler {
    const val CHANNEL_ID = "journal_schedule_reminders"
    private const val PREFS_NAME = "nilaiku_schedule_reminders"
    private const val KEY_ACTIVE_IDS = "active_schedule_ids"
    private const val KEY_REMINDERS_ENABLED = "global_reminders_enabled"
    private const val TAG = "JournalReminder"

    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_DAY_OF_WEEK = "extra_day_of_week"
    const val EXTRA_DAY_LABEL = "extra_day_label"
    const val EXTRA_CLASS_NAME = "extra_class_name"
    const val EXTRA_LESSON_HOUR = "extra_lesson_hour"
    const val EXTRA_SUBJECT = "extra_subject"
    const val EXTRA_REMINDER_HOUR = "extra_reminder_hour"
    const val EXTRA_REMINDER_MINUTE = "extra_reminder_minute"
    const val EXTRA_OPEN_JOURNAL_PREFILL = "extra_open_journal_prefill"

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun isRemindersEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_REMINDERS_ENABLED, true)
    }

    fun setRemindersEnabled(
        context: Context,
        enabled: Boolean,
        schedules: List<TeachingSchedule>
    ) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_REMINDERS_ENABLED, enabled).apply()
        syncReminders(appContext, schedules)
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Pengingat Jurnal Mengajar",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi pengingat pengisian jurnal guru sesuai jadwal hari, jam ke-, dan kelas."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun computeNextTriggerMillis(
        isoDayOfWeek: Int,
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        forceNextWeek: Boolean = false
    ): Long {
        val targetDay = ScheduleDay.fromIsoDay(isoDayOfWeek).calendarDay
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
        }
        val currentDow = cal.get(Calendar.DAY_OF_WEEK)
        var daysUntil = (targetDay - currentDow + 7) % 7
        if (forceNextWeek) {
            daysUntil = if (daysUntil == 0) 7 else daysUntil
        } else if (daysUntil == 0 && cal.timeInMillis <= nowMillis + 5_000L) {
            daysUntil = 7
        }
        cal.add(Calendar.DAY_OF_YEAR, daysUntil)
        return cal.timeInMillis
    }

    fun syncReminders(context: Context, schedules: List<TeachingSchedule>) {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_ACTIVE_IDS, emptySet()).orEmpty()

        if (!isRemindersEnabled(appContext)) {
            previousIds.forEach { staleId ->
                cancelAlarm(appContext, alarmManager, staleId)
            }
            schedules.forEach { schedule ->
                if (schedule.id.isNotBlank()) {
                    cancelAlarm(appContext, alarmManager, schedule.id)
                }
            }
            prefs.edit().putStringSet(KEY_ACTIVE_IDS, emptySet()).apply()
            return
        }

        val activeSchedules = schedules.filter { it.reminderEnabled && it.id.isNotBlank() }
        val newActiveIds = activeSchedules.map { it.id }.toSet()

        // Cancel removed or disabled schedule alarms
        (previousIds - newActiveIds).forEach { staleId ->
            cancelAlarm(appContext, alarmManager, staleId)
        }

        // Schedule or refresh all active schedule alarms
        activeSchedules.forEach { schedule ->
            scheduleSingleReminder(
                context = appContext,
                scheduleId = schedule.id,
                dayOfWeek = schedule.dayOfWeek,
                className = schedule.className,
                lessonHour = schedule.lessonHour,
                subject = schedule.subject,
                hour = schedule.reminderHour,
                minute = schedule.reminderMinute,
                forceNextWeek = false
            )
        }

        prefs.edit().putStringSet(KEY_ACTIVE_IDS, newActiveIds).apply()
    }

    fun scheduleSingleReminder(
        context: Context,
        scheduleId: String,
        dayOfWeek: Int,
        className: String,
        lessonHour: String,
        subject: String,
        hour: Int,
        minute: Int,
        forceNextWeek: Boolean
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val dayEnum = ScheduleDay.fromIsoDay(dayOfWeek)
        val triggerAt = computeNextTriggerMillis(
            isoDayOfWeek = dayOfWeek,
            hour = hour,
            minute = minute,
            forceNextWeek = forceNextWeek
        )

        val intent = Intent(appContext, JournalReminderReceiver::class.java).apply {
            action = "com.example.action.JOURNAL_REMINDER"
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_DAY_OF_WEEK, dayOfWeek)
            putExtra(EXTRA_DAY_LABEL, dayEnum.label)
            putExtra(EXTRA_CLASS_NAME, className)
            putExtra(EXTRA_LESSON_HOUR, lessonHour)
            putExtra(EXTRA_SUBJECT, subject)
            putExtra(EXTRA_REMINDER_HOUR, hour)
            putExtra(EXTRA_REMINDER_MINUTE, minute)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(scheduleId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to schedule reminder alarm for $scheduleId", e)
        }
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, scheduleId: String) {
        val intent = Intent(context, JournalReminderReceiver::class.java).apply {
            action = "com.example.action.JOURNAL_REMINDER"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(scheduleId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun showReminderNotification(
        context: Context,
        scheduleId: String,
        dayLabel: String,
        className: String,
        lessonHour: String,
        subject: String
    ): Boolean {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        if (!canPostNotifications(appContext)) {
            return false
        }

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_JOURNAL_PREFILL, true)
            putExtra(EXTRA_CLASS_NAME, className)
            putExtra(EXTRA_LESSON_HOUR, lessonHour)
            putExtra(EXTRA_SUBJECT, subject)
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            requestCodeFor(scheduleId) + 10_000,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subjectPart = if (subject.isNotBlank()) " • $subject" else ""
        val title = "Pengingat Jurnal — $className"
        val body = "Jadwal $dayLabel, Jam ke- $lessonHour$subjectPart. Ketuk untuk langsung mengisi jurnal guru."

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_journal)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(requestCodeFor(scheduleId), notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS denied while posting reminder", e)
            false
        }
    }

    private fun requestCodeFor(scheduleId: String): Int =
        (scheduleId.hashCode() and 0x0FFF_FFFF).coerceAtLeast(1)
}
