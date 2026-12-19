package ir.mrsh.sobh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

/**
 * Owns alarm audio independently of AlarmActivity, so playback survives screen/UI transitions.
 * The service is started by the exact alarm broadcast and stopped only when the user slides to dismiss.
 */
class AlarmSoundService : Service() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureServiceChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startForeground(SERVICE_NOTIFICATION_ID, buildForegroundNotification())
            acquireWakeLock()
            if (ringtone == null) startAlarmOutput()
        } catch (_: Exception) {
            stopAlarmOutput()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun buildForegroundNotification(): Notification {
        val openAlarm = PendingIntent.getActivity(
            this,
            4203,
            Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("آلارم سپیده‌دم در حال پخش است")
            .setContentText("برای قطع صدا، نوار صفحه آلارم را تا انتها بکش.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAlarm)
            .build()
    }

    private fun startAlarmOutput() {
        val prefs = getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE)
        val saved = prefs.getString(AppPrefs.SOUND_URI, null)
        val defaultAlarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val selectedUri = saved?.let { Uri.parse(it) } ?: defaultAlarm
        val selectedRingtone = try {
            selectedUri?.let { RingtoneManager.getRingtone(this, it) }
        } catch (_: Exception) {
            null
        }
        ringtone = selectedRingtone ?: defaultAlarm?.let {
            RingtoneManager.getRingtone(this, it)
        }

        ringtone?.let { tone ->
            try {
                tone.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tone.isLooping = true
                tone.play()
            } catch (_: Exception) {
                ringtone = null
            }
        }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 650, 350, 650, 650), 0)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 650, 350, 650, 650), 0)
            }
        } catch (_: SecurityException) {
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:SunriseAlarm"
            ).apply {
                setReferenceCounted(false)
                acquire(4 * 60 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmOutput() {
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        stopAlarmOutput()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "ir.mrsh.sobh.ACTION_START_ALARM_SOUND"
        const val ACTION_STOP = "ir.mrsh.sobh.ACTION_STOP_ALARM_SOUND"
        const val SERVICE_CHANNEL_ID = "sunrise_alarm_service_silent"
        const val SERVICE_NOTIFICATION_ID = 4203

        fun start(context: Context): Boolean {
            return try {
                val intent = Intent(context, AlarmSoundService::class.java).setAction(ACTION_START)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmSoundService::class.java))
        }

        private fun ensureServiceChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    SERVICE_CHANNEL_ID,
                    "پخش مداوم صدای آلارم",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "اعلان پایدار سرویس صدای آلارم"
                    setSound(null, null)
                    enableVibration(false)
                    lightColor = Color.TRANSPARENT
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
