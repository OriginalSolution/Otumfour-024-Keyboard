package gh.otumfour.o24.ime

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import gh.otumfour.o24.lang.KeyboardLanguage
import gh.otumfour.o24.suggest.SwipeKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * A glide that starts on T must not commit T's long-press digit.
 * The finger rests briefly, then slides, the way the phone QA swipe does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ThatGlideTest {
    @Test
    fun swipingThatAfterAShortDwellOnTDoesNotCommitFive() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.displayMetrics.density = 420f / 160f
        activity.resources.displayMetrics.densityDpi = 420
        val view = KeyboardView(activity)
        view.swipeEnabled = true
        view.rows = KeyboardModel.rows(
            BoardPage.LETTERS,
            KeyboardLanguage.ENGLISH,
            ShiftState.OFF,
            "Enter",
            "Manhyia",
        )
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight.coerceAtLeast(1))
        val centres = view.letterCentres().associateBy { it.letter }
        val extras = ArrayList<String>()
        var undone = 0
        var swiped = false
        view.onExtra = { extras.add(it) }
        view.onUndoExtra = { undone += 1 }
        view.onSwipe = { _, _, _ -> swiped = true }

        val start = centres.getValue('t')
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, start.x, start.y, 0L))
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)

        val density = activity.resources.displayMetrics.density
        val slop = SwipeGesture.slopPx(density)
        var x = start.x
        var guard = 0
        while (x - start.x < slop * 1.4f && guard < 40) {
            x += slop * 0.18f
            view.onTouchEvent(event(MotionEvent.ACTION_MOVE, x, start.y, SystemClock.uptimeMillis()))
            shadowOf(Looper.getMainLooper()).idleFor(40, TimeUnit.MILLISECONDS)
            guard += 1
        }
        val path = pathThrough(centres, "that")
        path.forEach { point ->
            view.onTouchEvent(event(MotionEvent.ACTION_MOVE, point.first, point.second, SystemClock.uptimeMillis()))
            shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
        }
        val end = path.last()
        view.onTouchEvent(event(MotionEvent.ACTION_UP, end.first, end.second, SystemClock.uptimeMillis()))
        shadowOf(Looper.getMainLooper()).idleFor(SwipeGesture.MOVE_GRACE_MS + 40, TimeUnit.MILLISECONDS)

        assertTrue("glide was dropped", swiped)
        assertEquals("long-press digit stayed after the glide: $extras undone=$undone", undone, extras.size)
    }

    @Test
    fun aStillFingerOnTStillGetsTheLongPressDigit() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = KeyboardView(activity)
        view.swipeEnabled = true
        view.rows = KeyboardModel.rows(
            BoardPage.LETTERS,
            KeyboardLanguage.ENGLISH,
            ShiftState.OFF,
            "Enter",
            "Manhyia",
        )
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight.coerceAtLeast(1))
        val t = view.letterCentres().first { it.letter == 't' }
        val extras = ArrayList<String>()
        view.onExtra = { extras.add(it) }
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, t.x, t.y, 0L))
        shadowOf(Looper.getMainLooper()).idleFor(SwipeGesture.LONG_PRESS_MS + 40, TimeUnit.MILLISECONDS)
        assertEquals(listOf("5"), extras)
    }

    private fun pathThrough(centres: Map<Char, SwipeKey>, word: String): List<Pair<Float, Float>> {
        val keys = word.map { centres.getValue(it) }
        val out = ArrayList<Pair<Float, Float>>()
        for (index in 0 until keys.size - 1) {
            val from = keys[index]
            val to = keys[index + 1]
            for (step in 1..8) {
                val t = step / 8f
                out.add(from.x + (to.x - from.x) * t to from.y + (to.y - from.y) * t)
            }
        }
        return out
    }

    private fun event(action: Int, x: Float, y: Float, time: Long): MotionEvent =
        MotionEvent.obtain(0L, time, action, x, y, 0)
}
