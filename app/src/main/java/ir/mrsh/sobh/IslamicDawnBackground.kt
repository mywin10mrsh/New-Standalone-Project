package ir.mrsh.sobh

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Bright morning illustration with a boy in sujood and a mosque in the distance. */
class IslamicDawnBackground(context: Context) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bitmap: Bitmap = context.assets.open("prayer-dawn-background.jpg").use { stream ->
        BitmapFactory.decodeStream(stream) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.rgb(250, 247, 239))
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        canvas.drawColor(Color.rgb(250, 247, 239))
        canvas.drawBitmap(
            bitmap,
            null,
            RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat()),
            paint
        )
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
