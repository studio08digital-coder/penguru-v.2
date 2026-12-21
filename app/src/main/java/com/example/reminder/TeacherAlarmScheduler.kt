package com.example.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.AlarmCategory
import com.example.data.HolidayConfig
import com.example.data.HolidayEntry
import com.example.data.ScheduleDay
import com.example.data.TeacherAlarm
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class ActiveAlarmPayload(
    val alarmId: String,
    val title: String,
    val category: String,
    val hour: Int,
    val minute: Int,
    val snoozeMinutes: Int,
    val soundUri: String,
    val soundTitle: String,
    val vibrate: Boolean,
    val notes: String,
    val snoozeCount: Int = 0,
    val isTest: Boolean = false
)

object TeacherAlarmScheduler {
    const val CHANNEL_ID_ALARM = "penguru_alarm_clock_v1"
    const val ACTION_TRIGGER_ALARM = "com.example.action.TRIGGER_TEACHER_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.example.action.SNOOZE_TEACHER_ALARM"
    const val ACTION_STOP_ALARM = "com.example.action.STOP_TEACHER_ALARM"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_TITLE = "extra_alarm_title"
    const val EXTRA_CATEGORY = "extra_alarm_category"
    const val EXTRA_HOUR = "extra_alarm_hour"
    const val EXTRA_MINUTE = "extra_alarm_minute"
    const val EXTRA_SNOOZE_MINUTES = "extra_alarm_snooze_minutes"
    const val EXTRA_SOUND_URI = "extra_alarm_sound_uri"
    const val EXTRA_SOUND_TITLE = "extra_alarm_sound_title"
    const val EXTRA_VIBRATE = "extra_alarm_vibrate"
    const val EXTRA_NOTES = "extra_alarm_notes"
    const val EXTRA_SNOOZE_COUNT = "extra_alarm_snooze_count"
    const val EXTRA_IS_SNOOZE = "extra_alarm_is_snooze"
    const val EXTRA_IS_TEST = "extra_alarm_is_test"
    const val EXTRA_SKIP_HOLIDAYS = "extra_alarm_skip_holidays"

