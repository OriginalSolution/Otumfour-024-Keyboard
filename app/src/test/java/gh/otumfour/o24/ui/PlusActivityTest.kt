package gh.otumfour.o24.ui

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import gh.otumfour.o24.billing.PlanChoice
import gh.otumfour.o24.billing.PlanOffer
import gh.otumfour.o24.billing.PricingPhase
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlusActivityTest {
    @Test
    fun showsBenefitsRestoreManageAndPlayPrices() {
        val activity = Robolectric.buildActivity(PlusActivity::class.java).setup().get()
        val root = activity.window.decorView
        val all = texts(root).joinToString(" | ")
        assertTrue(all, all.contains("Otumfour Plus"))
        assertTrue(all, all.contains("024"))
        assertFalse(all, all.contains("O24"))
        assertFalse(all, all.contains("Riddim", ignoreCase = true))
        assertTrue(all, all.contains("Free plan: 5 of 5 AI turns left today."))
        assertNotNull(root.findViewWithTag<View>("plus-restore"))
        assertNotNull(root.findViewWithTag<View>("plus-manage"))
        assertNotNull(root.findViewWithTag<View>("plus-subscribe"))

        // Prices on screen are exactly what Play returned.
        activity.onPlans(
            listOf(
                PlanChoice("monthly", PlanOffer("monthly", null, "m", listOf(PricingPhase("GH₵12.00", 12_000_000, "P1M", 0)))),
                PlanChoice("yearly", PlanOffer("yearly", "yearly-trial-7d", "y", listOf(PricingPhase("Free", 0, "P7D", 1), PricingPhase("GH₵65.00", 65_000_000, "P1Y", 0)))),
            ),
        )
        val after = texts(root).joinToString(" | ")
        assertTrue(after, after.contains("GH₵12.00") && after.contains("GH₵65.00") && after.contains("7-day free trial"))
        assertNotNull(root.findViewWithTag<View>("plan-yearly"))
    }

    private fun texts(root: View): List<String> {
        val out = ArrayList<String>()
        if (root is TextView && !root.text.isNullOrBlank()) out.add(root.text.toString())
        if (root is ViewGroup) for (i in 0 until root.childCount) out.addAll(texts(root.getChildAt(i)))
        return out
    }
}
