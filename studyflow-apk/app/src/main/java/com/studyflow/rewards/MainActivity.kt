package com.studyflow.rewards

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.util.Base64
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import org.json.JSONObject
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private val rewardScanner = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (contents != null) processRewardQr(contents)
    }
    private val rewardPublicKey = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA2tIcJj1oMYwqllCV/3TJsx6Z066EOTE2MeN05Xr/yAPccEZbimgRPeKEfQ/XDa5yzbbnFNcRgTMBTDqonF5AhctGoMM5nLOtR4JK2ZqWIWgzjgCFMArt3zrYpkiF+VppsJihnIW8DhXuH8rmuY+ni2l7oDvO/GNLnOM5rxu76EO/X2JLLVC9R325keCDcqO/0h+lY0VFd5v8TNv4NUqdZJ0Gryi7DaQELarrfG0hrGBGTwloKY8F/lNfj4aH9WrEJrHFH5BhLr1mpAsvzDkHo+dN83hwaubL7EPcH26izMzLUqOC0Fcw4GuQiCQd4QS9ok/q6Ad/Lo45RyPWyCQVSwIDAQAB"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) {
            refreshStatus()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(18))
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(20), dp(12) + bars.top, dp(20), dp(16) + bars.bottom)
            insets
        }
        val title = TextView(this).apply {
            text = "Study Flow Rewards"
            textSize = 24f
            setTextColor(0xFF303932.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }
        val subtitle = TextView(this).apply {
            text = "QR جایزه را اسکن کن؛ بدون کابل، بلوتوث یا اتصال بین دستگاه‌ها"
            textSize = 14f
            setTextColor(0xFF687266.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(18))
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF303932.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = roundedBackground(0xFFE7EBDD.toInt(), 14)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)

        addButton("انتخاب برنامه‌های جایزه", "فقط برنامه‌هایی که اینجا انتخاب می‌کنی، زمان جایزه را مصرف می‌کنند.") {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        addButton("کیف پول جایزه", "جایزه‌ها در کیف پول ذخیره می‌شوند، اما فقط تا ساعت ۰۰:۰۰ همان روز اعتبار دارند.") {
            showWallet()
        }
        addButton("اسکن QR جایزه", "QR هر پارت را از زبانهٔ جوایز لپ‌تاپ اسکن کن؛ هر کد فقط یک‌بار اعتبار می‌گیرد.") {
            startRewardScan()
        }
        addButton("روشن‌کردن دسترسی برنامه‌های در حال اجرا", "برای تشخیص اینکه کدام برنامه در پیش‌زمینه است.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        addButton("اجازهٔ نمایش روی برنامه‌ها", "برای نمایش صفحهٔ محدودیت روی برنامه‌های انتخابی بعد از تمام شدن اعتبار فعال.") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        addButton("فعال‌کردن پایش برنامه‌ها", "زمان جایزه فقط وقتی برنامهٔ انتخابی باز و صفحه روشن است مصرف می‌شود.") {
            startMonitoring()
        }
        addButton("توقف پایش", "پایش برنامه‌های انتخابی را متوقف می‌کند.", primary = false) {
            stopMonitoring()
        }
        val warning = TextView(this).apply {
            text = "روش دریافت جایزه: در لپ‌تاپ زبانهٔ «جوایز» را باز کن و QR پارت تکمیل‌شده را با این برنامه اسکن کن. هیچ اتصال یا همگام‌سازی‌ای بین گوشی و لپ‌تاپ انجام نمی‌شود."
            textSize = 12f
            setTextColor(0xFF7C8278.toInt())
            setPadding(dp(2), dp(18), dp(2), dp(4))
        }
        root.addView(warning)
        scroll.addView(root)
        setContentView(scroll)
        ViewCompat.requestApplyInsets(root)
    }

    private fun roundedBackground(color: Int, radiusDp: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun addButton(label: String, hint: String, primary: Boolean = true, action: () -> Unit) {
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            minHeight = dp(54)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setTextColor(if (primary) 0xFFFFFFFF.toInt() else 0xFF4A554A.toInt())
            background = roundedBackground(if (primary) 0xFF638B67.toInt() else 0xFFE1E5D9.toInt(), 15)
            elevation = dp(2).toFloat()
            setOnClickListener { action() }
        }
        val desc = TextView(this).apply {
            text = hint
            textSize = 11.5f
            setTextColor(0xFF7C8278.toInt())
            setPadding(dp(5), dp(5), dp(5), 0)
        }
        group.addView(button)
        group.addView(desc)
        root.addView(group)
    }

    private fun startRewardScan() {
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("QR جایزهٔ Study Flow را در قاب دوربین قرار بده")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
        rewardScanner.launch(options)
    }

    private fun processRewardQr(raw: String) {
        try {
            val payload = JSONObject(raw)
            if (payload.optInt("v", 0) == 1 && payload.optString("type") == "test") {
                val currentWallet = Prefs.walletBalanceMinutes(this)
                AlertDialog.Builder(this)
                    .setTitle("سکهٔ آزمایشی دریافت شد")
                    .setMessage("اسکن QR آزمایشی با موفقیت انجام شد.\nاین فقط یک آزمایش است و کیف پول شارژ نشد.\nموجودی فعلی: " +
                        currentWallet + " دقیقه")
                    .setPositiveButton("باشه", null)
                    .show()
                return
            }
            if (payload.optInt("v", 0) != 1) throw IllegalArgumentException("نسخهٔ QR پشتیبانی نمی‌شود.")
            val eventId = payload.optString("id", "")
            val date = payload.optString("date", "")
            val part = payload.optInt("part", 0)
            val minutes = payload.optInt("minutes", 0)
            val encodedSignature = payload.optString("sig", "")
            if (!eventId.matches(Regex("[a-fA-F0-9]{32}")) ||
                !date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) ||
                part !in 1..2 || minutes !in setOf(15, 30, 45, 60) || encodedSignature.isBlank()
            ) throw IllegalArgumentException("اطلاعات QR کامل یا معتبر نیست.")

            val canonical = "StudyFlow|1|$eventId|$date|$part|$minutes"
            val publicBytes = Base64.decode(rewardPublicKey, Base64.DEFAULT)
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(publicBytes))
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey)
            verifier.update(canonical.toByteArray(Charsets.UTF_8))
            val signatureBytes = Base64.decode(encodedSignature, Base64.DEFAULT)
            if (!verifier.verify(signatureBytes)) {
                throw IllegalArgumentException("امضای QR معتبر نیست؛ این کد از برنامهٔ لپ‌تاپ صادر نشده است.")
            }

            val saved = Prefs.depositReward(this, eventId, date, part, minutes)
            when {
                saved.optBoolean("expired") -> {
                    AlertDialog.Builder(this)
                        .setTitle("QR منقضی شده")
                        .setMessage("این جایزه مربوط به روز دیگری است و بعد از نیمه‌شب قابل استفاده نیست.")
                        .setPositiveButton("باشه", null)
                        .show()
                }
                !saved.optBoolean("ok") -> throw IllegalArgumentException("ثبت جایزه انجام نشد.")
                saved.optBoolean("duplicate") -> {
                    AlertDialog.Builder(this)
                        .setTitle("این QR قبلاً استفاده شده")
                        .setMessage("این کد یک‌بار قبلاً در کیف پول ثبت شده است و دوباره اعتباری اضافه نمی‌کند. موجودی فعلی: " +
                            saved.optInt("walletMinutes", 0) + " دقیقه")
                        .setPositiveButton("باشه", null)
                        .show()
                }
                else -> {
                    AlertDialog.Builder(this)
                        .setTitle("جایزه به کیف پول اضافه شد")
                        .setMessage("جایزهٔ پارت $part با موفقیت ثبت شد.\nمقدار: $minutes دقیقه\nموجودی کیف پول: " +
                            saved.optInt("walletMinutes", 0) + " دقیقه")
                        .setPositiveButton("عالی", null)
                        .show()
                }
            }
            refreshStatus()
        } catch (e: Exception) {
            AlertDialog.Builder(this)
                .setTitle("QR قابل قبول نیست")
                .setMessage(e.message ?: "کد خوانده‌شده معتبر نیست.")
                .setPositiveButton("باشه", null)
                .show()
        }
    }

    @Suppress("DEPRECATION")
    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } else {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun refreshStatus() {
        val apps = Prefs.selectedPackages(this).size
        val wallet = Prefs.walletBalanceMinutes(this)
        val active = Prefs.remaining(this) / 60_000L
        val usage = if (hasUsageAccess()) "فعال" else "نیازمند مجوز"
        val overlay = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) "فعال" else "نیازمند مجوز"
        status.text = "دریافت جایزه: اسکن QR یک‌بارمصرف" +
            "\nبرنامه‌های انتخاب‌شده: " + apps +
            "\nکیف پول ذخیره‌شده: " + wallet + " دقیقه" +
            "\nاعتبار فعال برای برنامه‌ها: " + active + " دقیقه" +
            "\nدسترسی Usage: " + usage +
            "\nنمایش روی برنامه‌ها: " + overlay
    }

    private fun showWallet() {
        val balance = Prefs.walletBalanceMinutes(this)
        val history = Prefs.walletHistory(this)
        val rows = history.take(12).map { item ->
            val part = item.optInt("part", 0)
            val minutes = item.optInt("minutes", 0)
            val date = item.optString("date", "")
            "پارت " + part + " · " + minutes + " دقیقه · " + date
        }
        val message = buildString {
            append("موجودی ذخیره‌شده: " + balance + " دقیقه\n\n")
            append("جایزه‌های اخیر:\n")
            append(if (rows.isEmpty()) "هنوز جایزه‌ای دریافت نشده است." else rows.joinToString("\n"))
            append("\n\nاعتبار ذخیره‌شده فقط تا پایان همین روز معتبر است و رأس ساعت ۰۰:۰۰ باقی‌مانده می‌سوزد؛ به فردا منتقل نمی‌شود.")
        }
        AlertDialog.Builder(this)
            .setTitle("کیف پول Study Flow")
            .setMessage(message)
            .setPositiveButton(if (balance > 0) "فعال‌کردن " + balance + " دقیقه" else "باشه") { _, _ ->
                if (balance > 0) {
                    val activated = Prefs.activateWallet(this)
                    Toast.makeText(this, activated.toString() + " دقیقه به اعتبار فعال اضافه شد.", Toast.LENGTH_LONG).show()
                    refreshStatus()
                }
            }
            .setNegativeButton("بستن", null)
            .show()
    }

    private fun startMonitoring() {
        if (Prefs.selectedPackages(this).isEmpty()) {
            Toast.makeText(this, "اول برنامه‌های مجاز را انتخاب کن.", Toast.LENGTH_LONG).show()
            return
        }
        if (!hasUsageAccess()) {
            Toast.makeText(this, "ابتدا مجوز دسترسی Usage را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "ابتدا مجوز نمایش روی برنامه‌ها را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        Prefs.setMonitoring(this, true)
        ContextCompat.startForegroundService(this, Intent(this, AppWatcherService::class.java))
        refreshStatus()
        Toast.makeText(this, "پایش فعال شد.", Toast.LENGTH_LONG).show()
    }

    private fun stopMonitoring() {
        Prefs.setMonitoring(this, false)
        stopService(Intent(this, AppWatcherService::class.java))
        refreshStatus()
        Toast.makeText(this, "پایش متوقف شد.", Toast.LENGTH_LONG).show()
    }
}