    private const val PREFS_NAME = "penguru_teacher_alarms"
    private const val KEY_ACTIVE_IDS = "active_alarm_ids"
    private const val KEY_ALARMS_JSON = "cached_alarms_json"
    private const val KEY_HOLIDAY_WEEKLY = "cached_holiday_weekly"
    private const val KEY_HOLIDAY_ENTRIES = "cached_holiday_entries"
    private const val KEY_SNOOZE_PREFIX = "snooze_until_"
    private const val TAG = "TeacherAlarmSched"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun ensureAlarmNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_ALARM) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_ALARM,
                    "Alarm PenGuru (Berulang & Snooze)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alarm pengingat berangkat sekolah, absensi masuk/pulang Pusaka, dengan suara berulang dan tunda 10 menit."
                    // Service plays the looping alarm ringtone directly via AudioAttributes.USAGE_ALARM
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun syncAlarms(
        context: Context,
        alarms: List<TeacherAlarm>,
        holidayConfig: HolidayConfig
    ) {
        val appContext = context.applicationContext
        ensureAlarmNotificationChannel(appContext)
        saveCache(appContext, alarms, holidayConfig)
        scheduleFromList(appContext, alarms, holidayConfig)
    }

    fun rescheduleAllFromCache(context: Context) {
        val appContext = context.applicationContext
        ensureAlarmNotificationChannel(appContext)
        val alarms = loadCachedAlarms(appContext)
        val holidayConfig = loadCachedHolidayConfig(appContext)
        scheduleFromList(appContext, alarms, holidayConfig)
    }

    fun isTodaySkippedForHolidays(context: Context): Boolean {
        val holidayConfig = loadCachedHolidayConfig(context.applicationContext)
        return holidayConfig.matchForDate(System.currentTimeMillis()) != null
    }

    fun rescheduleSingleFromCache(context: Context, alarmId: String) {
        val appContext = context.applicationContext
        val alarms = loadCachedAlarms(appContext)
        val holidayConfig = loadCachedHolidayConfig(appContext)
        val target = alarms.firstOrNull { it.id == alarmId } ?: return
        if (!target.enabled) return
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        scheduleRegularAlarm(appContext, alarmManager, target, holidayConfig, forceNextDay = true)
    }

    private fun scheduleFromList(
        context: Context,
        alarms: List<TeacherAlarm>,
        holidayConfig: HolidayConfig
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_ACTIVE_IDS, emptySet()).orEmpty()
        val activeAlarms = alarms.filter { it.enabled && it.id.isNotBlank() }
        val newActiveIds = activeAlarms.map { it.id }.toSet()

        (previousIds - newActiveIds).forEach { staleId ->
            cancelRegularAlarm(context, alarmManager, staleId)
            cancelSnooze(context, staleId)
        }

        activeAlarms.forEach { alarm ->
            scheduleRegularAlarm(context, alarmManager, alarm, holidayConfig, forceNextDay = false)
        }

        prefs.edit().putStringSet(KEY_ACTIVE_IDS, newActiveIds).apply()
    }

    fun computeNextTriggerMillis(
        alarm: TeacherAlarm,
        holidayConfig: HolidayConfig,
        nowMillis: Long = System.currentTimeMillis(),
        forceNextDay: Boolean = false
    ): Long? {
        val activeDays = alarm.sortedActiveDays
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, alarm.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
        }
        val startOffset = if (forceNextDay || cal.timeInMillis <= nowMillis + 3_000L) 1 else 0
        cal.add(Calendar.DAY_OF_YEAR, startOffset)

        for (dayStep in 0..370) {
            val candidateMillis = cal.timeInMillis
            val isoDay = ScheduleDay.fromDateMillis(candidateMillis).isoDay
            val dayMatches = activeDays.isEmpty() || isoDay in activeDays
            val blockedByHoliday = alarm.skipHolidays && holidayConfig.matchForDate(candidateMillis) != null
            if (dayMatches && !blockedByHoliday) {
                return candidateMillis
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return null
    }

    private fun scheduleRegularAlarm(
        context: Context,
        alarmManager: AlarmManager,
        alarm: TeacherAlarm,
        holidayConfig: HolidayConfig,
        forceNextDay: Boolean
    ) {
        val triggerAt = computeNextTriggerMillis(
            alarm = alarm,
            holidayConfig = holidayConfig,
            forceNextDay = forceNextDay
        ) ?: run {
            cancelRegularAlarm(context, alarmManager, alarm.id)
            return
        }

        val intent = buildAlarmIntent(
            context = context,
            payload = ActiveAlarmPayload(
                alarmId = alarm.id,
                title = alarm.title,
                category = alarm.category,
                hour = alarm.hour,
                minute = alarm.minute,
                snoozeMinutes = alarm.safeSnoozeMinutes,
                soundUri = alarm.soundUri,
                soundTitle = alarm.displaySoundTitle,
                vibrate = alarm.vibrate,
                notes = alarm.notes,
                snoozeCount = 0,
                isTest = false
            ),
            isSnooze = false,
            skipHolidays = alarm.skipHolidays
        )

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            regularRequestCode(alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleWithAlarmManager(context, alarmManager, triggerAt, pendingIntent)
    }

    fun scheduleSnooze(
        context: Context,
        payload: ActiveAlarmPayload,
        snoozeMinutes: Int = payload.snoozeMinutes.coerceIn(1, 60)
    ): Long {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return System.currentTimeMillis()
        val safeMinutes = snoozeMinutes.coerceIn(1, 60)
        val triggerAt = System.currentTimeMillis() + safeMinutes * 60_000L

        val nextPayload = payload.copy(
            snoozeMinutes = safeMinutes,
            snoozeCount = payload.snoozeCount + 1,
            isTest = false
        )

        val intent = buildAlarmIntent(
            context = appContext,
            payload = nextPayload,
            isSnooze = true,
            skipHolidays = false
        )
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            snoozeRequestCode(payload.alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleWithAlarmManager(appContext, alarmManager, triggerAt, pendingIntent)
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("$KEY_SNOOZE_PREFIX${payload.alarmId}", triggerAt)
            .apply()
        return triggerAt
    }

    fun cancelSnooze(context: Context, alarmId: String) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val intent = Intent(appContext, TeacherAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            snoozeRequestCode(alarmId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null && alarmManager != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_SNOOZE_PREFIX$alarmId")
            .apply()
    }

    fun clearSnoozeMarker(context: Context, alarmId: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_SNOOZE_PREFIX$alarmId")
            .apply()
    }

    fun activeSnoozeUntilMillis(context: Context, alarmId: String): Long? {
        val until = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("$KEY_SNOOZE_PREFIX$alarmId", 0L)
        return if (until > System.currentTimeMillis()) until else null
    }

    fun triggerTestAlarm(context: Context, alarm: TeacherAlarm) {
        val appContext = context.applicationContext
        ensureAlarmNotificationChannel(appContext)
        val serviceIntent = Intent(appContext, TeacherAlarmService::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id.ifBlank { "test_alarm" })
            putExtra(EXTRA_TITLE, alarm.title.ifBlank { "Tes Alarm PenGuru" })
            putExtra(EXTRA_CATEGORY, alarm.category)
            putExtra(EXTRA_HOUR, alarm.hour)
            putExtra(EXTRA_MINUTE, alarm.minute)
            putExtra(EXTRA_SNOOZE_MINUTES, alarm.safeSnoozeMinutes)
            putExtra(EXTRA_SOUND_URI, alarm.soundUri)
            putExtra(EXTRA_SOUND_TITLE, alarm.displaySoundTitle)
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
            putExtra(EXTRA_NOTES, alarm.notes)
            putExtra(EXTRA_SNOOZE_COUNT, 0)
            putExtra(EXTRA_IS_TEST, true)
        }
        ContextCompat.startForegroundService(appContext, serviceIntent)
    }

    private fun cancelRegularAlarm(context: Context, alarmManager: AlarmManager, alarmId: String) {
        val intent = Intent(context, TeacherAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            regularRequestCode(alarmId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleWithAlarmManager(
        context: Context,
        alarmManager: AlarmManager,
        triggerAt: Long,
        pendingIntent: PendingIntent
    ) {
        try {
            if (canScheduleExactAlarms(context)) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    999001,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
                alarmManager.setAlarmClock(info, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to setAndAllowWhileIdle", e)
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } catch (ex: Exception) {
                Log.w(TAG, "Unable to schedule alarm", ex)
            }
        }
    }

    private fun buildAlarmIntent(
        context: Context,
        payload: ActiveAlarmPayload,
        isSnooze: Boolean,
        skipHolidays: Boolean
    ): Intent = Intent(context, TeacherAlarmReceiver::class.java).apply {
        action = ACTION_TRIGGER_ALARM
        putExtra(EXTRA_ALARM_ID, payload.alarmId)
        putExtra(EXTRA_TITLE, payload.title)
        putExtra(EXTRA_CATEGORY, payload.category)
        putExtra(EXTRA_HOUR, payload.hour)
        putExtra(EXTRA_MINUTE, payload.minute)
        putExtra(EXTRA_SNOOZE_MINUTES, payload.snoozeMinutes)
        putExtra(EXTRA_SOUND_URI, payload.soundUri)
        putExtra(EXTRA_SOUND_TITLE, payload.soundTitle)
        putExtra(EXTRA_VIBRATE, payload.vibrate)
        putExtra(EXTRA_NOTES, payload.notes)
        putExtra(EXTRA_SNOOZE_COUNT, payload.snoozeCount)
        putExtra(EXTRA_IS_SNOOZE, isSnooze)
        putExtra(EXTRA_IS_TEST, payload.isTest)
        putExtra(EXTRA_SKIP_HOLIDAYS, skipHolidays)
    }

    private fun saveCache(
        context: Context,
        alarms: List<TeacherAlarm>,
        holidayConfig: HolidayConfig
    ) {
        val arr = JSONArray()
        alarms.forEach { alarm ->
            val obj = JSONObject().apply {
                put("id", alarm.id)
                put("title", alarm.title)
                put("category", alarm.category)
                put("hour", alarm.hour)
                put("minute", alarm.minute)
                put("activeDays", JSONArray(alarm.sortedActiveDays))
                put("enabled", alarm.enabled)
                put("snoozeMinutes", alarm.safeSnoozeMinutes)
                put("soundUri", alarm.soundUri)
                put("soundTitle", alarm.displaySoundTitle)
                put("skipHolidays", alarm.skipHolidays)
                put("vibrate", alarm.vibrate)
                put("notes", alarm.notes)
            }
            arr.put(obj)
        }
        val weeklyStr = holidayConfig.sortedWeeklyOffDays.joinToString(",")
        val entriesJson = JSONArray(holidayConfig.toEntriesStorageList()).toString()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ALARMS_JSON, arr.toString())
            .putString(KEY_HOLIDAY_WEEKLY, weeklyStr)
            .putString(KEY_HOLIDAY_ENTRIES, entriesJson)
            .apply()
    }

    private fun loadCachedAlarms(context: Context): List<TeacherAlarm> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ALARMS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val daysArr = obj.optJSONArray("activeDays")
                    val days = buildList {
                        if (daysArr != null) {
                            for (j in 0 until daysArr.length()) {
                                val d = daysArr.optInt(j, -1)
                                if (d in 1..7) add(d)
                            }
                        }
                    }
                    add(
                        TeacherAlarm(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            category = obj.optString("category", AlarmCategory.LAINNYA.name),
                            hour = obj.optInt("hour", 6),
                            minute = obj.optInt("minute", 30),
                            activeDays = days,
                            enabled = obj.optBoolean("enabled", true),
                            snoozeMinutes = obj.optInt("snoozeMinutes", 10),
                            soundUri = obj.optString("soundUri"),
                            soundTitle = obj.optString("soundTitle", "Default Alarm HP"),
                            skipHolidays = obj.optBoolean("skipHolidays", true),
                            vibrate = obj.optBoolean("vibrate", true),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached alarms", e)
            emptyList()
        }
    }

    private fun loadCachedHolidayConfig(context: Context): HolidayConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val weeklyRaw = prefs.getString(KEY_HOLIDAY_WEEKLY, null)
        val weekly = if (weeklyRaw == null) {
            listOf(ScheduleDay.MINGGU.isoDay)
        } else {
            weeklyRaw.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }
        }
        val entriesRaw = prefs.getString(KEY_HOLIDAY_ENTRIES, null)
        val entries = try {
            if (entriesRaw.isNullOrBlank()) {
                emptyList()
            } else {
                val arr = JSONArray(entriesRaw)
                buildList {
                    for (i in 0 until arr.length()) {
                        HolidayEntry.fromStorageString(arr.optString(i))?.let { add(it) }
                    }
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
        return HolidayConfig(weeklyOffDays = weekly, entries = entries, isSaved = true)
    }

    fun regularRequestCode(alarmId: String): Int =
        400_000 + ((alarmId.hashCode() and 0x0FFF_FFFF) % 200_000)

    fun snoozeRequestCode(alarmId: String): Int =
        650_000 + ((alarmId.hashCode() and 0x0FFF_FFFF) % 200_000)

    fun extractPayload(intent: Intent): ActiveAlarmPayload = ActiveAlarmPayload(
        alarmId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty().ifBlank { "alarm" },
        title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Alarm PenGuru" },
        category = intent.getStringExtra(EXTRA_CATEGORY).orEmpty().ifBlank { AlarmCategory.LAINNYA.name },
        hour = intent.getIntExtra(EXTRA_HOUR, 6),
        minute = intent.getIntExtra(EXTRA_MINUTE, 30),
        snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 10).coerceIn(1, 60),
        soundUri = intent.getStringExtra(EXTRA_SOUND_URI).orEmpty(),
        soundTitle = intent.getStringExtra(EXTRA_SOUND_TITLE).orEmpty().ifBlank { "Default Alarm HP" },
        vibrate = intent.getBooleanExtra(EXTRA_VIBRATE, true),
        notes = intent.getStringExtra(EXTRA_NOTES).orEmpty(),
        snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0),
        isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
    )
}
