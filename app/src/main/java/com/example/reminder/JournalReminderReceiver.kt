package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class JournalReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!JournalReminderScheduler.isRemindersEnabled(context)) return
        val scheduleId = intent.getStringExtra(JournalReminderScheduler.EXTRA_SCHEDULE_ID).orEmpty()
        val dayOfWeek = intent.getIntExtra(JournalReminderScheduler.EXTRA_DAY_OF_WEEK, 1)
        val dayLabel = intent.getStringExtra(JournalReminderScheduler.EXTRA_DAY_LABEL).orEmpty()
        val className = intent.getStringExtra(JournalReminderScheduler.EXTRA_CLASS_NAME).orEmpty()
        val lessonHour = intent.getStringExtra(JournalReminderScheduler.EXTRA_LESSON_HOUR).orEmpty()
        val subject = intent.getStringExtra(JournalReminderScheduler.EXTRA_SUBJECT).orEmpty()
        val hour = intent.getIntExtra(JournalReminderScheduler.EXTRA_REMINDER_HOUR, 8)
        val minute = intent.getIntExtra(JournalReminderScheduler.EXTRA_REMINDER_MINUTE, 30)

        if (className.isBlank() || lessonHour.isBlank()) return

        JournalReminderScheduler.showReminderNotification(
            context = context,
            scheduleId = scheduleId.ifBlank { "${dayOfWeek}_${className}_$lessonHour" },
            dayLabel = dayLabel.ifBlank { "Hari Ini" },
            className = className,
            lessonHour = lessonHour,
            subject = subject
        )

        // Automatically re-arm for next week on the same day & reminder time
        if (scheduleId.isNotBlank()) {
            JournalReminderScheduler.scheduleSingleReminder(
                context = context,
                scheduleId = scheduleId,
                dayOfWeek = dayOfWeek,
                className = className,
                lessonHour = lessonHour,
                subject = subject,
                hour = hour,
                minute = minute,
                forceNextWeek = true
            )
        }
    }
}
