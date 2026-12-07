package gh.otumfour.o24.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionChipStyleTest {
    @Test
    fun emptySlotsAreNeverPrimary() {
        assertFalse(SuggestionChipStyle.isPrimary(0, ""))
        assertFalse(SuggestionChipStyle.isPrimary(0, "   ".trim()))
        assertFalse(SuggestionChipStyle.isPrimary(0, null))
        assertFalse(SuggestionChipStyle.isPrimary(1, "mɛpɛ"))
        assertFalse(SuggestionChipStyle.isPrimary(2, "sɛ"))
    }

    @Test
    fun firstFilledSlotIsPrimary() {
        assertTrue(SuggestionChipStyle.isPrimary(0, "mɛpɛ"))
    }

    @Test
    fun clearingTheStripDropsEveryHighlight() {
        val afterClear = listOf("", "", "")
        afterClear.forEachIndexed { index, text ->
            assertFalse(SuggestionChipStyle.isPrimary(index, text))
        }
    }
}
