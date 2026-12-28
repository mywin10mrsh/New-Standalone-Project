package com.studyflow.rewards

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.zxing.integration.android.IntentIntegrator
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchScanner() else toast("برای اسکن QR باید اجازهٔ دوربین را بدهی.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        updateStatus()
    }

    override fun onResume() { super.onResume(); if (::status.isInitialized) updateStatus() }

    private fun buildUi() {
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 28)
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        val title = TextView(this).apply {
            text = "Study Flow Rewards"
            textSize = 25f
            setTextColor(0xFF303932.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "دسترسی برنامه‌های انتخابی فقط در زمان جایزه"
            textSize = 14f
            setTextColor(0xFF687266.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 20)
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF303932.toInt())
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFFE7EBDD.toInt())
        }
        root.addView(title); root.addView(subtitle); root.addView(status)
        addButton("انتخاب برنامه‌های جایزه", "فقط برنامه‌هایی که اینجا انتخاب می‌کنی مدیریت می‌شوند.") {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        addButton("دادن مجوز دسترسی به برنامه‌های در حال اجرا", "برای تشخیص اینکه کدام برنامه در پیش‌زمینه است.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        addButton("دادن مجوز نمایش روی برنامه‌ها", "برای نمایش صفحهٔ قفل روی برنامه‌های انتخابی پس از پایان جایزه.") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        addButton("اسکن QR جایزه", "گوشی و لپ‌تاپ باید به یک شبکهٔ محلی / هات‌اسپات متصل باشند.") { requestCameraAndScan() }
        addButton("فعال‌کردن پایش", "پایش فقط روی برنامه‌هایی اعمال می‌شود که خودت انتخاب کرده‌ای.") { startMonitoring() }
        addButton("توقف پایش", "پایش برنامه‌ها را متوقف می‌کند.") { stopMonitoring() }
        val warning = TextView(this).apply {
            text = "نکته: اندروید ممکن است سرویس پس‌زمینه را محدود کند. این ابزار قفل سیستمی یا ضد دورزدن نیست؛ برای عملکرد بهتر باید مجوزها را بدهی و محدودیت باتری را برای برنامه برداری."
            textSize = 12f
            setTextColor(0xFF7C8278.toInt())
            setPadding(2, 20, 2, 4)
        }
        root.addView(warning)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun addButton(label: String, hint: String, action: () -> Unit) {
        val group = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 18, 0, 0) }
        val button = Button(this).apply { text = label; isAllCaps = false; setOnClickListener { action() } }
        val desc = TextView(this).apply { text = hint; textSize = 11f; setTextColor(0xFF7C8278.toInt()); setPadding(4, 4, 4, 0) }
        group.addView(button); group.addView(desc); root.addView(group)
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

    private fun updateStatus() {
        val apps = Prefs.selectedPackages(this).size
        val usage = if (hasUsageAccess()) "روشن" else "نیازمند مجوز"
        val overlay = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) "روشن" else "نیازمند مجوز"
        val mins = Prefs.remaining(this) / 60_000L
        status.text = "برنامه‌های انتخاب‌شده: $apps\nدسترسی Usage: $usage\nنمایش روی برنامه‌ها: $overlay\nاعتبار جایزهٔ باقی‌مانده: $mins دقیقه\nپایش: ${if (Prefs.monitoring(this)) "فعال" else "خاموش"}"
    }

    private fun requestCameraAndScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchScanner()
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun launchScanner() {
        IntentIntegrator(this).apply {
            setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
            setPrompt("کد QR جایزه را اسکن کن")
            setBeepEnabled(false)
            setOrientationLocked(false)
            initiateScan()
        }
    }

    @Deprecated("Deprecated in Android, retained for ZXing result compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        val contents = result?.contents ?: return
        redeem(contents)
    }

    private fun redeem(contents: String) {
        val uri = runCatching { Uri.parse(contents) }.getOrNull()
        if (uri == null || uri.scheme != "http" || uri.path != "/api/redeem" || uri.host.isNullOrBlank()) {
            toast("این QR مربوط به جایزهٔ Study Flow نیست.")
            return
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(contents).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 7000; readTimeout = 7000
                }
                val responseCode = connection.responseCode
                val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (responseCode !in 200..299 || !json.optBoolean("ok")) throw IllegalStateException(json.optString("error", "کد قابل استفاده نیست."))
                val minutes = json.getInt("minutes")
                Prefs.addReward(this, minutes)
                runOnUiThread { toast("جایزه فعال شد: $minutes دقیقه"); updateStatus() }
            } catch (e: Exception) {
                runOnUiThread { toast("خطا در دریافت جایزه: ${e.message ?: "اتصال برقرار نشد"}") }
            } finally { connection?.disconnect() }
        }.start()
    }

    private fun startMonitoring() {
        if (Prefs.selectedPackages(this).isEmpty()) { toast("اول برنامه‌های مجاز را انتخاب کن."); return }
        if (!hasUsageAccess()) { toast("ابتدا مجوز دسترسی Usage را فعال کن."); startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) { toast("ابتدا مجوز نمایش روی برنامه‌ها را فعال کن."); startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return }
        Prefs.setMonitoring(this, true)
        ContextCompat.startForegroundService(this, Intent(this, AppWatcherService::class.java))
        updateStatus(); toast("پایش فعال شد.")
    }

    private fun stopMonitoring() {
        Prefs.setMonitoring(this, false)
        stopService(Intent(this, AppWatcherService::class.java))
        updateStatus(); toast("پایش متوقف شد.")
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
