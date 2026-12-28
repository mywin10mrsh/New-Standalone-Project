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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.zxing.integration.android.IntentIntegrator
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Inet4Address
import java.net.SocketTimeoutException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private var discoveredBaseUrl: String? = null

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchScanner() else toast("برای اسکن QR باید اجازهٔ دوربین را بدهی.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        updateStatus()
    }

    override fun onResume() { super.onResume(); if (::status.isInitialized) updateStatus() }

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
            text = "دسترسی برنامه‌های انتخابی فقط در زمان جایزه"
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
        root.addView(title); root.addView(subtitle); root.addView(status)
        addButton("انتخاب برنامه‌های جایزه", "فقط برنامه‌هایی که اینجا انتخاب می‌کنی مدیریت می‌شوند.") {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        addButton("پیدا کردن خودکار لپ‌تاپ", "بدون وارد کردن IP؛ لپ‌تاپ باید برنامهٔ Study Flow را اجرا کرده و به همین هات‌اسپات وصل باشد.") {
            discoverLaptop()
        }
        addButton("دادن مجوز دسترسی به برنامه‌های در حال اجرا", "برای تشخیص اینکه کدام برنامه در پیش‌زمینه است.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        addButton("دادن مجوز نمایش روی برنامه‌ها", "برای نمایش صفحهٔ قفل روی برنامه‌های انتخابی پس از پایان جایزه.") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        addButton("اسکن QR جایزه", "بعد از پیدا شدن لپ‌تاپ، کد QR جایزه را اسکن کن.") { requestCameraAndScan() }
        addButton("فعال‌کردن پایش", "پایش فقط روی برنامه‌هایی اعمال می‌شود که خودت انتخاب کرده‌ای.") { startMonitoring() }
        addButton("توقف پایش", "پایش برنامه‌ها را متوقف می‌کند.", primary = false) { stopMonitoring() }
        val warning = TextView(this).apply {
            text = "نکته: اندروید ممکن است سرویس پس‌زمینه را محدود کند. این ابزار قفل سیستمی یا ضد دورزدن نیست؛ برای عملکرد بهتر باید مجوزها را بدهی و محدودیت باتری را برای برنامه برداری."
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

    private fun discoverLaptop() {
        discoveredBaseUrl = null
        status.text = "در حال جست‌وجوی لپ‌تاپ در شبکهٔ محلی…"
        Thread {
            var found: String? = null
            var diagnostic = "پاسخی از لپ‌تاپ دریافت نشد."
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 650

                    // Send to the global broadcast and every interface's directed broadcast.
                    // This is more reliable on phone hotspots where 255.255.255.255 may be filtered.
                    val destinations = linkedMapOf<String, InetAddress>()
                    val global = InetAddress.getByName("255.255.255.255")
                    destinations[global.hostAddress ?: "global"] = global
                    try {
                        val interfaces = NetworkInterface.getNetworkInterfaces()
                        while (interfaces.hasMoreElements()) {
                            val network = interfaces.nextElement()
                            if (!network.isUp || network.isLoopback) continue
                            for (address in network.interfaceAddresses) {
                                if (address.address is Inet4Address) {
                                    val broadcast = address.broadcast
                                    if (broadcast != null) destinations[broadcast.hostAddress ?: broadcast.toString()] = broadcast
                                }
                            }
                        }
                    } catch (_: Exception) { }

                    val message = "STUDYFLOW_DISCOVER_V1".toByteArray(Charsets.UTF_8)
                    repeat(3) {
                        for (target in destinations.values) {
                            try {
                                socket.send(DatagramPacket(message, message.size, target, 37021))
                            } catch (_: Exception) { }
                        }
                        Thread.sleep(220)
                    }

                    val deadline = System.currentTimeMillis() + 6500L
                    val buffer = ByteArray(1024)
                    while (found == null && System.currentTimeMillis() < deadline) {
                        val response = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(response)
                            val text = String(response.data, 0, response.length, Charsets.UTF_8).trim()
                            val prefix = "STUDYFLOW_SERVER_V1|"
                            if (!text.startsWith(prefix)) continue
                            val candidate = text.removePrefix(prefix).trimEnd('/')
                            val uri = Uri.parse(candidate)
                            if (uri.scheme == "http" && !uri.host.isNullOrBlank() && uri.port > 0 && verifyStudyFlowServer(candidate)) {
                                found = candidate
                                diagnostic = "سرور لپ‌تاپ پاسخ داد."
                            }
                        } catch (_: SocketTimeoutException) {
                            // Keep listening until the discovery window expires.
                        }
                    }
                    if (found == null) {
                        diagnostic = "پیام شناسایی ارسال شد اما پاسخی نرسید. سرور لپ‌تاپ و مجوز فایروال ویندوز (UDP 37021 و TCP 8765) را بررسی کن."
                    }
                }
            } catch (e: Exception) {
                diagnostic = e.message ?: "امکان جست‌وجوی شبکه وجود نداشت."
            }
            if (found == null) {
                val subnetMatch = scanLocalSubnetForLaptop()
                if (subnetMatch != null) {
                    found = subnetMatch
                    diagnostic = "لپ‌تاپ با جست‌وجوی مستقیم شبکه پیدا شد."
                } else {
                    diagnostic = "لپ‌تاپ پیدا نشد. فایل HTML را مستقیم از درایو باز نکن؛ Start_StudyFlow.bat را اجرا کن، صفحهٔ http://127.0.0.1:8765 را باز نگه دار و به Python در فایروال شبکهٔ خصوصی اجازه بده."
                }
            }
            runOnUiThread {
                discoveredBaseUrl = found
                if (found != null) {
                    status.text = "لپ‌تاپ پیدا شد: ${Uri.parse(found).host}\nحالا QR جایزه را اسکن کن."
                    toast("لپ‌تاپ پیدا شد.")
                } else {
                    status.text = "لپ‌تاپ پیدا نشد. $diagnostic"
                    toast("پیدا کردن لپ‌تاپ ناموفق بود.")
                }
            }
        }.start()
    }

    private fun localIpv4Candidates(): List<String> {
        val candidates = linkedSetOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            while (interfaces.hasMoreElements() && candidates.size < 512) {
                val network = interfaces.nextElement()
                if (!network.isUp || network.isLoopback) continue
                for (interfaceAddress in network.interfaceAddresses) {
                    val address = interfaceAddress.address as? Inet4Address ?: continue
                    if (address.isLoopbackAddress || address.isLinkLocalAddress) continue
                    val bytes = address.address
                    val localIp = bytes.fold(0L) { value, byte ->
                        (value shl 8) or (byte.toLong() and 0xffL)
                    }
                    val prefix = interfaceAddress.networkPrefixLength.toInt().coerceIn(1, 30).coerceAtLeast(24)
                    val mask = (0xffffffffL shl (32 - prefix)) and 0xffffffffL
                    val networkIp = localIp and mask
                    val broadcastIp = networkIp or (mask xor 0xffffffffL)
                    var candidate = networkIp + 1
                    while (candidate < broadcastIp && candidates.size < 512) {
                        if (candidate != localIp) {
                            candidates.add(
                                "${(candidate shr 24) and 255}.${(candidate shr 16) and 255}.${(candidate shr 8) and 255}.${candidate and 255}"
                            )
                        }
                        candidate++
                    }
                }
            }
        } catch (_: Exception) { }
        return candidates.toList()
    }

    private fun scanLocalSubnetForLaptop(): String? {
        val hosts = localIpv4Candidates()
        if (hosts.isEmpty()) return null
        val executor = Executors.newFixedThreadPool(32)
        try {
            val completion = ExecutorCompletionService<String?>(executor)
            hosts.forEach { host ->
                completion.submit(Callable<String?> {
                    val base = "http://$host:8765"
                    if (verifyStudyFlowServer(base, 650)) base else null
                })
            }
            var completed = 0
            val deadline = System.currentTimeMillis() + 8500L
            while (completed < hosts.size && System.currentTimeMillis() < deadline) {
                val future = completion.poll(250, TimeUnit.MILLISECONDS) ?: continue
                completed++
                try {
                    val match = future.get()
                    if (match != null) return match
                } catch (_: Exception) { }
            }
        } catch (_: Exception) {
        } finally {
            executor.shutdownNow()
        }
        return null
    }

    private fun verifyStudyFlowServer(baseUrl: String, timeoutMs: Int = 1400): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("$baseUrl/api/health").openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                useCaches = false
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optBoolean("ok")
        } catch (_: Exception) {
            false
        } finally {
            connection?.disconnect()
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

    private fun updateStatus() {
        val apps = Prefs.selectedPackages(this).size
        val usage = if (hasUsageAccess()) "روشن" else "نیازمند مجوز"
        val overlay = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) "روشن" else "نیازمند مجوز"
        val mins = Prefs.remaining(this) / 60_000L
        val laptop = discoveredBaseUrl?.let { Uri.parse(it).host } ?: "هنوز پیدا نشده"
        status.text = "برنامه‌های انتخاب‌شده: $apps\nدسترسی Usage: $usage\nنمایش روی برنامه‌ها: $overlay\nلپ‌تاپ: $laptop\nاعتبار جایزهٔ باقی‌مانده: $mins دقیقه\nپایش: ${if (Prefs.monitoring(this)) "فعال" else "خاموش"}"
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
        val requestUrl = discoveredBaseUrl?.let { base ->
            Uri.parse(base).buildUpon()
                .encodedPath(uri.encodedPath ?: "/api/redeem")
                .encodedQuery(uri.encodedQuery)
                .build().toString()
        } ?: contents
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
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
