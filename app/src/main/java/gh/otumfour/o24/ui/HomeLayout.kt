package gh.otumfour.o24.ui

/** How the Home cards sit. Narrow phones use one column so the hint below the page never covers a card. */
object HomeLayout {
    fun cardColumns(widthDp: Int): Int = if (widthDp < 480) 1 else 2
}
