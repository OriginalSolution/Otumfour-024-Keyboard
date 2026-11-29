package gh.otumfour.o24.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidePanelTest {
    @Test
    fun shortChipRowSpreadsAndALongRowScrolls() {
        assertEquals(20, ToolbarSpread.extraPerChip(viewportPx = 1000, contentPx = 800, chipCount = 10))
        assertEquals(0, ToolbarSpread.extraPerChip(viewportPx = 400, contentPx = 800, chipCount = 10))
        assertEquals(0, ToolbarSpread.extraPerChip(viewportPx = 800, contentPx = 800, chipCount = 8))
    }

    @Test
    fun emojiColumnsFillAnUnfoldedFold() {
        val density = 374f / 160f
        val cell = (48f * density).toInt()
        val columns = EmojiGrid.columns(widthPx = 1812, cellPx = cell)
        assertTrue(columns > 8)
        assertEquals(1812 / cell, columns)
    }
}
