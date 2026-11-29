package gh.otumfour.o24.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    @Test
    fun narrowPhonesUseOneColumn() {
        assertEquals(1, HomeLayout.cardColumns(360))
        assertEquals(1, HomeLayout.cardColumns(320))
        assertEquals(2, HomeLayout.cardColumns(480))
        assertEquals(2, HomeLayout.cardColumns(800))
    }
}
