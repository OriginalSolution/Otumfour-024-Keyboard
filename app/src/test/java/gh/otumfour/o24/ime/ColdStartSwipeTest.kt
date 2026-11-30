package gh.otumfour.o24.ime

import android.view.MotionEvent
import android.view.View
import gh.otumfour.o24.lang.KeyboardLanguage
import gh.otumfour.o24.suggest.SwipeDecoder
import gh.otumfour.o24.suggest.SwipeKey
import gh.otumfour.o24.suggest.SwipeSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.app.Activity

/**
 * The first stroke after the keyboard is created, before it has been measured,
 * and a stroke the window cancels while the keyboard is resizing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ColdStartSwipeTest {
    @Test
    fun firstSwipeBeforeTheKeysAreMeasuredStillCommits() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val centres = centresOf(activity)
        val view = KeyboardView(activity)
        view.rows = letterRows()
        var committed: List<SwipeSample>? = null
        var keys: List<SwipeKey> = emptyList()
        var width = 0f
        view.onSwipe = { samples, letterKeys, keyWidth ->
            committed = samples
            keys = letterKeys
            width = keyWidth
        }
        // DOWN while the view has never been measured. This is the cold start.
        val start = centres.getValue('t')
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, start.x to start.y, 0L))
        assertTrue(committed == null)
        place(view)
        val path = pathThrough(centres, "the")
        path.drop(1).forEachIndexed { index, point ->
            view.onTouchEvent(event(MotionEvent.ACTION_MOVE, point, 16L * (index + 1)))
        }
        view.onTouchEvent(event(MotionEvent.ACTION_UP, path.last(), 16L * path.size))
        val samples = committed
        assertTrue("cold-start swipe was dropped", samples != null && samples.size > 2)
        val ranked = SwipeDecoder.rank(samples!!, keys, width, listOf("the" to 50, "he" to 20, "to" to 10))
        assertEquals(ranked.joinToString(), "the", ranked.firstOrNull())
    }

    @Test
    fun aSwipeCancelledByResizeStillCommits() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val centres = centresOf(activity)
        val view = KeyboardView(activity)
        view.rows = letterRows()
        place(view)
        var committed = false
        view.onSwipe = { _, _, _ -> committed = true }
        val path = pathThrough(centres, "the")
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, path.first(), 0L))
        path.drop(1).forEachIndexed { index, point ->
            view.onTouchEvent(event(MotionEvent.ACTION_MOVE, point, 16L * (index + 1)))
        }
        view.onTouchEvent(event(MotionEvent.ACTION_CANCEL, path.last(), 16L * path.size))
        assertTrue(committed)
    }

    private fun centresOf(activity: Activity): Map<Char, SwipeKey> {
        val probe = KeyboardView(activity)
        probe.rows = letterRows()
        place(probe)
        return probe.letterCentres().associateBy { it.letter }
    }

    private fun place(view: KeyboardView) {
        val width = 1080
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight.coerceAtLeast(1))
    }

    private fun letterRows() = KeyboardModel.rows(
        BoardPage.LETTERS,
        KeyboardLanguage.ENGLISH,
        ShiftState.OFF,
        "Enter",
        "Manhyia",
    )

    private fun pathThrough(centres: Map<Char, SwipeKey>, word: String): List<Pair<Float, Float>> {
        val keys = word.map { centres.getValue(it) }
        val out = ArrayList<Pair<Float, Float>>()
        out.add(keys.first().x to keys.first().y)
        for (index in 0 until keys.size - 1) {
            val from = keys[index]
            val to = keys[index + 1]
            val steps = 12
            for (step in 1..steps) {
                val t = step / steps.toFloat()
                out.add(from.x + (to.x - from.x) * t to from.y + (to.y - from.y) * t)
            }
        }
        return out
    }

    private fun event(action: Int, point: Pair<Float, Float>, time: Long): MotionEvent =
        MotionEvent.obtain(0L, time, action, point.first, point.second, 0)
}
