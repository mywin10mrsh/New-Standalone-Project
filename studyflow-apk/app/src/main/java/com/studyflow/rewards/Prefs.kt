package com.studyflow.rewards

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object Prefs {
    private const val FILE = "study_flow_rewards"
    private const val KEY_WALLET_MINUTES = "wallet_minutes"
    private const val KEY_WALLET_DAY = "wallet_day"
    private const val KEY_WALLET_EVENTS = "wallet_events"
    private const val KEY_WALLET_HISTORY = "wallet_history"
    private const val KEY_USED_TEST_QR_IDS = "used_test_qr_ids"
    private val walletLock = Any()

    private fun p(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun selectedPackages(context: Context): Set<String> =
        p(context).getStringSet("selected_packages", emptySet())?.toSet() ?: emptySet()

    fun saveSelectedPackages(context: Context, values: Set<String>) {
        p(context).edit().putStringSet("selected_packages", values.toSet()).apply()
    }

    fun monitoring(context: Context): Boolean = p(context).getBoolean("monitoring", false)
    fun setMonitoring(context: Context, value: Boolean) { p(context).edit().putBoolean("monitoring", value).apply() }

    private fun ensureDay(context: Context) {
        val prefs = p(context)
        val today = java.time.LocalDate.now().toString()
        val edit = prefs.edit()
        var changed = false

        if (prefs.getString("reward_day", "") != today) {
            edit.putString("reward_day", today)
                .putLong("remaining_ms", 0L)
                .putLong("last_tick", 0L)
            changed = true
        }

        // A missing wallet_day means this balance came from an older app version
        // and cannot be proven to belong to today, so expire it during migration.
        if (prefs.getString(KEY_WALLET_DAY, "") != today) {
            edit.putString(KEY_WALLET_DAY, today)
                .putInt(KEY_WALLET_MINUTES, 0)
            changed = true
        }

        if (changed) edit.apply()
    }

    fun remaining(context: Context): Long {
        ensureDay(context)
        return p(context).getLong("remaining_ms", 0L).coerceAtLeast(0L)
    }

    fun setRemaining(context: Context, value: Long) {
        ensureDay(context)
        p(context).edit().putLong("remaining_ms", value.coerceAtLeast(0L)).apply()
    }

    fun addReward(context: Context, minutes: Int) {
        ensureDay(context)
        setRemaining(context, remaining(context) + minutes.coerceIn(1, 120) * 60_000L)
    }

    fun walletBalanceMinutes(context: Context): Int {
        ensureDay(context)
        return p(context).getInt(KEY_WALLET_MINUTES, 0).coerceAtLeast(0)
    }

    fun consumeTestQrOnce(context: Context, eventId: String): Boolean = synchronized(walletLock) {
        if (!eventId.matches(Regex("[a-fA-F0-9]{32}"))) return@synchronized false
        val prefs = p(context)
        val used = prefs.getStringSet(KEY_USED_TEST_QR_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (eventId in used) return@synchronized false
        used.add(eventId)
        prefs.edit().putStringSet(KEY_USED_TEST_QR_IDS, used.toSet()).commit()
    }

    fun depositReward(context: Context, eventId: String, date: String, part: Int, minutes: Int): JSONObject =
        synchronized(walletLock) {
            ensureDay(context)
            val today = java.time.LocalDate.now().toString()
            if (date != today) {
                return@synchronized JSONObject()
                    .put("ok", false)
                    .put("expired", true)
                    .put("walletMinutes", walletBalanceMinutes(context))
                    .put("creditedMinutes", 0)
            }
            val prefs = p(context)
            val events = runCatching { JSONObject(prefs.getString(KEY_WALLET_EVENTS, "{}") ?: "{}") }
                .getOrElse { JSONObject() }
            val history = runCatching { JSONArray(prefs.getString(KEY_WALLET_HISTORY, "[]") ?: "[]") }
                .getOrElse { JSONArray() }
            val existing = events.optJSONObject(eventId)
            if (existing != null) {
                return@synchronized JSONObject()
                    .put("ok", true)
                    .put("duplicate", true)
                    .put("walletMinutes", walletBalanceMinutes(context))
                    .put("creditedMinutes", existing.optInt("minutes", 0))
            }

            val safeMinutes = minutes.coerceIn(1, 120)
            val entry = JSONObject()
                .put("eventId", eventId)
                .put("date", date)
                .put("part", part)
                .put("minutes", safeMinutes)
                .put("savedAt", System.currentTimeMillis())
            events.put(eventId, entry)
            history.put(entry)
            val trimmed = JSONArray()
            val start = (history.length() - 150).coerceAtLeast(0)
            for (i in start until history.length()) trimmed.put(history.getJSONObject(i))
            val balance = walletBalanceMinutes(context) + safeMinutes
            prefs.edit()
                .putString(KEY_WALLET_EVENTS, events.toString())
                .putString(KEY_WALLET_HISTORY, trimmed.toString())
                .putInt(KEY_WALLET_MINUTES, balance)
                .putString(KEY_WALLET_DAY, today)
                .commit()
            JSONObject()
                .put("ok", true)
                .put("duplicate", false)
                .put("walletMinutes", balance)
                .put("creditedMinutes", safeMinutes)
        }

    fun walletHistory(context: Context): List<JSONObject> {
        ensureDay(context)
        val raw = p(context).getString(KEY_WALLET_HISTORY, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (array.length() - 1 downTo 0).mapNotNull { index ->
            runCatching { array.getJSONObject(index) }.getOrNull()
        }
    }

    fun activateWallet(context: Context): Int = synchronized(walletLock) {
        ensureDay(context)
        val prefs = p(context)
        val wallet = prefs.getInt(KEY_WALLET_MINUTES, 0).coerceAtLeast(0)
        if (wallet <= 0) return@synchronized 0
        val active = prefs.getLong("remaining_ms", 0L).coerceAtLeast(0L)
        prefs.edit()
            .putLong("remaining_ms", active + wallet * 60_000L)
            .putInt(KEY_WALLET_MINUTES, 0)
            .commit()
        wallet
    }
}
