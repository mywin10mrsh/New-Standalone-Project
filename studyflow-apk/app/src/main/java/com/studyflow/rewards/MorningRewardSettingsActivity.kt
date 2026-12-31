package com.studyflow.rewards

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MorningRewardSettingsActivity : Activity() {
    private data class InstalledApp(val label: String, val packageName: String)
    private lateinit var root: LinearLayout
    private val rowViews = mutableMapOf<String, TextView>()
    private val rows = listOf(
        MorningRewardStore.Reward("gapfilm", "گپ‌فیلم · ۲۰ دقیقه انیمیشن", true),
        MorningRewardStore.Reward("youtube", "یوتیوب · ۲۰ دقیقه", true),
        MorningRewardStore.Reward("game", "بازی · ۲۰ دقیقه", true),
        MorningRewardStore.Reward("drawing", "نقاشی در گوشی · ۲۰ دقیقه", true),
        MorningRewardStore.Reward("traditional_music", "موسیقی سنتی · ۲۰ دقیقه", true)
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestSettingsPin()
    }

    private fun pinInput(hint: String): android.widget.EditText =
        android.widget.EditText(this).apply {
            this.hint = hint
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }

    private fun requestSettingsPin() {
        if (!Prefs.hasSettingsPin(this)) {
            createSettingsPin()
            return
        }
        val input = pinInput("رمز تنظیمات")
        AlertDialog.Builder(this)
            .setTitle("ورود به جوایز صبحگاهی")
            .setMessage("برای دیدن یا تغییر فهرست برنامه‌های جوایز صبحگاهی، رمز تنظیمات را وارد کن.")
            .setView(input)
            .setCancelable(false)
            .setNegativeButton("انصراف") { _, _ -> finish() }
            .setPositiveButton("ورود") { _, _ ->
                if (Prefs.verifySettingsPin(this, input.text?.toString().orEmpty())) {
                    buildScreen()
                } else {
                    android.widget.Toast.makeText(this, "رمز تنظیمات اشتباه است.", android.widget.Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            .show()
    }

    private fun createSettingsPin() {
        val first = pinInput("رمز جدید (حداقل ۴ نویسه)")
        val confirm = pinInput("تکرار رمز جدید")
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), 0)
            addView(first)
            addView(confirm)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("ساخت رمز تنظیمات")
            .setMessage("برای محافظت از فهرست جوایز صبحگاهی، ابتدا یک رمز تنظیمات بساز.")
            .setView(fields)
            .setCancelable(false)
            .setNegativeButton("انصراف") { _, _ -> finish() }
            .setPositiveButton("ذخیره رمز", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = first.text?.toString().orEmpty()
                when {
                    pin.length !in 4..32 ->
                        android.widget.Toast.makeText(this, "رمز باید بین ۴ تا ۳۲ نویسه باشد.", android.widget.Toast.LENGTH_LONG).show()
                    pin != confirm.text?.toString().orEmpty() ->
                        android.widget.Toast.makeText(this, "دو رمز یکسان نیستند.", android.widget.Toast.LENGTH_LONG).show()
                    !Prefs.saveSettingsPin(this, pin) ->
                        android.widget.Toast.makeText(this, "ذخیرهٔ رمز انجام نشد؛ دوباره تلاش کن.", android.widget.Toast.LENGTH_LONG).show()
                    else -> {
                        dialog.dismiss()
                        buildScreen()
                    }
                }
            }
        }
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) refreshLabels()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(26))
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(18), dp(12) + bars.top, dp(18), dp(20) + bars.bottom)
            insets
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "تنظیم برنامه‌های جایزه صبحگاهی"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF315D3E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        })
        root.addView(TextView(this).apply {
            text = "قبل از چرخاندن گردونه، برای هر جایزهٔ برنامه‌ای، برنامهٔ موردنظرت را انتخاب کن. ورزش بیرون از خانه نیازی به انتخاب برنامه ندارد."
            textSize = 13f
            setTextColor(0xFF657366.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(14))
        })

        rows.forEach { reward ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(0xFFE7EBDD.toInt(), 16)
            }
            val label = TextView(this).apply {
                text = reward.title
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF405A46.toInt())
            }
            val selection = TextView(this).apply {
                textSize = 12f
                setTextColor(0xFF7C8278.toInt())
                setPadding(0, dp(5), 0, dp(7))
            }
            rowViews[reward.id] = selection
            val choose = Button(this).apply {
                text = "انتخاب برنامه"
                isAllCaps = false
                setTextColor(0xFFFFFFFF.toInt())
                background = rounded(0xFF638B67.toInt(), 13)
                setOnClickListener { chooseApp(reward.id, reward.title) }
            }
            card.addView(label)
            card.addView(selection)
            card.addView(choose, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)
            ))
            root.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }

        root.addView(TextView(this).apply {
            text = "ورزش بیرون از خانه با موسیقی: این گزینه فعالیتی است و کد بازکردن برنامه ندارد."
            textSize = 12f
            setTextColor(0xFF657366.toInt())
            setPadding(dp(4), dp(16), dp(4), dp(12))
        })
        root.addView(Button(this).apply {
            text = "بازگشت به گردونه"
            isAllCaps = false
            setTextColor(0xFFFFFFFF.toInt())
            minHeight = dp(52)
            background = rounded(0xFF638B67.toInt(), 15)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ))
        refreshLabels()
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun refreshLabels() {
        rows.forEach { reward ->
            val pkg = MorningRewardStore.appForReward(this, reward.id)
            rowViews[reward.id]?.text = if (pkg.isNullOrBlank()) {
                "هنوز برنامه‌ای انتخاب نشده است."
            } else {
                "برنامهٔ انتخاب‌شده: " + appLabel(pkg)
            }
        }
    }

    private fun installedApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val infos = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val protected = listOf("settings", "systemui", "launcher", "permissioncontroller", "dialer", "incallui")
        return infos.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == packageName || protected.any { pkg.lowercase().contains(it) }) null
            else InstalledApp(info.loadLabel(packageManager).toString(), pkg)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    private fun chooseApp(rewardId: String, rewardTitle: String) {
        val apps = installedApps()
        if (apps.isEmpty()) {
            AlertDialog.Builder(this)
                .setMessage("هیچ برنامهٔ قابل‌انتخابی پیدا نشد. ابتدا برنامهٔ موردنظر را نصب کن.")
                .setPositiveButton("باشه", null).show()
            return
        }
        val current = MorningRewardStore.appForReward(this, rewardId)
        val labels = apps.map { app ->
            if (app.packageName == current) "✓  " + app.label + " (انتخاب فعلی)" else app.label
        }
        AlertDialog.Builder(this)
            .setTitle("انتخاب برنامه برای $rewardTitle")
            .setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)) { _, which ->
                MorningRewardStore.saveAppForReward(this, rewardId, apps[which].packageName)
                refreshLabels()
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    private fun appLabel(packageName: String): String =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() }
            .getOrDefault("برنامه نصب نیست")
}
