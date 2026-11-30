package gh.otumfour.o24.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashLayoutTest {
    @Test
    fun holdIsFiveSecondsUnlessMotionIsRemovedOrTheSettingIsOff() {
        assertEquals(5_000L, SplashTiming.holdMs(enabled = true, reduceMotion = false))
        assertEquals(1_500L, SplashTiming.holdMs(enabled = true, reduceMotion = true))
        assertEquals(0L, SplashTiming.holdMs(enabled = false, reduceMotion = false))
    }

    @Test
    fun umbrellaFitsPhoneFoldTabletAndLandscape() {
        val screens = listOf(
            Screen("narrow 720x1600@320", 720f, 1600f, 2f),
            Screen("phone 1080x2400@420", 1080f, 2400f, 420f / 160f),
            Screen("fold open 1812x2176@374", 1812f, 2176f, 374f / 160f),
            Screen("fold open landscape", 2176f, 1812f, 374f / 160f),
            Screen("narrow landscape", 1600f, 720f, 2f),
            Screen("tablet", 2560f, 1600f, 2f),
        )
        for (screen in screens) {
            val pad = 24f * screen.density
            val place = SplashLayout.place(
                screen.width,
                screen.height,
                pad,
                pad,
                pad,
                pad,
                screen.density,
            )
            val top = place.cy - place.radius * SplashLayout.TOP_EXTENT
            val bottom = place.cy + place.radius * SplashLayout.BOTTOM_EXTENT
            val side = place.radius * SplashLayout.SIDE_EXTENT
            val fringe = place.cy + place.radius * SplashLayout.FRINGE_BOTTOM
            assertTrue("${screen.name} radius", place.radius > 8f)
            assertTrue("${screen.name} top $top", top >= pad - 1f)
            assertTrue("${screen.name} group $bottom text ${place.textTop}", bottom <= place.textTop + 1f)
            assertTrue("${screen.name} mark under fringe", place.stoolTop + 1f >= fringe)
            assertTrue(
                "${screen.name} mark above words",
                place.stoolTop + place.stoolHeight <= place.textTop + 1f,
            )
            assertTrue(
                "${screen.name} mark width",
                place.cx - place.stoolWidth / 2f >= pad - 1f &&
                    place.cx + place.stoolWidth / 2f <= screen.width - pad + 1f,
            )
            assertTrue("${screen.name} left", place.cx - side >= pad - 1f)
            assertTrue("${screen.name} right", place.cx + side <= screen.width - pad + 1f)
            assertTrue(
                "${screen.name} words",
                place.textTop + place.textBlock <= screen.height - pad + 1f,
            )
            val shorter = minOf(screen.width - pad * 2f, screen.height - pad * 2f)
            assertTrue("${screen.name} size", place.radius * 2f <= shorter * 0.80f + 1f)
        }
    }

    private data class Screen(val name: String, val width: Float, val height: Float, val density: Float)
}
