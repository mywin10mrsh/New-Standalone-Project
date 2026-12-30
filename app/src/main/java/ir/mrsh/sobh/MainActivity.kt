package ir.mrsh.sobh

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.Spinner
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var statusView: TextView
    private lateinit var locationView: TextView
    private lateinit var timeView: TextView
    private lateinit var upcomingTable: LinearLayout
    private lateinit var alarmStatusButton: Button
    private lateinit var wakeTimeButton: Button
    private lateinit var locationModeButton: Button
    private lateinit var fullScreenPermissionButton: Button
    private lateinit var autoStartSettingsButton: Button
    private lateinit var batterySettingsButton: Button
    private lateinit var lockScreenSettingsButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val cityLookupsStarted = mutableSetOf<String>()

    companion object {
        private const val REQUEST_LOCATION = 501
        private const val REQUEST_NOTIFICATIONS = 502
        private const val REQUEST_RINGTONE = 503
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmReceiver.ensureChannel(this)
        buildScreen()
        refreshSavedLocation()
        refreshTimes()
        updateAlarmStatusButton()
        updateWakeTimeButton()
        updateLocationModeButton()
        updateFullScreenPermissionButton()
    }

    override fun onResume() {
        super.onResume()
        refreshSavedLocation()
        refreshTimes()
        updateAlarmStatusButton()
        updateWakeTimeButton()
        updateLocationModeButton()
        updateFullScreenPermissionButton()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            background = IslamicDawnBackground(this@MainActivity)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(28), dp(22), dp(30))
        }

        val heading = TextView(this).apply {
            text = "سپیده‌دم"
            textSize = 32f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(android.graphics.Color.rgb(30, 48, 69))
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "بیدارباش روزانه، با زمان انتخابی پیش از طلوع آفتاب"
            textSize = 15f
            setTextColor(android.graphics.Color.rgb(92, 102, 111))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(24))
        }

        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = rounded(android.graphics.Color.WHITE, dp(18).toFloat())
        }
        timeView = TextView(this).apply {
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(android.graphics.Color.rgb(37, 56, 76))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(14))
        }
        locationView = TextView(this).apply {
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(92, 102, 111))
            gravity = Gravity.CENTER
        }
        infoCard.addView(timeView, matchWidthWrap())
        infoCard.addView(locationView, matchWidthWrap())

        val sunriseScheduleCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(14))
            background = rounded(android.graphics.Color.WHITE, dp(18).toFloat())
        }
        val scheduleTitle = TextView(this).apply {
            text = "طلوع آفتاب ۱۴ روز آینده"
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(android.graphics.Color.rgb(37, 56, 76))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(5))
        }
        val scheduleSubtitle = TextView(this).apply {
            text = "بر اساس موقعیت فعال و روش مؤسسه ژئوفیزیک دانشگاه تهران"
            textSize = 12f
            setTextColor(android.graphics.Color.rgb(106, 109, 111))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        upcomingTable = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        sunriseScheduleCard.addView(scheduleTitle, matchWidthWrap())
        sunriseScheduleCard.addView(scheduleSubtitle, matchWidthWrap())
        sunriseScheduleCard.addView(upcomingTable, matchWidthWrap())

        val manualHomeButton = makeButton("انتخاب استان و شهر خانه") { showManualHomeDialog() }
        locationModeButton = makeButton("حالت خانه", primary = true) {
            if (AppPrefs.isTravelMode(this)) returnToHome()
            else fetchLocation()
        }
        val soundButton = makeButton("انتخاب صدای آلارم از گوشی") { chooseAlarmSound() }
        wakeTimeButton = makeButton("زمان بیدارباش") { showWakeTimeDialog() }
        alarmStatusButton = makeButton("وضعیت برنامه", primary = true) {
            if (AppPrefs.areAlarmsEnabled(this)) deactivateAlarm() else activateAlarm()
            updateAlarmStatusButton()
        }
        fullScreenPermissionButton = makeButton("اجازه نمایش تمام‌صفحه آلارم") {
            openFullScreenPermissionSettings()
        }
        autoStartSettingsButton = makeButton("اجازه آغاز خودکار در پس‌زمینه") {
            openAutoStartSettings()
        }
        batterySettingsButton = makeButton("حذف محدودیت باتری برای آلارم") {
            openBatteryOptimizationSettings()
        }
        lockScreenSettingsButton = makeButton("تنظیمات صفحه‌قفل گوشی") {
            openLockScreenSettings()
        }
        val testButton = makeButton("آزمایش آلارم؛ زنگ بعد از ۱ دقیقه", primary = true) {
            scheduleTestAlarm()
        }

        statusView = TextView(this).apply {
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(48, 85, 67))
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(18), dp(8), dp(10))
        }

        val method = TextView(this).apply {
            text = "روش محاسبه: مؤسسه ژئوفیزیک دانشگاه تهران\n" +
                "طلوع با مرکز ظاهری خورشید در ارتفاع ۰٫۸۳۳۳- درجه؛ " +
                "محاسبه روی خود گوشی و بدون نیاز به اینترنت انجام می‌شود.\n" +
                "منطقه زمانی از تنظیمات تاریخ و ساعت گوشی گرفته می‌شود.\n" +
                "فهرست شهرها: تقسیمات کشوری ۱۴۰۴؛ مختصات شهر انتخابی با Open-Meteo و داده‌های GeoNames."
            textSize = 13f
            setTextColor(android.graphics.Color.rgb(106, 109, 111))
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(10))
        }

        root.addView(heading, matchWidthWrap())
        root.addView(subtitle, matchWidthWrap())
        root.addView(infoCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })
        root.addView(sunriseScheduleCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(18) })
        root.addView(wakeTimeButton, buttonParams())
        root.addView(manualHomeButton, buttonParams())
        root.addView(locationModeButton, buttonParams())
        root.addView(soundButton, buttonParams())
        root.addView(alarmStatusButton, buttonParams())
        root.addView(fullScreenPermissionButton, buttonParams())
        root.addView(autoStartSettingsButton, buttonParams())
        root.addView(batterySettingsButton, buttonParams())
        root.addView(lockScreenSettingsButton, buttonParams())
        root.addView(testButton, buttonParams())
        root.addView(statusView, matchWidthWrap())
        root.addView(method, matchWidthWrap())

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun makeButton(label: String, primary: Boolean = false, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 15f
            isAllCaps = false
            setTextColor(if (primary) android.graphics.Color.WHITE else android.graphics.Color.rgb(35, 54, 74))
            background = rounded(
                if (primary) android.graphics.Color.rgb(35, 57, 78)
                else android.graphics.Color.rgb(232, 225, 210),
                dp(14).toFloat()
            )
            setOnClickListener { action() }
        }
    }

    private fun updateWakeTimeButton() {
        if (!::wakeTimeButton.isInitialized) return
        val minutes = AppPrefs.alarmAdvanceMinutes(this)
        wakeTimeButton.text = if (minutes == 60) {
            "زمان بیدارباش: یک ساعت قبل از طلوع"
        } else {
            "زمان بیدارباش: نیم ساعت قبل از طلوع"
        }
    }

    private fun showWakeTimeDialog() {
        val options = arrayOf("نیم ساعت قبل از طلوع", "یک ساعت قبل از طلوع")
        val values = intArrayOf(30, 60)
        val selected = values.indexOf(AppPrefs.alarmAdvanceMinutes(this)).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("زمان بیدارباش")
            .setSingleChoiceItems(options, selected) { dialog, which ->
                val minutes = values[which]
                AppPrefs.setAlarmAdvanceMinutes(this, minutes)
                updateWakeTimeButton()
                refreshTimes()
                if (AppPrefs.areAlarmsEnabled(this)) {
                    val point = AppPrefs.location(this)
                    val trigger = point?.let { AlarmScheduler.scheduleNext(this, it.first, it.second) }
                    statusView.text = if (trigger != null) {
                        "زمان بیدارباش تغییر کرد. آلارم بعدی: ${AlarmScheduler.formatTrigger(trigger)}"
                    } else {
                        "زمان انتخابی ذخیره شد، اما زمان‌بندی آلارم بعدی انجام نشد؛ دسترسی آلارم دقیق را بررسی کن."
                    }
                } else {
                    statusView.text = "زمان بیدارباش ذخیره شد؛ با فعال‌کردن برنامه اعمال می‌شود."
                }
                dialog.dismiss()
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    private fun updateAlarmStatusButton() {
        if (!::alarmStatusButton.isInitialized) return
        val enabled = AppPrefs.areAlarmsEnabled(this)
        alarmStatusButton.text = if (enabled) {
            "● برنامه فعال است  |  لمس برای غیرفعال‌سازی"
        } else {
            "● برنامه غیرفعال است  |  لمس برای فعال‌سازی"
        }
        alarmStatusButton.setTextColor(android.graphics.Color.WHITE)
        alarmStatusButton.background = rounded(
            if (enabled) android.graphics.Color.rgb(40, 145, 75)
            else android.graphics.Color.rgb(190, 55, 55),
            dp(14).toFloat()
        )
    }

    private fun updateFullScreenPermissionButton() {
        if (!::fullScreenPermissionButton.isInitialized) return
        if (Build.VERSION.SDK_INT < 34) {
            fullScreenPermissionButton.visibility = android.view.View.GONE
            return
        }

        fullScreenPermissionButton.visibility = android.view.View.VISIBLE
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val allowed = manager.canUseFullScreenIntent()
        val notificationsEnabled =
            androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()
        val channel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.getNotificationChannel(AlarmReceiver.CHANNEL_ID)
        } else null
        val channelReady = channel == null ||
            channel.importance >= android.app.NotificationManager.IMPORTANCE_HIGH

        val ready = allowed && notificationsEnabled && channelReady
        fullScreenPermissionButton.text = when {
            !allowed -> "● اجازهٔ تمام‌صفحه خاموش است  |  لمس برای فعال‌سازی"
            !notificationsEnabled -> "● اعلان‌های برنامه خاموش است"
            !channelReady -> "● اولویت اعلان آلارم پایین است"
            else -> "● مجوز تمام‌صفحه و اولویت اعلان فعال است"
        }
        fullScreenPermissionButton.setTextColor(android.graphics.Color.WHITE)
        fullScreenPermissionButton.background = rounded(
            if (ready) android.graphics.Color.rgb(40, 145, 75)
            else android.graphics.Color.rgb(190, 105, 35),
            dp(14).toFloat()
        )
    }

    private fun openFullScreenPermissionSettings() {
        if (Build.VERSION.SDK_INT < 34) {
            statusView.text = "در نسخهٔ اندروید این گوشی، مجوز جداگانهٔ تمام‌صفحه وجود ندارد."
            return
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (manager.canUseFullScreenIntent()) {
            statusView.text = "اجازهٔ نمایش تمام‌صفحه آلارم از قبل روشن است."
            updateFullScreenPermissionButton()
            return
        }

        statusView.text = "در صفحهٔ تنظیمات، اجازهٔ نمایش اعلان تمام‌صفحه را برای سپیده‌دم روشن کن؛ سپس به برنامه برگرد."
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                statusView.text = "از تنظیمات گوشی وارد دسترسی‌های ویژهٔ برنامه‌ها و سپس اعلان‌های تمام‌صفحهٔ سپیده‌دم شو."
            }
        }
    }

    private fun openAutoStartSettings() {
        statusView.text =
            "در صفحهٔ آغاز خودکار، اجازهٔ سپیده‌دم را روشن کن. این گزینه برای شروع برنامه پس از روشن‌شدن گوشی است."

        // HyperOS/MIUI keeps Background autostart in Xiaomi Security Center.
        val settingsTargets = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            Intent("miui.intent.action.OP_AUTO_START")
                .setPackage("com.miui.securitycenter")
        )

        for (target in settingsTargets) {
            try {
                startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
                // Try the next known Xiaomi route.
            }
        }

        // On non-Xiaomi builds or newer HyperOS variants, open this app's details.
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
            )
            statusView.text =
                "مسیر خودکار باز نشد. در اطلاعات برنامه، بخش «آغاز خودکار در پس‌زمینه» را باز و سپیده‌دم را روشن کن."
        } catch (_: Exception) {
            statusView.text =
                "تنظیمات > برنامه‌ها > آغاز خودکار در پس‌زمینه؛ سپیده‌دم را روشن کن."
        }
    }

    private fun openBatteryOptimizationSettings() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !powerManager.isIgnoringBatteryOptimizations(packageName)
        ) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:$packageName"))
                )
                statusView.text =
                    "درخواست حذف بهینه‌سازی باتری باز شد. اجازه را تأیید کن؛ سپس در تنظیمات برنامهٔ شیائومی، Battery saver را روی «No restrictions / بدون محدودیت» بگذار."
                return
            } catch (_: Exception) {
                // Continue to the app details page.
            }
        }

        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
            )
            statusView.text =
                "در اطلاعات سپیده‌دم، Battery saver را روی «No restrictions / بدون محدودیت» بگذار. سپس در صفحهٔ برنامه‌های اخیر، کارت سپیده‌دم را قفل کن."
        } catch (_: Exception) {
            statusView.text =
                "از تنظیمات گوشی > برنامه‌ها > سپیده‌دم، Battery saver را روی «بدون محدودیت» بگذار و برنامه را در صفحهٔ اخیر قفل کن."
        }
    }

    private fun openLockScreenSettings() {
        statusView.text =
            "برای نمایش صفحهٔ آلارم روی قفل گوشی، در صفحهٔ اطلاعات سپیده‌دم این موارد را فعال کن: " +
            "نمایش روی صفحهٔ قفل، پنجره‌های بازشو در پس‌زمینه و شروع خودکار/فعالیت پس‌زمینه. " +
            "همچنین اعلان سپیده‌دم را در اعلان‌های صفحهٔ قفل مجاز کن."

        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            statusView.text =
                "تنظیمات > برنامه‌ها > سپیده‌دم > سایر مجوزها؛ «نمایش روی صفحهٔ قفل» و «نمایش پنجرهٔ بازشو» را فعال کن."
        }
    }

    private fun updateLocationModeButton() {
        if (!::locationModeButton.isInitialized) return
        val travelling = AppPrefs.isTravelMode(this)
        locationModeButton.text = if (travelling) {
            "● حالت سفر فعال است  |  لمس برای بازگشت به خانه"
        } else {
            "● حالت خانه فعال است  |  لمس برای شروع سفر و دریافت GPS"
        }
        locationModeButton.setTextColor(android.graphics.Color.WHITE)
        locationModeButton.background = rounded(
            if (travelling) android.graphics.Color.rgb(226, 126, 35)
            else android.graphics.Color.rgb(38, 105, 190),
            dp(14).toFloat()
        )
    }

    private fun ensureAlarmPermissions(): Boolean {
        // Exact alarm permission is required for reliable sunrise scheduling.
        // Notification and full-screen permissions only affect presentation;
        // they must never prevent the audible alarm from being scheduled.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!manager.canScheduleExactAlarms()) {
                statusView.text = "دسترسی «زنگ هشدار و یادآورها» را فعال کن و دوباره بزن."
                try {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:$packageName"))
                    )
                } catch (_: Exception) {
                    statusView.text = "از تنظیمات گوشی، دسترسی زنگ هشدار و یادآورها را فعال کن."
                }
                return false
            }
        }

        val notificationsEnabled =
            androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()
        val postNotificationsGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if ((!notificationsEnabled || !postNotificationsGranted) && Build.VERSION.SDK_INT >= 33) {
            // Ask for notification display permission, but keep scheduling the alarm:
            // the alarm audio is started independently by AlarmSoundService.
            if (postNotificationsGranted.not()) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS
                )
            }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!notificationManager.canUseFullScreenIntent()) {
                statusView.text =
                    "هشدار: مجوز تمام‌صفحه خاموش است؛ آلارم صوتی همچنان زمان‌بندی می‌شود. برای نمایش صفحهٔ قفل، دکمهٔ مجوز تمام‌صفحه را فعال کن."
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val channel = notificationManager.getNotificationChannel(AlarmReceiver.CHANNEL_ID)
            if (channel != null &&
                channel.importance < android.app.NotificationManager.IMPORTANCE_HIGH
            ) {
                statusView.text =
                    "هشدار: اولویت اعلان برای نمایش تمام‌صفحه پایین است؛ صدای مستقل آلارم زمان‌بندی می‌شود."
            }
        }

        return true
    }

    private fun activateAlarm() {
        if (!ensureAlarmPermissions()) {
            updateAlarmStatusButton()
            return
        }

        val point = AppPrefs.location(this)
        if (point == null) {
            statusView.text = "اول موقعیت خانه را با GPS یا ورود دستی تنظیم کن."
            updateAlarmStatusButton()
            return
        }

        AppPrefs.setAlarmsEnabled(this, true)
        val trigger = AlarmScheduler.scheduleNext(this, point.first, point.second)
        if (trigger == null) {
            AppPrefs.setAlarmsEnabled(this, false)
            statusView.text = "زمان طلوع برای این موقعیت محاسبه نشد یا اجازه آلارم دقیق فعال نیست."
            updateAlarmStatusButton()
            return
        }
        updateAlarmStatusButton()
        val fullScreenNote = if (
            Build.VERSION.SDK_INT >= 34 &&
            !(getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                .canUseFullScreenIntent()
        ) " (نمایش تمام‌صفحه محدود است، اما صدا و اعلان فعال‌اند.)" else ""
        statusView.text = "آلارم روزانه فعال شد. زمان بعدی: ${AlarmScheduler.formatTrigger(trigger)}$fullScreenNote"
        refreshTimes()
    }

    private fun deactivateAlarm() {
        AlarmScheduler.cancelAll(this)
        statusView.text = "برنامه غیرفعال شد؛ آلارم روزانه و آزمایشی لغو شدند."
        updateAlarmStatusButton()
    }

    private fun scheduleTestAlarm() {
        if (!ensureAlarmPermissions()) return
        val trigger = AlarmScheduler.scheduleTest(this)
        if (trigger == null) {
            statusView.text = "آزمایش زمان‌بندی نشد؛ دسترسی آلارم دقیق را بررسی کن."
            return
        }
        val fullScreenNote = if (
            Build.VERSION.SDK_INT >= 34 &&
            !(getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                .canUseFullScreenIntent()
        ) " (صفحهٔ تمام‌صفحه ممکن است باز نشود، اما صدا و اعلان فعال‌اند.)" else ""
        statusView.text = "آلارم آزمایشی تنظیم شد؛ حدود ۱ دقیقه دیگر زنگ می‌زند. این آزمایش آلارم روزانه را تغییر نمی‌دهد.$fullScreenNote"
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun fetchLocation() {
        if (!hasLocationPermission()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQUEST_LOCATION
            )
            statusView.text = "برای حالت سفر، اجازه دریافت موقعیت را بده."
            return
        }

        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { provider -> try { manager.isProviderEnabled(provider) } catch (_: Exception) { false } }

        if (providers.isEmpty()) {
            statusView.text = "موقعیت مکانی گوشی خاموش است؛ آن را روشن کن و دوباره بزن."
            return
        }

        val cached = providers.mapNotNull { provider ->
            try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
        }.filter { System.currentTimeMillis() - it.time <= 5 * 60 * 1000L }
            .maxByOrNull { it.time }

        var received = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (received) return
                received = true
                manager.removeUpdates(this)
                handler.removeCallbacksAndMessages(null)
                saveTravelLocation(location)
            }
            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try {
            providers.forEach { provider ->
                try {
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                } catch (_: Exception) {}
            }
        } catch (_: SecurityException) {
            statusView.text = "دسترسی موقعیت در تنظیمات گوشی فعال نیست."
            return
        }

        handler.postDelayed({
            if (!received) {
                manager.removeUpdates(listener)
                if (cached != null) {
                    saveTravelLocation(cached)
                    statusView.text = "آخرین موقعیت تازه گوشی برای سفر ذخیره شد؛ نام شهر هم در حال تشخیص است."
                } else {
                    statusView.text = "موقعیت دریافت نشد؛ GPS را روشن کن و دوباره تلاش کن."
                }
            }
        }, 20_000)

        statusView.text = "در حال یافتن موقعیت فعلی برای حالت سفر با GPS…"
    }

    private fun saveTravelLocation(location: Location) {
        val point = location.latitude to location.longitude
        AppPrefs.saveTravelLocation(this, point.first, point.second)
        refreshSavedLocation()
        refreshTimes()
        updateLocationModeButton()
        rescheduleActiveAlarmIfPossible()
        statusView.text = "حالت سفر فعال شد؛ موقعیت ذخیره شد و نام شهر در حال تشخیص است."
        resolveSavedCityName(point, isTravel = true)
    }

    private fun showManualHomeDialog() {
        val provinces = try {
            IranCityDirectory.provinces(this)
        } catch (_: Exception) {
            statusView.text = "فهرست استان‌ها و شهرها بارگذاری نشد."
            return
        }
        if (provinces.isEmpty()) {
            statusView.text = "فهرست شهرها خالی است."
            return
        }

        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), 0)
        }
        val provinceLabel = TextView(this).apply {
            text = "استان"
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(50, 60, 70))
            setPadding(0, dp(4), 0, dp(6))
        }
        val provinceSpinner = Spinner(this)
        val cityLabel = TextView(this).apply {
            text = "شهر"
            textSize = 14f
            setTextColor(android.graphics.Color.rgb(50, 60, 70))
            setPadding(0, dp(14), 0, dp(6))
        }
        val citySpinner = Spinner(this)
        val provinceAdapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, provinces.map { it.name }
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        provinceSpinner.adapter = provinceAdapter

        fun fillCities(provinceIndex: Int, preferredCity: String? = null) {
            val province = provinces.getOrNull(provinceIndex) ?: return
            val names = IranCityDirectory.cities(this, province.id)
            val cityAdapter = ArrayAdapter(
                this, android.R.layout.simple_spinner_item, names
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            citySpinner.adapter = cityAdapter
            val preferredIndex = names.indexOf(preferredCity)
            if (preferredIndex >= 0) citySpinner.setSelection(preferredIndex)
        }

        provinceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long
            ) {
                fillCities(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        fields.addView(provinceLabel, matchWidthWrap())
        fields.addView(provinceSpinner, matchWidthWrap())
        fields.addView(cityLabel, matchWidthWrap())
        fields.addView(citySpinner, matchWidthWrap())

        val dialog = AlertDialog.Builder(this)
            .setTitle("انتخاب استان و شهر خانه")
            .setMessage("استان و شهر را انتخاب کن؛ مختصات جغرافیایی به‌صورت خودکار پیدا می‌شود.")
            .setView(fields)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("ثبت شهر خانه", null)
            .create()

        dialog.setOnShowListener {
            val savedProvince = AppPrefs.homeProvinceName(this)
            val initialProvince = provinces.indexOfFirst { it.name == savedProvince }
            if (initialProvince >= 0) {
                provinceSpinner.setSelection(initialProvince)
                fillCities(initialProvince, AppPrefs.homeCityName(this))
            } else {
                fillCities(0)
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val province = provinces.getOrNull(provinceSpinner.selectedItemPosition)
                val city = citySpinner.selectedItem as? String
                if (province == null || city.isNullOrBlank()) {
                    statusView.text = "استان و شهر را انتخاب کن."
                    return@setOnClickListener
                }

                val confirmButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                confirmButton.isEnabled = false
                statusView.text = "در حال پیدا کردن مختصات $city، ${province.name}…"

                CityResolver.findCityCoordinates(city, province.name) { result ->
                    if (isFinishing) return@findCityCoordinates
                    if (result == null) {
                        statusView.text = "مختصات این شهر پیدا نشد؛ اتصال اینترنت را بررسی کن یا از GPS استفاده کن."
                        confirmButton.isEnabled = true
                    } else {
                        AppPrefs.saveHomeLocation(
                            this, result.latitude, result.longitude, city, province.name
                        )
                        refreshSavedLocation()
                        refreshTimes()
                        updateLocationModeButton()
                        rescheduleActiveAlarmIfPossible()
                        statusView.text = "موقعیت خانه روی $city، استان ${province.name} تنظیم شد."
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun returnToHome() {
        if (AppPrefs.homeLocation(this) == null) {
            statusView.text = "هنوز موقعیت خانه ثبت نشده است."
            return
        }
        AppPrefs.useHomeLocation(this)
        refreshSavedLocation()
        refreshTimes()
        updateLocationModeButton()
        rescheduleActiveAlarmIfPossible()
        statusView.text = "حالت سفر خاموش شد؛ از این به بعد موقعیت خانه مبنای محاسبه است."
    }

    private fun rescheduleActiveAlarmIfPossible() {
        if (!AppPrefs.areAlarmsEnabled(this)) return
        val manager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return
        val point = AppPrefs.location(this) ?: return
        AlarmScheduler.scheduleNext(this, point.first, point.second)
    }

    private fun refreshSavedLocation() {
        val home = AppPrefs.homeLocation(this)
        val active = AppPrefs.location(this)
        val travelling = AppPrefs.isTravelMode(this)
        val mode = if (travelling) "سفر" else "خانه"
        val homeText = home?.let { "${formatCoordinate(it.first)}، ${formatCoordinate(it.second)}" }
            ?: "ثبت نشده"
        val activeText = active?.let { "${formatCoordinate(it.first)}، ${formatCoordinate(it.second)}" }
            ?: "ثبت نشده"
        val homeCity = AppPrefs.homeCityName(this)
            ?: if (home == null) "ثبت نشده" else "در حال تشخیص شهر…"
        val activeCity = if (travelling) {
            AppPrefs.travelCityName(this)
                ?: if (active == null) "ثبت نشده" else "در حال تشخیص شهر…"
        } else {
            AppPrefs.homeCityName(this)
                ?: if (home == null) "ثبت نشده" else "در حال تشخیص شهر…"
        }
        val activeProvince = if (travelling) AppPrefs.travelProvinceName(this)
            else AppPrefs.homeProvinceName(this)
        val activeCityLabel = if (activeProvince.isNullOrBlank()) activeCity
            else "$activeCity، $activeProvince"

        locationView.text =
            "شهر خانه: $homeCity\nموقعیت خانه: $homeText\n\n" +
            "شهر محل حضور ($mode): $activeCityLabel\nمبنای محاسبه: $activeText"

        if (home != null && AppPrefs.homeCityName(this).isNullOrBlank()) {
            resolveSavedCityName(home, isTravel = false)
        }
        val travel = AppPrefs.travelLocation(this)
        if (travel != null && AppPrefs.travelCityName(this).isNullOrBlank()) {
            resolveSavedCityName(travel, isTravel = true)
        }
    }

    private fun resolveSavedCityName(point: Pair<Double, Double>, isTravel: Boolean) {
        val key = (if (isTravel) "travel:" else "home:") +
            String.format(Locale.US, "%.5f,%.5f", point.first, point.second)
        if (!cityLookupsStarted.add(key)) return

        CityResolver.lookupLiveLocation(this, point.first, point.second) { cityName ->
            if (isFinishing || isDestroyed) return@lookupLiveLocation
            if (cityName.isNullOrBlank()) {
                cityLookupsStarted.remove(key)
                if (::statusView.isInitialized) {
                    statusView.text = "موقعیت ذخیره شد؛ نام شهر هنوز از سرویس نقشه دریافت نشده است."
                }
                return@lookupLiveLocation
            }
            if (isTravel) AppPrefs.setTravelCityName(this, cityName)
            else AppPrefs.setHomeCityName(this, cityName)
            refreshSavedLocation()
        }
    }

    private fun formatCoordinate(value: Double): String =
        String.format(Locale.US, "%.4f", value)

    private fun refreshTimes() {
        if (!::timeView.isInitialized) return
        val point = AppPrefs.location(this)
        if (point == null) {
            timeView.text = "ابتدا شهر خانه را از فهرست استان‌ها و شهرها انتخاب کن."
            renderUpcomingSunrises(null)
            return
        }
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = LocalDate.now(zone)
        var date = today
        var sunrise = SunriseCalculator.sunrise(date, point.first, point.second, zone)
        val advanceMinutes = AppPrefs.alarmAdvanceMinutes(this)
        var trigger = sunrise?.minusMinutes(advanceMinutes.toLong())
        if (trigger == null) {
            timeView.text = "طلوع در این موقعیت با این تاریخ محاسبه‌پذیر نیست."
            renderUpcomingSunrises(point)
            return
        }
        if (!trigger.toInstant().isAfter(now)) {
            date = today.plusDays(1)
            sunrise = SunriseCalculator.sunrise(date, point.first, point.second, zone)
            trigger = sunrise?.minusMinutes(advanceMinutes.toLong())
        }
        if (sunrise == null || trigger == null) {
            timeView.text = "زمان طلوع برای روز بعد قابل محاسبه نیست."
            renderUpcomingSunrises(point)
            return
        }
        val format = DateTimeFormatter.ofPattern("HH:mm")
        val advanceLabel = if (advanceMinutes == 60) "یک ساعت قبل" else "نیم ساعت قبل"
        timeView.text = "طلوع آفتاب: ${sunrise.format(format)}\\n" +
            "زمان آلارم: ${trigger.format(format)}  ($advanceLabel)"
        renderUpcomingSunrises(point)
    }


    private fun renderUpcomingSunrises(point: Pair<Double, Double>?) {
        if (!::upcomingTable.isInitialized) return
        upcomingTable.removeAllViews()

        if (point == null) {
            val empty = TextView(this).apply {
                text = "برای نمایش برنامهٔ ۱۴ روزه، ابتدا موقعیت خانه را ثبت کن."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(android.graphics.Color.rgb(106, 109, 111))
                setPadding(0, dp(12), 0, dp(12))
            }
            upcomingTable.addView(empty, matchWidthWrap())
            return
        }

        val zone = ZoneId.systemDefault()
        addScheduleRow("تاریخ", "طلوع", "آلارم", header = true)

        val today = LocalDate.now(zone)
        val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale("fa", "IR"))
        for (offset in 0 until 14) {
            val date = today.plusDays(offset.toLong())
            val sunrise = SunriseCalculator.sunrise(date, point.first, point.second, zone)
            val dateText = formatPersianDate(date)
            val sunriseText = sunrise?.format(timeFormat) ?: "—"
            val advanceMinutes = AppPrefs.alarmAdvanceMinutes(this)
            val alarmText = sunrise?.minusMinutes(advanceMinutes.toLong())?.format(timeFormat) ?: "—"
            addScheduleRow(dateText, sunriseText, alarmText, header = false)
        }
    }

    private fun addScheduleRow(
        date: String,
        sunrise: String,
        alarm: String,
        header: Boolean
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(9), dp(2), dp(9))
            if (header) {
                setBackgroundColor(android.graphics.Color.rgb(238, 233, 222))
            }
        }

        fun cell(value: String, weight: Float, align: Int): TextView =
            TextView(this).apply {
                text = value
                textSize = if (header) 12f else 11.5f
                gravity = align or Gravity.CENTER_VERTICAL
                setTextColor(
                    if (header) android.graphics.Color.rgb(42, 59, 76)
                    else android.graphics.Color.rgb(75, 82, 88)
                )
                if (header) typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(dp(2), 0, dp(2), 0)
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, weight
                )
            }

        row.addView(cell(date, 2.2f, Gravity.RIGHT))
        row.addView(cell(sunrise, 1f, Gravity.CENTER))
        row.addView(cell(alarm, 1f, Gravity.CENTER))
        upcomingTable.addView(row, matchWidthWrap())

        if (!header) {
            val divider = android.view.View(this).apply {
                setBackgroundColor(android.graphics.Color.rgb(235, 233, 228))
            }
            upcomingTable.addView(divider, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ))
        }
    }

    private fun formatPersianDate(date: LocalDate): String {
        val (year, month, day) = gregorianToJalali(date.year, date.monthValue, date.dayOfMonth)
        val monthNames = arrayOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
        )
        val weekdayNames = arrayOf(
            "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه",
            "جمعه", "شنبه", "یکشنبه"
        )
        val weekday = weekdayNames[date.dayOfWeek.value - 1]
        return persianDigits(weekday + "، " + day + " " + monthNames[month - 1] + " " + year)
    }

    /** Gregorian to Solar Hijri/Jalali civil date conversion. */
    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val monthOffsets = intArrayOf(
            0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334
        )
        val adjustedYear = if (gm > 2) gy + 1 else gy
        var days = 355666L +
            365L * gy +
            (adjustedYear + 3L) / 4L -
            (adjustedYear + 99L) / 100L +
            (adjustedYear + 399L) / 400L +
            gd +
            monthOffsets[gm - 1]

        var jy = -1595L + 33L * (days / 12053L)
        days %= 12053L
        jy += 4L * (days / 1461L)
        days %= 1461L

        if (days > 365L) {
            jy += (days - 1L) / 365L
            days = (days - 1L) % 365L
        }

        val jm: Int
        val jd: Int
        if (days < 186L) {
            jm = 1 + (days / 31L).toInt()
            jd = 1 + (days % 31L).toInt()
        } else {
            jm = 7 + ((days - 186L) / 30L).toInt()
            jd = 1 + ((days - 186L) % 30L).toInt()
        }
        return Triple(jy.toInt(), jm, jd)
    }

    private fun persianDigits(value: String): String {
        val latin = "0123456789"
        val persian = "۰۱۲۳۴۵۶۷۸۹"
        return buildString(value.length) {
            value.forEach { ch ->
                val index = latin.indexOf(ch)
                append(if (index >= 0) persian[index] else ch)
            }
        }
    }

    private fun chooseAlarmSound() {
        val prefs = getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE)
        val existing = prefs.getString(AppPrefs.SOUND_URI, null)?.let { Uri.parse(it) }
        val picker = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "انتخاب صدای بیدارباش")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
        }
        startActivityForResult(picker, REQUEST_RINGTONE)
    }

    @Deprecated("Deprecated by Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_RINGTONE && resultCode == RESULT_OK) {
            val picked = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE).edit()
                .putString(AppPrefs.SOUND_URI, picked?.toString())
                .apply()
            statusView.text = "صدای انتخاب‌شده ذخیره شد."
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_LOCATION -> {
                if (hasLocationPermission()) fetchLocation()
                else statusView.text = "بدون اجازه موقعیت، حالت سفر نمی‌تواند موقعیت را دریافت کند."
            }
            REQUEST_NOTIFICATIONS -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    statusView.text = "اجازه اعلان فعال شد؛ حالا دکمه فعال‌سازی یا آزمایش را دوباره بزن."
                } else {
                    statusView.text = "برای نمایش صفحه آلارم باید اجازه اعلان‌ها را فعال کنی."
                }
            }
        }
    }

    private fun rounded(color: Int, radius: Float): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }
    }

    private fun buttonParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
    ).apply { bottomMargin = dp(10) }

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
