package ir.mrsh.sobh

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED
            )
        ) return

        if (!AppPrefs.areAlarmsEnabled(context)) return
        AppPrefs.location(context)?.let { (latitude, longitude) ->
            AlarmScheduler.scheduleNext(context, latitude, longitude)
        }
    }
}
