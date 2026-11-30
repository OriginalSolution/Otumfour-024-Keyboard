package gh.otumfour.o24.ime

import kotlin.math.min

/** One placed key. The keyboard view and the glide tests share this placement. */
data class KeyBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = right - left
}

/**
 * The same row maths the keyboard uses: letter keys are capped, then the row is centred
 * in the spare space. Shift and backspace stay wider, so the bottom letter row sits inward.
 */
object KeyBoxes {
    fun place(
        row: List<KeySpec>,
        left: Float,
        right: Float,
        y: Float,
        rowH: Float,
        gap: Float,
        cap: Float,
    ): List<KeyBox> {
        val weight = row.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        val inner = (right - left - gap * (row.size - 1)).coerceAtLeast(1f)
        val widths = row.map { key ->
            val raw = inner * (key.weight / weight)
            if (key.role == KeySpec.Role.LETTER) min(raw, cap) else raw
        }
        val used = widths.sum() + gap * (row.size - 1).coerceAtLeast(0)
        var x = left + ((right - left - used) / 2f).coerceAtLeast(0f)
        return widths.map { w ->
            val box = KeyBox(x, y, x + w, y + rowH)
            x += w + gap
            box
        }
    }
}
