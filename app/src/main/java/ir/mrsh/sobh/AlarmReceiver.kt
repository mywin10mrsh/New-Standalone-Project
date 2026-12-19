package ir.mrsh.sobh

import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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

        // Keep the next daily alarm scheduled before displaying the current one.
        if (action == AlarmScheduler.ACTION_ALARM) {
            AppPrefs.location(context)?.let { (latitude, longitude) ->
                AlarmScheduler.scheduleNext(context, latitude, longitude)
            }
        }

        // Match the proven نماز من flow: a high-priority full-screen notification
        // launches AlarmActivity, and the Activity itself owns the looping ringtone.
        val alarmScreen = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE

        val fullScreenPendingIntent = if (Build.VERSION.SDK_INT >= 34) {
            val options = ActivityOptions.makeBasic().apply {
                pendingIntentCreatorBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            PendingIntent.getActivity(
                context, 4201, alarmScreen, pendingIntentFlags, options.toBundle()
            )
        } else {
            PendingIntent.getActivity(context, 4201, alarmScreen, pendingIntentFlags)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("زمان بیداری")
            .setContentText("برای شروع روز آماده شو.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission is needed by Android to show the full-screen Activity.
        }
    }

    companion object {
        // New ID is intentional: Android notification-channel sound settings are immutable.
        const val CHANNEL_ID = "sunrise_wakeup_alarm_v7"
        const val NOTIFICATION_ID = 4202

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "هشدار بیدارباش سپیده‌دم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "هشدار صوتی و نمایش تمام‌صفحهٔ آلارم سپیده‌دم"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 500)
                // Do not silence this channel. It is the audible safety net if Android
                // does not launch the full-screen Activity for any reason.
            }
            manager.createNotificationChannel(channel)
        }
    }
}
