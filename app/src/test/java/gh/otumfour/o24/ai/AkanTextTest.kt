package gh.otumfour.o24.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AkanTextTest {
    @Test
    fun threeBecomesOpenE() {
        assertEquals("mɛpɛ", AkanText.offline("m3p3").text)
    }

    @Test
    fun cInVowelSlotBecomesOpenO() {
        assertEquals("Me pɛ sɛ mekɔ fie", AkanText.offline("Me p3 s3 mekc fie").text)
    }

    @Test
    fun englishCWordsStay() {
        assertEquals("check the clinic music", AkanText.offline("check the clinic music").text)
        assertEquals("cocoa", AkanText.offline("cocoa").text)
    }

    @Test
    fun numbersStay() {
        assertEquals("024 3", AkanText.offline("024 3").text)
    }

    @Test
    fun ambiguousWordsAreOfferedNotReplaced() {
        val fix = AkanText.offline("Me p3 fie")
        assertEquals("Me pɛ fie", fix.text)
        assertEquals(listOf(AkanText.Alternative("Mɛ", "Mɛ pɛ fie")), fix.alternatives)
    }

    @Test
    fun asciiTwiDetection() {
        assertTrue(AkanText.looksLikeAsciiTwi("me p3 s3"))
        assertFalse(AkanText.looksLikeAsciiTwi("call me at 3 pm"))
    }

    @Test
    fun phraseStartsOnWordBoundary() {
        assertEquals("fie", AkanText.phraseBeforeCursor("first line\nfie"))
        assertEquals("", AkanText.phraseBeforeCursor("line\n"))
        val long = "a".repeat(50) + " " + "mekc fie"
        assertEquals("mekc fie", AkanText.phraseBeforeCursor(long, maxChars = 12))
    }
}
