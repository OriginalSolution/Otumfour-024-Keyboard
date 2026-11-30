package gh.otumfour.o24.ime

import kotlin.math.max

/**
 * A short slip of the finger is still a tap.
 * Swipe typing starts only after the finger has travelled past this distance.
 */
object SwipeGesture {
    const val LONG_PRESS_MS = 380L

    /** After the finger first shifts, keep the digit back so a glide can claim the stroke. */
    const val MOVE_GRACE_MS = 220L

    fun engagePx(averageKeyWidthPx: Float, density: Float): Float {
        val floor = 36f * density.coerceAtLeast(1f)
        val acrossKeys = averageKeyWidthPx * 0.34f
        return max(floor, acrossKeys)
    }

    fun slopPx(density: Float): Float = 8f * density.coerceAtLeast(1f)

    /** A finger that has already started to slide must not open the long-press digit. */
    fun suppressLongPress(travelPx: Float, density: Float): Boolean = travelPx > slopPx(density)

    fun movementStarted(travelPx: Float, density: Float): Boolean =
        travelPx > 2f * density.coerceAtLeast(1f)

    /**
     * The digit stays back for a short grace after the first movement, and for good
     * once the finger has passed the glide slop.
     */
    fun deferLongPress(travelPx: Float, density: Float, firstMoveAt: Long, now: Long): Boolean {
        if (suppressLongPress(travelPx, density)) return true
        if (firstMoveAt == 0L) return false
        return now - firstMoveAt < MOVE_GRACE_MS
    }
}
