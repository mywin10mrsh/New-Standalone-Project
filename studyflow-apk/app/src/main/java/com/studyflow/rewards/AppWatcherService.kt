package com.studyflow.rewards

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class AppWatcherService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var overlayPackage: String? = null
    private var lastForegroundPackage: String? = null
    private var lastTick = 0L
    private var lastNotificationUpdate = 0L

    private val loop = object : Runnable {
        override fun run() {
            if (!Prefs.monitoring(this@AppWatcherService)) {
                stopSelf()
                return
            }
            try { inspectForeground() } catch (_: Exception) { }
            handler.postDelayed(this, 1100L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(41, makeNotification("پایش برنامه‌های منتخب فعال است"))
        lastTick = System.currentTimeMillis()
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs.monitoring(this)) Prefs.setMonitoring(this, true)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun inspectForeground() {
        val now = System.currentTimeMillis()
        val current = foregroundPackage()
        val selected = Prefs.selectedPackages(this) + MorningRewardStore.trackedPackages(this)
        // The accessibility detector reports visible app windows, including PiP/floating windows.
        val visibleSelected = Prefs.visibleSelectedPackage(this)
        val targetPackage = visibleSelected?.takeIf { selected.contains(it) && it != packageName }
            ?: current?.takeIf { selected.contains(it) && it != packageName }
        val isTarget = targetPackage != null
        val screenOn = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive

        if (isTarget && screenOn) {
            val elapsed = (now - lastTick).coerceIn(0L, 1600L)
            val target = targetPackage!!
            when {
                MorningRewardStore.hasActiveAccess(this, target) &&
                    MorningRewardStore.consumeAccess(this, target, elapsed) -> removeOverlay()
                Prefs.remaining(this) > 0L &&
                    Prefs.selectedPackages(this).contains(target) -> {
                    val remaining = Prefs.remaining(this)
                    if (remaining > 0L) Prefs.setRemaining(this, (remaining - elapsed).coerceAtLeast(0L))
                    if (Prefs.remaining(this) <= 0L) showOverlay(target) else removeOverlay()
                }
                else -> showOverlay(target)
            }
        } else {
            removeOverlay()
        }

        lastForegroundPackage = current
        lastTick = now
        if (now - lastNotificationUpdate > 15000L) {
            val minutes = Prefs.remaining(this) / 60000L
            val text = if (minutes > 0) "اعتبار باقی‌مانده: $minutes دقیقه" else "برای برنامه‌های انتخابی جایزه‌ای باقی نمانده"
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(41, makeNotification(text))
            lastNotificationUpdate = now
        }
    }

    @Suppress("DEPRECATION")
    private fun foregroundPackage(): String? {
        val manager = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = manager.queryEvents(end - 12000L, end)
        val event = UsageEvents.Event()
        var latestTime = 0L
        var latest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val foreground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (foreground && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latest = event.packageName
            }
        }
        return latest ?: lastForegroundPackage
    }

    @Suppress("DEPRECATION")
    private fun showOverlay(targetPackage: String) {
        if (overlay != null && overlayPackage == targetPackage) return
        removeOverlay()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) return
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(0xF5F4EFE6.toInt())
        }
        val title = TextView(this).apply {
            text = "زمان جایزه تمام شده"
            textSize = 25f
            setTextColor(Color.rgb(48, 57, 50))
            gravity = Gravity.CENTER
        }
        val isMorningTarget = MorningRewardStore.isMappedMorningPackage(this, targetPackage)
        val desc = TextView(this).apply {
            text = if (isMorningTarget) {
                "این برنامه در فهرست جایزه‌های صبحگاهی است و از ساعت ۰۸:۰۰ تا ۰۴:۰۰ مسدود می‌ماند. برای بازکردن ۲۰ دقیقه‌ای، کد جایزهٔ صبحگاهی را همین‌جا وارد کن؛ یا با اعتبار پارت مطالعه آن را فعال کن."
            } else {
                "برای بازشدن دوبارهٔ این برنامه، باید پارت بعدی مطالعه را کامل کنی و QR جدید اسکن شود."
            }
            textSize = 15f
            setTextColor(Color.rgb(104, 114, 102))
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 24)
        }
        val home = Button(this).apply {
            text = "بازگشت به صفحهٔ اصلی"
            isAllCaps = false
            setOnClickListener {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            }
        }
        box.addView(title)
        box.addView(desc)
        if (isMorningTarget) {
            val codeInput = android.widget.EditText(this).apply {
                hint = "کد ۸ حرفی جایزهٔ صبحگاهی"
                isSingleLine = true
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                setTextColor(Color.rgb(48, 57, 50))
                setPadding(20, 12, 20, 12)
            }
            val redeem = Button(this).apply {
                text = "تأیید کد و بازکردن برنامه"
                isAllCaps = false
                setOnClickListener {
                    val saved = MorningRewardStore.redeemCode(
                        this@AppWatcherService,
                        codeInput.text?.toString().orEmpty(),
                        expectedTest = null,
                        expectedPackageName = targetPackage
                    )
                    if (saved.optBoolean("ok")) {
                        val testCode = saved.optBoolean("test")
                        val appName = runCatching {
                            packageManager.getApplicationLabel(
                                packageManager.getApplicationInfo(targetPackage, 0)
                            ).toString()
                        }.getOrDefault("برنامه")
                        android.widget.Toast.makeText(
                            this@AppWatcherService,
                            if (testCode) "کد آزمایشی تأیید شد؛ $appName برای ۲۰ دقیقه باز شد."
                            else "کد صبحگاهی تأیید شد؛ $appName برای ۲۰ دقیقه باز شد.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        removeOverlay()
                    } else {
                        android.widget.Toast.makeText(
                            this@AppWatcherService,
                            saved.optString("error", "کد پذیرفته نشد."),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            box.addView(codeInput, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 })
            box.addView(redeem)
        }
        box.addView(home)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        try {
            windowManager.addView(box, params)
            overlay = box
            overlayPackage = targetPackage
        } catch (_: Exception) { overlay = null; overlayPackage = null }
    }

    private fun removeOverlay() {
        val current = overlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(current) } catch (_: Exception) { }
        overlay = null
        overlayPackage = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("studyflow_monitor", "Study Flow monitoring", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun makeNotification(text: String): Notification {
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "studyflow_monitor")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Study Flow Rewards")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        removeOverlay()
        super.onDestroy()
    }
}
