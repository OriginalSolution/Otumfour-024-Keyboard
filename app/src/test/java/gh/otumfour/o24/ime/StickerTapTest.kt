package gh.otumfour.o24.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A tap on an Adinkra mark inserts its name. It must not open the share sheet. */
class StickerTapTest {
    @Test
    fun tappingASymbolDoesNotSendAShareIntent() {
        val roots = listOf(
            File("src/main/java/gh/otumfour/o24/ime/O24InputMethodService.kt"),
            File("app/src/main/java/gh/otumfour/o24/ime/O24InputMethodService.kt"),
        )
        val source = roots.first { it.exists() }.readText()
        val body = source.substringAfter("override fun insertSticker").substringBefore("override fun phrases")
        assertTrue(body.contains("commitText(symbol.name, 1)"))
        assertFalse(body, body.contains("ACTION_SEND"))
        assertFalse(body.contains("createChooser"))
    }
}
