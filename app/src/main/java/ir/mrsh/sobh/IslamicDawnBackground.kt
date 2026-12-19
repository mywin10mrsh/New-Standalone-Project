package ir.mrsh.sobh

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Minimal hopeful Islamic background:
 * warm sunrise gradient, a small crescent and star, a light mosque silhouette,
 * and a very subtle eight-point geometric pattern.
 */
class IslamicDawnBackground(context: Context) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundColors = intArrayOf(
        Color.rgb(255, 251, 242),
        Color.rgb(239, 247, 250),
        Color.rgb(231, 242, 245)
    )

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())

        // Soft morning sky.
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            backgroundColors,
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Gentle halo and sunrise.
        paint.color = Color.argb(45, 237, 187, 105)
        canvas.drawCircle(w * 0.82f, h * 0.14f, w * 0.18f, paint)
        paint.color = Color.argb(130, 244, 211, 157)
        canvas.drawCircle(w * 0.82f, h * 0.14f, w * 0.085f, paint)

        // Crescent moon and small star near the upper corner.
        paint.color = Color.rgb(199, 157, 83)
        canvas.drawCircle(w * 0.17f, h * 0.12f, 18f * density, paint)
        paint.color = Color.rgb(247, 249, 244)
        canvas.drawCircle(w * 0.185f, h * 0.105f, 16f * density, paint)
        paint.color = Color.rgb(199, 157, 83)
        drawStar(canvas, w * 0.235f, h * 0.085f, 7f * density, 3.2f * density)

        // Very light eight-point geometric ornaments, kept away from the text area.
        paint.color = Color.argb(22, 65, 119, 133)
        for (row in 0..5) {
            for (column in 0..2) {
                val x = w * (0.10f + column * 0.40f)
                val y = h * (0.30f + row * 0.105f)
                drawStar(canvas, x, y, 10f * density, 4.5f * density)
            }
        }

        // A subtle central arch outline, inspired by mosque mihrab geometry.
        paint.color = Color.argb(28, 91, 137, 143)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * density
        val arch = Path().apply {
            moveTo(w * 0.13f, h * 0.82f)
            lineTo(w * 0.13f, h * 0.48f)
            quadTo(w * 0.50f, h * 0.08f, w * 0.87f, h * 0.48f)
            lineTo(w * 0.87f, h * 0.82f)
        }
        canvas.drawPath(arch, paint)

        // Distant, muted mosque silhouette at the bottom edge.
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(48, 112, 153, 151)
        val ground = Path().apply {
            moveTo(0f, h * 0.91f)
            quadTo(w * 0.35f, h * 0.87f, w * 0.58f, h * 0.91f)
            quadTo(w * 0.82f, h * 0.94f, w, h * 0.89f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        canvas.drawPath(ground, paint)

        // Dome and minarets.
        val centerX = w * 0.50f
        val baseY = h * 0.93f
        val dome = Path().apply {
            moveTo(centerX - w * 0.16f, baseY)
            cubicTo(
                centerX - w * 0.16f, baseY - h * 0.11f,
                centerX + w * 0.16f, baseY - h * 0.11f,
                centerX + w * 0.16f, baseY
            )
            close()
        }
        paint.color = Color.argb(62, 94, 139, 139)
        canvas.drawPath(dome, paint)
        canvas.drawRect(w * 0.31f, h * 0.93f, w * 0.69f, h, paint)
        canvas.drawRoundRect(
            RectF(w * 0.22f, h * 0.86f, w * 0.245f, h * 0.98f),
            3f * density, 3f * density, paint
        )
        canvas.drawRoundRect(
            RectF(w * 0.755f, h * 0.86f, w * 0.78f, h * 0.98f),
            3f * density, 3f * density, paint
        )

        paint.color = Color.argb(90, 177, 139, 76)
        canvas.drawRect(w * 0.492f, h * 0.805f, w * 0.508f, h * 0.835f, paint)

        canvas.restoreToCount(save)
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, outer: Float, inner: Float) {
        val path = Path()
        for (i in 0 until 16) {
            val angle = -PI / 2.0 + i * PI / 8.0
            val radius = if (i % 2 == 0) outer else inner
            val x = cx + cos(angle).toFloat() * radius
            val y = cy + sin(angle).toFloat() * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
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
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
