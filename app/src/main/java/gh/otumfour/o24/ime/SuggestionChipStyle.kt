package gh.otumfour.o24.ime

/**
 * Visual state for the three suggestion-bar chips.
 * The first slot may show a gold outline only while it holds text.
 * After an Akan fix is applied, or the strip is cleared, every slot is
 * non-primary so an empty chip cannot keep a leftover gold outline.
 */
internal object SuggestionChipStyle {
    fun isPrimary(index: Int, text: CharSequence?): Boolean =
        index == 0 && !text.isNullOrEmpty()
}
