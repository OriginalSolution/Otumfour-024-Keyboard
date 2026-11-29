package gh.otumfour.o24.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import gh.otumfour.o24.R

/**
 * The stool cropped from the launcher artwork, drawn on both sides of the space-bar word.
 * Colours stay as they are in the logo. Nothing here is a new drawing.
 */
object SpaceStool {
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dest = RectF()

    fun bitmap(context: Context): Bitmap? {
        val cached = bitmap
        if (cached != null && !cached.isRecycled) return cached
        val decoded = BitmapFactory.decodeResource(context.resources, R.drawable.space_stool) ?: return null
        bitmap = decoded
        return decoded
    }

    fun drawBeside(
        canvas: Canvas,
        context: Context,
        centerX: Float,
        centerY: Float,
        textWidth: Float,
        capHeight: Float,
        bounds: RectF,
        gap: Float,
    ) {
        val image = bitmap(context) ?: return
        if (image.width <= 0 || image.height <= 0) return
        var height = capHeight.coerceAtMost(bounds.height() * 0.72f)
        if (height < 4f) return
        var width = height * image.width / image.height.toFloat()
        val room = ((bounds.width() - textWidth) / 2f - gap * 2f).coerceAtLeast(0f)
        if (room < 4f) return
        if (width > room) {
            width = room
            height = width * image.height / image.width.toFloat()
        }
        paint.alpha = 255
        paint.colorFilter = null
        val left = centerX - textWidth / 2f - gap - width / 2f
        val right = centerX + textWidth / 2f + gap + width / 2f
        for (cx in floatArrayOf(left, right)) {
            dest.set(cx - width / 2f, centerY - height / 2f, cx + width / 2f, centerY + height / 2f)
            if (dest.left < bounds.left || dest.right > bounds.right) continue
            canvas.drawBitmap(image, null, dest, paint)
        }
    }
}
