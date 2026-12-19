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

        // Start audio FIRST. A setAlarmClock broadcast is allowed to start a
        // foreground service in the background, and the service acquires a wake lock.
        val serviceStarted = AlarmSoundService.start(context)

        ensureChannel(context)

        // Keep the next daily sunrise alarm scheduled without delaying audio startup.
        if (action == AlarmScheduler.ACTION_ALARM) {
            AppPrefs.location(context)?.let { (latitude, longitude) ->
                AlarmScheduler.scheduleNext(context, latitude, longitude)
            }
        }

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

        // If the looping service started, its audio is primary and this channel is silent.
        // If service launch failed, the notification channel itself plays the selected alarm.
        val channelId = if (serviceStarted) CHANNEL_ID else FALLBACK_CHANNEL_ID
        val notification = NotificationCompat.Builder(context, channelId)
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
            // Foreground service audio does not depend on notification permission.
        }
    }

    companion object {
        // Fresh IDs avoid inheriting older channel settings that may have been muted.
        const val CHANNEL_ID = "sunrise_wakeup_alarm_silent_v8"
        const val FALLBACK_CHANNEL_ID = "sunrise_wakeup_alarm_audible_v2"
        const val NOTIFICATION_ID = 4202

        private fun selectedAlarmUri(context: Context): Uri? {
            val saved = context.getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE)
                .getString(AppPrefs.SOUND_URI, null)
            return saved?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            val silent = NotificationChannel(
                CHANNEL_ID,
                "نمایش صفحهٔ آلارم سپیده‌دم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "صدای اصلی از سرویس پایدار آلارم پخش می‌شود."
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(silent)

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val audible = NotificationChannel(
                FALLBACK_CHANNEL_ID,
                "صدای پشتیبان آلارم سپیده‌دم",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "صدای پشتیبان هنگام شروع نشدن سرویس اصلی"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setSound(selectedAlarmUri(context), attributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 500)
            }
            manager.createNotificationChannel(audible)
        }
    }
}
