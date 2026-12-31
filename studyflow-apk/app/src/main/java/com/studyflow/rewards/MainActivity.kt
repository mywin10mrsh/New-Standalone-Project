package com.studyflow.rewards

import android.app.AppOpsManager
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import java.util.Calendar
import android.widget.Button
import android.widget.ImageView
import android.widget.HorizontalScrollView
import android.widget.EditText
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
    private lateinit var usedStatus: TextView
    private lateinit var selectedAppsRow: LinearLayout
    private var showingSettings = false
    private val midnightHandler = Handler(Looper.getMainLooper())
    private val midnightRunnable = Runnable {
        Prefs.walletBalanceMinutes(this)
        refreshStatus()
        scheduleMidnightRefresh()
    }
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
        if (::status.isInitialized) refreshStatus()
        scheduleMidnightRefresh()
        scheduleUsageRefresh()
        if (::selectedAppsRow.isInitialized && !showingSettings) updateSelectedApps()
    }

    override fun onPause() {
        midnightHandler.removeCallbacks(midnightRunnable)
        midnightHandler.removeCallbacks(usageRefreshRunnable)
        super.onPause()
    }

    private val usageRefreshRunnable = object : Runnable {
        override fun run() {
            if (::status.isInitialized && !showingSettings) refreshStatus()
            midnightHandler.postDelayed(this, 1000L)
        }
    }

    private fun scheduleUsageRefresh() {
        midnightHandler.removeCallbacks(usageRefreshRunnable)
        midnightHandler.post(usageRefreshRunnable)
    }

    private fun formatUsedDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "${persianDigits(hours.toString())} ساعت و ${persianDigits(minutes.toString())} دقیقه"
        } else if (minutes > 0L) {
            "${persianDigits(minutes.toString())} دقیقه و ${persianDigits(seconds.toString())} ثانیه"
        } else {
            "${persianDigits(seconds.toString())} ثانیه"
        }
    }

    private fun scheduleMidnightRefresh() {
        midnightHandler.removeCallbacks(midnightRunnable)
        val now = Calendar.getInstance()
        val midnight = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        midnightHandler.postDelayed(midnightRunnable, (midnight.timeInMillis - now.timeInMillis).coerceAtLeast(1000L))
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (showingSettings) buildWalletHome() else super.onBackPressed()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(22))
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(20), dp(12) + bars.top, dp(20), dp(18) + bars.bottom)
            insets
        }
        scroll.addView(root)
        setContentView(scroll)
        buildWalletHome()
    }

    private fun persianDigits(value: String): String {
        val digits = "۰۱۲۳۴۵۶۷۸۹"
        return value.map { ch -> if (ch in '0'..'9') digits[ch - '0'] else ch }.joinToString("")
    }

    private fun buildWalletHome() {
        showingSettings = false
        root.removeAllViews()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(18))
        }
        val brand = TextView(this).apply {
            text = "Study Flow"
            textSize = 23f
            setTextColor(0xFF303932.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val gear = Button(this).apply {
            text = "⚙"
            isAllCaps = false
            textSize = 23f
            minWidth = dp(52)
            minHeight = dp(48)
            setPadding(dp(8), 0, dp(8), 0)
            setTextColor(0xFF405A46.toInt())
            background = roundedBackground(0xFFE7EBDD.toInt(), 15)
            setOnClickListener { requestSettingsAccess() }
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(52), 1f))
        header.addView(gear, LinearLayout.LayoutParams(dp(54), dp(50)))
        root.addView(header)

        val walletCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(34), dp(22), dp(38))
            background = roundedBackground(0xFFE7EBDD.toInt(), 26)
            elevation = dp(2).toFloat()
        }
        val walletIcon = TextView(this).apply {
            text = "👛"
            textSize = 54f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        val label = TextView(this).apply {
            text = if (Prefs.isTestMode(this@MainActivity)) "موجودی کیف پول آزمایشی" else "موجودی کیف پول جایزه"
            textSize = 16f
            setTextColor(0xFF607363.toInt())
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 39f
            setTextColor(0xFF315D3E.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, dp(8))
        }
        val hint = TextView(this).apply {
            text = "اعتبار باقی‌مانده تا ساعت ۰۰:۰۰ امروز"
            textSize = 12f
            setTextColor(0xFF7C8278.toInt())
            gravity = Gravity.CENTER
        }
        walletCard.addView(walletIcon)
        walletCard.addView(label)
        walletCard.addView(status)
        usedStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF607363.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(10))
        }
        walletCard.addView(usedStatus)
        walletCard.addView(hint)
        root.addView(walletCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(40) })

        val selectedAppsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedBackground(0xFFF9F7F1.toInt(), 18)
        }
        val selectedAppsTitle = TextView(this).apply {
            text = "برنامه‌های انتخاب‌شده"
            textSize = 14f
            setTextColor(0xFF405A46.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(9))
        }
        selectedAppsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val selectedAppsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(selectedAppsRow)
        }
        selectedAppsPanel.addView(selectedAppsTitle)
        selectedAppsPanel.addView(selectedAppsScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(94)
        ))
        root.addView(selectedAppsPanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })
        updateSelectedApps()

        val scanButton = Button(this).apply {
            text = "▦ اسکن QR جایزه"
            isAllCaps = false
            textSize = 13f
            minWidth = dp(150)
            minHeight = dp(42)
            setPadding(dp(16), dp(4), dp(16), dp(4))
            setTextColor(0xFF466348.toInt())
            background = roundedBackground(0xFFE7EBDD.toInt(), 14)
            elevation = dp(1).toFloat()
            setOnClickListener { startRewardScan() }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(dp(166), dp(44)).apply {
            gravity = Gravity.CENTER
            topMargin = dp(16)
        })

        val useCreditButton = Button(this).apply {
            text = "▶ استفاده از اعتبار گوشی"
            isAllCaps = false
            textSize = 14f
            minHeight = dp(50)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setTextColor(0xFFFFFFFF.toInt())
            background = roundedBackground(0xFF638B67.toInt(), 15)
            elevation = dp(1).toFloat()
            setOnClickListener { usePhoneCredit() }
        }
        root.addView(useCreditButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).apply { topMargin = dp(12) })

        val morningRewardButton = Button(this).apply {
            text = "🎡 جایزهٔ صبحگاهی"
            isAllCaps = false
            textSize = 14f
            minHeight = dp(50)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setTextColor(0xFF405A46.toInt())
            background = roundedBackground(0xFFF2D28A.toInt(), 15)
            elevation = dp(1).toFloat()
            setOnClickListener {
                startActivity(Intent(this@MainActivity, MorningRewardsActivity::class.java))
            }
        }
        root.addView(morningRewardButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).apply { topMargin = dp(12) })

        refreshStatus()
    }

    private fun updateSelectedApps() {
        if (!::selectedAppsRow.isInitialized) return
        selectedAppsRow.removeAllViews()

        val apps = Prefs.selectedPackages(this).mapNotNull { packageName ->
            runCatching {
                val info = packageManager.getApplicationInfo(packageName, 0)
                val label = packageManager.getApplicationLabel(info).toString()
                val icon = packageManager.getApplicationIcon(info)
                Triple(packageName, label, icon)
            }.getOrNull()
        }.sortedBy { it.second.lowercase() }

        if (apps.isEmpty()) {
            val empty = TextView(this).apply {
                text = "هنوز برنامه‌ای انتخاب نکرده‌ای"
                textSize = 12f
                setTextColor(0xFF7C8278.toInt())
                gravity = Gravity.CENTER
            }
            selectedAppsRow.addView(empty, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72)
            ))
            return
        }

        apps.forEach { (packageName, label, icon) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(5), dp(5), dp(5))
                background = roundedBackground(0xFFE7EBDD.toInt(), 14)
                contentDescription = label
            }
            val appIcon = ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = label
            }
            val appName = TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(0xFF405A46.toInt())
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            item.addView(appIcon, LinearLayout.LayoutParams(dp(42), dp(42)))
            item.addView(appName, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(25)
            ))
            selectedAppsRow.addView(item, LinearLayout.LayoutParams(dp(82), dp(82)).apply {
                marginEnd = dp(8)
            })
        }
    }

    private fun settingsPinInput(fieldHint: String): EditText = EditText(this).apply {
        hint = fieldHint
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        setSingleLine(true)
    }

    private fun requestSettingsAccess() {
        if (Prefs.hasSettingsPin(this)) showSettingsPinDialog() else showCreateSettingsPinDialog()
    }

    private fun showCreateSettingsPinDialog() {
        val firstPin = settingsPinInput("رمز جدید (حداقل ۴ نویسه)")
        val confirmPin = settingsPinInput("تکرار رمز جدید")
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), 0)
            addView(firstPin, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(confirmPin, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("ساخت رمز تنظیمات")
            .setMessage("برای محافظت از تنظیمات، یک رمز تعیین کن. دفعه‌های بعد برای ورود به تنظیمات همین رمز لازم است.")
            .setView(fields)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("ذخیره رمز", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = firstPin.text?.toString().orEmpty()
                val confirmation = confirmPin.text?.toString().orEmpty()
                when {
                    pin.length < 4 -> Toast.makeText(this, "رمز باید حداقل ۴ نویسه داشته باشد.", Toast.LENGTH_LONG).show()
                    pin.length > 32 -> Toast.makeText(this, "رمز نباید بیشتر از ۳۲ نویسه باشد.", Toast.LENGTH_LONG).show()
                    pin != confirmation -> Toast.makeText(this, "دو رمز یکسان نیستند.", Toast.LENGTH_LONG).show()
                    !Prefs.saveSettingsPin(this, pin) -> Toast.makeText(this, "ذخیرهٔ رمز انجام نشد؛ دوباره تلاش کن.", Toast.LENGTH_LONG).show()
                    else -> {
                        dialog.dismiss()
                        buildSettingsUi()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showSettingsPinDialog() {
        val pinInput = settingsPinInput("رمز تنظیمات")
        AlertDialog.Builder(this)
            .setTitle("ورود به تنظیمات")
            .setMessage("برای دیدن یا تغییر تنظیمات، رمز را وارد کن.")
            .setView(pinInput)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("ورود") { _, _ ->
                if (Prefs.verifySettingsPin(this, pinInput.text?.toString().orEmpty())) {
                    buildSettingsUi()
                } else {
                    Toast.makeText(this, "رمز تنظیمات اشتباه است.", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun showChangeSettingsPinDialog() {
        val currentPin = settingsPinInput("رمز فعلی")
        val newPin = settingsPinInput("رمز جدید (حداقل ۴ نویسه)")
        val confirmPin = settingsPinInput("تکرار رمز جدید")
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), 0)
            addView(currentPin, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(newPin, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            addView(confirmPin, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("تغییر رمز تنظیمات")
            .setMessage("برای تغییر رمز، ابتدا رمز فعلی را وارد کن؛ سپس رمز جدید را دو بار بنویس.")
            .setView(fields)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("تغییر رمز", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val oldValue = currentPin.text?.toString().orEmpty()
                val newValue = newPin.text?.toString().orEmpty()
                val confirmation = confirmPin.text?.toString().orEmpty()
                when {
                    !Prefs.verifySettingsPin(this, oldValue) ->
                        Toast.makeText(this, "رمز فعلی اشتباه است.", Toast.LENGTH_LONG).show()
                    newValue.length < 4 ->
                        Toast.makeText(this, "رمز جدید باید حداقل ۴ نویسه داشته باشد.", Toast.LENGTH_LONG).show()
                    newValue.length > 32 ->
                        Toast.makeText(this, "رمز جدید نباید بیشتر از ۳۲ نویسه باشد.", Toast.LENGTH_LONG).show()
                    newValue != confirmation ->
                        Toast.makeText(this, "تکرار رمز جدید یکسان نیست.", Toast.LENGTH_LONG).show()
                    !Prefs.saveSettingsPin(this, newValue) ->
                        Toast.makeText(this, "ذخیرهٔ رمز جدید انجام نشد؛ دوباره تلاش کن.", Toast.LENGTH_LONG).show()
                    else -> {
                        dialog.dismiss()
                        Toast.makeText(this, "رمز تنظیمات با موفقیت تغییر کرد.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun buildSettingsUi() {
        showingSettings = true
        root.removeAllViews()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(12))
        }
        val back = Button(this).apply {
            text = "‹ کیف پول"
            isAllCaps = false
            textSize = 14f
            setTextColor(0xFF405A46.toInt())
            background = roundedBackground(0xFFE7EBDD.toInt(), 13)
            setOnClickListener { buildWalletHome() }
        }
        val title = TextView(this).apply {
            text = "تنظیمات"
            textSize = 21f
            setTextColor(0xFF303932.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        header.addView(back, LinearLayout.LayoutParams(dp(115), dp(46)))
        header.addView(title, LinearLayout.LayoutParams(0, dp(46), 1f))
        root.addView(header)

        addButton("تغییر رمز تنظیمات", "برای تغییر رمز، ابتدا رمز فعلی را درست وارد کن.") {
            showChangeSettingsPinDialog()
        }
        addButton(
            if (Prefs.isTestMode(this)) "خاموش‌کردن حالت آزمایش" else "روشن‌کردن حالت آزمایش",
            "اعتبار آزمایشی در کیف پول جدا ذخیره می‌شود و با خاموش‌کردن این حالت پاک می‌شود."
        ) {
            val enabled = !Prefs.isTestMode(this)
            Prefs.setTestMode(this, enabled)
            Toast.makeText(this, if (enabled) "حالت آزمایش روشن شد." else "حالت آزمایش خاموش شد و داده‌های آزمایشی پاک شدند.", Toast.LENGTH_LONG).show()
            buildSettingsUi()
        }
        addButton("انتخاب برنامه‌های جایزه", "فقط برنامه‌هایی که اینجا انتخاب می‌کنی، اعتبار جایزه را مصرف می‌کنند.") {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }
        addButton("تنظیم برنامه‌های جایزه صبحگاهی", "قبل از چرخاندن گردونه، برنامهٔ مربوط به هر جایزهٔ صبحگاهی را انتخاب کن.") {
            startActivity(Intent(this, MorningRewardSettingsActivity::class.java))
        }
        addButton("نمایش کیف پول و تاریخچه", "موجودی فعلی و جایزه‌های ثبت‌شده را ببین یا اعتبار امروز را فعال کن.") {
            showWallet()
        }
        addButton("روشن‌کردن دسترسی برنامه‌های در حال اجرا", "برای تشخیص اینکه کدام برنامه در پیش‌زمینه است.") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        addButton("اجازهٔ نمایش روی برنامه‌ها", "برای نمایش صفحهٔ محدودیت روی برنامه‌های انتخابی بعد از تمام شدن اعتبار فعال.") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        addButton("فعال‌کردن تشخیص پنجره‌های شناور", "برای شناسایی پنجرهٔ شناور و تصویرِ در تصویر برنامه‌های انتخابی.") {
            if (hasFloatingWindowDetectionAccess()) {
                Toast.makeText(this, "تشخیص پنجره‌های شناور فعال است.", Toast.LENGTH_SHORT).show()
            } else {
                requestFloatingWindowDetectionAccess()
            }
        }
        addButton("فعال‌کردن پایش برنامه‌ها", "زمان جایزه فقط وقتی برنامهٔ انتخابی باز و صفحه روشن است مصرف می‌شود.") {
            startMonitoring()
        }
        addButton("توقف پایش", "پایش برنامه‌های انتخابی را متوقف می‌کند.", primary = false) {
            stopMonitoring()
        }
        val note = TextView(this).apply {
            text = "کیف پول فقط موجودی جایزه‌های همین روز را نگه می‌دارد. اعتبار باقی‌مانده رأس ساعت ۰۰:۰۰ منقضی می‌شود."
            textSize = 12f
            setTextColor(0xFF7C8278.toInt())
            setPadding(dp(3), dp(18), dp(3), dp(6))
        }
        root.addView(note)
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

    private fun usePhoneCredit() {
        val balance = Prefs.walletBalanceMinutes(this)
        if (balance <= 0) {
            Toast.makeText(this, "اعتبار قابل استفاده‌ای در کیف پول امروز نداری.", Toast.LENGTH_LONG).show()
            return
        }

        if (Prefs.selectedPackages(this).isEmpty()) {
            Toast.makeText(this, "ابتدا برنامه‌های جایزه را در تنظیمات انتخاب کن.", Toast.LENGTH_LONG).show()
            return
        }

        if (!hasFloatingWindowDetectionAccess()) {
            requestFloatingWindowDetectionAccess()
            return
        }

        // Do not move wallet credit into the active timer until all required permissions are ready.
        if (!hasUsageAccess()) {
            Toast.makeText(this, "برای استفاده از اعتبار، ابتدا دسترسی برنامه‌های در حال اجرا را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "برای قفل‌شدن برنامه‌ها پس از پایان اعتبار، اجازهٔ نمایش روی برنامه‌ها را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }

        val activated = Prefs.activateWallet(this)
        if (activated <= 0) {
            Toast.makeText(this, "اعتبار کیف پول فعال نشد؛ موجودی را دوباره بررسی کن.", Toast.LENGTH_LONG).show()
            refreshStatus()
            return
        }

        Prefs.setMonitoring(this, true)
        ContextCompat.startForegroundService(this, Intent(this, AppWatcherService::class.java))
        refreshStatus()
        Toast.makeText(
            this,
            persianDigits(activated.toString()) + " دقیقه اعتبار فعال شد؛ برنامه‌های انتخابی تا پایان زمان باز می‌مانند.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun startRewardScan() {
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("QR جایزهٔ Study Flow را در قاب دوربین قرار بده")
            .setBeepEnabled(false)
            .setCaptureActivity(RewardQrCaptureActivity::class.java)
            .setOrientationLocked(true)
        rewardScanner.launch(options)
    }

    private fun processRewardQr(raw: String) {
        try {
            val payload = JSONObject(raw)
            if (payload.optInt("v", 0) != 2 || payload.optString("type") != "reward_batch") {
                throw IllegalArgumentException("این QR با نسخهٔ جدید برنامه سازگار نیست.")
            }

            val eventId = payload.optString("id", "")
            val date = payload.optString("date", "")
            val phase = payload.optInt("phase", 0)
            val minutes = payload.optInt("minutes", 0)
            val testReward = payload.optBoolean("test", false)
            val encodedSignature = payload.optString("sig", "")

            if (!eventId.matches(Regex("[a-fA-F0-9]{32}")) ||
                !date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) ||
                phase !in 1..2 || minutes !in 5..300 || minutes % 5 != 0 ||
                encodedSignature.isBlank()
            ) throw IllegalArgumentException("اطلاعات QR کامل یا معتبر نیست.")

            if (testReward != Prefs.isTestMode(this)) {
                throw IllegalArgumentException(
                    if (testReward) "برای دریافت QR آزمایشی، ابتدا حالت آزمایش گوشی را روشن کن."
                    else "در حالت آزمایش، QR واقعی پذیرفته نمی‌شود. ابتدا حالت آزمایش را خاموش کن."
                )
            }

            val now = java.time.LocalTime.now()
            val releaseTime = if (phase == 1) java.time.LocalTime.of(14, 0) else java.time.LocalTime.of(22, 0)
            if (!testReward && now.isBefore(releaseTime)) {
                throw IllegalArgumentException("QR بازهٔ ${if (phase == 1) "اول" else "دوم"} فقط از ساعت ${if (phase == 1) "۱۴:۰۰" else "۲۲:۰۰"} قابل ثبت است.")
            }

            val canonical = "StudyFlow|2|$eventId|$date|$phase|$minutes|${if (testReward) "1" else "0"}"
            val publicBytes = Base64.decode(rewardPublicKey, Base64.DEFAULT)
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(publicBytes))
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey)
            verifier.update(canonical.toByteArray(Charsets.UTF_8))
            val signatureBytes = Base64.decode(encodedSignature, Base64.DEFAULT)
            if (!verifier.verify(signatureBytes)) {
                throw IllegalArgumentException("امضای QR معتبر نیست؛ کد از برنامهٔ لپ‌تاپ صادر نشده است.")
            }

            val saved = Prefs.depositReward(this, eventId, date, phase, minutes, testReward)
            when {
                saved.optBoolean("expired") -> {
                    AlertDialog.Builder(this).setTitle("QR منقضی شده")
                        .setMessage("این جایزه مربوط به روز دیگری است و بعد از نیمه‌شب قابل استفاده نیست.")
                        .setPositiveButton("باشه", null).show()
                }
                saved.optBoolean("wrongMode") -> throw IllegalArgumentException("حالت آزمایش گوشی و لپ‌تاپ با هم هماهنگ نیستند.")
                saved.optBoolean("duplicate") -> {
                    AlertDialog.Builder(this).setTitle("این QR قبلاً استفاده شده")
                        .setMessage("این کد قبلاً در همین گوشی ثبت شده و دوباره اعتبار اضافه نمی‌کند. موجودی فعلی: " +
                            saved.optInt("walletMinutes", 0) + " دقیقه")
                        .setPositiveButton("باشه", null).show()
                }
                !saved.optBoolean("ok") -> throw IllegalArgumentException("ثبت جایزه انجام نشد.")
                else -> {
                    val walletName = if (testReward) "کیف پول آزمایشی" else "کیف پول"
                    AlertDialog.Builder(this).setTitle(if (testReward) "اعتبار آزمایشی دریافت شد" else "اعتبار به کیف پول اضافه شد")
                        .setMessage("بازهٔ $phase با موفقیت ثبت شد.\nمقدار: $minutes دقیقه\n$walletName: " +
                            saved.optInt("walletMinutes", 0) + " دقیقه")
                        .setPositiveButton("باشه", null).show()
                }
            }
            refreshStatus()
        } catch (e: Exception) {
            AlertDialog.Builder(this).setTitle("QR قابل قبول نیست")
                .setMessage(e.message ?: "کد خوانده‌شده معتبر نیست.")
                .setPositiveButton("باشه", null).show()
        }
    }

    private fun hasFloatingWindowDetectionAccess(): Boolean {
        val expected = ComponentName(this, SelectedAppsAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { entry ->
            ComponentName.unflattenFromString(entry)?.flattenToString() == expected
        }
    }

    private fun requestFloatingWindowDetectionAccess() {
        AlertDialog.Builder(this)
            .setTitle("فعال‌کردن تشخیص پنجرهٔ شناور")
            .setMessage("برای شناسایی پنجرهٔ شناور برنامه‌های انتخاب‌شده، دسترسی «Study Flow – تشخیص پنجره‌های برنامه» را در صفحهٔ دسترس‌پذیری اندروید روشن کن. برنامه فقط نام برنامهٔ پنجرهٔ قابل‌مشاهده را بررسی می‌کند.")
            .setNegativeButton("بعداً", null)
            .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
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
        val wallet = Prefs.walletBalanceMinutes(this)
        status.text = persianDigits(wallet.toString()) + " دقیقه"
        if (::usedStatus.isInitialized) {
            usedStatus.text = "مدت استفاده از برنامه‌های انتخابی: " + formatUsedDuration(Prefs.activeUsedMillis(this))
        }
    }

    private fun showWallet() {
        val balance = Prefs.walletBalanceMinutes(this)
        val history = Prefs.walletHistory(this)
        val rows = history.take(12).map { item ->
            val part = item.optInt("phase", item.optInt("part", 0))
            val minutes = item.optInt("minutes", 0)
            val date = item.optString("date", "")
            "بازهٔ " + part + " · " + minutes + " دقیقه · " + date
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
        if (!hasFloatingWindowDetectionAccess()) {
            requestFloatingWindowDetectionAccess()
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
