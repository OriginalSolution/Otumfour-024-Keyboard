package gh.otumfour.o24.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import gh.otumfour.o24.R
import gh.otumfour.o24.theme.SpaceStool
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Design C: an Ashanti royal state umbrella on the black field.
 * Drawn in code, so it stays sharp and adds no picture file.
 * It turns about its pole and the fringe travels in a slow wave.
 */
class RoyalUmbrellaView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var durationMs: Long = SplashTiming.FULL_MS
    var reduceMotion: Boolean = false
    var onFinished: () -> Unit = {}

    /** When set, draws that moment instead of the live clock. Tests use it. */
    internal var previewSeconds: Float = Float.NaN

    private var startedAt = 0L
    private var finished = false
    private val motes = Array(26) { index ->
        Mote(
            x = (index * 37 % 100) / 100f,
            speed = 0.045f + (index % 5) * 0.012f,
            phase = (index * 17 % 100) / 100f,
            size = 1.4f + (index % 4) * 0.7f,
            front = index % 3 == 0,
        )
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val word = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("serif", Typeface.BOLD)
        letterSpacing = 0.14f
    }
    private val panel = Path()
    private val ticker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || finished) return
            val elapsed = SystemClock.uptimeMillis() - startedAt
            if (elapsed >= durationMs) {
                finished = true
                onFinished()
                return
            }
            invalidate()
            // One frame. postOnAnimation can spin forever under Robolectric's idle loop.
            postDelayed(this, FRAME_MS)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        invalidate()
    }

    /** True once the umbrella has actually been drawn and the hold has begun. */
    internal val splashClockRunning: Boolean
        get() = startedAt != 0L

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (startedAt == 0L && previewSeconds.isNaN() && width > 0 && height > 0) {
            startedAt = SystemClock.uptimeMillis()
            removeCallbacks(ticker)
            postDelayed(ticker, FRAME_MS)
        }
        val elapsed = if (startedAt == 0L) 0L else SystemClock.uptimeMillis() - startedAt
        val seconds = when {
            !previewSeconds.isNaN() -> previewSeconds
            reduceMotion -> 0.65f
            else -> elapsed / 1000f
        }
        val place = SplashLayout.place(
            width.toFloat(),
            height.toFloat(),
            paddingLeft.toFloat(),
            paddingTop.toFloat(),
            paddingRight.toFloat(),
            paddingBottom.toFloat(),
            resources.displayMetrics.density,
        )
        canvas.drawColor(Color.parseColor(O24Color.BG))
        drawRays(canvas, place, seconds)
        drawMotes(canvas, place, seconds, front = false)
        drawUmbrella(canvas, place, seconds)
        drawStool(canvas, place, seconds)
        drawMotes(canvas, place, seconds, front = true)
        drawWordmark(canvas, place, elapsed)
    }

    private fun drawRays(canvas: Canvas, place: SplashLayout.Place, seconds: Float) {
        val pulse = 0.42f + 0.58f * (sin(seconds * 1.35f) * 0.5f + 0.5f)
        val glow = RadialGradient(
            place.cx,
            place.cy - place.radius * 0.15f,
            place.radius * 1.65f,
            Color.argb((70 * pulse).toInt(), 232, 196, 106),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        fill.shader = glow
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null
        stroke.strokeWidth = resources.displayMetrics.density * 1.4f
        val spin = seconds * 0.18f
        for (index in 0 until 14) {
            val angle = spin + index * TAU / 14f
            val length = place.radius * (1.35f + 0.12f * sin(seconds * 1.1f + index))
            val alpha = (28 + 36 * pulse * (0.55f + 0.45f * ((index % 2) + 0))).toInt().coerceIn(18, 90)
            stroke.color = Color.argb(alpha, 232, 196, 106)
            canvas.drawLine(
                place.cx,
                place.cy - place.radius * 0.1f,
                place.cx + sin(angle) * length,
                place.cy - place.radius * 0.1f - cos(angle) * length * 0.72f,
                stroke,
            )
        }
    }

    private fun drawUmbrella(canvas: Canvas, place: SplashLayout.Place, seconds: Float) {
        val radius = place.radius
        val cx = place.cx
        val bob = if (reduceMotion) 0f else sin(seconds * 1.15f) * resources.displayMetrics.density * 3f
        val cy = place.cy + bob
        val turn = seconds * 0.55f
        val scaleX = 0.34f + 0.66f * kotlin.math.abs(cos(turn))
        val rimRx = radius * scaleX
        val rimRy = radius * 0.16f
        val apexY = cy - radius * 0.46f
        val rimCy = cy + radius * 0.10f

        fun dome(angle: Float, t: Float): Pair<Float, Float> {
            val spread = sin(t * PI.toFloat() / 2f)
            val x = cx + sin(angle) * rimRx * spread
            val y = apexY + (rimCy - apexY) * t + cos(angle) * rimRy * spread
            return x to y
        }

        val order = (0 until GORES).sortedBy { cos(turn + (it + 0.5f) * TAU / GORES) }
        for (index in order) {
            val a0 = turn + index * TAU / GORES
            val a1 = a0 + TAU / GORES
            val mid = (a0 + a1) / 2f
            panel.rewind()
            panel.moveTo(cx, apexY)
            val steps = 5
            for (step in 1..steps) panel.lineTo(dome(a0, step / steps.toFloat()))
            for (step in steps downTo 0) panel.lineTo(dome(a1, step / steps.toFloat()))
            panel.close()
            val front = cos(mid)
            val goldPanel = index % 2 == 0
            fill.color = when {
                goldPanel && front > 0f -> Color.parseColor("#E8C46A")
                goldPanel -> Color.parseColor("#A6843A")
                front > 0.15f -> Color.parseColor("#16130E")
                else -> Color.parseColor("#070605")
            }
            canvas.drawPath(panel, fill)
        }
        stroke.color = Color.parseColor("#F6E7B4")
        stroke.strokeWidth = resources.displayMetrics.density * 1.25f
        for (index in 0 until GORES) {
            val angle = turn + index * TAU / GORES
            val end = dome(angle, 1f)
            canvas.drawLine(cx, apexY, end.first, end.second, stroke)
        }
        stroke.color = Color.parseColor(O24Color.GOLD)
        stroke.strokeWidth = resources.displayMetrics.density * 2.4f
        canvas.drawOval(cx - rimRx, rimCy - rimRy, cx + rimRx, rimCy + rimRy, stroke)

        drawFinial(canvas, cx, apexY, radius)
        drawPole(canvas, cx, rimCy, radius)
        drawFringe(canvas, radius, cx, rimRx, rimRy, rimCy, turn, seconds)
    }

    private fun Path.lineTo(point: Pair<Float, Float>) {
        lineTo(point.first, point.second)
    }

    private fun drawFinial(canvas: Canvas, cx: Float, apexY: Float, radius: Float) {
        val density = resources.displayMetrics.density
        fill.color = Color.parseColor(O24Color.GOLD)
        canvas.drawOval(
            cx - radius * 0.07f,
            apexY - density * 2f,
            cx + radius * 0.07f,
            apexY + radius * 0.05f,
            fill,
        )
        canvas.drawCircle(cx, apexY - radius * 0.055f, radius * 0.04f, fill)
        canvas.drawCircle(cx, apexY - radius * 0.115f, radius * 0.024f, fill)
        stroke.color = Color.parseColor("#F6E7B4")
        stroke.strokeWidth = density * 2f
        canvas.drawLine(cx, apexY - radius * 0.135f, cx, apexY - radius * 0.24f, stroke)
        fill.color = Color.parseColor("#F6E7B4")
        canvas.drawCircle(cx, apexY - radius * 0.25f, density * 2.2f, fill)
    }

    private fun drawPole(canvas: Canvas, cx: Float, top: Float, radius: Float) {
        val density = resources.displayMetrics.density
        val bottom = top + radius * 0.16f
        stroke.color = Color.parseColor("#C6A15B")
        stroke.strokeWidth = density * 5f
        canvas.drawLine(cx, top, cx, bottom, stroke)
        fill.color = Color.parseColor("#1A1408")
        val band = density * 3f
        canvas.drawRect(cx - density * 4f, top + radius * 0.04f, cx + density * 4f, top + radius * 0.04f + band, fill)
        canvas.drawRect(cx - density * 4f, top + radius * 0.10f, cx + density * 4f, top + radius * 0.10f + band, fill)
    }

    private fun drawFringe(
        canvas: Canvas,
        radius: Float,
        cx: Float,
        rimRx: Float,
        rimRy: Float,
        rimCy: Float,
        turn: Float,
        seconds: Float,
    ) {
        val density = resources.displayMetrics.density
        val order = (0 until FRINGE).sortedBy { cos(turn + it * TAU / FRINGE) }
        for (index in order) {
            val angle = turn + index * TAU / FRINGE
            val x = cx + sin(angle) * rimRx
            val y = rimCy + cos(angle) * rimRy
            val side = kotlin.math.abs(sin(angle))
            val wave = sin(seconds * 3.1f - index * 0.42f)
            val sway = wave * radius * (0.035f + 0.05f * side)
            val hang = radius * (0.14f + 0.035f * (cos(angle) * 0.5f + 0.5f))
            val endX = x + sway * 0.65f
            val endY = y + hang
            stroke.color = if (index % 2 == 0) Color.parseColor(O24Color.GOLD) else Color.parseColor("#F6E7B4")
            stroke.strokeWidth = density * 1.35f
            canvas.drawLine(x, y, endX, endY, stroke)
            fill.color = stroke.color
            canvas.drawCircle(endX, endY, density * 1.7f, fill)
        }
    }

    /** The same mark that sits on the space bar. It does not turn. */
    private fun drawStool(canvas: Canvas, place: SplashLayout.Place, seconds: Float) {
        val image = SpaceStool.bitmap(context) ?: return
        if (image.width <= 0 || image.height <= 0) return
        val cx = place.cx
        val top = place.stoolTop
        val width = place.stoolWidth
        val height = place.stoolHeight
        val pulse = 0.55f + 0.45f * (sin(seconds * 1.35f) * 0.5f + 0.5f)
        val glow = RadialGradient(
            cx,
            top + height * 0.45f,
            height * 0.7f,
            Color.argb((90 * pulse).toInt(), 232, 196, 106),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        fill.shader = glow
        canvas.drawCircle(cx, top + height * 0.45f, height * 0.62f, fill)
        fill.shader = null
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            image,
            null,
            android.graphics.RectF(cx - width / 2f, top, cx + width / 2f, top + height),
            bitmapPaint,
        )
    }

    private fun drawMotes(canvas: Canvas, place: SplashLayout.Place, seconds: Float, front: Boolean) {
        val density = resources.displayMetrics.density
        val left = paddingLeft.toFloat()
        val contentW = (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(1f)
        val top = paddingTop.toFloat()
        val span = (place.textTop - top).coerceAtLeast(1f)
        for (mote in motes) {
            if (mote.front != front) continue
            val travel = if (reduceMotion) mote.phase else (mote.phase + seconds * mote.speed) % 1f
            val yNorm = 1f - travel
            val x = left + mote.x * contentW + sin(seconds * 0.9f + mote.phase * 8f) * 12f * density
            val y = top + yNorm * span
            val alpha = (150 * (0.35f + 0.65f * yNorm)).toInt().coerceIn(30, 180)
            fill.color = Color.argb(alpha, 232, 196, 106)
            canvas.drawCircle(x, y, mote.size * density, fill)
        }
    }

    private fun drawWordmark(canvas: Canvas, place: SplashLayout.Place, elapsed: Long) {
        val density = resources.displayMetrics.density
        val block = place.textBlock
        val cx = place.cx
        var y = place.textTop + block * 0.08f
        word.color = Color.parseColor(O24Color.GOLD)
        word.textSize = min(36f * density, block * 0.26f)
        word.letterSpacing = 0.16f
        val name = resources.getString(R.string.brand_name)
        y += word.textSize
        canvas.drawText(name, cx, y, word)
        y += block * 0.06f
        val line = min(place.radius * 0.9f, (width - paddingLeft - paddingRight) * 0.42f)
        stroke.color = Color.parseColor(O24Color.GOLD)
        stroke.strokeWidth = density.coerceAtLeast(1f)
        canvas.drawLine(cx - line / 2f, y, cx + line / 2f, y, stroke)
        y += block * 0.05f
        word.color = Color.parseColor(O24Color.CREAM)
        word.textSize = min(18f * density, block * 0.16f)
        word.letterSpacing = 0.42f
        y += word.textSize
        canvas.drawText("024", cx, y, word)
        y += block * 0.10f
        val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val bar = min((width - paddingLeft - paddingRight) * 0.56f, 240f * density)
        val barTop = y
        val barHeight = density.coerceAtLeast(1f) * 2f
        fill.color = Color.parseColor("#33E8C46A")
        canvas.drawRoundRect(cx - bar / 2f, barTop, cx + bar / 2f, barTop + barHeight, barHeight, barHeight, fill)
        fill.color = Color.parseColor(O24Color.GOLD)
        canvas.drawRoundRect(
            cx - bar / 2f,
            barTop,
            cx - bar / 2f + bar * progress,
            barTop + barHeight,
            barHeight,
            barHeight,
            fill,
        )
        word.color = Color.parseColor(O24Color.MUTED)
        word.textSize = min(13f * density, block * 0.12f)
        word.letterSpacing = 0.08f
        val skip = resources.getString(R.string.splash_skip)
        val skipY = (place.textTop + block - density * 4f).coerceAtMost(height - paddingBottom - density * 2f)
        canvas.drawText(skip, cx, skipY, word)
    }

    private class Mote(
        val x: Float,
        val speed: Float,
        val phase: Float,
        val size: Float,
        val front: Boolean,
    )

    private companion object {
        const val GORES = 16
        const val FRINGE = 48
        const val TAU = (PI * 2.0).toFloat()
        const val FRAME_MS = 16L
    }
}
