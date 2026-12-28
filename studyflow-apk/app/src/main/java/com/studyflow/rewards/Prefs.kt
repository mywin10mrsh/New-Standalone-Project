package com.studyflow.rewards

import android.content.Context
import java.time.LocalDate

object Prefs {
    private const val FILE = "study_flow_rewards"
    private fun p(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun selectedPackages(context: Context): Set<String> = p(context).getStringSet("selected_packages", emptySet())?.toSet() ?: emptySet()
    fun saveSelectedPackages(context: Context, values: Set<String>) { p(context).edit().putStringSet("selected_packages", values.toSet()).apply() }
    fun monitoring(context: Context): Boolean = p(context).getBoolean("monitoring", false)
    fun setMonitoring(context: Context, value: Boolean) { p(context).edit().putBoolean("monitoring", value).apply() }

    private fun ensureDay(context: Context) {
        val today = LocalDate.now().toString()
        if (p(context).getString("reward_day", "") != today) {
            p(context).edit().putString("reward_day", today).putLong("remaining_ms", 0L).putLong("last_tick", 0L).apply()
        }
    }
    fun remaining(context: Context): Long { ensureDay(context); return p(context).getLong("remaining_ms", 0L).coerceAtLeast(0L) }
    fun setRemaining(context: Context, value: Long) { ensureDay(context); p(context).edit().putLong("remaining_ms", value.coerceAtLeast(0L)).apply() }
    fun addReward(context: Context, minutes: Int) { ensureDay(context); setRemaining(context, remaining(context) + minutes.coerceIn(1, 120) * 60_000L) }
}
