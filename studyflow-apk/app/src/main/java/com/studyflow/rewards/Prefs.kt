package com.studyflow.rewards

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.json.JSONArray
import org.json.JSONObject

object Prefs {
    private const val FILE = "study_flow_rewards"
    private const val KEY_WALLET_MINUTES = "wallet_minutes"
    private const val KEY_WALLET_DAY = "wallet_day"
    private const val KEY_WALLET_EVENTS = "wallet_events"
    private const val KEY_WALLET_HISTORY = "wallet_history"
    private const val KEY_ACTIVE_TOTAL_MS = "active_total_ms"
    private const val KEY_USED_TEST_QR_IDS = "used_test_qr_ids"
    private const val KEY_SETTINGS_PIN_SALT = "settings_pin_salt"
    private const val KEY_SETTINGS_PIN_HASH = "settings_pin_hash"
    private const val KEY_VISIBLE_SELECTED_PACKAGE = "visible_selected_package"
    private const val TEST_PREFIX = "test_"
    private val walletLock = Any()

    private fun p(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun hasSettingsPin(context: Context): Boolean {
        val prefs = p(context)
        return !prefs.getString(KEY_SETTINGS_PIN_SALT, null).isNullOrBlank() &&
            !prefs.getString(KEY_SETTINGS_PIN_HASH, null).isNullOrBlank()
    }

    fun saveSettingsPin(context: Context, pin: String): Boolean = synchronized(walletLock) {
        if (pin.length !in 4..32) return@synchronized false
        return@synchronized try {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val hash = deriveSettingsPinHash(pin, salt)
            p(context).edit()
                .putString(KEY_SETTINGS_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(KEY_SETTINGS_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                .commit()
        } catch (_: Exception) {
            false
        }
    }

    fun verifySettingsPin(context: Context, pin: String): Boolean = synchronized(walletLock) {
        if (pin.length !in 4..32) return@synchronized false
        return@synchronized try {
            val prefs = p(context)
            val saltText = prefs.getString(KEY_SETTINGS_PIN_SALT, null) ?: return@synchronized false
            val hashText = prefs.getString(KEY_SETTINGS_PIN_HASH, null) ?: return@synchronized false
            val salt = Base64.decode(saltText, Base64.NO_WRAP)
            val expected = Base64.decode(hashText, Base64.NO_WRAP)
            val actual = deriveSettingsPinHash(pin, salt)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun deriveSettingsPinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun isTestMode(context: Context): Boolean = p(context).getBoolean("test_mode", false)

    private fun key(context: Context, realKey: String): String =
        if (isTestMode(context)) TEST_PREFIX + realKey else realKey

    private fun clearTestData(context: Context) {
        val prefs = p(context)
        prefs.edit()
            .remove(TEST_PREFIX + KEY_WALLET_MINUTES)
            .remove(TEST_PREFIX + KEY_WALLET_DAY)
            .remove(TEST_PREFIX + KEY_WALLET_EVENTS)
            .remove(TEST_PREFIX + KEY_WALLET_HISTORY)
            .remove(TEST_PREFIX + "reward_day")
            .remove(TEST_PREFIX + "remaining_ms")
            .remove(TEST_PREFIX + "last_tick")
            .remove(TEST_PREFIX + KEY_ACTIVE_TOTAL_MS)
            .remove(TEST_PREFIX + KEY_USED_TEST_QR_IDS)
            .commit()
    }

    fun setTestMode(context: Context, enabled: Boolean) = synchronized(walletLock) {
        val current = isTestMode(context)
        if (current == enabled) return@synchronized
        if (enabled) {
            clearTestData(context)
            p(context).edit().putBoolean("test_mode", true).commit()
        } else {
            p(context).edit().putBoolean("test_mode", false).commit()
            clearTestData(context)
        }
    }

    fun selectedPackages(context: Context): Set<String> =
        p(context).getStringSet("selected_packages", emptySet())?.toSet() ?: emptySet()

    fun saveSelectedPackages(context: Context, values: Set<String>) {
        p(context).edit().putStringSet("selected_packages", values.toSet()).apply()
    }

    fun monitoring(context: Context): Boolean = p(context).getBoolean("monitoring", false)
    fun setMonitoring(context: Context, value: Boolean) {
        p(context).edit().putBoolean("monitoring", value).apply()
        if (!value) setVisibleSelectedPackage(context, null)
    }

    fun setVisibleSelectedPackage(context: Context, packageName: String?) {
        p(context).edit().putString(KEY_VISIBLE_SELECTED_PACKAGE, packageName).apply()
    }

    fun visibleSelectedPackage(context: Context): String? =
        p(context).getString(KEY_VISIBLE_SELECTED_PACKAGE, null)

    private fun ensureDay(context: Context) {
        val prefs = p(context)
        val today = java.time.LocalDate.now().toString()
        val walletDayKey = key(context, KEY_WALLET_DAY)
        val walletMinutesKey = key(context, KEY_WALLET_MINUTES)
        val rewardDayKey = key(context, "reward_day")
        val remainingKey = key(context, "remaining_ms")
        val lastTickKey = key(context, "last_tick")
        val edit = prefs.edit()
        var changed = false

        if (prefs.getString(rewardDayKey, "") != today) {
            edit.putString(rewardDayKey, today)
                .putLong(remainingKey, 0L)
                .putLong(lastTickKey, 0L)
                .putLong(key(context, KEY_ACTIVE_TOTAL_MS), 0L)
            changed = true
        }

        if (prefs.getString(walletDayKey, "") != today) {
            edit.putString(walletDayKey, today)
                .putInt(walletMinutesKey, 0)
            changed = true
        }
        if (changed) edit.apply()
    }

    fun remaining(context: Context): Long {
        ensureDay(context)
        return p(context).getLong(key(context, "remaining_ms"), 0L).coerceAtLeast(0L)
    }

    fun setRemaining(context: Context, value: Long) {
        ensureDay(context)
        p(context).edit().putLong(key(context, "remaining_ms"), value.coerceAtLeast(0L)).apply()
    }

    fun addReward(context: Context, minutes: Int) {
        ensureDay(context)
        setRemaining(context, remaining(context) + minutes.coerceIn(1, 120) * 60_000L)
    }

    fun walletBalanceMinutes(context: Context): Int {
        ensureDay(context)
        return p(context).getInt(key(context, KEY_WALLET_MINUTES), 0).coerceAtLeast(0)
    }

    fun activeUsedMillis(context: Context): Long {
        ensureDay(context)
        val prefs = p(context)
        val total = prefs.getLong(key(context, KEY_ACTIVE_TOTAL_MS), 0L).coerceAtLeast(0L)
        val left = remaining(context)
        return (total - left).coerceAtLeast(0L)
    }

    fun consumeTestQrOnce(context: Context, eventId: String): Boolean = synchronized(walletLock) {
        if (!eventId.matches(Regex("[a-fA-F0-9]{32}"))) return@synchronized false
        val prefs = p(context)
        val usedKey = key(context, KEY_USED_TEST_QR_IDS)
        val used = prefs.getStringSet(usedKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (eventId in used) return@synchronized false
        used.add(eventId)
        prefs.edit().putStringSet(usedKey, used.toSet()).commit()
    }

    fun depositReward(
        context: Context,
        eventId: String,
        date: String,
        phase: Int,
        minutes: Int,
        testReward: Boolean
    ): JSONObject = synchronized(walletLock) {
        ensureDay(context)
        val testMode = isTestMode(context)
        if (testMode != testReward) {
            return@synchronized JSONObject()
                .put("ok", false)
                .put("wrongMode", true)
                .put("walletMinutes", walletBalanceMinutes(context))
                .put("creditedMinutes", 0)
        }

        val today = java.time.LocalDate.now().toString()
        if (date != today) {
            return@synchronized JSONObject()
                .put("ok", false)
                .put("expired", true)
                .put("walletMinutes", walletBalanceMinutes(context))
                .put("creditedMinutes", 0)
        }

        if (phase !in 1..2 || minutes !in 5..300 || minutes % 5 != 0) {
            return@synchronized JSONObject().put("ok", false).put("invalid", true)
        }

        val prefs = p(context)
        val eventsKey = key(context, KEY_WALLET_EVENTS)
        val historyKey = key(context, KEY_WALLET_HISTORY)
        val walletKey = key(context, KEY_WALLET_MINUTES)
        val walletDayKey = key(context, KEY_WALLET_DAY)
        val events = runCatching { JSONObject(prefs.getString(eventsKey, "{}") ?: "{}") }
            .getOrElse { JSONObject() }
        val history = runCatching { JSONArray(prefs.getString(historyKey, "[]") ?: "[]") }
            .getOrElse { JSONArray() }
        val existing = events.optJSONObject(eventId)
        if (existing != null) {
            return@synchronized JSONObject()
                .put("ok", true)
                .put("duplicate", true)
                .put("walletMinutes", walletBalanceMinutes(context))
                .put("creditedMinutes", existing.optInt("minutes", 0))
        }

        val entry = JSONObject()
            .put("eventId", eventId)
            .put("date", date)
            .put("phase", phase)
            .put("minutes", minutes)
            .put("test", testReward)
            .put("savedAt", System.currentTimeMillis())
        events.put(eventId, entry)
        history.put(entry)
        val trimmed = JSONArray()
        val start = (history.length() - 150).coerceAtLeast(0)
        for (i in start until history.length()) trimmed.put(history.getJSONObject(i))
        val balance = walletBalanceMinutes(context) + minutes
        prefs.edit()
            .putString(eventsKey, events.toString())
            .putString(historyKey, trimmed.toString())
            .putInt(walletKey, balance)
            .putString(walletDayKey, today)
            .commit()
        JSONObject()
            .put("ok", true)
            .put("duplicate", false)
            .put("walletMinutes", balance)
            .put("creditedMinutes", minutes)
    }

    fun walletHistory(context: Context): List<JSONObject> {
        ensureDay(context)
        val raw = p(context).getString(key(context, KEY_WALLET_HISTORY), "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return (array.length() - 1 downTo 0).mapNotNull { index ->
            runCatching { array.getJSONObject(index) }.getOrNull()
        }
    }

    fun activateWallet(context: Context): Int = synchronized(walletLock) {
        ensureDay(context)
        val prefs = p(context)
        val walletKey = key(context, KEY_WALLET_MINUTES)
        val remainingKey = key(context, "remaining_ms")
        val wallet = prefs.getInt(walletKey, 0).coerceAtLeast(0)
        if (wallet <= 0) return@synchronized 0
        val active = prefs.getLong(remainingKey, 0L).coerceAtLeast(0L)
        val activeTotalKey = key(context, KEY_ACTIVE_TOTAL_MS)
        val activeTotal = prefs.getLong(activeTotalKey, 0L).coerceAtLeast(0L)
        prefs.edit()
            .putLong(remainingKey, active + wallet * 60_000L)
            .putLong(activeTotalKey, activeTotal + wallet * 60_000L)
            .putInt(walletKey, 0)
            .commit()
        wallet
    }
}
