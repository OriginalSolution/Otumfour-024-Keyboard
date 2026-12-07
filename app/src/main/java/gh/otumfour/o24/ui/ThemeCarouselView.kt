package gh.otumfour.o24.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs
import gh.otumfour.o24.R
import gh.otumfour.o24.data.SettingsStore
import gh.otumfour.o24.theme.ThemeId
/**
 * One theme at a time, with neighbours peeking. Every theme stays in the list so it can be chosen again.
 */
class ThemeCarouselView(context: Context) : LinearLayout(context) {
    private val store = SettingsStore(context)
    private val pager = ViewPager2(context)
    private val name = TextView(context)
    private val history = TextView(context)
    private val dots = PageDotsView(context)
    private val apply = Button(context)
    private val swatches = LinearLayout(context)
    var onReadHistory: (ThemeId) -> Unit = {}

    init {
        orientation = VERTICAL
        clipChildren = true
        clipToPadding = true
        setBackgroundColor(Color.TRANSPARENT)
        name.setTextColor(o24Color(O24Color.GOLD))
        name.textSize = 22f
        name.typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
        name.gravity = Gravity.CENTER
        name.setPadding(dp(16), dp(10), dp(16), dp(4))

        val content = LinearLayout(context).apply { orientation = VERTICAL }
        content.addView(name, matchWrap())
        val pad = dp(18)
        pager.adapter = CardAdapter()
        pager.offscreenPageLimit = 2
        pager.clipToPadding = false
        pager.clipChildren = true
        pager.isNestedScrollingEnabled = false
        pager.setPadding(pad, dp(4), pad, dp(4))
        pager.setPageTransformer { page, position ->
            val scale = 0.92f + (1f - abs(position).coerceAtMost(1f)) * 0.08f
            page.scaleY = scale
            page.alpha = 0.72f + (1f - abs(position).coerceAtMost(1f)) * 0.28f
        }
        keepCarouselSwipesInside(pager)
        val previewHeight = if (resources.configuration.screenHeightDp < 520) dp(168) else dp(210)
        content.addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, previewHeight))

        dots.count = ThemeId.entries.size
        content.addView(dots, matchWrap())

        swatches.orientation = HORIZONTAL
        ThemeId.entries.forEachIndexed { index, theme ->
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(swatch(theme))
                    setStroke(dp(1), Color.parseColor("#E8B52D"))
                }
                contentDescription = context.getString(theme.titleRes)
                setOnClickListener { pager.setCurrentItem(index, true) }
            }
            swatches.addView(dot, LayoutParams(dp(28), dp(28)).apply { marginStart = dp(5); marginEnd = dp(5) })
        }
        content.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            clipToPadding = false
            setPadding(dp(12), dp(8), dp(12), dp(4))
            addView(swatches, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }, matchWrap())

        history.setTextColor(Color.parseColor("#F6F1E4"))
        history.textSize = 15f
        history.setLineSpacing(dp(2).toFloat(), 1.15f)
        val historyCard = o24Card(context, rule = false) {
            addView(history)
            val read = textButton(context.getString(R.string.learn_more))
            read.setOnClickListener { onReadHistory(current()) }
            addView(read)
        }
        content.addView(historyCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(16)
            marginEnd = dp(16)
            topMargin = dp(8)
        })

        styleGold(apply)
        apply.setOnClickListener {
            if (!canUse(current())) {
                context.startActivity(android.content.Intent(context, PlusActivity::class.java))
                return@setOnClickListener
            }
            store.update { it.copy(theme = current()) }
            bind(pager.currentItem)
        }
        content.addView(apply, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(20)
            marginEnd = dp(20)
            topMargin = dp(12)
            bottomMargin = dp(16)
        })
        addView(NestedScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            clipToPadding = true
            clipChildren = true
            // The step title stays above this scroller. Inset the viewport so a scrolled
            // card's first lines are not sliced against that bar.
            setPadding(0, dp(24), 0, dp(8))
            clipToPadding = false
            addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = bind(position)
        })
        val start = ThemeId.entries.indexOf(store.get().theme).coerceAtLeast(0)
        pager.setCurrentItem(start, false)
        bind(start)
    }

    private fun keepCarouselSwipesInside(carousel: ViewPager2) {
        carousel.post {
            val recycler = carousel.getChildAt(0) as? RecyclerView ?: return@post
            recycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
                var startX = 0f
                var startY = 0f
                override fun onInterceptTouchEvent(rv: RecyclerView, event: MotionEvent): Boolean {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            startX = event.x
                            startY = event.y
                            disallowParents(rv, true)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val horizontal = abs(event.x - startX) > abs(event.y - startY)
                            disallowParents(rv, horizontal)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> disallowParents(rv, false)
                    }
                    return false
                }
            })
        }
    }

    private fun disallowParents(view: View, disallow: Boolean) {
        var parent = view.parent
        while (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow)
            parent = parent.parent
        }
    }

    fun setBottomInset(px: Int) {
        val scroll = getChildAt(0) as? android.view.ViewGroup ?: return
        if (scroll.paddingBottom == px) return
        scroll.setPadding(scroll.paddingLeft, scroll.paddingTop, scroll.paddingRight, px)
        scroll.clipToPadding = false
    }

    fun refresh() = bind(pager.currentItem)

    fun showTheme(index: Int) {
        val safe = index.coerceIn(0, ThemeId.entries.lastIndex)
        pager.setCurrentItem(safe, false)
        bind(safe)
    }

    private fun current(): ThemeId = ThemeId.entries[pager.currentItem]

    private fun canUse(theme: ThemeId): Boolean {
        val plus = gh.otumfour.o24.billing.PlusStore(context)
        return gh.otumfour.o24.billing.PlusGate.canUse(theme, plus.isPlus(), plus.grandfatheredTheme(store.get().theme.storage))
    }

    /** Re-reads Plus after the purchase screen closes. */
    fun refreshPlus() = bind(pager.currentItem)

    private fun bind(position: Int) {
        val theme = ThemeId.entries[position]
        name.text = context.getString(theme.titleRes)
        history.text = context.getString(theme.historyRes) + "\n\n" + context.getString(R.string.history_disclaimer)
        dots.selected = position
        val active = store.get().theme == theme
        apply.text = when {
            active && canUse(theme) -> "✓  " + context.getString(R.string.theme_in_use)
            !canUse(theme) -> context.getString(R.string.plus_theme_unlock)
            else -> context.getString(R.string.use_theme)
        }
        for (i in 0 until swatches.childCount) {
            swatches.getChildAt(i).alpha = if (i == position) 1f else 0.45f
        }
    }

    private class CardAdapter : RecyclerView.Adapter<CardAdapter.Holder>() {
        class Holder(val preview: ThemePreviewView) : RecyclerView.ViewHolder(preview.parent as View)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val frame = FrameLayout(parent.context)
            frame.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            frame.background = GradientDrawable().apply {
                cornerRadius = parent.resources.displayMetrics.density * 18f
                setStroke((2 * parent.resources.displayMetrics.density).toInt(), Color.parseColor("#E8B52D"))
                setColor(Color.parseColor("#100E0A"))
            }
            val preview = ThemePreviewView(parent.context)
            val margin = (10 * parent.resources.displayMetrics.density).toInt()
            frame.addView(preview, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ).apply { setMargins(margin, margin, margin, margin) })
            return Holder(preview)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.preview.theme = ThemeId.entries[position]
        }

        override fun getItemCount(): Int = ThemeId.entries.size
    }

    private fun swatch(theme: ThemeId): Int = when (theme) {
        ThemeId.NIGHT, ThemeId.OTUMFUO, ThemeId.GOLD_REGALIA, ThemeId.YAA_PHOTO, ThemeId.ANOKYE_PHOTO ->
            Color.parseColor("#0D1016")
        ThemeId.DAY -> Color.parseColor("#D5D8E0")
        ThemeId.GOLDEN_STOOL -> Color.parseColor("#E8B52D")
        ThemeId.KENTE -> Color.parseColor("#0E7A3A")
        ThemeId.ADINKRA -> Color.parseColor("#3A3A3A")
        ThemeId.ASANTE_FLAG -> Color.parseColor("#111111")
        ThemeId.SIKA_DWA -> Color.parseColor("#E0B83A")
        ThemeId.ROYAL_CREST -> Color.parseColor("#0E6B32")
        ThemeId.OKOMFO_ANOKYE -> Color.parseColor("#6A3A28")
        ThemeId.YAA_ASANTEWAA -> Color.parseColor("#3A2060")
        ThemeId.KOTOKO -> Color.parseColor("#8E1A2B")
        ThemeId.ASANTEMAN_JERSEY -> Color.parseColor("#F2C200")
    }

    private fun textButton(label: String) = Button(context).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor("#E8B52D"))
        background = null
    }

    private fun styleGold(button: Button) {
        button.isAllCaps = false
        button.setTextColor(Color.parseColor("#1A1408"))
        button.backgroundTintList = null
        button.background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#E8B52D"))
        }
    }

    private fun matchWrap() = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
