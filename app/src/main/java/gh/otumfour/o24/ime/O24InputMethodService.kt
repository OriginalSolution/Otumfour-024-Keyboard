package gh.otumfour.o24.ime

import android.app.ActivityOptions
import android.app.Dialog
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import gh.otumfour.o24.ai.AiClient
import gh.otumfour.o24.ai.AiResult
import gh.otumfour.o24.ai.AkanClient
import gh.otumfour.o24.ai.AkanText
import gh.otumfour.o24.data.ClipboardHistory
import gh.otumfour.o24.data.LearnedWords
import gh.otumfour.o24.data.O24Settings
import gh.otumfour.o24.data.PhrasesStore
import gh.otumfour.o24.data.SettingsStore
import gh.otumfour.o24.lang.KeyboardLanguage
import gh.otumfour.o24.suggest.Autocorrect
import gh.otumfour.o24.suggest.GlideWords
import gh.otumfour.o24.suggest.Lexicon
import gh.otumfour.o24.suggest.Suggestion
import gh.otumfour.o24.suggest.SwipeDecoder
import gh.otumfour.o24.suggest.SwipeKey
import gh.otumfour.o24.suggest.SwipeSample
import gh.otumfour.o24.suggest.TypingEdits
import gh.otumfour.o24.suggest.WordSpan
import gh.otumfour.o24.theme.BackgroundStrength
import gh.otumfour.o24.theme.PhotoBackdrop
import gh.otumfour.o24.theme.ThemeId
import gh.otumfour.o24.theme.colorsFor
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import gh.otumfour.o24.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class O24InputMethodService : InputMethodService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var store: SettingsStore
    private lateinit var learned: LearnedWords

    private val lexicons = HashMap<String, Lexicon>()
    private var settings: O24Settings = O24Settings(
        theme = ThemeId.OTUMFUO,
        language = KeyboardLanguage.ENGLISH,
        enabledLanguages = KeyboardLanguage.entries.toList(),
        autocorrect = true,
        autoCapitalise = true,
        haptic = true,
        keySound = false,
        aiEndpoint = "",
        aiModel = "",
        aiKey = "",
        aiEnabled = true,
        swipeTyping = true,
    )

    private var page = BoardPage.LETTERS
    private var shift = ShiftState.OFF
    private var enterLabel = "Enter"
    private var suppressSuggest = false
    private var ranked: List<Suggestion> = emptyList()
    private var shown: List<Suggestion?> = listOf(null, null, null)
    private var root: LinearLayout? = null
    private var keyboard: KeyboardView? = null
    private var boardController: BoardController? = null
    private var gifEnabled = false
    private var suggestionViews: List<TextView> = emptyList()
    private var statusView: TextView? = null
    private var hairline: View? = null
    private var toneRow: LinearLayout? = null
    private var languageButton: Button? = null
    private var popup: PopupWindow? = null
    private var themeDialog: Dialog? = null
    private var undo: Undo? = null
    private var swipeCommitted: String? = null
    private var pendingExtra: String? = null
    private val rejected = HashSet<String>()
    private var lastChar = ""
    /** Akan API ɛ/ɔ fixes shown in the strip. A slot with a phrase here replaces [akanPhrase]. */
    private val akanSlots = arrayOfNulls<String>(3)
    private var akanPhrase: String? = null
    private var akanApplied: String? = null
    private var akanJob: Job? = null
    private var lastCharAt = 0L
    private val plus by lazy { gh.otumfour.o24.billing.PlusStore(this) }

    /** Settings with the theme held to what this install may use (premium themes need Plus). */
    private fun gatedSettings(): gh.otumfour.o24.data.O24Settings {
        val raw = store.get()
        val grandfathered = plus.grandfatheredTheme(raw.theme.storage)
        val theme = gh.otumfour.o24.billing.PlusGate.effectiveTheme(raw.theme, plus.isPlus(), grandfathered)
        return if (theme == raw.theme) raw else raw.copy(theme = theme)
    }

    private fun canUseTheme(theme: ThemeId): Boolean =
        gh.otumfour.o24.billing.PlusGate.canUse(theme, plus.isPlus(), plus.grandfatheredTheme(store.get().theme.storage))

    private fun openPlus() {
        launchExternal(Intent(this, gh.otumfour.o24.ui.PlusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun onAllowance(allowance: gh.otumfour.o24.billing.AiAllowance) = plus.saveAllowance(allowance)

    override fun onCreate() {
        super.onCreate()
        try {
            store = SettingsStore(this)
            learned = LearnedWords(this)
            settings = gatedSettings()
            window?.window?.let { imeWindow ->
                // API 36 ignores the old opt-out. Pad the input view ourselves.
                WindowCompat.setDecorFitsSystemWindows(imeWindow, false)
                imeWindow.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(colorsFor(settings.theme).keyboardBg))
                ViewCompat.setOnApplyWindowInsetsListener(imeWindow.decorView) { _, insets ->
                    applyNavigationPadding(insets)
                    insets
                }
            }
            getSharedPreferences(SettingsStore.NAME, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(this)
            runCatching { gh.otumfour.o24.billing.PlusBilling.refreshQuietly(this) }
        } catch (error: Throwable) {
            rememberFailure("onCreate", error)
        }
    }

    override fun onDestroy() {
        getSharedPreferences(SettingsStore.NAME, MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        settings = gatedSettings()
        reloadKeyboard()
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        try {
            super.onStartInput(attribute, restarting)
            clearTransientUi()
        } catch (error: Throwable) {
            rememberFailure("onStartInput", error)
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        try {
            if (::store.isInitialized) settings = gatedSettings()
            enterLabel = enterLabel(info)
            suppressSuggest = isPassword(info) || isNumber(info)
            page = if (isNumber(info)) BoardPage.NUMPAD else BoardPage.LETTERS
            shift = if (wantsCaps(info)) ShiftState.ONCE else ShiftState.OFF
            undo = null
            rejected.clear()
            clearTransientUi()
            keyboard?.swipeEnabled = settings.swipeTyping && !suppressSuggest
            reloadKeyboard()
            applyNavigationPadding(null)
            refreshSuggestions()
            consumeVoice()
        } catch (error: Throwable) {
            rememberFailure("onStartInputView", error)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        popup?.dismiss()
        clearTransientUi()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Text can change without our keys (paste, a hardware keyboard). Check it for ɛ/ɔ too.
        try {
            if (newSelStart == newSelEnd) scheduleAkan()
        } catch (error: Throwable) {
            Log.e(TAG, "Akan check failed", error)
        }
    }

    private fun clearTransientUi() {
        hideChoices()
        showStatus("")
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboard?.requestLayout()
        applyNavigationPadding(null)
    }

    override fun onComputeInsets(outInsets: Insets) {
        try {
            super.onComputeInsets(outInsets)
            val view = root ?: return
            if (view.height <= 0) return
            val location = IntArray(2)
            view.getLocationInWindow(location)
            val windowHeight = window?.window?.decorView?.height?.takeIf { it > 0 } ?: view.height
            val top = location[1].coerceIn(0, windowHeight)
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
        } catch (error: RuntimeException) {
            Log.e(TAG, "onComputeInsets failed during a resize", error)
        }
    }

    override fun onCreateInputView(): View {
        return try {
            createKeyboard()
        } catch (error: Throwable) {
            rememberFailure("onCreateInputView", error)
            fallbackKeyboard()
        }
    }

    private fun createKeyboard(): View {
        if (::store.isInitialized) settings = gatedSettings()
        val colors = colorsFor(settings.theme)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
            setBackgroundColor(colors.keyboardBg)
        }
        root = column
        hairline = View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0x00000000, 0xFFE11D2E.toInt(), 0xFFFFB703.toInt(), 0xFFE11D2E.toInt(), 0x00000000),
            )
            visibility = if (colors.modern) View.VISIBLE else View.GONE
        }
        column.addView(hairline, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2)))

        statusView = TextView(this).apply {
            setTextColor(colors.suggestionText)
            textSize = 13f
            setPadding(dp(12), dp(6), dp(12), dp(2))
            visibility = View.GONE
        }
        column.addView(statusView, matchWrap())

        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(colors.suggestionBg)
            layoutParams = matchWrap()
        }
        suggestionViews = List(3) { index ->
            TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 16f
                setTextColor(colors.suggestionText)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener { applyShown(index) }
            }.also { suggestions.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        column.addView(suggestions)

        toneRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        column.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(toneRow)
                visibility = View.GONE
                tag = "ai-choices"
            },
            matchWrap(),
        )

        val controller = BoardController(this, boardBridge())
        controller.attach(column)
        boardController = controller
        languageButton = controller.toolbar.getChildAt(0) as? Button

        keyboard = KeyboardView(this).also { board ->
        board.onKey = { key -> onKey(key) }
        board.onAlternate = { key -> onAlternate(key) }
        board.onExtra = { text ->
            val written = WordSpan.insertion(text)
            currentInputConnection?.let { commitChar(it, written) }
            pendingExtra = written
        }
        board.onUndoExtra = {
            val extra = pendingExtra
            if (extra != null) {
                pendingExtra = null
                currentInputConnection?.deleteSurroundingText(extra.length, 0)
            }
        }
        board.onSwipe = { samples, keys, width -> onSwipe(samples, keys, width) }
        board.hapticEnabled = settings.haptic
            column.addView(board, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        scope.launch(Dispatchers.IO) {
            val reply = GifClient.search("", settings.akanClientId)
            withContext(Dispatchers.Main) {
                gifEnabled = reply is GifReply.Ready
                if (reply is GifReply.MissingKey) {
                    Log.i(TAG, "GIF tab hidden. Server secret ${reply.keyName} is not set.")
                }
                boardController?.rebuildToolbar()
            }
        }
        reloadKeyboard()
        applyNavigationPadding(null)
        return column
    }

    /** A plain board used only if the themed keyboard cannot be built. The service stays up. */
    private fun fallbackKeyboard(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToPadding = false
            setBackgroundColor(colorsFor(ThemeId.GOLDEN_STOOL).keyboardBg)
        }
        root = column
        val board = KeyboardView(this).apply {
            theme = ThemeId.GOLDEN_STOOL
            colors = colorsFor(ThemeId.GOLDEN_STOOL)
            rows = KeyboardModel.rows(BoardPage.LETTERS, KeyboardLanguage.ENGLISH, ShiftState.OFF, "Enter", "Manhyia")
            onKey = { key -> onKey(key) }
        }
        keyboard = board
        column.addView(board, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        applyNavigationPadding(null)
        return column
    }

    /**
     * Lift the keys by the navigation-bar inset. The input view's background
     * still fills the padded strip, so the cloth or photo runs behind the bar.
     */
    private fun applyNavigationPadding(insets: WindowInsetsCompat?) {
        val board = keyboard
        if (board != null && board.gestureActive) {
            board.deferUntilGestureEnds { applyNavigationPadding(insets) }
            return
        }
        val view = root ?: return
        val resolved = insets
            ?: ViewCompat.getRootWindowInsets(view)
            ?: window?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        val nav = resolved?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
        val gesture = resolved?.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures())?.bottom
        val legacyInsets = view.rootWindowInsets ?: window?.window?.decorView?.rootWindowInsets
        val legacy = if (nav == null && gesture == null && legacyInsets != null) {
            WindowInsetsCompat.toWindowInsetsCompat(legacyInsets)
                .getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        } else {
            0
        }
        val bottom = if (nav != null || gesture != null) {
            ImeWindowLayout.bottomPaddingPx(nav ?: 0, gesture ?: 0)
        } else {
            ImeWindowLayout.bottomPaddingPx(legacy, 0)
        }
        if (view.paddingBottom != bottom) view.setPadding(0, 0, 0, bottom)
    }

    private fun rememberFailure(where: String, error: Throwable) {
        Log.e(TAG, "$where failed", error)
        runCatching { gh.otumfour.o24.CrashReport.save(this, error) }
    }

    private fun reloadKeyboard() {
        val board = keyboard ?: return
        val colors = colorsFor(settings.theme)
        board.theme = settings.theme
        board.colors = colors
        board.hapticEnabled = settings.haptic
        board.soundEnabled = settings.keySound
        board.previewEnabled = settings.keyPreview
        board.keyHeight = settings.keyHeight
        board.letterSize = settings.letterSize
        board.backgroundStrength = settings.backgroundStrength
        board.heightScale = settings.keyboardScale
        board.handedness = when (settings.hand) {
            "left" -> Handedness.LEFT
            "right" -> Handedness.RIGHT
            else -> Handedness.CENTER
        }
        board.swipeEnabled = settings.swipeTyping && !suppressSuggest
        board.rows = KeyboardModel.rows(page, settings.language, shift, enterLabel, colors.spaceTitle)
        val photo = colors.photoAsset
        if (photo != null && settings.backgroundStrength != BackgroundStrength.OFF) {
            root?.background = PhotoBackdrop.drawable(this, photo, settings.backgroundStrength, colors.keyboardBg)
        } else {
            root?.setBackgroundColor(colors.keyboardBg)
        }
        window?.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(colors.keyboardBg))
        hairline?.visibility = if (colors.modern) View.VISIBLE else View.GONE
        suggestionViews.forEachIndexed { index, view ->
            styleChip(view, SuggestionChipStyle.isPrimary(index, view.text))
        }
        val strip = if (photo != null) android.graphics.Color.TRANSPARENT else colors.suggestionBg
        (suggestionViews.firstOrNull()?.parent as? View)?.setBackgroundColor(strip)
        statusView?.setTextColor(colors.suggestionText)
        styleToolbar()
        languageButton?.text = settings.language.shortLabel
        boardController?.rebuildToolbar()
        languageButton = boardController?.toolbar?.getChildAt(0) as? Button
        val symbols = page == BoardPage.SYMBOLS || page == BoardPage.SYMBOLS_MORE
        boardController?.showRecents(symbols && boardController?.searching != true)
    }

    private fun boardBridge() = object : BoardController.Bridge {
        override fun commit(text: String) {
            currentInputConnection?.let { commitChar(it, WordSpan.insertion(text)) }
        }
        override fun insertPhrase(phrase: String) {
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
            val lead = if (before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
            val tail = if (phrase.endsWith(" ") || phrase.endsWith("?") || phrase.endsWith("!")) "" else " "
            commitChar(ic, lead + phrase + tail)
        }
        override fun backspace() {
            val ic = currentInputConnection ?: return
            if (!revertCorrection(ic)) deleteBackward(ic)
        }
        override fun colors() = colorsFor(settings.theme)
        override fun openSettings() = this@O24InputMethodService.openSettings()
        override fun openThemes(anchor: View) = showThemePicker(anchor)
        override fun openAi() = onAi()
        override fun openTranslate() = onTranslate()
        override fun openMic() = startVoice()
        override fun shareSelection() = shareText()
        override fun edit(command: String) = editText(command)
        override fun setHand(hand: String) {
            store.update { it.copy(hand = hand) }
            settings = gatedSettings()
            reloadKeyboard()
        }
        override fun setScale(scale: Float) {
            store.update { it.copy(keyboardScale = scale.coerceIn(0.8f, 1.35f)) }
            settings = gatedSettings()
            reloadKeyboard()
        }
        override fun currentScale() = settings.keyboardScale
        override fun toolbarOrder() = ToolbarItem.parse(settings.toolbar)
        override fun saveToolbar(order: List<ToolbarItem>) {
            store.update { it.copy(toolbar = ToolbarItem.join(order)) }
            settings = gatedSettings()
        }
        override fun clips() = ClipboardHistory(this@O24InputMethodService)
        override fun recentEmoji(): List<String> {
            val saved = getSharedPreferences(EMOJI_PREFS, MODE_PRIVATE).getString(EMOJI_KEY, null)
                ?.split('\u001F').orEmpty().filter { it.isNotBlank() }
            return (saved + listOf("😀", "😂", "❤️", "👍", "🇬🇭", "🙏", "🔥", "✨")).distinct().take(12)
        }
        override fun rememberEmoji(emoji: String) {
            val next = listOf(emoji) + recentEmoji().filter { it != emoji }
            getSharedPreferences(EMOJI_PREFS, MODE_PRIVATE).edit()
                .putString(EMOJI_KEY, next.take(16).joinToString("\u001F"))
                .apply()
        }
        override fun gifEnabled() = gifEnabled
        override fun loadGifs(query: String) {
            scope.launch(Dispatchers.IO) {
                val reply = GifClient.search(query, settings.akanClientId)
                withContext(Dispatchers.Main) {
                    when (reply) {
                        is GifReply.Ready -> boardController?.showGifHits(reply.hits)
                        is GifReply.MissingKey -> {
                            gifEnabled = false
                            boardController?.rebuildToolbar()
                            Log.i(TAG, "GIF search hidden. Server secret ${reply.keyName} is not set.")
                        }
                        is GifReply.Failed -> showStatus(reply.message)
                    }
                }
            }
        }
        override fun insertGif(hit: GifHit) {
            scope.launch(Dispatchers.IO) {
                val bytes = GifClient.download(hit.gif)
                val file = bytes?.let { writeMedia("gif-${System.currentTimeMillis()}.gif", it) }
                withContext(Dispatchers.Main) {
                    val ic = currentInputConnection
                    val inserted = file != null && ic != null && MediaInsert.commitFile(this@O24InputMethodService, ic, file, "image/gif")
                    if (!inserted) ic?.commitText(hit.gif, 1)
                }
            }
        }
        override fun plusActive(): Boolean = plus.isPlus()
        override fun openPlus() = this@O24InputMethodService.openPlus()
        override fun insertSticker(id: String) {
            val onBlack = id.endsWith("#black")
            val symbolId = id.removeSuffix("#black")
            val symbol = Adinkra.byId(symbolId)
            val bitmap = if (symbol != null) Adinkra.bitmap(this@O24InputMethodService, symbolId, 512, onBlack) else StickerArt.bitmap(symbolId, 256)
            val safe = symbolId.replace(Regex("[^a-z0-9-]"), "") + if (onBlack) "-black" else ""
            val dir = java.io.File(cacheDir, "o24-media").apply { mkdirs() }
            val file = java.io.File(dir, "$safe.png")
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val ic = currentInputConnection
            val inserted = ic != null && MediaInsert.commitFile(this@O24InputMethodService, ic, file, "image/png")
            if (inserted) return
            if (symbol == null) {
                showStatus("This field does not accept stickers.")
                return
            }
            ic?.commitText(symbol.name, 1)
            showStatus(symbol.name)
        }
        override fun phrases(): List<String> = PhrasesStore(this@O24InputMethodService).all()
        override fun openPhrases() = openSettings(gh.otumfour.o24.ui.SettingsPages.TYPING)
        override fun showStatus(message: String) = this@O24InputMethodService.showStatus(message)
        override fun keysVisible(visible: Boolean) {
            keyboard?.visibility = if (visible) View.VISIBLE else View.GONE
        }
        override fun languageLabel() = settings.language.shortLabel
        override fun cycleLanguage() = this@O24InputMethodService.cycleLanguage()
        override fun showLanguages(anchor: View) = showLanguagePopup(anchor)
    }

    private fun writeMedia(name: String, bytes: ByteArray): java.io.File {
        val dir = java.io.File(cacheDir, "o24-media").apply { mkdirs() }
        return java.io.File(dir, name).apply { writeBytes(bytes) }
    }

    private fun startVoice() {
        val opened = runCatching {
            startActivity(Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) showStatus("Voice typing is not available on this phone.")
    }

    private fun consumeVoice() {
        val prefs = getSharedPreferences(VOICE_PREFS, MODE_PRIVATE)
        val text = prefs.getString(VOICE_KEY, null)?.takeIf { it.isNotBlank() } ?: return
        prefs.edit().remove(VOICE_KEY).apply()
        currentInputConnection?.commitText(text, 1)
    }

    private fun shareText() {
        val ic = currentInputConnection
        val text = ic?.getSelectedText(0)?.toString()?.takeIf { it.isNotBlank() }
            ?: ic?.getTextBeforeCursor(240, 0)?.toString().orEmpty()
        if (text.isBlank()) {
            showStatus("Nothing to share.")
            return
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun editText(command: String) {
        val ic = currentInputConnection ?: return
        when (command) {
            "left" -> moveCursor(ic, -1)
            "right" -> moveCursor(ic, 1)
            "select" -> {
                val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0) ?: return
                val end = extracted.selectionEnd
                ic.setSelection((extracted.selectionStart - 1).coerceAtLeast(0), end)
            }
            "all" -> ic.performContextMenuAction(android.R.id.selectAll)
            "copy" -> {
                val selected = ic.getSelectedText(0)?.toString().orEmpty()
                ic.performContextMenuAction(android.R.id.copy)
                if (selected.isNotBlank()) ClipboardHistory(this).add(selected)
            }
            "paste" -> ic.performContextMenuAction(android.R.id.paste)
        }
    }

    private fun moveCursor(ic: InputConnection, delta: Int) {
        val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0) ?: return
        val next = (extracted.selectionStart + delta).coerceAtLeast(0)
        ic.setSelection(next, next)
    }

    private fun styleToolbar() {
        val colors = colorsFor(settings.theme)
        languageButton?.let { stylePill(it, colors.pillFill, colors.pillText, glow = false) }
        val parent = languageButton?.parent as? LinearLayout ?: return
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is Button && child !== languageButton) {
                stylePill(child, colors.actionFill, colors.actionLabel, glow = false)
            }
        }
        val bar = if (colors.photoAsset != null) Color.TRANSPARENT else colors.toolbarBg
        parent.setBackgroundColor(bar)
        (parent.parent as? View)?.setBackgroundColor(bar)
    }

    private fun onKey(key: KeySpec) {
        val controller = boardController
        if (controller?.searching == true) {
            when (key.action) {
                KeyAction.CHAR -> controller.acceptSearch(key.value)
                KeyAction.BACKSPACE -> controller.acceptSearch("\b")
                KeyAction.MODE, KeyAction.ENTER -> controller.closeSearch()
                else -> Unit
            }
            return
        }
        val ic = currentInputConnection ?: return
        when (key.action) {
            KeyAction.CHAR -> commitChar(ic, key.value)
            KeyAction.SHIFT -> {
                if (page != BoardPage.LETTERS) return
                shift = when (shift) {
                    ShiftState.OFF -> ShiftState.ONCE
                    ShiftState.ONCE -> ShiftState.CAPS
                    ShiftState.CAPS -> ShiftState.OFF
                }
                reloadKeyboard()
            }
            KeyAction.BACKSPACE -> {
                if (!revertCorrection(ic)) deleteBackward(ic)
                refreshSuggestions()
            }
            KeyAction.ENTER -> {
                commitEnter(ic)
                refreshSuggestions()
            }
            KeyAction.SPACE -> commitSpace(ic)
            KeyAction.MODE -> {
                page = if (page == BoardPage.LETTERS) BoardPage.SYMBOLS else BoardPage.LETTERS
                controller?.closePanel()
                reloadKeyboard()
            }
            KeyAction.SYMBOL_PAGE -> {
                page = when (page) {
                    BoardPage.SYMBOLS -> BoardPage.SYMBOLS_MORE
                    else -> BoardPage.SYMBOLS
                }
                reloadKeyboard()
            }
            KeyAction.NUMPAD -> {
                page = BoardPage.NUMPAD
                reloadKeyboard()
            }
            KeyAction.EMOJI -> controller?.open("emoji")
            KeyAction.LANGUAGE -> cycleLanguage()
        }
    }

    private fun onAlternate(key: KeySpec) {
        val ic = currentInputConnection ?: return
        when (key.alternate) {
            "lang" -> cycleLanguage()
            null -> Unit
            else -> {
                val symbol = key.alternate ?: return
                commitChar(ic, WordSpan.insertion(symbol))
            }
        }
    }

    private fun commitChar(ic: InputConnection, value: String) {
        if (value.isEmpty()) return
        val now = android.os.SystemClock.uptimeMillis()
        if (value == lastChar && now - lastCharAt < 40L && value.length == 1 && value[0].isLetter()) return
        lastChar = value
        lastCharAt = now
        undo = null
        swipeCommitted = null
        if (pendingExtra != value) pendingExtra = null
        if (value.length == 1 && value[0] in ".!?,") {
            val token = currentWord()
            correctCurrentWord(ic, trailing = value)
            if (settings.autoCapitalise && WordSpan.capitaliseAfter(value[0], token)) {
                shift = ShiftState.ONCE
            }
        } else {
            ic.commitText(value, 1)
            if (shift == ShiftState.ONCE && value.any { it.isLetter() }) shift = ShiftState.OFF
        }
        reloadKeyboard()
        refreshSuggestions()
    }

    private fun commitSpace(ic: InputConnection) {
        val before = ic.getTextBeforeCursor(8, 0)?.toString().orEmpty()
        if (settings.autoCapitalise && TypingEdits.doubleSpace(before)) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            shift = ShiftState.ONCE
            undo = null
            swipeCommitted = null
            reloadKeyboard()
            refreshSuggestions()
            return
        }
        if (before.endsWith(" ")) return
        val word = currentWord()
        if (settings.autoCapitalise && word == "i") {
            ic.deleteSurroundingText(1, 0)
            ic.commitText("I ", 1)
            finishWord()
            return
        }
        correctCurrentWord(ic, trailing = " ")
        finishWord()
    }

    private fun correctCurrentWord(ic: InputConnection, trailing: String) {
        val word = currentWord()
        if (WordSpan.leaveAsTyped(word)) {
            ic.commitText(WordSpan.insertion(trailing), 1)
            undo = null
            return
        }
        val beforeWord = ic.getTextBeforeCursor(word.length + 24, 0)?.toString().orEmpty().dropLast(word.length)
        val known = wordIsKnown(word) || TypingEdits.capitalisedName(word, beforeWord)
        val choice = if (!suppressSuggest && settings.autocorrect) {
            correction(word, known)
        } else {
            null
        }
        if (choice != null) {
            ic.deleteSurroundingText(word.length, 0)
            val written = Lexicon.matchCase(word, choice)
            ic.commitText(written + trailing, 1)
            undo = Undo(word, written)
            swipeCommitted = null
            learned.learn(settings.language.code, written)
        } else {
            if (shouldRemember(word)) learned.learn(settings.language.code, word)
            ic.commitText(trailing, 1)
            undo = null
        }
    }

    /** The suggestion bar can still be empty on the first letters. Ask the word list directly. */
    private fun correction(word: String, known: Boolean): String? {
        val live = Lexicon.autocorrect(word, ranked, known, rejected)
        if (live != null) return live
        val fresh = lexicon(settings.language).suggest(word, learned.load(settings.language.code))
        return Lexicon.autocorrect(word, fresh, known, rejected)
    }

    private fun shouldRemember(word: String): Boolean {
        if (suppressSuggest || word.length < 3 || wordIsKnown(word)) return false
        if (!settings.autocorrect) return true
        val suggestions = lexicon(settings.language).suggest(word)
        return Autocorrect.shouldLearn(word, suggestions)
    }

    private fun wordIsKnown(word: String): Boolean {
        if (word.isEmpty()) return false
        val learnedWords = learned.load(settings.language.code)
        if (word.lowercase() in learnedWords) return true
        return settings.enabledLanguages.any { lexicon(it).contains(word) }
    }

    private fun revertCorrection(ic: InputConnection): Boolean {
        val pending = undo ?: return false
        val before = ic.getTextBeforeCursor(pending.replacement.length + 1, 0)?.toString().orEmpty()
        val withSpace = pending.replacement + " "
        val count = when {
            before.endsWith(withSpace) -> withSpace.length
            before.endsWith(pending.replacement) -> pending.replacement.length
            else -> return false
        }
        ic.deleteSurroundingText(count, 0)
        ic.commitText(pending.original, 1)
        rejected.add(pending.original.lowercase())
        undo = null
        return true
    }

    private fun finishWord() {
        if (shift == ShiftState.ONCE) shift = ShiftState.OFF
        ranked = emptyList()
        shown = listOf(null, null, null)
        suggestionViews.forEach { it.text = "" }
        clearAkan()
        scheduleAkan()
        reloadKeyboard()
    }

    private fun commitEnter(ic: InputConnection) {
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_UNSPECIFIED
        val noEnter = info?.imeOptions?.and(EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnter && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun deleteBackward(ic: InputConnection) {
        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val count = if (before.length >= 2 && Character.isSurrogatePair(before[0], before[1]) && before.length == 2) 2 else 1
        ic.deleteSurroundingText(count.coerceAtLeast(1), 0)
    }

    private fun onAi() {
        if (suppressSuggest) {
            showStatus("Rewrite stays off on password and number fields.")
            return
        }
        val target = captureTarget()
        if (target == null) {
            showStatus("Type or select something to rewrite.")
            return
        }
        aiUnavailable()?.let {
            showAiProblem(it)
            return
        }
        showTones(target)
    }

    private fun showTones(target: EditTarget) {
        val row = toneRow ?: return
        row.removeAllViews()
        showChoices()
        listOf(
            "Improve" to "improve",
            "Formal" to "formal",
            "Casual" to "casual",
            "Shorter" to "shorter",
            "Fix spelling" to "fix",
        ).forEach { (label, style) ->
            row.addView(pill(label).also { button ->
                button.setOnClickListener {
                    hideChoices()
                    runRewrite(target, style)
                }
            }, marginStart())
        }
        showStatus("Pick a style.")
    }

    private fun showLanguages(text: String) {
        val row = toneRow ?: return
        row.removeAllViews()
        showChoices()
        // Akan API translate sits beside the o24-ai languages. It opens a dialect picker.
        row.addView(pill("Twi · Akan API").also { button ->
            button.setOnClickListener { showAkanDialects(text) }
        }, marginStart())
        KeyboardLanguage.entries.forEach { language ->
            row.addView(pill(language.shortLabel).also { button ->
                button.setOnClickListener {
                    hideChoices()
                    runTranslate(text, language.englishName)
                }
            }, marginStart())
        }
        showStatus("Translate into…")
    }

    private fun showAkanDialects(text: String) {
        val row = toneRow ?: return
        row.removeAllViews()
        showChoices()
        AkanClient.DIALECTS.forEach { dialect ->
            val label = AkanClient.dialectLabel(dialect) + if (dialect == settings.akanDialect) " ✓" else ""
            row.addView(pill(label).also { button ->
                button.setOnClickListener {
                    hideChoices()
                    if (dialect != settings.akanDialect) store.update { it.copy(akanDialect = dialect) }
                    runAkanTranslate(text, source = "en", target = "tw", dialect = dialect)
                }
            }, marginStart())
        }
        row.addView(pill("Twi → English").also { button ->
            button.setOnClickListener {
                hideChoices()
                runAkanTranslate(text, source = "tw", target = "en", dialect = akanDialect())
            }
        }, marginStart())
        showStatus("Akan API: pick a dialect.")
    }

    private fun runAkanTranslate(text: String, source: String, target: String, dialect: String) {
        val target0 = captureTarget() ?: return
        showStatus("Translating with the Akan API (${AkanClient.dialectLabel(dialect)})…")
        val snapshot = settings
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AkanClient(snapshot, plus.serverToken(), ::onAllowance).translate(text, source, target, dialect) }
                    .getOrElse { AiResult.Unavailable("Could not reach the Akan API.") }
            }
            applyAi(target0, result)
        }
    }

    private fun showChoices() {
        (toneRow?.parent as? View)?.visibility = View.VISIBLE
    }

    private fun hideChoices() {
        (toneRow?.parent as? View)?.visibility = View.GONE
        toneRow?.removeAllViews()
    }

    private fun runRewrite(target: EditTarget, style: String) {
        showStatus("Rewriting…")
        scope.launch {
            val result = withContext(Dispatchers.IO) { client().rewrite(target.text, style) }
            applyAi(target, result)
        }
    }

    private fun runTranslate(text: String, targetName: String) {
        val target = captureTarget() ?: return
        showStatus("Translating…")
        scope.launch {
            val result = withContext(Dispatchers.IO) { client().translate(text, targetName) }
            applyAi(target, result)
        }
    }

    private fun onTranslate() {
        if (suppressSuggest) {
            showStatus("Translate stays off on password and number fields.")
            return
        }
        val target = captureTarget()
        if (target == null) {
            showStatus("Type or select something to translate.")
            return
        }
        aiUnavailable()?.let {
            showAiProblem(it)
            return
        }
        showLanguages(target.text)
    }

    private fun applyAi(target: EditTarget, result: AiResult) {
        when (result) {
            is AiResult.Ok -> {
                replace(target, result.text)
                showStatus(freeUsesNote() ?: result.text)
                refreshSuggestions()
            }
            is AiResult.Unavailable -> if (result.upsell) showPlusUpsell(result.message) else showAiProblem(result.message)
        }
    }

    /** "2 free AI turns left today", shown when the free allowance is nearly spent. */
    private fun freeUsesNote(): String? {
        if (plus.isPlus() || AiClient.usesCustom(settings)) return null
        val left = plus.allowance()?.takeIf { it.plan == "free" }?.remainingOn(gh.otumfour.o24.billing.PlusStore.today()) ?: return null
        return when {
            left > 2 -> null
            left == 1 -> "1 free AI turn left today."
            else -> "$left free AI turns left today."
        }
    }

    private fun showPlusUpsell(message: String) {
        val row = toneRow
        if (row == null) {
            showAiProblem(message)
            return
        }
        row.removeAllViews()
        showChoices()
        row.addView(pill("Otumfour Plus").also { button ->
            button.setOnClickListener {
                hideChoices()
                openPlus()
            }
        }, marginStart())
        row.addView(pill("Not now").also { button ->
            button.setOnClickListener { hideChoices() }
        }, marginStart())
        showStatus(message)
    }

    private fun showAiProblem(message: String) {
        showStatus(message)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun aiUnavailable(): String? {
        if (!settings.aiEnabled) return "Turn on AI in Otumfour settings to rewrite and translate."
        return null
    }

    private fun client() = AiClient(settings, plus.serverToken(), ::onAllowance)

    private fun captureTarget(): EditTarget? {
        val ic = currentInputConnection ?: return null
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) return EditTarget(selected = true, before = 0, after = 0, text = selected)
        val before = ic.getTextBeforeCursor(400, 0)?.toString() ?: return null
        val after = ic.getTextAfterCursor(200, 0)?.toString().orEmpty()
        val start = before.lastIndexOf('\n') + 1
        val head = before.substring(start)
        val cut = after.indexOf('\n').let { if (it < 0) after.length else it }
        val tail = after.substring(0, cut)
        val text = (head + tail).trim()
        if (text.isEmpty()) return null
        return EditTarget(selected = false, before = head.length, after = tail.length, text = head + tail)
    }

    private fun replace(target: EditTarget, text: String) {
        val ic = currentInputConnection ?: return
        if (target.selected) {
            ic.commitText(text, 1)
        } else {
            ic.deleteSurroundingText(target.before, target.after)
            ic.commitText(text, 1)
        }
    }

    private fun refreshSuggestions() {
        clearAkan()
        scheduleAkan()
        if (suppressSuggest) {
            clearSuggestionViews()
            return
        }
        val word = currentWord()
        if (WordSpan.leaveAsTyped(word)) {
            ranked = emptyList()
            shown = listOf(null, null, null)
            clearSuggestionViews()
            return
        }
        if (word.isEmpty()) {
            ranked = emptyList()
            shown = listOf(null, null, null)
            clearSuggestionViews()
            return
        }
        ranked = lexicon(settings.language).suggest(word, learned.load(settings.language.code))
        shown = Autocorrect.display(word, ranked).map { suggestion ->
            suggestion?.copy(word = Lexicon.matchCase(word, suggestion.word))
        }
        swipeCommitted = null
        suggestionViews.forEachIndexed { index, view ->
            val suggestion = shown.getOrNull(index)
            view.text = suggestion?.word.orEmpty()
            styleChip(view, SuggestionChipStyle.isPrimary(index, view.text))
        }
    }

    private fun applyShown(index: Int) {
        akanSlots.getOrNull(index)?.let { replacement ->
            applyAkan(replacement)
            return
        }
        val suggestion = shown.getOrNull(index) ?: return
        val ic = currentInputConnection ?: return
        val word = currentWord()
        if (WordSpan.leaveAsTyped(word)) return
        val committed = swipeCommitted
        if (word.isEmpty() && committed != null) {
            val token = "$committed "
            val before = ic.getTextBeforeCursor(token.length, 0)?.toString().orEmpty()
            if (before == token) {
                ic.deleteSurroundingText(token.length, 0)
                ic.commitText(suggestion.word + " ", 1)
                swipeCommitted = suggestion.word
                return
            }
        }
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        val written = Lexicon.matchCase(word.ifEmpty { suggestion.word }, suggestion.word)
        ic.commitText(written, 1)
        learned.learn(settings.language.code, written)
        swipeCommitted = null
        finishWord()
    }

    private fun akanDialect(): String = when (settings.language) {
        KeyboardLanguage.AKUAPEM -> "akuapem"
        KeyboardLanguage.FANTE -> "fante"
        KeyboardLanguage.ASANTE -> "asante"
        else -> settings.akanDialect
    }

    private fun typingTwi(): Boolean = settings.language in setOf(
        KeyboardLanguage.ASANTE,
        KeyboardLanguage.AKUAPEM,
        KeyboardLanguage.FANTE,
    )

    /** Debounced normalize of the phrase before the cursor. A failed call falls back to on-device rules. */
    private fun scheduleAkan() {
        akanJob?.cancel()
        if (!settings.akanFix || suppressSuggest) return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(160, 0)?.toString().orEmpty()
        val phrase = AkanText.phraseBeforeCursor(before)
        if (phrase.isBlank() || phrase == akanApplied) return
        if (!typingTwi() && !AkanText.looksLikeAsciiTwi(phrase)) return
        val dialect = akanDialect()
        val snapshot = settings
        akanJob = scope.launch {
            delay(AKAN_DEBOUNCE_MS)
            val fix = withContext(Dispatchers.IO) {
                runCatching { AkanClient(snapshot).normalize(phrase, dialect) }.getOrNull()
                    ?: AkanText.offline(phrase)
            }
            val now = currentInputConnection?.getTextBeforeCursor(phrase.length, 0)?.toString()
            if (now != phrase) return@launch
            showAkan(phrase, fix)
        }
    }

    private fun showAkan(phrase: String, fix: AkanText.Fix) {
        val changed = fix.changed(phrase)
        if (!changed && fix.alternatives.isEmpty()) return
        if (suggestionViews.size < 3) return
        clearAkan()
        akanPhrase = phrase
        if (changed) {
            setAkanSlot(0, fix.text, fix.text, primary = true)
            fix.alternatives.take(2).forEachIndexed { i, alt -> setAkanSlot(1 + i, alt.word, alt.phrase, primary = false) }
        } else {
            fix.alternatives.take(2).forEachIndexed { i, alt -> setAkanSlot(2 - i, alt.word, alt.phrase, primary = false) }
        }
        Log.i(TAG, "Akan fix from ${if (fix.fromServer) "Akan API" else "on-device rules"}")
    }

    private fun setAkanSlot(index: Int, label: String, replacement: String, primary: Boolean) {
        val view = suggestionViews.getOrNull(index) ?: return
        akanSlots[index] = replacement
        shown = shown.toMutableList().also { list -> if (index < list.size) list[index] = null }
        view.text = label
        view.maxLines = 1
        view.ellipsize = android.text.TextUtils.TruncateAt.START
        view.contentDescription = "Akan fix: $label"
        (view.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
            params.weight = if (primary) 2f else 1f
            view.layoutParams = params
        }
        styleChip(view, primary)
    }

    private fun clearAkan() {
        val had = akanPhrase != null
        akanSlots.fill(null)
        akanPhrase = null
        if (!had) return
        suggestionViews.forEach { view ->
            view.ellipsize = null
            view.contentDescription = null
            (view.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
                params.weight = 1f
                view.layoutParams = params
            }
            // Drop the gold outline so an empty first slot cannot keep it
            // after a fix is tapped or the strip is filled with ordinary suggestions.
            styleChip(view, false)
        }
    }

    private fun clearSuggestionViews() {
        suggestionViews.forEach { view ->
            view.text = ""
            styleChip(view, false)
        }
    }

    private fun applyAkan(replacement: String) {
        val phrase = akanPhrase ?: return
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(phrase.length, 0)?.toString()
        if (before != phrase) {
            refreshSuggestions()
            return
        }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(phrase.length, 0)
        ic.commitText(replacement, 1)
        ic.endBatchEdit()
        akanApplied = replacement
        undo = null
        swipeCommitted = null
        clearAkan()
        refreshSuggestions()
    }

    /** Debug strokes: logcat tag O24Glide, and the same text in filesDir/o24-glide.txt. */
    private fun traceGlide(
        samples: List<SwipeSample>,
        keys: List<SwipeKey>,
        keyWidth: Float,
        matches: List<String>,
        best: String?,
    ) {
        if (!settings.glideTrace) return
        val location = IntArray(2)
        keyboard?.getLocationOnScreen(location)
        val header = "best=${best ?: "-"} alts=${matches.take(5).joinToString(",")} points=${samples.size} " +
            "keyWidth=${"%.1f".format(keyWidth)} origin=${location[0]},${location[1]} " +
            "view=${keyboard?.width ?: 0}x${keyboard?.height ?: 0}"
        Log.i("O24Glide", header)
        val body = buildString {
            append(header).append('\n')
            samples.forEach { sample ->
                val point = "p ${"%.1f".format(sample.x)} ${"%.1f".format(sample.y)} ${sample.time}"
                Log.i("O24Glide", point)
                append(point).append('\n')
            }
            keys.forEach { key ->
                val centre = "k ${key.letter} ${"%.1f".format(key.x)} ${"%.1f".format(key.y)}"
                Log.i("O24Glide", centre)
                append(centre).append('\n')
            }
            append('\n')
        }
        runCatching {
            val file = java.io.File(filesDir, "o24-glide.txt")
            if (file.length() > 200_000) file.writeText("")
            file.appendText(body)
        }.onFailure { Log.w("O24Glide", "could not write o24-glide.txt", it) }
    }

    private fun onSwipe(samples: List<SwipeSample>, keys: List<SwipeKey>, keyWidth: Float) {
        if (!settings.swipeTyping || suppressSuggest) return
        val ic = currentInputConnection ?: return
        val learnedPairs = learned.load(settings.language.code).map { (word, count) -> word to count + 40 }
        val listed = GlideWords.sources(settings.language, settings.enabledLanguages)
            .flatMap { lexicon(it).entries() }
        val dictionary = (listed + learnedPairs)
            .groupBy { it.first.lowercase() }
            .map { (word, items) -> word to items.maxOf { it.second } }
        val matches = SwipeDecoder.rank(samples, keys, keyWidth, dictionary)
        val best = matches.firstOrNull()
        traceGlide(samples, keys, keyWidth, matches, best)
        if (best == null) return
        val pending = currentWord()
        if (pending.isNotEmpty()) ic.deleteSurroundingText(pending.length, 0)
        val written = when (shift) {
            ShiftState.CAPS -> best.uppercase()
            ShiftState.ONCE -> Lexicon.matchCase(best.replaceFirstChar { it.titlecase() }, best)
            ShiftState.OFF -> best
        }
        ic.commitText("$written ", 1)
        swipeCommitted = written
        undo = null
        if (shift == ShiftState.ONCE) shift = ShiftState.OFF
        ranked = emptyList()
        shown = matches.take(3).map { Suggestion(Lexicon.matchCase(written, it), 0, 0, false) }
        suggestionViews.forEachIndexed { index, view ->
            val suggestion = shown.getOrNull(index)
            view.text = suggestion?.word.orEmpty()
            styleChip(view, SuggestionChipStyle.isPrimary(index, view.text))
        }
        reloadKeyboard()
    }

    private fun styleChip(view: TextView, primary: Boolean) {
        val colors = colorsFor(settings.theme)
        view.typeface = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(this, gh.otumfour.o24.R.font.outfit_semibold)
        }.getOrNull()
        if (!colors.modern) {
            view.setTextColor(colors.suggestionText)
            view.setBackgroundColor(colors.suggestionBg)
            return
        }
        view.setTextColor(if (primary) Color.parseColor("#F0C94A") else colors.suggestionText)
        val chip = if (colors.photoAsset != null) Color.argb(220, 18, 21, 28) else colors.keyFill
        view.background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(if (primary) 0xE61A1408.toInt() else chip)
            val stroke = if (primary) Color.parseColor("#F0C94A") else colors.keyStroke
            setStroke(dp(if (primary) 2 else 1), stroke)
        }
    }

    private fun cycleLanguage() {
        val enabled = settings.enabledLanguages.ifEmpty { listOf(KeyboardLanguage.ENGLISH) }
        val index = enabled.indexOf(settings.language).let { if (it < 0) 0 else it }
        val next = enabled[(index + 1) % enabled.size]
        store.update { it.copy(language = next) }
        settings = gatedSettings()
        reloadKeyboard()
        refreshSuggestions()
    }

    private fun showLanguagePopup(anchor: View) {
        popup?.dismiss()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setBackgroundColor(colorsFor(settings.theme).suggestionBg)
        }
        settings.enabledLanguages.forEach { language ->
            column.addView(pill(language.label).also { button ->
                button.setOnClickListener {
                    store.update { it.copy(language = language) }
                    settings = gatedSettings()
                    popup?.dismiss()
                    reloadKeyboard()
                    refreshSuggestions()
                }
            })
        }
        val window = PopupWindow(column, dp(180), LinearLayout.LayoutParams.WRAP_CONTENT, true)
        window.isOutsideTouchable = true
        window.elevation = dp(6).toFloat()
        popup = window
        window.showAsDropDown(anchor)
    }

    private fun showThemePicker(anchor: View) {
        popup?.dismiss()
        themeDialog?.dismiss()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#12151C"))
            }
        }
        column.addView(TextView(this).apply {
            text = getString(gh.otumfour.o24.R.string.settings_theme)
            setTextColor(Color.parseColor("#F4F6FB"))
            textSize = 16f
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val photosFirst = listOf(
            ThemeId.OTUMFUO,
            ThemeId.GOLD_REGALIA,
            ThemeId.YAA_PHOTO,
            ThemeId.ANOKYE_PHOTO,
            ThemeId.NIGHT,
            ThemeId.DAY,
        )
        val rest = ThemeId.entries.filter { it !in photosFirst }
        (photosFirst + rest).forEach { theme -> row.addView(themeCard(theme)) }
        column.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        })
        column.addView(Button(this).apply {
            text = getString(gh.otumfour.o24.R.string.theme_picker_settings)
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.parseColor("#12151C"))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#F0C94A"))
            }
            setOnClickListener {
                themeDialog?.dismiss()
                openSettings()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(column)
        val token = window?.window?.decorView?.windowToken
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            if (token != null) {
                setType(WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG)
                attributes = attributes.apply { this.token = token }
            }
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        themeDialog = dialog
        dialog.show()
    }

    private fun themeCard(theme: ThemeId): View {
        val selected = settings.theme == theme
        val colors = colorsFor(theme)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1A1F2A"))
                setStroke(dp(if (selected) 2 else 1), if (selected) Color.parseColor("#F0C94A") else Color.argb(36, 255, 255, 255))
            }
        }
        val thumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val photo = colors.photoAsset
            if (photo != null) setImageBitmap(PhotoBackdrop.bitmap(this@O24InputMethodService, photo))
            else setBackgroundColor(colors.keyboardBg)
        }
        card.addView(thumb, LinearLayout.LayoutParams(dp(108), dp(72)))
        card.addView(TextView(this).apply {
            text = getString(theme.titleRes)
            setTextColor(Color.parseColor("#F4F6FB"))
            textSize = 12f
            maxLines = 2
            setPadding(dp(2), dp(4), dp(2), 0)
        }, LinearLayout.LayoutParams(dp(108), LinearLayout.LayoutParams.WRAP_CONTENT))
        if (!canUseTheme(theme)) {
            card.alpha = 0.92f
            card.addView(TextView(this).apply {
                text = "Plus"
                setTextColor(Color.parseColor("#F0C94A"))
                textSize = 11f
                setPadding(dp(2), dp(2), dp(2), 0)
            })
        }
        card.setOnClickListener {
            if (!canUseTheme(theme)) {
                themeDialog?.dismiss()
                popup?.dismiss()
                openPlus()
                return@setOnClickListener
            }
            store.update { it.copy(theme = theme) }
            settings = gatedSettings()
            themeDialog?.dismiss()
            popup?.dismiss()
            reloadKeyboard()
        }
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        params.marginEnd = dp(8)
        card.layoutParams = params
        return card
    }

    private fun openSettings(page: Int = 0) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN, true)
            putExtra(MainActivity.EXTRA_PAGE, page)
        }
        launchExternal(intent)
    }

    private fun launchExternal(intent: Intent) {
        val flagged = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val options = ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode =
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
                val pending = PendingIntent.getActivity(
                    this,
                    flagged.hashCode(),
                    flagged,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                pending.send(this, 0, null, null, null, null, options.toBundle())
            } else {
                startActivity(flagged)
            }
        } catch (error: Throwable) {
            Log.e(TAG, "Could not open from the keyboard", error)
            runCatching { startActivity(flagged) }
                .onFailure { Log.e(TAG, "External launch fallback failed", it) }
        }
    }

    private fun showStatus(message: String) {
        val view = statusView ?: return
        view.text = message
        view.visibility = if (message.isBlank()) View.GONE else View.VISIBLE
    }

    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        return WordSpan.ending(before)
    }

    private fun lexicon(language: KeyboardLanguage): Lexicon = lexicons.getOrPut(language.code) {
        val text = assets.open("dictionaries/${language.asset}").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val extra = if (language == KeyboardLanguage.ENGLISH) {
            runCatching {
                assets.open("dictionaries/en-freq.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("")
        } else {
            ""
        }
        Lexicon.parse(text + "\n" + extra)
    }

    private fun pill(text: String): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(12), dp(6), dp(12), dp(6))
        val colors = colorsFor(settings.theme)
        stylePill(this, colors.pillFill, colors.pillText, glow = false)
    }

    private fun stylePill(button: Button, fill: Int, text: Int, glow: Boolean) {
        button.setTextColor(text)
        button.backgroundTintList = null
        button.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(fill)
            if (glow) {
                setStroke(dp(2), colorsFor(settings.theme).micGlow)
            }
        }
        if (glow) button.setShadowLayer(dp(8).toFloat(), 0f, 0f, colorsFor(settings.theme).micGlow)
    }

    private fun enterLabel(info: EditorInfo?): String {
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: return "Enter"
        return when (action) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "Enter"
        }
    }

    private fun wantsCaps(info: EditorInfo?): Boolean {
        if (!settings.autoCapitalise) return false
        val ic = currentInputConnection ?: return false
        val type = info?.inputType ?: return false
        return ic.getCursorCapsMode(type) != 0
    }

    private fun isPassword(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        val noSuggestions = (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
        val variationIsPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
        return noSuggestions || variationIsPassword
    }

    private fun isNumber(info: EditorInfo?): Boolean {
        val klass = info?.inputType?.and(InputType.TYPE_MASK_CLASS) ?: return false
        return klass == InputType.TYPE_CLASS_NUMBER || klass == InputType.TYPE_CLASS_PHONE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    )

    private fun marginStart() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { marginStart = dp(6) }

    private data class EditTarget(val selected: Boolean, val before: Int, val after: Int, val text: String)
    private data class Undo(val original: String, val replacement: String)

    private companion object {
        const val TAG = "O24IME"
        const val AKAN_DEBOUNCE_MS = 300L
        const val EMOJI_PREFS = "o24_emoji"
        const val EMOJI_KEY = "recent"
        const val VOICE_PREFS = "o24_voice"
        const val VOICE_KEY = "pending"
    }
}
