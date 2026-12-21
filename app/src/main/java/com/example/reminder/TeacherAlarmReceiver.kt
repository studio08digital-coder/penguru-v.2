package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class TeacherAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TeacherAlarmScheduler.ACTION_TRIGGER_ALARM -> {
                val isSnooze = intent.getBooleanExtra(TeacherAlarmScheduler.EXTRA_IS_SNOOZE, false)
                val skipHolidays = intent.getBooleanExtra(TeacherAlarmScheduler.EXTRA_SKIP_HOLIDAYS, false)
                val alarmId = intent.getStringExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID).orEmpty()

                // Re-arm next regular occurrence automatically if this wasn't a snooze trigger
                if (!isSnooze && alarmId.isNotBlank()) {
                    TeacherAlarmScheduler.rescheduleSingleFromCache(context, alarmId)
                }

                // Skip ringing if today is configured as a holiday and skipHolidays is enabled (non-snooze)
                if (!isSnooze && skipHolidays && TeacherAlarmScheduler.isTodaySkippedForHolidays(context)) {
                    return
                }

                val serviceIntent = Intent(context, TeacherAlarmService::class.java).apply {
                    action = TeacherAlarmScheduler.ACTION_TRIGGER_ALARM
                    putExtras(intent)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }

            TeacherAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                val payload = TeacherAlarmScheduler.extractPayload(intent)
                TeacherAlarmService.snoozeActiveAlarm(context, payload)
            }

            TeacherAlarmScheduler.ACTION_STOP_ALARM -> {
                val alarmId = intent.getStringExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID)
                if (!alarmId.isNullOrBlank()) {
                    TeacherAlarmScheduler.cancelSnooze(context, alarmId)
                }
                TeacherAlarmService.stopActiveAlarm(context, alarmId)
            }
        }
    }
}

class TeacherAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                TeacherAlarmScheduler.rescheduleAllFromCache(context)
            }
        }
    }
}
