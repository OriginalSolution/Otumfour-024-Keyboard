package gh.otumfour.o24.ime

import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import gh.otumfour.o24.data.ClipboardHistory
import gh.otumfour.o24.theme.ThemeId
import gh.otumfour.o24.theme.colorsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StickerTabTest {
    @Test
    fun tappingAdinkraSwitchesTheGrid() {
        val (column, _) = openAdinkra(plus = true) {}
        assertNotNull(findDescription(column, "Gye Nyame"))
    }

    @Test
    fun adinkraPackIsLockedWithoutPlus() {
        var opened = 0
        val (column, _) = openAdinkra(plus = false) { opened++ }
        assertNull(findDescription(column, "Gye Nyame"))
        assertNotNull(findTag(column, "plus-locked"))
        val button = findTag(column, "plus-open")
        assertNotNull(button)
        button!!.performClick()
        assertEquals(1, opened)
        // Kente stays free.
        findText(column, "Kente")!!.performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNull(findTag(column, "plus-locked"))
    }

    private fun openAdinkra(plus: Boolean, onPlus: () -> Unit): Pair<LinearLayout, BoardController> {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val column = LinearLayout(activity)
        activity.setContentView(column)
        val board = BoardController(activity, bridge(activity, plus, onPlus))
        board.attach(column)
        board.open("stickers")
        val width = 1080
        val height = 1800
        column.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        column.layout(0, 0, width, height)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val panelWidth = column.width.coerceAtLeast(width)
        val panelHeight = board.panel.layoutParams.height.coerceAtLeast(1)
        board.panel.measure(
            View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(panelHeight, View.MeasureSpec.EXACTLY),
        )
        board.panel.layout(0, 0, panelWidth, board.panel.measuredHeight)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val adinkra = findText(column, "Adinkra")
        assertNotNull(texts(column).joinToString(" | "), adinkra)
        val (x, y) = centerIn(column, adinkra!!)
        assertTrue(
            "w=${adinkra.width} h=${adinkra.height} panel=${board.panel.width}x${board.panel.height} col=${column.width}x${column.height}",
            adinkra.width > 0 && adinkra.height > 0,
        )
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(0, 40, MotionEvent.ACTION_UP, x, y, 0)
        column.dispatchTouchEvent(down)
        column.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        board.panel.measure(
            View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(panelHeight, View.MeasureSpec.EXACTLY),
        )
        board.panel.layout(0, 0, panelWidth, board.panel.measuredHeight)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val sizes = (0 until board.panel.childCount).joinToString { index ->
            val child = board.panel.getChildAt(index)
            "${child.javaClass.simpleName}:${child.width}x${child.height}"
        }
        assertTrue("panelKids=$sizes", board.panel.childCount > 0)
        return column to board
    }

    private fun bridge(activity: Activity, plus: Boolean, onPlus: () -> Unit) = object : BoardController.Bridge {
        override fun plusActive() = plus
        override fun openPlus() = onPlus()
        override fun commit(text: String) = Unit
        override fun insertPhrase(phrase: String) = Unit
        override fun backspace() = Unit
        override fun colors() = colorsFor(ThemeId.NIGHT)
        override fun openSettings() = Unit
        override fun openThemes(anchor: View) = Unit
        override fun openAi() = Unit
        override fun openTranslate() = Unit
        override fun openMic() = Unit
        override fun shareSelection() = Unit
        override fun edit(command: String) = Unit
        override fun setHand(hand: String) = Unit
        override fun setScale(scale: Float) = Unit
        override fun currentScale() = 1f
        override fun toolbarOrder() = ToolbarItem.DEFAULT
        override fun saveToolbar(order: List<ToolbarItem>) = Unit
        override fun clips() = ClipboardHistory(activity)
        override fun recentEmoji() = emptyList<String>()
        override fun rememberEmoji(emoji: String) = Unit
        override fun gifEnabled() = false
        override fun loadGifs(query: String) = Unit
        override fun insertGif(hit: GifHit) = Unit
        override fun insertSticker(id: String) = Unit
        override fun phrases() = emptyList<String>()
        override fun openPhrases() = Unit
        override fun showStatus(message: String) = Unit
        override fun keysVisible(visible: Boolean) = Unit
        override fun languageLabel() = "EN"
        override fun cycleLanguage() = Unit
        override fun showLanguages(anchor: View) = Unit
    }

    private fun centerIn(root: View, child: View): Pair<Float, Float> {
        var x = 0f
        var y = 0f
        var view: View = child
        while (view !== root) {
            x += view.left
            y += view.top
            view = view.parent as View
        }
        return x + child.width / 2f to y + child.height / 2f
    }

    private fun texts(root: View): List<String> {
        val out = ArrayList<String>()
        if (root is TextView && !root.text.isNullOrBlank()) out.add(root.text.toString())
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) out.addAll(texts(root.getChildAt(index)))
        }
        return out
    }

    private fun findText(root: View, text: String): View? {
        if (root is TextView && root.text?.toString().equals(text, ignoreCase = true)) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findText(root.getChildAt(index), text)?.let { return it }
            }
        }
        return null
    }

    private fun descriptions(root: View): List<String> {
        val out = ArrayList<String>()
        root.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) out.addAll(descriptions(root.getChildAt(index)))
        }
        return out
    }

    private fun findDescription(root: View, text: String): View? {
        if (root.contentDescription?.toString() == text) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findDescription(root.getChildAt(index), text)?.let { return it }
            }
        }
        return null
    }

    private fun findTag(root: View, tag: String): View? {
        if (root.tag == tag) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findTag(root.getChildAt(index), tag)?.let { return it }
            }
        }
        return null
    }
}
