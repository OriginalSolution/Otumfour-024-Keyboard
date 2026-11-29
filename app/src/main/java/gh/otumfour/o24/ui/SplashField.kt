package gh.otumfour.o24.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** Dark splash ground: a warm gold glow and a faint pattern, with no striped cloth. */
class SplashField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.parseColor(O24Color.BG))
        val glow = RadialGradient(
            width / 2f,
            height * 0.16f,
            width * 0.72f,
            Color.parseColor("#38E8C46A"),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        paint.shader = glow
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        paint.color = Color.parseColor("#14E8C46A")
        paint.strokeWidth = 1f
        val step = 28f * resources.displayMetrics.density
        var x = -height.toFloat()
        while (x < width) {
            canvas.drawLine(x, 0f, x + height, height.toFloat(), paint)
            x += step
        }
    }
}
