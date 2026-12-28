package com.studyflow.rewards

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED && Prefs.monitoring(context)) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, AppWatcherService::class.java)) }
        }
    }
}
