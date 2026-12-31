package com.studyflow.rewards

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MorningWheelView(context: Context) : View(context) {
    private val segmentColors = intArrayOf(
        0xFF5D956F.toInt(), 0xFFE7B953.toInt(), 0xFF6E91B8.toInt(),
        0xFFB58CCB.toInt(), 0xFFE78E9E.toInt(), 0xFF4F9C9B.toInt(),
        0xFFC58B5A.toInt()
    )
    private val labels = listOf("گپ‌فیلم", "ورزش", "یوتیوب", "بازی", "نقاشی", "موسیقی", "کتاب صوتی")
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.2f)
        color = 0xFFFFFFFF.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = dp(11.5f)
        isFakeBoldText = true
        setShadowLayer(dp(1.5f), 0f, dp(1f), 0x66000000)
    }
    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7F3E9.toInt() }
    private val hubBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF315D3E.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
    }
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF315D3E.toInt() }
    private var rotationDegrees = 0f
    private var spinning = false
    private val oval = RectF()
    private val segmentSweep = 360f / 7f

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = dp(310f).toInt()
        val width = resolveSize(desired, widthMeasureSpec)
        val height = resolveSize(desired, heightMeasureSpec)
        val size = min(width, height)
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.435f
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)

        canvas.save()
        canvas.rotate(rotationDegrees, cx, cy)
        for (index in 0 until 7) {
            val start = -90f + index * segmentSweep
            fillPaint.color = segmentColors[index]
            canvas.drawArc(oval, start, segmentSweep, true, fillPaint)
            canvas.drawArc(oval, start, segmentSweep, true, borderPaint)
            val centerAngle = Math.toRadians((start + segmentSweep / 2f).toDouble())
            val labelRadius = radius * 0.66f
            val tx = cx + cos(centerAngle).toFloat() * labelRadius
            val ty = cy + sin(centerAngle).toFloat() * labelRadius
            canvas.save()
            canvas.rotate(start + segmentSweep / 2f + 90f, tx, ty)
            canvas.drawText(labels[index], tx, ty + textPaint.textSize * 0.35f, textPaint)
            canvas.restore()
        }
        canvas.restore()

        canvas.drawCircle(cx, cy, radius * 0.115f, hubPaint)
        canvas.drawCircle(cx, cy, radius * 0.115f, hubBorderPaint)
        canvas.drawCircle(cx, cy, radius * 0.045f, pointerPaint)
        val pointer = Path().apply {
            moveTo(cx, cy - radius - dp(11f))
            lineTo(cx - dp(15f), cy - radius + dp(17f))
            lineTo(cx + dp(15f), cy - radius + dp(17f))
            close()
        }
        canvas.drawPath(pointer, pointerPaint)
    }

    fun spinTo(rewardId: String, onFinished: () -> Unit) {
        val index = MorningRewardStore.rewards.indexOfFirst { it.id == rewardId }
        if (index < 0 || spinning) return
        spinning = true
        val desired = ((360f - (index * segmentSweep + segmentSweep / 2f)) % 360f + 360f) % 360f
        val current = ((rotationDegrees % 360f) + 360f) % 360f
        val extra = (desired - current + 360f) % 360f
        val start = rotationDegrees
        val end = start + 6f * 360f + extra
        ValueAnimator.ofFloat(start, end).apply {
            duration = 4700L
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener {
                rotationDegrees = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    rotationDegrees = desired
                    spinning = false
                    invalidate()
                    onFinished()
                }
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    spinning = false
                }
            })
            start()
        }
    }

    fun isSpinning(): Boolean = spinning
}
