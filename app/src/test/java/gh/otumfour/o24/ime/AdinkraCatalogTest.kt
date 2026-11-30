package gh.otumfour.o24.ime

import gh.otumfour.o24.data.PhraseBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdinkraCatalogTest {
    @Test
    fun catalogHoldsTheWellKnownMarks() {
        val names = Adinkra.all.map { it.name }
        assertTrue(Adinkra.all.size in 20..30)
        assertEquals(Adinkra.all.size, names.distinct().size)
        listOf(
            "Gye Nyame",
            "Sankofa",
            "Dwennimmen",
            "Adinkrahene",
            "Akoma",
            "Nyame Dua",
            "Fawohodie",
            "Funtunfunefu Denkyemfunefu",
            "Mate Masie",
            "Nkyinkyim",
            "Ese Ne Tekrema",
            "Aya",
            "Bese Saka",
            "Duafe",
            "Hye Won Hye",
            "Osram Ne Nsoromma",
            "Nea Onnim",
            "Akoben",
            "Epa",
            "Mpatapo",
            "Owo Foro Adobe",
            "Nsoromma",
            "Kintinkantan",
            "Wawa Aba",
        ).forEach { assertTrue(names.contains(it)) }
        Adinkra.all.forEach { symbol ->
            assertTrue(symbol.meaning.isNotBlank())
            assertTrue(symbol.id.matches(Regex("[a-z0-9-]+")))
        }
    }

    @Test
    fun phrasesStartWithTheSixDefaults() {
        assertEquals(
            listOf("Akwaaba", "Me ho yɛ", "Medaase", "Ɛte sɛn?", "Yɛbɛhyia bio", "Nyame nhyira wo"),
            PhraseBook.defaults,
        )
    }

    @Test
    fun toolbarKeepsPhrasesForExistingLayouts() {
        val parsed = ToolbarItem.parse("grid,stickers,gif")
        assertTrue(parsed.contains(ToolbarItem.PHRASES))
    }
}
