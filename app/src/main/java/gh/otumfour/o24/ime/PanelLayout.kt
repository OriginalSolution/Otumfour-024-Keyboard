package gh.otumfour.o24.ime

/** How wide toolbar chips and the emoji grid share a wide keyboard. */
object ToolbarSpread {
    /** Pixels added across each chip so a short row fills the keyboard. Zero when the row must scroll. */
    fun extraPerChip(viewportPx: Int, contentPx: Int, chipCount: Int): Int {
        if (chipCount <= 1 || contentPx >= viewportPx || viewportPx <= 0) return 0
        return (viewportPx - contentPx) / chipCount
    }
}

object EmojiGrid {
    /** Columns that fill the panel. About one cell per 48dp. */
    fun columns(widthPx: Int, cellPx: Int): Int {
        if (widthPx <= 0 || cellPx <= 0) return 1
        return (widthPx / cellPx).coerceAtLeast(1)
    }
}
