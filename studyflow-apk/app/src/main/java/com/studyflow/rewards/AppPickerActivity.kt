package com.studyflow.rewards

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class AppPickerActivity : Activity() {
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var entries: List<AppEntry>
    private lateinit var list: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entries = loadLaunchableApps()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 20, 16, 16)
            setBackgroundColor(0xFFF4EFE6.toInt())
        }
        val title = TextView(this).apply {
            text = "برنامه‌های مجاز در زمان جایزه"
            textSize = 19f
            setTextColor(0xFF303932.toInt())
            setPadding(4, 4, 4, 14)
        }
        list = ListView(this).apply {
            choiceMode = ListView.CHOICE_MODE_MULTIPLE
            adapter = ArrayAdapter(this@AppPickerActivity, android.R.layout.simple_list_item_multiple_choice, entries.map { it.label })
        }
        val existing = Prefs.selectedPackages(this)
        entries.forEachIndexed { index, app -> if (existing.contains(app.packageName)) list.setItemChecked(index, true) }
        val save = Button(this).apply {
            text = "ذخیرهٔ انتخاب‌ها"
            isAllCaps = false
            setOnClickListener {
                val selected = entries.mapIndexedNotNull { index, app -> if (list.isItemChecked(index)) app.packageName else null }.toSet()
                Prefs.saveSelectedPackages(this@AppPickerActivity, selected)
                Toast.makeText(this@AppPickerActivity, "${selected.size} برنامه ذخیره شد.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        layout.addView(title)
        layout.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        layout.addView(save)
        setContentView(layout)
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
