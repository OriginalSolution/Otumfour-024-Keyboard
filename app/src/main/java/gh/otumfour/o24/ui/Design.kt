package gh.otumfour.o24.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import gh.otumfour.o24.R
import kotlin.math.min

object O24Color {
    const val INK = "#1A1408"
    const val BG = "#050403"
    const val CARD = "#14120E"
    const val GOLD = "#E8C46A"
    const val GOLD_SOFT = "#E8C46A"
    const val CREAM = "#F6F1E4"
    const val MUTED = "#B7AB96"
    const val GREEN = "#3DDC97"
    const val RED = "#E11D2E"
    const val HAIRLINE = "#47E8C46A"
}

fun o24Color(hex: String): Int = Color.parseColor(hex)

enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

fun Context.widthClass(): WidthClass {
    val width = resources.configuration.screenWidthDp
    return when {
        width >= 840 -> WidthClass.EXPANDED
        width >= 600 -> WidthClass.MEDIUM
        else -> WidthClass.COMPACT
    }
}

/** Near-black field with a soft gold glow, the same calm ground as the splash. */
class PatternFrame(context: Context) : FrameLayout(context) {
    init {
        setBackgroundColor(o24Color(O24Color.BG))
        addView(SplashField(context), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
}

class CenterFrame(context: Context) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec)
        val max = resources.getDimensionPixelSize(R.dimen.content_max_width)
        val childWidth = min(available, max)
        val childWidthSpec = MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY)
        var contentHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val heightMode = MeasureSpec.getMode(heightMeasureSpec)
            val heightSize = MeasureSpec.getSize(heightMeasureSpec)
            val childHeightSpec = when {
                child.layoutParams.height == ViewGroup.LayoutParams.MATCH_PARENT && heightMode != MeasureSpec.UNSPECIFIED ->
                    MeasureSpec.makeMeasureSpec(heightSize, MeasureSpec.EXACTLY)
                child.layoutParams.height == ViewGroup.LayoutParams.WRAP_CONTENT ->
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                heightMode == MeasureSpec.EXACTLY ->
                    MeasureSpec.makeMeasureSpec(heightSize, MeasureSpec.AT_MOST)
                else -> heightMeasureSpec
            }
            child.measure(childWidthSpec, childHeightSpec)
            contentHeight = maxOf(contentHeight, child.measuredHeight)
        }
        val height = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> min(MeasureSpec.getSize(heightMeasureSpec), contentHeight)
            else -> contentHeight
        }
        setMeasuredDimension(available, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val max = resources.getDimensionPixelSize(R.dimen.content_max_width)
        val childWidth = min(width, max)
        val x = (width - childWidth) / 2
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val childHeight = if (child.layoutParams.height == ViewGroup.LayoutParams.MATCH_PARENT) height else child.measuredHeight
            child.layout(x, 0, x + childWidth, childHeight)
        }
    }
}

fun kenteRule(context: Context): View {
    val density = context.resources.displayMetrics.density
    val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (6 * density).toInt())
    }
    listOf(O24Color.GOLD, "#111111", O24Color.GREEN, O24Color.RED, O24Color.GOLD).forEach { hex ->
        row.addView(View(context).apply { setBackgroundColor(o24Color(hex)) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
    }
    return row
}

fun o24Card(context: Context, rule: Boolean = false, block: LinearLayout.() -> Unit): LinearLayout {
    val density = context.resources.displayMetrics.density
    return LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = 20f * density
            setColor(o24Color(O24Color.CARD))
            setStroke((1f * density).toInt().coerceAtLeast(1), Color.parseColor(O24Color.HAIRLINE))
        }
        val pad = (18 * density).toInt()
        setPadding(pad, pad, pad, pad)
        if (rule) addView(goldHairline(context))
        block()
    }
}

/** One thin gold line, used under a header rather than on every card. */
fun goldHairline(context: Context): View {
    val density = context.resources.displayMetrics.density
    return View(context).apply {
        setBackgroundColor(o24Color(O24Color.GOLD))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1.5f * density).toInt().coerceAtLeast(1))
    }
}

fun sectionLabel(context: Context, text: String): TextView = TextView(context).apply {
    this.text = text
    setTextColor(o24Color(O24Color.GOLD))
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
    typeface = Typeface.create("serif", Typeface.BOLD)
    val density = resources.displayMetrics.density
    setPadding(0, (12 * density).toInt(), 0, (6 * density).toInt())
}

fun bodyText(context: Context, text: String): TextView = TextView(context).apply {
    this.text = text
    setTextColor(o24Color(O24Color.CREAM))
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
    setLineSpacing(4f, 1.15f)
}

fun mutedText(context: Context, text: String): TextView = TextView(context).apply {
    this.text = text
    setTextColor(o24Color(O24Color.MUTED))
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
    setLineSpacing(2f, 1.1f)
}

fun titleText(context: Context, text: String): TextView = TextView(context).apply {
    this.text = text
    setTextColor(o24Color(O24Color.GOLD_SOFT))
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
    typeface = Typeface.create("serif", Typeface.BOLD)
    gravity = Gravity.CENTER_HORIZONTAL
}

fun switchTint(switch: android.widget.Switch) {
    val gold = o24Color(O24Color.GOLD)
    val ink = o24Color(O24Color.INK)
    switch.thumbTintList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(gold, o24Color("#CDBF98")),
    )
    switch.trackTintList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(Color.parseColor("#665C3A"), Color.parseColor("#3A3428")),
    )
    switch.setTextColor(ink)
}

fun marginBelow(view: View, dp: Int) {
    val px = (dp * view.resources.displayMetrics.density).toInt()
    val params = (view.layoutParams as? LinearLayout.LayoutParams)
        ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    params.bottomMargin = px
    params.width = LinearLayout.LayoutParams.MATCH_PARENT
    view.layoutParams = params
}
