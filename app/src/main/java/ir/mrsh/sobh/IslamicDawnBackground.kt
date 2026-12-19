package ir.mrsh.sobh

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** A calm Islamic-inspired dawn background with geometric motifs and a mosque silhouette. */
class IslamicDawnBackground(private val dark: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())

        val topColor = if (dark) Color.rgb(10, 25, 45) else Color.rgb(249, 246, 238)
        val bottomColor = if (dark) Color.rgb(27, 52, 72) else Color.rgb(226, 216, 195)
        paint.shader = LinearGradient(0f, 0f, 0f, h, topColor, bottomColor, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val motif = if (dark) Color.argb(28, 230, 196, 128) else Color.argb(34, 130, 102, 58)
        val stepX = (w * 0.27f).coerceAtLeast(76f)
        val stepY = (h * 0.16f).coerceAtLeast(74f)
        var y = h * 0.08f
        while (y < h * 0.78f) {
            var x = w * 0.08f
            while (x < w) {
                drawStar(canvas, x, y, (w.coerceAtMost(h) * 0.025f).coerceAtLeast(7f), motif)
                x += stepX
            }
            y += stepY
        }

        // Crescent moon and a small star.
        val moonX = w * 0.78f
        val moonY = h * 0.16f
        val moonR = w.coerceAtMost(h) * 0.065f
        paint.color = if (dark) Color.argb(190, 232, 198, 129) else Color.argb(175, 177, 139, 70)
        canvas.drawCircle(moonX, moonY, moonR, paint)
        paint.color = topColor
        canvas.drawCircle(moonX + moonR * 0.40f, moonY - moonR * 0.22f, moonR * 0.90f, paint)
        paint.color = if (dark) Color.argb(205, 232, 198, 129) else Color.argb(190, 177, 139, 70)
        canvas.drawCircle(moonX + moonR * 1.24f, moonY - moonR * 0.66f, moonR * 0.075f, paint)

        drawMosque(canvas, w, h, if (dark) Color.argb(110, 5, 17, 33) else Color.argb(70, 75, 68, 54))
        canvas.restoreToCount(save)
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val path = Path()
        for (i in 0 until 16) {
            val angle = (Math.PI * i / 8.0) - Math.PI / 2.0
            val r = if (i % 2 == 0) radius else radius * 0.43f
            val x = cx + (kotlin.math.cos(angle) * r).toFloat()
            val y = cy + (kotlin.math.sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private fun drawMosque(canvas: Canvas, width: Float, height: Float, color: Int) {
        val baseY = height * 0.94f
        val centerX = width * 0.50f
        val buildingWidth = width * 0.68f
        val left = centerX - buildingWidth / 2f
        val right = centerX + buildingWidth / 2f
        val roofY = height * 0.79f

        paint.color = color
        val building = Path().apply {
            moveTo(left, baseY)
            lineTo(left, roofY)
            lineTo(centerX - buildingWidth * 0.30f, roofY)
            cubicTo(centerX - buildingWidth * 0.28f, height * 0.66f,
                centerX - buildingWidth * 0.15f, height * 0.61f, centerX, height * 0.60f)
            cubicTo(centerX + buildingWidth * 0.15f, height * 0.61f,
                centerX + buildingWidth * 0.28f, height * 0.66f, centerX + buildingWidth * 0.30f, roofY)
            lineTo(right, roofY)
            lineTo(right, baseY)
            close()
        }
        canvas.drawPath(building, paint)

        val minaretWidth = width * 0.045f
        val minaretHeight = height * 0.28f
        for (mx in listOf(left + buildingWidth * 0.08f, right - buildingWidth * 0.08f)) {
            canvas.drawRect(mx - minaretWidth / 2f, baseY - minaretHeight,
                mx + minaretWidth / 2f, baseY, paint)
            canvas.drawRoundRect(
                RectF(mx - minaretWidth * 1.4f, baseY - minaretHeight - height * 0.025f,
                    mx + minaretWidth * 1.4f, baseY - minaretHeight + height * 0.012f),
                minaretWidth, minaretWidth, paint
            )
            canvas.drawCircle(mx, baseY - minaretHeight - height * 0.04f, minaretWidth * 0.42f, paint)
        }
        canvas.drawRect(centerX - width * 0.008f, height * 0.54f,
            centerX + width * 0.008f, height * 0.60f, paint)
        canvas.drawCircle(centerX, height * 0.535f, width * 0.012f, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
