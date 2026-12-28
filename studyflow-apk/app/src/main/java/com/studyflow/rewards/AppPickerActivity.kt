package com.studyflow.rewards

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class AppPickerActivity : Activity() {
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var entries: List<AppEntry>
    private lateinit var list: ListView

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entries = loadLaunchableApps()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(12))
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        ViewCompat.setOnApplyWindowInsetsListener(layout) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(18), dp(10) + bars.top, dp(18), dp(12) + bars.bottom)
            insets
        }

        val title = TextView(this).apply {
            text = "برنامه‌های مجاز در زمان جایزه"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF303932.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }
        val subtitle = TextView(this).apply {
            text = "فقط برنامه‌های انتخاب‌شده در زمان جایزه باز می‌مانند."
            textSize = 12.5f
            setTextColor(0xFF7C8278.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(2), dp(4), dp(12))
        }
        list = ListView(this).apply {
            choiceMode = ListView.CHOICE_MODE_MULTIPLE
            divider = android.graphics.drawable.ColorDrawable(0xFFD8D5CC.toInt())
            dividerHeight = dp(1)
            selector = android.graphics.drawable.ColorDrawable(0x12A0A080)
            adapter = ArrayAdapter(this@AppPickerActivity, android.R.layout.simple_list_item_multiple_choice, entries.map { it.label })
        }
        val existing = Prefs.selectedPackages(this)
        entries.forEachIndexed { index, app -> if (existing.contains(app.packageName)) list.setItemChecked(index, true) }

        val save = Button(this).apply {
            text = "ذخیرهٔ انتخاب‌ها"
            isAllCaps = false
            textSize = 15f
            minHeight = dp(54)
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                setColor(0xFF638B67.toInt())
                cornerRadius = dp(15).toFloat()
            }
            elevation = dp(2).toFloat()
            setOnClickListener {
                val selected = entries.mapIndexedNotNull { index, app -> if (list.isItemChecked(index)) app.packageName else null }.toSet()
                Prefs.saveSelectedPackages(this@AppPickerActivity, selected)
                Toast.makeText(this@AppPickerActivity, "${selected.size} برنامه ذخیره شد.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val saveHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(4))
            addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        layout.addView(saveHolder)
        setContentView(layout)
        ViewCompat.requestApplyInsets(layout)
    }

    private fun loadLaunchableApps(): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val infos = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val protectedFragments = listOf("settings", "systemui", "launcher", "permissioncontroller", "dialer", "incallui", "contacts")
        return infos.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == packageName || protectedFragments.any { pkg.lowercase().contains(it) }) return@mapNotNull null
            AppEntry(info.loadLabel(packageManager).toString(), pkg)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
}
