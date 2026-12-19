package ir.mrsh.sobh

import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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

        // Match the proven prayer-reminder flow: the full-screen Activity owns the
        // visible alarm and starts audio once it is foreground. Do not start a
        // mediaPlayback foreground service from this background receiver.
        val alarmScreen = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE

        // Android 15+ requires the PendingIntent creator to explicitly delegate
        // background-activity launch privileges for this user-requested alarm flow.
        val fullScreenPendingIntent = if (Build.VERSION.SDK_INT >= 34) {
            val options = ActivityOptions.makeBasic().apply {
                pendingIntentCreatorBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            PendingIntent.getActivity(
                context,
                4201,
                alarmScreen,
                pendingIntentFlags,
                options.toBundle()
            )
        } else {
            PendingIntent.getActivity(
                context,
                4201,
                alarmScreen,
                pendingIntentFlags
            )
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
            // Notification permission is checked before alarms are enabled.
        }
    }

    companion object {
        // A fresh HIGH-importance channel avoids stale user-modified channel settings.
        // Its fallback tone uses the same ringtone selected inside the app.
        const val CHANNEL_ID = "sunrise_wakeup_alarm_v5"
        const val NOTIFICATION_ID = 4202

        private fun selectedAlarmUri(context: Context): Uri? {
            val saved = context.getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE)
                .getString(AppPrefs.SOUND_URI, null)
            return saved?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_ID) != null) return

                val alarmAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "آلارم سپیده‌دم",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "آلارم بیدارباش با نمایش تمام‌صفحه"
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(selectedAlarmUri(context), alarmAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500, 500)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
