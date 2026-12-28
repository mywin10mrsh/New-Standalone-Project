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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.NetworkInterface
import java.net.URL

class MainActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        startUsbRewardServer()
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) {
            startUsbRewardServer()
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
            text = "جایزه‌ها مستقیم از لپ‌تاپ به کیف پول گوشی می‌آیند؛ بدون QR"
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
        addButton("بررسی اتصال USB tethering", "کابل را وصل کن و از تنظیمات گوشی «تترینگ USB» را روشن کن.") {
            checkUsbServer()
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
            text = "روش اتصال: کابل USB را وصل کن و در تنظیمات گوشی USB tethering را روشن کن. روی لپ‌تاپ هیچ Python، ADB یا نرم‌افزار کمکی نصب نمی‌شود؛ فایل شروع لپ‌تاپ از PowerShell داخلی ویندوز ۱۰ استفاده می‌کند."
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

    private fun startUsbRewardServer() {
        val intent = Intent(this, UsbTetherRewardServerService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.startForegroundService(this, intent)
            else startService(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "سرور جایزه اجرا نشد؛ برنامه را دوباره باز کن.", Toast.LENGTH_LONG).show()
        }
    }

    private fun hasTetherInterface(): Boolean {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return false
            while (interfaces.hasMoreElements()) {
                val item = interfaces.nextElement()
                val name = item.name.lowercase()
                if (item.isUp && !item.isLoopback && (name.contains("rndis") || name.contains("usb") || name.contains("eth"))) return true
            }
            false
        } catch (_: Exception) { false }
    }

    private fun checkUsbServer() {
        startUsbRewardServer()
        Thread {
            val healthy = checkHealth()
            runOnUiThread {
                if (healthy) {
                    Toast.makeText(this, "سرور کیف پول گوشی فعال است. USB tethering را روشن نگه دار و فایل شروع لپ‌تاپ را اجرا کن.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "سرور گوشی هنوز آماده نیست؛ برنامه را دوباره باز کن.", Toast.LENGTH_LONG).show()
                }
                refreshStatus()
            }
        }.start()
    }

    private fun checkHealth(): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("http://127.0.0.1:8766/api/health").openConnection() as HttpURLConnection).apply {
                connectTimeout = 1500
                readTimeout = 1500
                requestMethod = "GET"
                useCaches = false
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            json.optBoolean("ok")
        } catch (_: Exception) {
            false
        } finally { connection?.disconnect() }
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
        status.text = "سرور پیام USB: در حال اجرا\nرابط تترینگ USB: " + (if (hasTetherInterface()) "شناسایی شد" else "هنوز شناسایی نشده") +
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
