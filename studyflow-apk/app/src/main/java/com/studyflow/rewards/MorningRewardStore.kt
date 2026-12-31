package com.studyflow.rewards

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

object MorningRewardStore {
    private const val FILE = "study_flow_morning_rewards"
    private const val KEY_DAILY_SPIN = "daily_spin"
    private const val KEY_CYCLE_START = "cycle_start"
    private const val KEY_HISTORY = "history"
    private const val KEY_CODES = "codes"
    private const val KEY_APP_MAP = "app_map"
    private const val KEY_LIVE_ACCESS = "live_access"
    private const val KEY_TEST_ACCESS = "test_access"

    data class Reward(val id: String, val title: String, val needsApp: Boolean)

    val rewards = listOf(
        Reward("gapfilm", "۲۰ دقیقه انیمیشن از گپ‌فیلم", true),
        Reward("outdoor", "۲۰ دقیقه ورزش بیرون از خانه با موسیقی", false),
        Reward("youtube", "۲۰ دقیقه یوتیوب", true),
        Reward("game", "۲۰ دقیقه بازی", true),
        Reward("drawing", "۲۰ دقیقه نقاشی در گوشی", true),
        Reward("traditional_music", "۲۰ دقیقه موسیقی سنتی", true)
    )

    // Seven wheel slots in each seven-day cycle; YouTube has two slots.
    val wheelRewardIds = listOf(
        "gapfilm", "outdoor", "youtube", "game", "drawing", "traditional_music", "youtube"
    )

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun codeMap(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(KEY_CODES, "{}") ?: "{}") }.getOrElse { JSONObject() }

    fun isRealSpinTime(): Boolean {
        val now = LocalTime.now()
        return !now.isBefore(LocalTime.of(4, 0)) && !now.isAfter(LocalTime.of(7, 15))
    }

    fun isMorningCodeWindow(): Boolean {
        val now = LocalTime.now()
        return !now.isBefore(LocalTime.of(4, 0)) && now.isBefore(LocalTime.of(8, 0))
    }

    // Morning-wheel apps are blocked from 08:00 until 04:00 the next day.
    fun isMorningLockPeriod(): Boolean {
        val now = LocalTime.now()
        return !now.isBefore(LocalTime.of(8, 0)) || now.isBefore(LocalTime.of(4, 0))
    }

    fun isMappedMorningPackage(context: Context, packageName: String): Boolean {
        val apps = runCatching {
            JSONObject(prefs(context).getString(KEY_APP_MAP, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        val keys = apps.keys()
        while (keys.hasNext()) {
            if (apps.optString(keys.next()) == packageName) return true
        }
        return false
    }

    fun isMorningPackageLocked(context: Context, packageName: String): Boolean =
        isMorningLockPeriod() && isMappedMorningPackage(context, packageName)

    fun spin(context: Context, test: Boolean): JSONObject = synchronized(this) {
        val today = LocalDate.now()
        val p = prefs(context)
        if (!test) {
            if (!isRealSpinTime()) {
                return@synchronized JSONObject().put("ok", false)
                    .put("error", "گردونهٔ واقعی فقط از ساعت ۰۴:۰۰ تا ۰۷:۱۵ فعال است.")
            }
            if (p.getString(KEY_DAILY_SPIN, "") == today.toString()) {
                return@synchronized JSONObject().put("ok", false)
                    .put("error", "امروز یک بار گردونه را چرخانده‌ای؛ فردا دوباره می‌توانی.")
            }

            var cycleStart = runCatching { LocalDate.parse(p.getString(KEY_CYCLE_START, "")) }.getOrNull()
            if (cycleStart == null || !today.isBefore(cycleStart.plusDays(7))) {
                cycleStart = today
                p.edit().putString(KEY_CYCLE_START, today.toString()).putString(KEY_HISTORY, "[]").apply()
            }

            val history = runCatching { JSONArray(p.getString(KEY_HISTORY, "[]") ?: "[]") }.getOrElse { JSONArray() }
            val historyEntries = (0 until history.length()).map { history.optString(it) }
            val slotUsage = wheelRewardIds.mapIndexedNotNull { index, id ->
                if (id == "youtube" && historyEntries.count { it == "youtube" } >= 2) null
                else if (id != "youtube" && id in historyEntries) null
                else index
            }
            if (slotUsage.isEmpty()) {
                p.edit().putString(KEY_CYCLE_START, today.toString()).putString(KEY_HISTORY, "[]").apply()
                return@synchronized JSONObject().put("ok", false)
                    .put("error", "همهٔ گزینه‌های این چرخهٔ هفت‌روزه استفاده شده‌اند؛ چرخهٔ بعدی از فردا شروع می‌شود.")
            }
            val chosenSlot = slotUsage[SecureRandom().nextInt(slotUsage.size)]
            val chosenId = wheelRewardIds[chosenSlot]
            val chosen = rewards.first { it.id == chosenId }
            history.put(chosen.id)
            p.edit()
                .putString(KEY_DAILY_SPIN, today.toString())
                .putString(KEY_HISTORY, history.toString())
                .apply()
            JSONObject()
                .put("ok", true)
                .put("test", false)
                .put("id", chosen.id)
                .put("sectorIndex", chosenSlot)
                .put("title", chosen.title)
                .put("needsApp", chosen.needsApp)
                .put("minutes", 20)
                .put("expiresAt", LocalDateTime.of(today, LocalTime.of(8, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        } else {
            val chosenSlot = SecureRandom().nextInt(wheelRewardIds.size)
            val chosen = rewards.first { it.id == wheelRewardIds[chosenSlot] }
            JSONObject()
                .put("ok", true)
                .put("test", true)
                .put("id", chosen.id)
                .put("sectorIndex", chosenSlot)
                .put("title", chosen.title)
                .put("needsApp", chosen.needsApp)
                .put("minutes", 20)
                .put("expiresAt", System.currentTimeMillis() + 60L * 60L * 1000L)
        }
    }

    fun saveAppForReward(context: Context, rewardId: String, packageName: String) {
        val p = prefs(context)
        val apps = runCatching { JSONObject(p.getString(KEY_APP_MAP, "{}") ?: "{}") }.getOrElse { JSONObject() }
        apps.put(rewardId, packageName)
        p.edit().putString(KEY_APP_MAP, apps.toString()).apply()
    }

    fun appForReward(context: Context, rewardId: String): String? =
        runCatching { JSONObject(prefs(context).getString(KEY_APP_MAP, "{}") ?: "{}").optString(rewardId).takeIf { it.isNotBlank() } }.getOrNull()

    fun missingAppSelections(context: Context): List<Reward> =
        rewards.filter { it.needsApp && appForReward(context, it.id).isNullOrBlank() }

    fun createCode(context: Context, rewardId: String, packageName: String, test: Boolean, expiresAt: Long): String = synchronized(this) {
        val map = codeMap(context)
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        var code: String
        do {
            code = buildString { repeat(8) { append(chars[SecureRandom().nextInt(chars.length)]) } }
        } while (map.has(code))
        val record = JSONObject()
            .put("rewardId", rewardId)
            .put("packageName", packageName)
            .put("minutes", 20)
            .put("test", test)
            .put("expiresAt", if (test) System.currentTimeMillis() + 60L * 60L * 1000L else expiresAt)
            .put("used", false)
        map.put(code, record)
        prefs(context).edit().putString(KEY_CODES, map.toString()).apply()
        code
    }

    fun redeemCode(
        context: Context,
        rawCode: String,
        expectedTest: Boolean? = null,
        expectedPackageName: String? = null
    ): JSONObject = synchronized(this) {
        val code = rawCode.trim().uppercase(Locale.ROOT)
        if (!code.matches(Regex("[A-HJ-NP-Z2-9]{8}"))) {
            return@synchronized JSONObject().put("ok", false).put("error", "ساختار کد درست نیست؛ کد ۸ حرف و عدد دارد.")
        }
        val map = codeMap(context)
        val record = map.optJSONObject(code)
            ?: return@synchronized JSONObject().put("ok", false).put("error", "این کد شناخته نشد.")
        if (record.optBoolean("used")) {
            return@synchronized JSONObject().put("ok", false).put("error", "این کد قبلاً استفاده شده است.")
        }
        val test = record.optBoolean("test")
        if (expectedTest != null && test != expectedTest) {
            return@synchronized JSONObject().put("ok", false)
                .put("error", if (test) "این کد آزمایشی است؛ آن را در بخش کد آزمایشی وارد کن." else "این کد واقعی صبحگاهی است؛ آن را در بخش کد واقعی وارد کن.")
        }
        val now = System.currentTimeMillis()
        if (now >= record.optLong("expiresAt", 0L)) {
            return@synchronized JSONObject().put("ok", false).put("error", "مهلت استفاده از این کد تمام شده است.")
        }
        val packageName = record.optString("packageName")
        if (packageName.isBlank()) {
            return@synchronized JSONObject().put("ok", false).put("error", "برنامهٔ مربوط به این کد مشخص نیست.")
        }
        if (expectedPackageName != null && packageName != expectedPackageName) {
            return@synchronized JSONObject().put("ok", false)
                .put("error", "این کد برای برنامهٔ دیگری صادر شده است.")
        }

        // Test codes are validation-only: consume them and report success without granting app access.
        if (test) {
            record.put("used", true).put("usedAt", now)
            map.put(code, record)
            prefs(context).edit().putString(KEY_CODES, map.toString()).commit()
            return@synchronized JSONObject()
                .put("ok", true)
                .put("test", true)
                .put("packageName", packageName)
                .put("received", true)
        }

        val access = runCatching { JSONObject(prefs(context).getString(KEY_LIVE_ACCESS, "{}") ?: "{}") }.getOrElse { JSONObject() }
        val existing = access.optJSONObject(packageName) ?: JSONObject().put("remainingMs", 0L).put("expiresAt", 0L)
        val oldExpiry = existing.optLong("expiresAt", 0L)
        existing.put("remainingMs", existing.optLong("remainingMs", 0L) + 20L * 60L * 1000L)
            .put("grantedMs", existing.optLong("grantedMs", 0L) + 20L * 60L * 1000L)
            .put("grantedAt", now)
            .put("expiresAt", maxOf(oldExpiry, record.optLong("expiresAt")))
        access.put(packageName, existing)
        record.put("used", true).put("usedAt", now)
        map.put(code, record)
        prefs(context).edit()
            .putString(KEY_LIVE_ACCESS, access.toString())
            .putString(KEY_CODES, map.toString())
            .commit()
        JSONObject().put("ok", true).put("test", false).put("packageName", packageName)
            .put("minutes", 20).put("remainingMs", existing.optLong("remainingMs"))
    }

    fun trackedPackages(context: Context): Set<String> {
        val now = System.currentTimeMillis()
        val result = mutableSetOf<String>()
        if (isMorningLockPeriod()) {
            val apps = runCatching {
                JSONObject(prefs(context).getString(KEY_APP_MAP, "{}") ?: "{}")
            }.getOrElse { JSONObject() }
            val keys = apps.keys()
            while (keys.hasNext()) {
                val pkg = apps.optString(keys.next())
                if (pkg.isNotBlank()) result.add(pkg)
            }
        }
        for (key in listOf(KEY_LIVE_ACCESS, KEY_TEST_ACCESS)) {
            val access = runCatching { JSONObject(prefs(context).getString(key, "{}") ?: "{}") }.getOrElse { JSONObject() }
            val iterator = access.keys()
            while (iterator.hasNext()) {
                val pkg = iterator.next()
                val record = access.optJSONObject(pkg) ?: continue
                if (now < record.optLong("expiresAt", 0L)) result.add(pkg)
            }
        }
        return result
    }

    fun latestMorningAccessStatus(context: Context): JSONObject? {
        val mapped = runCatching {
            val apps = JSONObject(prefs(context).getString(KEY_APP_MAP, "{}") ?: "{}")
            val packages = mutableSetOf<String>()
            val keys = apps.keys()
            while (keys.hasNext()) packages.add(apps.optString(keys.next()))
            packages
        }.getOrElse { emptySet() }
        if (mapped.isEmpty()) return null
        val access = runCatching {
            JSONObject(prefs(context).getString(KEY_LIVE_ACCESS, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        var best: JSONObject? = null
        val keys = access.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            if (pkg !in mapped) continue
            val record = access.optJSONObject(pkg) ?: continue
            if (record.optLong("grantedAt", 0L) <= 0L) continue
            if (best == null || record.optLong("grantedAt") > best!!.optLong("grantedAt")) {
                best = JSONObject(record.toString()).put("packageName", pkg)
            }
        }
        return best
    }

    fun hasActiveAccess(context: Context, packageName: String): Boolean {
        val now = System.currentTimeMillis()
        for (key in listOf(KEY_LIVE_ACCESS, KEY_TEST_ACCESS)) {
            val access = runCatching { JSONObject(prefs(context).getString(key, "{}") ?: "{}") }.getOrElse { JSONObject() }
            val record = access.optJSONObject(packageName) ?: continue
            if (now < record.optLong("expiresAt", 0L) && record.optLong("remainingMs", 0L) > 0L) return true
        }
        return false
    }

    fun consumeAccess(context: Context, packageName: String, elapsedMs: Long): Boolean = synchronized(this) {
        val now = System.currentTimeMillis()
        for (key in listOf(KEY_LIVE_ACCESS, KEY_TEST_ACCESS)) {
            val access = runCatching { JSONObject(prefs(context).getString(key, "{}") ?: "{}") }.getOrElse { JSONObject() }
            val record = access.optJSONObject(packageName) ?: continue
            if (now >= record.optLong("expiresAt", 0L)) continue
            val remaining = record.optLong("remainingMs", 0L).coerceAtLeast(0L)
            if (remaining <= 0L) continue
            val updated = (remaining - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)
            record.put("remainingMs", updated)
                .put("lastUsedAt", now)
            access.put(packageName, record)
            prefs(context).edit().putString(key, access.toString()).apply()
            return@synchronized updated > 0L
        }
        false
    }
}
