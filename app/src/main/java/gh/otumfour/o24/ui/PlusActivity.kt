package gh.otumfour.o24.ui

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import gh.otumfour.o24.R
import gh.otumfour.o24.billing.PlanChoice
import gh.otumfour.o24.billing.PlanPicker
import gh.otumfour.o24.billing.PlusBilling
import gh.otumfour.o24.billing.PlusCatalog
import gh.otumfour.o24.billing.PlusStore
import gh.otumfour.o24.billing.PurchaseKind

/**
 * Otumfour Plus: benefits, the plans Google Play offers (prices always from Play), Restore and Manage.
 */
class PlusActivity : AppCompatActivity(), PlusBilling.Listener {
    private lateinit var billing: PlusBilling
    private lateinit var plus: PlusStore
    private lateinit var status: TextView
    private lateinit var plansBox: LinearLayout
    private var plans: List<PlanChoice> = emptyList()
    private var selected: PlanChoice? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prepareEdgeToEdge()
        plus = PlusStore(this)
        billing = PlusBilling(this, this)

        val frame = PatternFrame(this)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val center = CenterFrame(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        column.addView(slideBackButton(this) { finish() })
        column.addView(titleText(this, getString(R.string.plus_title)))
        column.addView(TextView(this).apply {
            text = "024"
            setTextColor(o24Color(O24Color.CREAM))
            textSize = 14f
            letterSpacing = 0.42f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        })
        status = bodyText(this, "").apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), dp(12))
            tag = "plus-status"
        }
        column.addView(status)

        column.addView(o24Card(this) {
            addView(sectionLabel(this@PlusActivity, getString(R.string.plus_benefits_title)))
            listOf(R.string.plus_benefit_ai, R.string.plus_benefit_themes, R.string.plus_benefit_adinkra, R.string.plus_benefit_free).forEach {
                addView(bodyText(this@PlusActivity, "•  " + getString(it)).apply { setPadding(0, dp(4), 0, dp(4)) })
            }
        }.also { marginBelow(it, 12) })

        plansBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = "plus-plans"
        }
        plansBox.addView(mutedText(this, getString(R.string.plus_loading)).apply { gravity = Gravity.CENTER })
        column.addView(plansBox)

        column.addView(goldPill(this, getString(R.string.plus_subscribe)) { subscribe() }.apply { tag = "plus-subscribe" }, fullWidth(top = 12))
        column.addView(outlinePill(this, getString(R.string.plus_restore)) {
            status.text = getString(R.string.plus_checking)
            billing.refresh()
        }.apply { tag = "plus-restore" }, fullWidth(top = 10))
        column.addView(TextView(this).apply {
            text = getString(R.string.plus_manage)
            setTextColor(o24Color(O24Color.GOLD))
            textSize = 15f
            gravity = Gravity.CENTER
            paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            setPadding(0, dp(14), 0, dp(6))
            tag = "plus-manage"
            setOnClickListener { openManage() }
        })
        column.addView(mutedText(this, getString(R.string.plus_fine_print)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), 0)
        })

        center.addView(column)
        scroll.addView(center)
        frame.addView(scroll)
        setContentView(frame)
        frame.applySystemBarInsets()

        bindStatus(currentKind())
        billing.loadPlans()
        billing.refresh()
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    private fun currentKind(): PurchaseKind {
        val cache = plus.cache()
        return when {
            cache.entitled(System.currentTimeMillis()) -> PurchaseKind.ACTIVE
            cache.pending -> PurchaseKind.PENDING
            else -> PurchaseKind.NONE
        }
    }

    private fun bindStatus(kind: PurchaseKind) {
        status.text = when (kind) {
            PurchaseKind.ACTIVE -> getString(R.string.plus_status_active)
            PurchaseKind.PENDING -> getString(R.string.plus_status_pending)
            PurchaseKind.NONE -> getString(R.string.plus_status_free, plus.freeUsesLeft(), PlusCatalog.FREE_AI_PER_DAY)
        }
    }

    override fun onPlans(plans: List<PlanChoice>) {
        this.plans = plans
        selected = plans.firstOrNull { it.basePlanId == PlusCatalog.BASE_YEARLY } ?: plans.firstOrNull()
        renderPlans()
    }

    override fun onPlusChanged(kind: PurchaseKind) = bindStatus(kind)

    override fun onMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun renderPlans() {
        plansBox.removeAllViews()
        if (plans.isEmpty()) {
            plansBox.addView(mutedText(this, getString(R.string.plus_unavailable)).apply { gravity = Gravity.CENTER })
            return
        }
        val row = LinearLayout(this).apply {
            orientation = if (widthClass() == WidthClass.COMPACT && resources.configuration.screenWidthDp < 360) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        plans.forEach { plan -> row.addView(planCard(plan), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (row.orientation == LinearLayout.VERTICAL) width = LinearLayout.LayoutParams.MATCH_PARENT
            marginStart = dp(4)
            marginEnd = dp(4)
            topMargin = dp(4)
        }) }
        plansBox.addView(row)
    }

    private fun planCard(plan: PlanChoice): View {
        val chosen = plan == selected
        val recurring = plan.offer.recurring!!
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(16), dp(12), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = 20f * resources.displayMetrics.density
                setColor(o24Color(O24Color.CARD))
                setStroke(dp(if (chosen) 2 else 1), o24Color(if (chosen) O24Color.GOLD else O24Color.HAIRLINE))
            }
            tag = "plan-" + plan.basePlanId
            setOnClickListener {
                selected = plan
                renderPlans()
            }
        }
        card.addView(TextView(this).apply {
            text = if (plan.basePlanId == PlusCatalog.BASE_YEARLY) getString(R.string.plus_yearly) else getString(R.string.plus_monthly)
            setTextColor(o24Color(O24Color.GOLD_SOFT))
            textSize = 16f
            typeface = Typeface.create("serif", Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = recurring.formattedPrice
            setTextColor(o24Color(O24Color.CREAM))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, 0)
        })
        card.addView(mutedText(this, "per " + PlanPicker.periodLabel(recurring.billingPeriod)))
        plan.offer.trialPeriod?.let { trial ->
            card.addView(TextView(this).apply {
                text = PlanPicker.trialLabel(trial)
                setTextColor(o24Color(O24Color.GREEN))
                textSize = 13f
                setPadding(0, dp(6), 0, 0)
            })
        }
        return card
    }

    private fun subscribe() {
        if (currentKind() == PurchaseKind.ACTIVE) {
            onMessage(getString(R.string.plus_status_active))
            return
        }
        val plan = selected ?: run {
            onMessage(getString(R.string.plus_unavailable))
            return
        }
        billing.buy(this, plan)
    }

    private fun openManage() {
        val uri = Uri.parse(PlusCatalog.manageUrl(packageName))
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure { onMessage(getString(R.string.plus_manage_failed)) }
    }

    private fun fullWidth(top: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(top)
        marginStart = dp(4)
        marginEnd = dp(4)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
