package gh.otumfour.o24.ui

import kotlin.math.min

/** How long the launch umbrella stays up, and where it sits so nothing is clipped. */
object SplashTiming {
    const val FULL_MS = 5_000L
    const val STILL_MS = 1_500L

    fun holdMs(enabled: Boolean, reduceMotion: Boolean): Long = when {
        !enabled -> 0L
        reduceMotion -> STILL_MS
        else -> FULL_MS
    }
}

object SplashLayout {
    /** Space above the canopy centre, in radii, including the finial. */
    const val TOP_EXTENT = 1.02f

    /** Lowest the swaying fringe reaches below the canopy centre, in radii. */
    const val FRINGE_BOTTOM = 0.50f

    /** Clear air between the fringe and the mark from the space bar. */
    const val STOOL_GAP = 0.06f

    /** Height of that mark, in radii. Width follows the artwork. */
    const val STOOL_HEIGHT_OF_RADIUS = 0.36f

    /** Width / height of drawable space_stool. */
    const val STOOL_ASPECT = 100f / 64f

    /** Fringe, gap, and the mark, below the canopy centre. */
    const val BOTTOM_EXTENT = FRINGE_BOTTOM + STOOL_GAP + STOOL_HEIGHT_OF_RADIUS

    /** Extra width for the fringe as it swings out. */
    const val SIDE_EXTENT = 1.12f

    data class Place(
        val radius: Float,
        val cx: Float,
        val cy: Float,
        val textTop: Float,
        val textBlock: Float,
        val stoolTop: Float,
        val stoolWidth: Float,
        val stoolHeight: Float,
    )

    fun place(
        width: Float,
        height: Float,
        padLeft: Float,
        padTop: Float,
        padRight: Float,
        padBottom: Float,
        density: Float,
    ): Place {
        val contentW = (width - padLeft - padRight).coerceAtLeast(1f)
        val contentH = (height - padTop - padBottom).coerceAtLeast(1f)
        val shorter = min(contentW, contentH)
        var textBlock = min(148f * density, contentH * 0.40f)
        val minText = min(88f * density, contentH * 0.28f)
        if (textBlock < minText) textBlock = minText
        var artH = contentH - textBlock
        if (artH < contentH * 0.42f) {
            textBlock = contentH * 0.32f
            artH = contentH - textBlock
        }
        val slack = 8f * density
        val verticalRadius = ((artH - slack * 2f).coerceAtLeast(artH * 0.5f)) / (TOP_EXTENT + BOTTOM_EXTENT)
        val sideRadius = (contentW / SIDE_EXTENT) / 2f
        val desired = shorter * 0.78f / 2f
        val radius = min(desired, min(verticalRadius, sideRadius)).coerceAtLeast(1f)
        val artTop = padTop
        val textTop = padTop + artH
        val used = radius * (TOP_EXTENT + BOTTOM_EXTENT)
        val cy = artTop + slack + radius * TOP_EXTENT + (artH - slack * 2f - used).coerceAtLeast(0f) / 2f
        val cx = padLeft + contentW / 2f
        val stoolHeight = radius * STOOL_HEIGHT_OF_RADIUS
        val stoolWidth = stoolHeight * STOOL_ASPECT
        val stoolTop = cy + radius * (FRINGE_BOTTOM + STOOL_GAP)
        return Place(radius, cx, cy, textTop, textBlock, stoolTop, stoolWidth, stoolHeight)
    }
}
