package com.example.reminder

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TeacherAlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentPayload: ActiveAlarmPayload? = null

    private val autoRepeatRunnable = Runnable {
        val payload = currentPayload ?: return@Runnable
        // If unanswered for 2 minutes, automatically schedule the next repeat snooze (default 10 min)
        if (!payload.isTest) {
            TeacherAlarmScheduler.scheduleSnooze(this, payload, payload.snoozeMinutes)
        }
        stopAlarmAndSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TeacherAlarmScheduler.ACTION_STOP_ALARM -> {
                val id = intent.getStringExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID)
                    ?: currentPayload?.alarmId
                if (!id.isNullOrBlank()) {
                    TeacherAlarmScheduler.cancelSnooze(this, id)
                }
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            TeacherAlarmScheduler.ACTION_SNOOZE_ALARM -> {
                val payload = currentPayload ?: TeacherAlarmScheduler.extractPayload(intent)
                TeacherAlarmScheduler.scheduleSnooze(this, payload, payload.snoozeMinutes)
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }

            else -> {
                val payload = intent?.let { TeacherAlarmScheduler.extractPayload(it) }
                    ?: return START_NOT_STICKY
                startRinging(payload)
                return START_NOT_STICKY
            }
        }
    }

    private fun startRinging(payload: ActiveAlarmPayload) {
        stopAudioAndVibration()
        mainHandler.removeCallbacks(autoRepeatRunnable)
        currentPayload = payload
        _activeAlarm.value = payload

        TeacherAlarmScheduler.ensureAlarmNotificationChannel(this)
        TeacherAlarmScheduler.clearSnoozeMarker(this, payload.alarmId)

        acquireShortWakeLock()
        val notification = buildRingingNotification(payload)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enter foreground for alarm service", e)
        }

        startLoopingAlarmSound(payload.soundUri)
        if (payload.vibrate) {
            startRepeatingVibration()
        }

        // Auto-repeat every snoozeMinutes (default 10 min) if untouched for 2 minutes
        mainHandler.postDelayed(autoRepeatRunnable, AUTO_REPEAT_TIMEOUT_MS)

        // Open full-screen ringing UI
        try {
            val activityIntent = buildRingingActivityIntent(payload)
            startActivity(activityIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to launch ringing activity directly; fullScreenIntent notification active", e)
        }
    }

    private fun buildRingingActivityIntent(payload: ActiveAlarmPayload): Intent =
        Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID, payload.alarmId)
            putExtra(TeacherAlarmScheduler.EXTRA_TITLE, payload.title)
            putExtra(TeacherAlarmScheduler.EXTRA_CATEGORY, payload.category)
            putExtra(TeacherAlarmScheduler.EXTRA_HOUR, payload.hour)
            putExtra(TeacherAlarmScheduler.EXTRA_MINUTE, payload.minute)
            putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_MINUTES, payload.snoozeMinutes)
            putExtra(TeacherAlarmScheduler.EXTRA_SOUND_URI, payload.soundUri)
            putExtra(TeacherAlarmScheduler.EXTRA_SOUND_TITLE, payload.soundTitle)
            putExtra(TeacherAlarmScheduler.EXTRA_VIBRATE, payload.vibrate)
            putExtra(TeacherAlarmScheduler.EXTRA_NOTES, payload.notes)
            putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_COUNT, payload.snoozeCount)
            putExtra(TeacherAlarmScheduler.EXTRA_IS_TEST, payload.isTest)
        }

    private fun buildRingingNotification(payload: ActiveAlarmPayload): android.app.Notification {
        val fullScreenPending = PendingIntent.getActivity(
            this,
            910_001,
            buildRingingActivityIntent(payload),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, TeacherAlarmReceiver::class.java).apply {
            action = TeacherAlarmScheduler.ACTION_SNOOZE_ALARM
            putExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID, payload.alarmId)
            putExtra(TeacherAlarmScheduler.EXTRA_TITLE, payload.title)
            putExtra(TeacherAlarmScheduler.EXTRA_CATEGORY, payload.category)
            putExtra(TeacherAlarmScheduler.EXTRA_HOUR, payload.hour)
            putExtra(TeacherAlarmScheduler.EXTRA_MINUTE, payload.minute)
            putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_MINUTES, payload.snoozeMinutes)
            putExtra(TeacherAlarmScheduler.EXTRA_SOUND_URI, payload.soundUri)
            putExtra(TeacherAlarmScheduler.EXTRA_SOUND_TITLE, payload.soundTitle)
            putExtra(TeacherAlarmScheduler.EXTRA_VIBRATE, payload.vibrate)
            putExtra(TeacherAlarmScheduler.EXTRA_NOTES, payload.notes)
            putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_COUNT, payload.snoozeCount)
        }
        val snoozePending = PendingIntent.getBroadcast(
            this,
            910_002,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TeacherAlarmReceiver::class.java).apply {
            action = TeacherAlarmScheduler.ACTION_STOP_ALARM
            putExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID, payload.alarmId)
        }
        val stopPending = PendingIntent.getBroadcast(
            this,
            910_003,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val repeatText = if (payload.snoozeCount > 0) " (Pengulangan ke-${payload.snoozeCount})" else ""
        val bodyText = buildString {
            if (payload.notes.isNotBlank()) {
                append(payload.notes)
            } else {
                append("Ketuk Tunda ${payload.snoozeMinutes} menit atau Matikan Alarm.")
            }
        }

        return NotificationCompat.Builder(this, TeacherAlarmScheduler.CHANNEL_ID_ALARM)
            .setSmallIcon(R.drawable.ic_notification_journal)
            .setContentTitle("${payload.title}$repeatText")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "Tunda ${payload.snoozeMinutes} mnt", snoozePending)
            .addAction(0, "Matikan", stopPending)
            .build()
    }

    private fun startLoopingAlarmSound(customUriStr: String) {
        val candidateUris = buildList<Uri> {
            if (customUriStr.isNotBlank()) {
                try {
                    add(Uri.parse(customUriStr))
                } catch (_: Exception) {
                }
            }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
        }.distinct()

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidateUris) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@TeacherAlarmService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                Log.w(TAG, "MediaPlayer failed for uri $uri, trying next fallback", e)
            }
        }

        // Last-resort Ringtone API fallback
        val fallbackUri = candidateUris.firstOrNull() ?: return
        try {
            val ringtone = RingtoneManager.getRingtone(this, fallbackUri)
            if (ringtone != null) {
                ringtone.audioAttributes = attrs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = true
                }
                ringtone.play()
                fallbackRingtone = ringtone
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fallback ringtone failed", e)
        }
    }

    private fun startRepeatingVibration() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return
            vibrator = vib
            val pattern = longArrayOf(0L, 650L, 400L, 650L, 900L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start alarm vibration", e)
        }
    }

    private fun acquireShortWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PenGuru:AlarmRingingLock")
            wl.setReferenceCounted(false)
            wl.acquire(3 * 60 * 1000L)
            wakeLock = wl
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquisition skipped", e)
        }
    }

    private fun stopAudioAndVibration() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
        } finally {
            fallbackRingtone = null
        }

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        } finally {
            vibrator = null
        }
    }

    private fun stopAlarmAndSelf() {
        mainHandler.removeCallbacks(autoRepeatRunnable)
        stopAudioAndVibration()
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
        currentPayload = null
        _activeAlarm.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoRepeatRunnable)
        stopAudioAndVibration()
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wakeLock = null
        currentPayload = null
        _activeAlarm.value = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TeacherAlarmService"
        private const val NOTIFICATION_ID = 91_042
        private const val AUTO_REPEAT_TIMEOUT_MS = 2 * 60 * 1000L

        private val _activeAlarm = MutableStateFlow<ActiveAlarmPayload?>(null)
        val activeAlarm: StateFlow<ActiveAlarmPayload?> = _activeAlarm.asStateFlow()

        fun stopActiveAlarm(context: Context, alarmId: String? = null) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, TeacherAlarmService::class.java).apply {
                action = TeacherAlarmScheduler.ACTION_STOP_ALARM
                if (!alarmId.isNullOrBlank()) {
                    putExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                }
            }
            appContext.startService(intent)
        }

        fun snoozeActiveAlarm(context: Context, payload: ActiveAlarmPayload) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, TeacherAlarmService::class.java).apply {
                action = TeacherAlarmScheduler.ACTION_SNOOZE_ALARM
                putExtra(TeacherAlarmScheduler.EXTRA_ALARM_ID, payload.alarmId)
                putExtra(TeacherAlarmScheduler.EXTRA_TITLE, payload.title)
                putExtra(TeacherAlarmScheduler.EXTRA_CATEGORY, payload.category)
                putExtra(TeacherAlarmScheduler.EXTRA_HOUR, payload.hour)
                putExtra(TeacherAlarmScheduler.EXTRA_MINUTE, payload.minute)
                putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_MINUTES, payload.snoozeMinutes)
                putExtra(TeacherAlarmScheduler.EXTRA_SOUND_URI, payload.soundUri)
                putExtra(TeacherAlarmScheduler.EXTRA_SOUND_TITLE, payload.soundTitle)
                putExtra(TeacherAlarmScheduler.EXTRA_VIBRATE, payload.vibrate)
                putExtra(TeacherAlarmScheduler.EXTRA_NOTES, payload.notes)
                putExtra(TeacherAlarmScheduler.EXTRA_SNOOZE_COUNT, payload.snoozeCount)
            }
            appContext.startService(intent)
        }
    }
}
