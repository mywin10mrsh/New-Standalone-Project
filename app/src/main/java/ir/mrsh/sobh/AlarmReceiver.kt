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

        // A fresh task prevents Android from reusing a stale screen beneath the keyguard.
        val alarmScreen = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
        }

        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE

        // Android 15+ target-SDK apps must explicitly delegate background-activity
        // launch privileges when creating a PendingIntent for a system-triggered alarm.
        // Without this opt-in, Android can block the full-screen Activity launch.
        val fullScreenPendingIntent = if (Build.VERSION.SDK_INT >= 35) {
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
            .setSilent(true)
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
        // Use a fresh silent channel so an old user-modified channel cannot keep
        // the alert below HIGH importance. The ringtone remains in AlarmSoundService.
        const val CHANNEL_ID = "sunrise_wakeup_single_sound_v4"
        const val NOTIFICATION_ID = 4202

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "اعلان بی‌صدای آلارم سپیده‌دم",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "صدای آلارم فقط از صدای انتخاب‌شده داخل برنامه پخش می‌شود."
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
