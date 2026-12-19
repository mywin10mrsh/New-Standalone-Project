package ir.mrsh.sobh

import android.Manifest
import android.app.AlarmManager
import android.app.Activity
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
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

class MainActivity : Activity() {
    private lateinit var statusView: TextView
    private lateinit var locationView: TextView
    private lateinit var timeView: TextView
    private val handler = Handler(Looper.getMainLooper())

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
    }

    override fun onResume() {
        super.onResume()
        refreshTimes()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(245, 242, 235))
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
            text = "بیدارباش روزانه، ۳۰ دقیقه پیش از طلوع آفتاب"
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

        val locationButton = makeButton("دریافت موقعیت فعلی گوشی") { fetchLocation() }
        val soundButton = makeButton("انتخاب صدای آلارم از گوشی") { chooseAlarmSound() }
        val enableButton = makeButton("فعال‌سازی آلارم روزانه", primary = true) { activateAlarm() }
        val testButton = makeButton("آزمایش صفحه تمام‌صفحه") {
            startActivity(Intent(this, AlarmActivity::class.java))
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
                "محاسبه روی خود گوشی و بدون نیاز به اینترنت انجام می‌شود."
            textSize = 13f
            setTextColor(android.graphics.Color.rgb(106, 109, 111))
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(10))
        }

        root.addView(heading, matchWidthWrap())
        root.addView(subtitle, matchWidthWrap())
        root.addView(infoCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(18) })
        root.addView(locationButton, buttonParams())
        root.addView(soundButton, buttonParams())
        root.addView(enableButton, buttonParams())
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

    private fun activateAlarm() {
        if (!hasLocationPermission()) {
            statusView.text = "برای محاسبه زمان طلوع، اجازه دسترسی به موقعیت را بده."
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQUEST_LOCATION
            )
            return
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            statusView.text = "برای نمایش صفحه آلارم، اجازه اعلان‌ها لازم است."
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!manager.canScheduleExactAlarms()) {
                statusView.text = "دسترسی «زنگ هشدار و یادآورها» را فعال کن و دوباره بزن."
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    statusView.text = "از تنظیمات گوشی، دسترسی زنگ هشدار و یادآورها را برای برنامه فعال کن."
                }
                return
            }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!manager.canUseFullScreenIntent()) {
                statusView.text = "برای بازشدن صفحه تمام‌صفحه، اجازه اعلان تمام‌صفحه را فعال کن."
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    statusView.text = "از دسترسی‌های ویژه برنامه، اعلان تمام‌صفحه را فعال کن."
                }
                return
            }
        }

        val point = AppPrefs.location(this)
        if (point == null) {
            statusView.text = "اول موقعیت فعلی گوشی را دریافت کن."
            fetchLocation()
            return
        }

        val trigger = AlarmScheduler.scheduleNext(this, point.first, point.second)
        if (trigger == null) {
            statusView.text = "زمان طلوع برای این موقعیت محاسبه نشد یا اجازه آلارم دقیق فعال نیست."
            return
        }
        statusView.text = "آلارم روزانه فعال شد. زمان بعدی: ${AlarmScheduler.formatTrigger(trigger)}"
        refreshTimes()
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
            statusView.text = "برای دریافت موقعیت، اجازه دسترسی را بده."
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
        }.maxByOrNull { it.time }

        var received = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (received) return
                received = true
                manager.removeUpdates(this)
                handler.removeCallbacksAndMessages(null)
                saveLocation(location)
            }
            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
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
                    saveLocation(cached)
                    statusView.text = "از آخرین موقعیت ذخیره‌شده استفاده شد؛ برای دقت بیشتر GPS را تازه‌سازی کن."
                } else {
                    statusView.text = "موقعیت دریافت نشد؛ GPS را روشن کن و در فضای باز دوباره تلاش کن."
                }
            }
        }, 20_000)

        statusView.text = "در حال دریافت موقعیت گوشی…"
    }

    private fun saveLocation(location: Location) {
        AppPrefs.storeLocation(this, location.latitude, location.longitude)
        refreshSavedLocation()
        refreshTimes()
        statusView.text = "موقعیت فعلی ذخیره شد."
    }

    private fun refreshSavedLocation() {
        val point = AppPrefs.location(this)
        locationView.text = if (point == null) {
            "موقعیت هنوز تنظیم نشده است."
        } else {
            "موقعیت ذخیره‌شده: ${"%.4f".format(point.first)}، ${"%.4f".format(point.second)}"
        }
    }

    private fun refreshTimes() {
        if (!::timeView.isInitialized) return
        val point = AppPrefs.location(this)
        if (point == null) {
            timeView.text = "پس از دریافت موقعیت، زمان طلوع و آلارم نمایش داده می‌شود."
            return
        }
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val today = LocalDate.now(zone)
        var date = today
        var sunrise = SunriseCalculator.sunrise(date, point.first, point.second, zone)
        var trigger = sunrise?.minusMinutes(30)
        if (trigger == null) {
            timeView.text = "طلوع در این موقعیت با این تاریخ محاسبه‌پذیر نیست."
            return
        }
        if (!trigger.toInstant().isAfter(now)) {
            date = today.plusDays(1)
            sunrise = SunriseCalculator.sunrise(date, point.first, point.second, zone)
            trigger = sunrise?.minusMinutes(30)
        }
        if (sunrise == null || trigger == null) {
            timeView.text = "زمان طلوع برای روز بعد قابل محاسبه نیست."
            return
        }
        val format = DateTimeFormatter.ofPattern("HH:mm")
        timeView.text = "طلوع آفتاب: ${sunrise.format(format)}\n" +
            "زمان آلارم: ${trigger.format(format)}  (۳۰ دقیقه قبل)"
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
                else statusView.text = "بدون اجازه موقعیت، زمان طلوع محاسبه نمی‌شود."
            }
            REQUEST_NOTIFICATIONS -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    statusView.text = "اجازه اعلان فعال شد؛ حالا آلارم را فعال کن."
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
