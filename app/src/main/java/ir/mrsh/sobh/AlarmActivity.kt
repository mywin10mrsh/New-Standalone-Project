package ir.mrsh.sobh

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationManagerCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class AlarmActivity : android.app.Activity() {
    private var ringtone: Ringtone? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyAlarmWindowFlags()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(44), dp(28), dp(34))
            background = IslamicDawnBackground(this@AlarmActivity)
        }

        val eyebrow = TextView(this).apply {
            text = "وقت شروع روز رسیده"
            textSize = 17f
            setTextColor(android.graphics.Color.rgb(35, 67, 99))
            gravity = Gravity.CENTER
        }
        val title = TextView(this).apply {
            text = "صبح بخیر"
            textSize = 34f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(android.graphics.Color.rgb(24, 53, 83))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(12))
        }
        val time = TextView(this).apply {
            text = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            textSize = 54f
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
            setTextColor(android.graphics.Color.rgb(176, 113, 28))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(34))
        }
        val reminder = TextView(this).apply {
            text = "نمازت را بخوان و روزت را با آرامش شروع کن."
            textSize = 16f
            setTextColor(android.graphics.Color.rgb(35, 67, 99))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(58))
        }
        val sliderLabel = TextView(this).apply {
            text = "برای قطع آلارم، نوار را تا انتها به راست بکش"
            textSize = 15f
            setTextColor(android.graphics.Color.rgb(24, 53, 83))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(18))
        }
        val slider = SlideToDismissView(this).apply {
            onCompleted = { dismissAlarm() }
            contentDescription = "برای قطع آلارم نوار را تا انتها به راست بکشید"
        }

        root.addView(eyebrow, matchWidthWrap())
        root.addView(title, matchWidthWrap())
        root.addView(time, matchWidthWrap())
        root.addView(reminder, matchWidthWrap())
        root.addView(sliderLabel, matchWidthWrap())
        root.addView(slider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(72)
        ))
        setContentView(root)
        startAlarmAudioSafely()
    }

    private fun applyAlarmWindowFlags() {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.statusBarColor = android.graphics.Color.rgb(220, 239, 255)
        window.navigationBarColor = android.graphics.Color.rgb(255, 249, 239)
        window.decorView.keepScreenOn = true
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    override fun onResume() {
        super.onResume()
        applyAlarmWindowFlags()
        if (ringtone == null || ringtone?.isPlaying != true) startAlarmAudioSafely()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyAlarmWindowFlags()
        startAlarmAudioSafely()
    }

    private fun startAlarmAudioSafely() {
        // The BroadcastReceiver normally starts the foreground audio service before
        // any screen is launched. If that path is blocked, play locally as a fallback.
        if (AlarmSoundService.start(this)) {
            stopAlarmAudio()
            return
        }
        playAlarmAudioLocally()
    }

    private fun playAlarmAudioLocally() {
        stopAlarmAudio()
        val preferences = getSharedPreferences(AppPrefs.FILE, Context.MODE_PRIVATE)
        val savedUri = preferences.getString(AppPrefs.SOUND_URI, null)
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val selectedUri = savedUri ?: defaultUri

        var selected = selectedUri?.let {
            runCatching { RingtoneManager.getRingtone(this, it) }.getOrNull()
        }
        if (selected == null && defaultUri != null && defaultUri != selectedUri) {
            selected = runCatching {
                RingtoneManager.getRingtone(this, defaultUri)
            }.getOrNull()
        }

        ringtone = selected
        selected?.let { tone ->
            runCatching {
                tone.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tone.isLooping = true
                tone.play()
            }
        }
    }

    private fun stopAlarmAudio() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    private fun dismissAlarm() {
        stopAlarmAudio()
        AlarmSoundService.stop(this)
        NotificationManagerCompat.from(this).cancel(AlarmReceiver.NOTIFICATION_ID)
        NotificationManagerCompat.from(this).cancel(AlarmSoundService.SERVICE_NOTIFICATION_ID)
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        stopAlarmAudio()
        super.onDestroy()
    }

    override fun onBackPressed() {
        // Deliberately keep the alarm screen active; dismissal is through the slider.
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
}

/** A drag-only slider: tapping the far end does not dismiss the alarm. */
class SlideToDismissView(context: Context) : View(context) {
    var onCompleted: (() -> Unit)? = null
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f
    private var dragging = false
    private val radius = 25f * density
    private val trackHeight = 58f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = paddingLeft + radius
        val right = width - paddingRight - radius
        val centerY = height / 2f
        val top = centerY - trackHeight / 2f
        val bottom = centerY + trackHeight / 2f

        paint.color = android.graphics.Color.rgb(47, 66, 88)
        canvas.drawRoundRect(RectF(left, top, right, bottom), trackHeight / 2, trackHeight / 2, paint)

        val thumbX = left + (right - left) * progress
        paint.color = android.graphics.Color.rgb(215, 174, 85)
        canvas.drawRoundRect(RectF(left, top, thumbX, bottom), trackHeight / 2, trackHeight / 2, paint)

        paint.color = android.graphics.Color.rgb(215, 174, 85)
        canvas.drawCircle(thumbX, centerY, radius, paint)

        paint.color = android.graphics.Color.rgb(16, 29, 47)
        paint.textSize = 31f * density
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("→", thumbX, centerY + 10f * density, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val left = paddingLeft + radius
        val right = width - paddingRight - radius
        val centerY = height / 2f
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val thumbX = left + (right - left) * progress
                dragging = kotlin.math.abs(event.x - thumbX) <= radius * 1.8f &&
                    kotlin.math.abs(event.y - centerY) <= trackHeight
                if (dragging) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    progress = ((event.x - left) / (right - left)).coerceIn(0f, 1f)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    if (progress >= 0.96f) {
                        onCompleted?.invoke()
                    } else {
                        progress = 0f
                        invalidate()
                    }
                    return true
                }
            }
        }
        return true
    }
}
