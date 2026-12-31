package com.studyflow.rewards

import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.time.LocalTime

class MorningRewardsActivity : Activity() {
    private lateinit var result: TextView
    private lateinit var wheel: MorningWheelView
    private lateinit var realCodeView: TextView
    private lateinit var realCodeInput: EditText
    private lateinit var realRedeemButton: Button
    private lateinit var testCodeView: TextView
    private lateinit var testCodeInput: EditText
    private lateinit var testRedeemButton: Button
    private lateinit var realSpinButton: Button
    private lateinit var testSpinButton: Button
    private lateinit var realCodePanel: LinearLayout
    private lateinit var testCodePanel: LinearLayout
    private var wheelAnimating = false

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        updateTimeState()
    }

    override fun onResume() {
        super.onResume()
        if (::realSpinButton.isInitialized) updateTimeState()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        scroll.addView(root)
        setContentView(scroll)

        val title = TextView(this).apply {
            text = "جایزهٔ صبحگاهی"
            textSize = 24f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFF315D3E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(8))
        }
        val intro = TextView(this).apply {
            text = "گردونهٔ صبحگاهی از ۰۴:۰۰ تا ۰۷:۱۵ فعال است. جایزه‌های واقعی تا ساعت ۰۸:۰۰ اعتبار دارند."
            textSize = 13f
            setTextColor(0xFF657366.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(4), dp(6), dp(10))
        }
        root.addView(title)
        root.addView(intro)

        val settingsButton = Button(this).apply {
            text = "⚙ تنظیم برنامه‌های جایزه صبحگاهی"
            isAllCaps = false
            textSize = 13f
            minHeight = dp(46)
            setTextColor(0xFF405A46.toInt())
            background = rounded(0xFFE7EBDD.toInt(), 14)
            setOnClickListener {
                startActivity(Intent(this@MorningRewardsActivity, MorningRewardSettingsActivity::class.java))
            }
        }
        root.addView(settingsButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
        ).apply { bottomMargin = dp(12) })

        val wheelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(18), dp(12), dp(18))
            background = rounded(0xFFE7EBDD.toInt(), 24)
            elevation = dp(2).toFloat()
        }
        wheel = MorningWheelView(this)
        wheelCard.addView(wheel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(310)
        ))
        result = TextView(this).apply {
            text = "برای دیدن جایزهٔ امروز، گردونه را بچرخان."
            textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFF315D3E.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(14), dp(4), dp(12))
        }
        realSpinButton = Button(this).apply {
            text = "چرخاندن گردونهٔ صبحگاهی"
            isAllCaps = false
            textSize = 15f
            minHeight = dp(54)
            setTextColor(0xFFFFFFFF.toInt())
            background = rounded(0xFF638B67.toInt(), 16)
            setOnClickListener { spin(test = false) }
        }
        wheelCard.addView(result)
        wheelCard.addView(realSpinButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
        ))
        root.addView(wheelCard)

        realCodePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFFF9F7F1.toInt(), 18)
        }
        realCodeView = TextView(this).apply {
            text = "بعد از برنده‌شدن جایزهٔ برنامه‌ای، کد یک‌بارمصرف اینجا نمایش داده می‌شود."
            textSize = 13f
            setTextColor(0xFF405A46.toInt())
            gravity = Gravity.CENTER
        }
        realCodeInput = EditText(this).apply {
            hint = "کد واقعی ۸ حرفی را وارد کن"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setTextColor(0xFF303932.toInt())
            visibility = View.GONE
        }
        realRedeemButton = Button(this).apply {
            text = "تأیید کد واقعی و بازکردن برنامه"
            isAllCaps = false
            visibility = View.GONE
            setOnClickListener { redeem(realCodeInput.text?.toString().orEmpty(), expectedTest = false) }
        }
        realCodePanel.addView(realCodeView)
        realCodePanel.addView(realCodeInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
        ).apply { topMargin = dp(8) })
        realCodePanel.addView(realRedeemButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(6) })
        root.addView(realCodePanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(14) })

        val testHeader = TextView(this).apply {
            text = "بخش آزمایش — جدا از جایزه‌های واقعی"
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFF9A6A1E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, dp(8))
        }
        testSpinButton = Button(this).apply {
            text = "آزمایش جایزه صبحگاهی · چرخش چندباره"
            isAllCaps = false
            textSize = 14f
            minHeight = dp(54)
            setTextColor(0xFF4E3C1A.toInt())
            background = rounded(0xFFF2D28A.toInt(), 16)
            setOnClickListener { spin(test = true) }
        }
        root.addView(testHeader)
        root.addView(testSpinButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
        ))

        testCodePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFFFFF8E8.toInt(), 18)
            visibility = View.GONE
        }
        testCodeView = TextView(this).apply {
            text = "کد آزمایشی اینجا نمایش داده می‌شود."
            textSize = 13f
            setTextColor(0xFF76531B.toInt())
            gravity = Gravity.CENTER
        }
        testCodeInput = EditText(this).apply {
            hint = "کد آزمایشی را اینجا وارد کن"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        testRedeemButton = Button(this).apply {
            text = "تأیید کد آزمایشی و آزمایش بازشدن برنامه"
            isAllCaps = false
            setOnClickListener { redeem(testCodeInput.text?.toString().orEmpty(), expectedTest = true) }
        }
        testCodePanel.addView(testCodeView)
        testCodePanel.addView(testCodeInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
        ).apply { topMargin = dp(8) })
        testCodePanel.addView(testRedeemButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(6) })
        root.addView(testCodePanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        val note = TextView(this).apply {
            text = "کد را داخل همین صفحهٔ Study Flow وارد کن؛ برنامه‌های دیگر خودشان کد Study Flow را نمی‌شناسند. کدها یک‌بارمصرف‌اند. برای برنامه‌های مشترک، بعد از پایان اعتبار صبحگاهی همان قفل و جایزهٔ QR پارت‌ها برقرار می‌ماند."
            textSize = 12f
            setTextColor(0xFF7C8278.toInt())
            setPadding(dp(4), dp(18), dp(4), 0)
        }
        root.addView(note)
    }

    private fun rounded(color: Int, radiusDp: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun updateTimeState() {
        val spinAllowed = MorningRewardStore.isRealSpinTime()
        realSpinButton.isEnabled = spinAllowed && !wheelAnimating
        realSpinButton.alpha = if (realSpinButton.isEnabled) 1f else 0.45f
        realSpinButton.text = if (spinAllowed) "چرخاندن گردونهٔ صبحگاهی" else "گردونهٔ واقعی فقط ۰۴:۰۰ تا ۰۷:۱۵"
        realCodePanel.visibility = if (MorningRewardStore.isMorningCodeWindow()) View.VISIBLE else View.GONE
        if (!MorningRewardStore.isMorningCodeWindow()) {
            realCodeInput.setText("")
            realCodeView.text = "مهلت جایزهٔ صبحگاهی ساعت ۰۸:۰۰ تمام شده است."
            realCodeInput.visibility = View.GONE
            realRedeemButton.visibility = View.GONE
        }
    }

    private fun missingAppSelections(): List<MorningRewardStore.Reward> =
        MorningRewardStore.missingAppSelections(this).filter { reward ->
            val pkg = MorningRewardStore.appForReward(this, reward.id)
            pkg.isNullOrBlank() || !appInstalled(pkg)
        }

    private fun ensureSelectionsBeforeSpin(): Boolean {
        val missing = missingAppSelections()
        if (missing.isEmpty()) return true
        val names = missing.joinToString("\n") { "• " + it.title }
        AlertDialog.Builder(this)
            .setTitle("اول برنامه‌های جایزه را انتخاب کن")
            .setMessage("برای این گزینه‌ها هنوز برنامه انتخاب نشده یا برنامه از گوشی حذف شده است:\n\n$names")
            .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                startActivity(Intent(this, MorningRewardSettingsActivity::class.java))
            }
            .setNegativeButton("بعداً", null)
            .show()
        return false
    }

    private fun spin(test: Boolean) {
        if (wheelAnimating) return
        if (!ensureSelectionsBeforeSpin()) return

        val outcome = MorningRewardStore.spin(this, test)
        if (!outcome.optBoolean("ok")) {
            result.text = outcome.optString("error", "چرخاندن گردونه انجام نشد.")
            return
        }

        val id = outcome.optString("id")
        val title = outcome.optString("title")
        val sectorIndex = outcome.optInt("sectorIndex", 0)
        val expiresAt = outcome.optLong("expiresAt")
        wheelAnimating = true
        realSpinButton.isEnabled = false
        testSpinButton.isEnabled = false
        result.text = "گردونه در حال چرخیدن است…"

        wheel.spinToSector(sectorIndex) {
            wheelAnimating = false
            testSpinButton.isEnabled = true
            updateTimeState()
            result.text = "🎉 جایزهٔ انتخاب‌شده: $title"
            if (outcome.optBoolean("needsApp")) {
                val selectedPackage = MorningRewardStore.appForReward(this, id)
                if (!selectedPackage.isNullOrBlank() && appInstalled(selectedPackage)) {
                    issueCode(id, selectedPackage, test, expiresAt)
                } else {
                    result.text = "$title\nبرنامهٔ مربوط در تنظیمات انتخاب نشده است."
                }
            } else {
                if (test) {
                    testCodePanel.visibility = View.GONE
                    testCodeView.text = "این جایزه فعالیتی است و به کد بازکردن برنامه نیاز ندارد."
                } else {
                    realCodeInput.visibility = View.GONE
                    realRedeemButton.visibility = View.GONE
                    realCodeView.text = "این جایزه فعالیتی است و کد بازکردن برنامه ندارد."
                }
            }
        }
    }

    private fun appInstalled(packageName: String): Boolean =
        runCatching { packageManager.getApplicationInfo(packageName, 0) }.isSuccess

    private fun issueCode(rewardId: String, packageName: String, test: Boolean, expiresAt: Long) {
        val code = MorningRewardStore.createCode(this, rewardId, packageName, test, expiresAt)
        if (test) {
            testCodePanel.visibility = View.VISIBLE
            testCodeView.text = "کد آزمایشی یک‌بارمصرف: $code\nبرنامهٔ انتخاب‌شده: " + appLabel(packageName) +
                "\nاین کد فقط برای آزمایش است و در جایزهٔ واقعی یا چرخهٔ ۷روزه اثری ندارد."
            testCodeInput.setText("")
            testCodeInput.requestFocus()
        } else {
            realCodePanel.visibility = if (MorningRewardStore.isMorningCodeWindow()) View.VISIBLE else View.GONE
            realCodeView.text = "کد آزادسازی یک‌بارمصرف: $code\nبرنامه: " + appLabel(packageName) +
                "\nمهلت ثبت این کد تا ساعت ۰۸:۰۰ صبح است."
            realCodeInput.visibility = View.VISIBLE
            realRedeemButton.visibility = View.VISIBLE
            realCodeInput.setText("")
            realCodeInput.requestFocus()
        }
    }

    private fun appLabel(packageName: String): String =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() }
            .getOrDefault(packageName)

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasAccessibilityAccess(): Boolean {
        val expected = ComponentName(this, SelectedAppsAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { ComponentName.unflattenFromString(it)?.flattenToString() == expected }
    }

    private fun redeem(raw: String, expectedTest: Boolean) {
        if (raw.isBlank()) {
            Toast.makeText(this, "ابتدا کد را وارد کن.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!expectedTest && !MorningRewardStore.isMorningCodeWindow()) {
            Toast.makeText(this, "مهلت کد واقعی صبحگاهی ساعت ۰۸:۰۰ تمام شده است.", Toast.LENGTH_LONG).show()
            return
        }
        if (!hasAccessibilityAccess()) {
            AlertDialog.Builder(this).setTitle("نیاز به مجوز تشخیص برنامه")
                .setMessage("برای تشخیص برنامهٔ باز و پنجره‌های شناور، دسترسی Study Flow را در تنظیمات دسترس‌پذیری روشن کن.")
                .setPositiveButton("رفتن به تنظیمات") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .setNegativeButton("بعداً", null).show()
            return
        }
        if (!hasUsageAccess()) {
            Toast.makeText(this, "ابتدا دسترسی برنامه‌های در حال اجرا را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "ابتدا اجازهٔ نمایش روی برنامه‌ها را فعال کن.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }

        val saved = MorningRewardStore.redeemCode(this, raw, expectedTest)
        if (!saved.optBoolean("ok")) {
            val message = saved.optString("error", "کد پذیرفته نشد.")
            if (expectedTest) testCodeView.text = message else realCodeView.text = message
            return
        }
        val isTestCode = saved.optBoolean("test")
        Prefs.setMonitoring(this, true)
        ContextCompat.startForegroundService(this, Intent(this, AppWatcherService::class.java))
        val target = appLabel(saved.optString("packageName"))
        val message = if (isTestCode) "کد آزمایشی تأیید شد؛ $target برای ۲۰ دقیقهٔ استفاده باز شد."
            else "کد صبحگاهی تأیید شد؛ $target برای ۲۰ دقیقهٔ استفاده، حداکثر تا ساعت ۰۸:۰۰ باز شد."
        if (expectedTest) testCodeView.text = message else realCodeView.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
