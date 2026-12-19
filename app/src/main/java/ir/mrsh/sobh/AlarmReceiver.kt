package ir.mrsh.sobh

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != AlarmScheduler.ACTION_ALARM && action != AlarmScheduler.ACTION_TEST) return

        if (action == AlarmScheduler.ACTION_ALARM && !AppPrefs.areAlarmsEnabled(context)) return
        if (action == AlarmScheduler.ACTION_TEST && !AppPrefs.isTestArmed(context)) return
        if (action == AlarmScheduler.ACTION_TEST) AppPrefs.setTestArmed(context, false)

        ensureChannel(context)

        // Only the daily sunrise alarm schedules the next sunrise. Test alarms stay isolated.
        if (action == AlarmScheduler.ACTION_ALARM) {
            AppPrefs.location(context)?.let { (latitude, longitude) ->
                AlarmScheduler.scheduleNext(context, latitude, longitude)
            }
        }

        // Keep playback in a foreground service so the alarm continues even if the UI
        // cannot be launched as a full-screen activity by the operating system.
        try {
            AlarmSoundService.start(context)
        } catch (_: Exception) {
            // The audible notification channel below is the fallback.
        }

        val alarmScreen = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = android.app.PendingIntent.getActivity(
            context,
            4201,
            alarmScreen,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("زمان بیداری")
            .setContentText("برای شروع روز آماده شو.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // The app checks notification access before enabling its alarms.
        }
    }

    companion object {
        // A new channel ID is intentional: the previous channel was explicitly silent.
        const val CHANNEL_ID = "sunrise_wakeup_audible_v2"
        const val NOTIFICATION_ID = 4202

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager
                val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val alarmAudioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "صدای آلارم بیداری سپیده‌دم",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "صدای هشدار و اعلان آلارم روزانه و آزمایشی"
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(alarmSound, alarmAudioAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 650, 350, 650, 650)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
