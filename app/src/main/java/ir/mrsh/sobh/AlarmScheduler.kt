package ir.mrsh.sobh

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object AlarmScheduler {
    const val ACTION_ALARM = "ir.mrsh.sobh.ACTION_SUNRISE_ALARM"
    const val ACTION_TEST = "ir.mrsh.sobh.ACTION_TEST_ALARM"
    private const val ALARM_REQUEST_CODE = 4107
    private const val MAIN_REQUEST_CODE = 4108
    private const val TEST_REQUEST_CODE = 4109

    fun scheduleNext(context: Context, latitude: Double, longitude: Double): Long? {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) return null

        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = LocalDate.now(zone)

        val trigger = sequenceOf(today, today.plusDays(1), today.plusDays(2))
            .mapNotNull { date ->
                SunriseCalculator.sunrise(date, latitude, longitude, zone)
                    ?.minusMinutes(30)
                    ?.toInstant()
            }
            .firstOrNull { it.isAfter(now) }
            ?: return null

        val alarmPendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showPendingIntent = PendingIntent.getActivity(
            context,
            MAIN_REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(trigger.toEpochMilli(), showPendingIntent),
                alarmPendingIntent
            )
        } catch (_: SecurityException) {
            return null
        }
        return trigger.toEpochMilli()
    }

    /** Separate request code/action keeps the one-minute test independent of the daily alarm. */
    fun scheduleTest(context: Context): Long? {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) return null

        val trigger = System.currentTimeMillis() + 60 * 1000L
        val alarmPendingIntent = PendingIntent.getBroadcast(
            context,
            TEST_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEST),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showPendingIntent = PendingIntent.getActivity(
            context,
            MAIN_REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(trigger, showPendingIntent),
                alarmPendingIntent
            )
        } catch (_: SecurityException) {
            AppPrefs.setTestArmed(context, false)
            return null
        }
        AppPrefs.setTestArmed(context, true)
        return trigger
    }


    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val dailyIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val testIntent = PendingIntent.getBroadcast(
            context,
            TEST_REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEST),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(dailyIntent)
        alarmManager.cancel(testIntent)
        dailyIntent.cancel()
        testIntent.cancel()
        AppPrefs.setAlarmsEnabled(context, false)
        AppPrefs.setTestArmed(context, false)
        AlarmSoundService.stop(context)
        androidx.core.app.NotificationManagerCompat.from(context)
            .cancel(AlarmReceiver.NOTIFICATION_ID)
        androidx.core.app.NotificationManagerCompat.from(context)
            .cancel(AlarmSoundService.SERVICE_NOTIFICATION_ID)
    }

    fun formatTrigger(epochMillis: Long): String {
        return DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMillis))
    }
}
