package gh.otumfour.o24.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import gh.otumfour.o24.BuildConfig
import gh.otumfour.o24.CrashReport
import gh.otumfour.o24.R
import gh.otumfour.o24.data.KeyHeight
import gh.otumfour.o24.data.LearnedWords
import gh.otumfour.o24.data.LetterSize
import gh.otumfour.o24.data.PhrasesStore
import gh.otumfour.o24.data.SettingsStore
import gh.otumfour.o24.ime.O24InputMethodService
import gh.otumfour.o24.lang.KeyboardLanguage
import gh.otumfour.o24.theme.BackgroundStrength
import gh.otumfour.o24.theme.ThemeId

/** Home and settings slides. Wide screens use a two-pane layout. */
class MainActivity : AppCompatActivity() {
    private lateinit var store: SettingsStore
    private var pager: ViewPager2? = null
    private var dots: PageDotsView? = null
    private var stepLabel: TextView? = null
    private var swipeHint: TextView? = null
    private var nextButton: android.widget.Button? = null
    private var backButton: android.widget.Button? = null
    private var section = 0
    private val navRows = ArrayList<TextView>()
    private var homeScroll: ScrollView? = null
    private val insetColumns = ArrayList<LinearLayout>()
    private var themeCarousel: ThemeCarouselView? = null
    private var chromeFooter: View? = null
    private var developerBox: View? = null
    private var detail: FrameLayout? = null
    private var freezeAdvance = false
    private var versionTaps = 0
    private var waitingForEnable = false
    private var waitingForDefault = false
    private var imeStatusSlot: LinearLayout? = null
    private val serviceClass = O24InputMethodService::class.java.name

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        prepareEdgeToEdge()
        store = SettingsStore(this)
        if (SetupDone.shouldClose(store.closeWhenActive(), imeReadiness())) {
            store.setCloseWhenActive(false)
            finishAndRemoveTask()
            return
        }
        if (SetupDone.launchDestination(store.isOnboarded(), runAgain = false) == LaunchDestination.ONBOARDING &&
            shouldLeaveForOnboarding(intent)
        ) {
            startActivity(
                Intent(this, OnboardingActivity::class.java)
                    .putExtra(OnboardingActivity.EXTRA_PAGE, store.onboardingPage()),
            )
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        val start = savedInstanceState?.getInt(STATE_PAGE)
            ?: intent.getIntExtra(EXTRA_PAGE, 0)
        installUi(start.coerceIn(0, PAGE_COUNT - 1))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!::store.isInitialized) return
        if (SetupDone.shouldClose(store.closeWhenActive(), imeReadiness())) {
            store.setCloseWhenActive(false)
            finishAndRemoveTask()
            return
        }
        if (store.isOnboarded()) {
            val page = if (intent.hasExtra(EXTRA_PAGE)) intent.getIntExtra(EXTRA_PAGE, 0) else SettingsPages.HOME
            installUi(page.coerceIn(0, PAGE_COUNT - 1))
            return
        }
        if (shouldLeaveForOnboarding(intent)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        installUi(intent.getIntExtra(EXTRA_PAGE, 0).coerceIn(0, PAGE_COUNT - 1))
    }

    private fun shouldLeaveForOnboarding(source: Intent): Boolean {
        val fromKeyboard = source.getBooleanExtra(EXTRA_OPEN, false)
        val afterSlides = source.getBooleanExtra(EXTRA_AFTER_ONBOARDING, false)
        return !OnboardingRouter.showSettingsFromKeyboard(store.isOnboarded(), fromKeyboard) && !afterSlides
    }

    override fun onResume() {
        super.onResume()
        if (!::store.isInitialized) return
        runCatching { gh.otumfour.o24.billing.PlusBilling.refreshQuietly(this, everyMs = 30 * 60_000L) }
        themeCarousel?.refreshPlus()
        bindAiAllowance()
        continueImeSetup()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::store.isInitialized) continueImeSetup()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PAGE, currentSection())
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFinishing || !::store.isInitialized) return
        freezeAdvance = true
        installUi(currentSection())
        freezeAdvance = false
    }

    private fun installUi(page: Int) {
        section = page
        imeStatusSlot = null
        val shell = if (widthClass() == WidthClass.EXPANDED) twoPane(page) else slideShell(page)
        setContentView(shell)
        shell.applySystemBarInsets()
    }

    private fun slideShell(page: Int): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = true
            clipToPadding = true
            setBackgroundColor(o24Color(O24Color.BG))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(o24Color(O24Color.BG))
            val bar = dp(8)
            setPadding(bar, bar, bar, bar)
        }
        top.addView(slideBackButton(this) { goBack() })
        stepLabel = TextView(this).apply {
            setTextColor(o24Color(O24Color.GOLD))
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(stepLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(top)
        root.addView(goldHairline(this))
        val pages = ViewPager2(this)
        pages.adapter = PageAdapter()
        pages.offscreenPageLimit = 1
        pages.clipChildren = true
        pages.clipToPadding = true
        pages.setBackgroundColor(o24Color(O24Color.BG))
        val pagerHost = FrameLayout(this).apply {
            clipChildren = true
            clipToPadding = true
            addView(pages, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        root.addView(pagerHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(o24Color(O24Color.BG))
        }
        swipeHint = mutedText(this, getString(R.string.swipe_hint)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(2))
        }
        footer.addView(swipeHint)
        dots = PageDotsView(this).apply { count = PAGE_COUNT }
        footer.addView(dots)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val pad = dp(16)
            setPadding(pad, dp(6), pad, dp(16))
        }
        backButton = outlinePill(this, getString(R.string.slide_back)) { goBack() }.also {
            it.contentDescription = getString(R.string.slide_back)
            row.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        }
        nextButton = goldPill(this, getString(R.string.slide_next)) { advance() }.also {
            it.contentDescription = getString(R.string.slide_next)
            row.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        footer.addView(row)
        root.addView(footer)
        chromeFooter = footer
        footer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyFooterInset() }
        pager = pages
        pages.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (!freezeAdvance) section = position
                bindChrome(position)
            }
        })
        top.bringToFront()
        pages.post {
            (pages.getChildAt(0) as? RecyclerView)?.apply {
                setBackgroundColor(o24Color(O24Color.BG))
                clipChildren = true
                clipToPadding = true
            }
            pages.setCurrentItem(page, false)
            bindChrome(page)
        }
        return root
    }

    private fun twoPane(page: Int): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(o24Color(O24Color.BG))
        }
        navRows.clear()
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(16))
            addView(titleText(this@MainActivity, getString(R.string.brand_name)).apply { textSize = 22f })
            addView(mutedText(this@MainActivity, getString(R.string.brand_line)))
        }
        PAGE_TITLES.forEachIndexed { index, title ->
            val row = navRow(getString(title)) { showDetail(index) }
            navRows.add(row)
            nav.addView(row)
        }
        root.addView(ScrollView(this).apply {
            addView(nav)
            setBackgroundColor(o24Color(O24Color.BG))
        }, LinearLayout.LayoutParams(dp(280), LinearLayout.LayoutParams.MATCH_PARENT))
        val right = PatternFrame(this)
        detail = FrameLayout(this)
        right.addView(CenterFrame(this).apply {
            addView(detail, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        showDetail(page)
        return root
    }

    private fun showDetail(index: Int) {
        section = index
        selectNav(index)
        val host = detail ?: return
        host.removeAllViews()
        val page = pageAt(index)
        host.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun selectNav(index: Int) {
        navRows.forEachIndexed { rowIndex, row ->
            val on = rowIndex == index
            row.setTextColor(if (on) o24Color(O24Color.INK) else o24Color(O24Color.CREAM))
            row.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (on) o24Color(O24Color.GOLD) else Color.TRANSPARENT)
            }
        }
    }

    private fun navRow(label: String, onClick: () -> Unit): TextView {
        val row = TextView(this).apply {
            text = label
            textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnClickListener { onClick() }
        }
        return row.also {
            it.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
    }

    private fun bindChrome(position: Int) {
        dots?.selected = position
        stepLabel?.text = getString(R.string.step_of, position + 1, PAGE_COUNT) + "  ·  " + getString(PAGE_TITLES[position])
        swipeHint?.visibility = if (position == 0) View.VISIBLE else View.GONE
        backButton?.visibility = if (position == 0) View.GONE else View.VISIBLE
        val last = position == PAGE_COUNT - 1
        nextButton?.text = getString(if (last) R.string.slide_done else R.string.slide_next)
        nextButton?.contentDescription = nextButton?.text
    }

    private fun currentSection(): Int = pager?.currentItem ?: section

    private fun goBack() {
        val pages = pager
        if (pages != null && pages.currentItem > 0) pages.currentItem = pages.currentItem - 1
        else if (pages == null && section > 0) showDetail(0)
        else finish()
    }

    private fun advance() {
        val pages = pager ?: return
        when (SetupDone.onPrimary(pages.currentItem, PAGE_COUNT, imeReadiness())) {
            DoneStep.ADVANCE -> pages.currentItem = pages.currentItem + 1
            DoneStep.OPEN_INPUT_SETTINGS -> leaveForIme(showPicker = false)
            DoneStep.SHOW_IME_PICKER -> leaveForIme(showPicker = true)
            DoneStep.CLOSE -> closeAfterDone()
        }
    }

    /** Writes onboarding_complete before this activity can be recreated. */
    private fun leaveForIme(showPicker: Boolean) {
        store.setOnboarded()
        store.setCloseWhenActive(true)
        waitingForEnable = !showPicker
        waitingForDefault = showPicker
        if (showPicker) showImePicker() else openInputSettings()
    }

    private fun closeAfterDone() {
        waitingForEnable = false
        waitingForDefault = false
        store.setOnboarded()
        store.setCloseWhenActive(false)
        finishAndRemoveTask()
    }

    private fun continueImeSetup() {
        if (!store.closeWhenActive()) {
            bindImeStatus()
            return
        }
        val state = imeReadiness()
        if (SetupDone.shouldClose(true, state)) {
            closeAfterDone()
            return
        }
        if (state == ImeReadiness.NOT_DEFAULT && !waitingForDefault) {
            waitingForEnable = false
            waitingForDefault = true
            showImePicker()
        }
        bindImeStatus()
    }

    private fun runSetupAgain() {
        store.clearOnboarded()
        startActivity(
            Intent(this, OnboardingActivity::class.java)
                .putExtra(OnboardingActivity.EXTRA_PAGE, 0)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    private fun imeReadiness(): ImeReadiness {
        val enabledList = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
        }.getOrNull()
        val current = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull()
        return SetupDone.readiness(
            ImeMatch.listContains(enabledList, packageName, serviceClass),
            ImeMatch.isOurs(current, packageName, serviceClass),
        )
    }

    private fun openInputSettings() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(flags))
        }.isSuccess
        if (!opened) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(flags)) }
        }
    }

    private fun showImePicker() {
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        if (!hasWindowFocus()) {
            window.decorView.post { if (hasWindowFocus()) runCatching { imm.showInputMethodPicker() } }
            return
        }
        runCatching { imm.showInputMethodPicker() }
    }

    private fun openSection(index: Int) {
        val pages = pager
        val target = SettingsPages.clamp(index)
        if (pages != null) {
            val smooth = SettingsPages.useSmoothScroll(pages.currentItem, target)
            pages.setCurrentItem(target, smooth)
        } else {
            showDetail(target)
        }
    }

    private fun pageAt(index: Int): View = when (index) {
        0 -> homePage()
        1 -> themePage()
        2 -> languagesPage()
        3 -> typingPage()
        4 -> aiPage()
        5 -> learnedPage()
        else -> aboutPage()
    }

    private fun homePage(): View = scrollPage(insetForFooter = true) {
        addView(homeHero())
        addView(mutedText(this@MainActivity, getString(R.string.home_intro)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(4))
        })
        imeStatusSlot = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        addView(imeStatusSlot)
        bindImeStatus()
        val cards = listOf(
            Triple(R.string.settings_theme, R.string.home_theme_blurb, 1),
            Triple(R.string.settings_languages, R.string.home_languages_blurb, 2),
            Triple(R.string.settings_typing, R.string.home_typing_blurb, 3),
            Triple(R.string.settings_ai, R.string.home_ai_blurb, 4),
            Triple(R.string.settings_learned, R.string.home_learned_blurb, 5),
            Triple(R.string.settings_about, R.string.home_about_blurb, 6),
            Triple(R.string.plus_title, R.string.plus_home_blurb, PLUS_CARD),
        )
        val columns = HomeLayout.cardColumns(resources.configuration.screenWidthDp)
        cards.chunked(columns).forEach { pair ->
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (title, blurb, index) ->
                row.addView(homeCard(getString(title), getString(blurb)) { if (index == PLUS_CARD) openPlus() else openSection(index) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                    marginStart = dp(6)
                    topMargin = dp(8)
                })
            }
            if (pair.size < columns) {
                repeat(columns - pair.size) {
                    row.addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 0, 1f))
                }
            }
            addView(row)
        }
        addView(outlinePill(this@MainActivity, getString(R.string.run_setup_again)) { runSetupAgain() }.apply {
            contentDescription = getString(R.string.run_setup_again)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
            marginStart = dp(6)
            marginEnd = dp(6)
        })
        addView(mutedText(this@MainActivity, getString(R.string.run_setup_again_help)).apply {
            setPadding(dp(8), dp(6), dp(8), dp(12))
        })
    }

    private fun homeHero(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
        }
        box.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_splash_logo)
            adjustViewBounds = true
            contentDescription = getString(R.string.brand_name)
        }, LinearLayout.LayoutParams(dp(132), dp(132)))
        box.addView(titleText(this, getString(R.string.brand_name)).apply {
            setPadding(0, dp(8), 0, 0)
        })
        box.addView(TextView(this).apply {
            text = "024"
            setTextColor(o24Color(O24Color.CREAM))
            textSize = 14f
            letterSpacing = 0.42f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        })
        return box
    }

    private fun homeCard(title: String, blurb: String, onClick: () -> Unit): View {
        val card = o24Card(this) {
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(o24Color(O24Color.GOLD_SOFT))
                textSize = 16f
                typeface = Typeface.create("serif", Typeface.BOLD)
            })
            addView(mutedText(this@MainActivity, blurb).apply { setPadding(0, dp(4), 0, 0) })
        }
        card.setOnClickListener { onClick() }
        card.minimumHeight = dp(108)
        return card
    }

    private fun themePage(): View = fillPage(ThemeCarouselView(this).apply {
        themeCarousel = this
        onReadHistory = { showThemeHistory(it) }
        val requested = intent.getIntExtra(EXTRA_THEME, -1)
        if (requested >= 0) post { showTheme(requested) }
    })

    private fun languagesPage(): View = scrollPage {
        addView(sectionLabel(this@MainActivity, getString(R.string.default_language)))
        addView(mutedText(this@MainActivity, getString(R.string.default_language_help)))
        val chips = ChipFlow(this@MainActivity)
        addView(chips)
        fun refreshChips() {
            chips.removeAllViews()
            val settings = store.get()
            settings.enabledLanguages.forEach { language ->
                val selected = language == settings.language
                val chip = TextView(this@MainActivity).apply {
                    text = language.label
                    textSize = 14f
                    setTextColor(if (selected) o24Color(O24Color.INK) else o24Color(O24Color.GOLD))
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(20).toFloat()
                        if (selected) setColor(o24Color(O24Color.GOLD)) else {
                            setColor(Color.TRANSPARENT)
                            setStroke(dp(1), o24Color(O24Color.GOLD))
                        }
                    }
                    setOnClickListener {
                        store.update { it.copy(language = language) }
                        refreshChips()
                    }
                }
                chips.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                    topMargin = dp(8)
                })
            }
        }
        refreshChips()
        addView(sectionLabel(this@MainActivity, getString(R.string.languages_on_keyboard)))
        KeyboardLanguage.entries.forEach { language ->
            addView(languageCard(language) { refreshChips() })
        }
    }

    private fun languageCard(language: KeyboardLanguage, onChanged: () -> Unit): View {
        val settings = store.get()
        val enabled = language in settings.enabledLanguages
        val letters = language.extraLetters(false).joinToString(" ").ifBlank { "A–Z" }
        val card = o24Card(this) {
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val names = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            names.addView(TextView(this@MainActivity).apply {
                text = language.label
                setTextColor(o24Color(O24Color.CREAM))
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
            })
            names.addView(mutedText(this@MainActivity, language.nativeName + "   ·   " + letters))
            row.addView(names, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(this@MainActivity).apply {
                text = if (enabled) "✓" else ""
                setTextColor(o24Color(O24Color.GOLD))
                textSize = 20f
            })
            addView(row)
        }
        card.setOnClickListener {
            val current = store.get()
            val set = current.enabledLanguages.toMutableSet()
            if (language in set) {
                if (set.size == 1) return@setOnClickListener
                set.remove(language)
            } else {
                set.add(language)
            }
            val nextLanguage = if (current.language in set) current.language else set.first()
            store.update { it.copy(enabledLanguages = KeyboardLanguage.entries.filter { lang -> lang in set }, language = nextLanguage) }
            onChanged()
            (card.parent as? LinearLayout)?.let { parent ->
                val index = parent.indexOfChild(card)
                parent.removeView(card)
                parent.addView(languageCard(language, onChanged), index)
            }
        }
        marginBelow(card, 8)
        return card
    }

    private fun bindImeStatus() {
        val slot = imeStatusSlot ?: return
        if (!::store.isInitialized) return
        slot.removeAllViews()
        val card = when (imeReadiness()) {
            ImeReadiness.NOT_ENABLED -> statusCard(
                getString(R.string.ime_enable_title),
                getString(R.string.ime_enable_body),
                getString(R.string.ime_enable_action),
            ) {
                waitingForEnable = true
                openInputSettings()
            }
            ImeReadiness.NOT_DEFAULT -> statusCard(
                getString(R.string.ime_default_title),
                getString(R.string.ime_default_body),
                getString(R.string.ime_default_action),
            ) {
                waitingForDefault = true
                showImePicker()
            }
            ImeReadiness.READY -> statusCard(
                getString(R.string.ime_ready_title),
                getString(R.string.ime_ready_body),
                null,
                null,
            )
        }
        marginBelow(card, 8)
        slot.addView(card)
    }

    private fun statusCard(title: String, body: String, action: String?, onClick: (() -> Unit)?): View {
        val card = o24Card(this) {
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(o24Color(O24Color.GOLD))
                textSize = 18f
                typeface = Typeface.create("serif", Typeface.BOLD)
            })
            addView(bodyText(this@MainActivity, body).apply { setPadding(0, dp(6), 0, 0) })
            if (action != null && onClick != null) {
                addView(goldPill(this@MainActivity, action, onClick), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) })
            }
        }
        return card
    }

    private fun typingPage(): View = scrollPage {
        addView(sectionLabel(this@MainActivity, getString(R.string.settings_typing)))
        addView(phrasesCard())
        val settings = store.get()
        addView(choiceCard(
            getString(R.string.typing_key_height),
            getString(R.string.typing_key_height_help),
            listOf(
                KeyHeight.SMALL.storage to getString(R.string.key_height_small),
                KeyHeight.NORMAL.storage to getString(R.string.key_height_normal),
                KeyHeight.LARGE.storage to getString(R.string.key_height_large),
                KeyHeight.EXTRA_LARGE.storage to getString(R.string.key_height_extra),
            ),
            settings.keyHeight.storage,
        ) { value ->
            store.update { it.copy(keyHeight = KeyHeight.fromStorage(value)) }
        })
        addView(choiceCard(
            getString(R.string.typing_letter_size),
            getString(R.string.typing_letter_size_help),
            listOf(
                LetterSize.NORMAL.storage to getString(R.string.letter_size_normal),
                LetterSize.LARGE.storage to getString(R.string.letter_size_large),
                LetterSize.EXTRA_LARGE.storage to getString(R.string.letter_size_extra),
            ),
            settings.letterSize.storage,
        ) { value ->
            store.update { it.copy(letterSize = LetterSize.fromStorage(value)) }
        })
        addView(choiceCard(
            getString(R.string.typing_background),
            getString(R.string.typing_background_help),
            listOf(
                BackgroundStrength.OFF.storage to getString(R.string.background_off),
                BackgroundStrength.SOFT.storage to getString(R.string.background_soft),
                BackgroundStrength.FULL.storage to getString(R.string.background_full),
            ),
            settings.backgroundStrength.storage,
        ) { value ->
            store.update { it.copy(backgroundStrength = BackgroundStrength.fromStorage(value)) }
        })
        addView(toggleCard(getString(R.string.typing_preview), getString(R.string.typing_preview_help), settings.keyPreview) { checked ->
            store.update { it.copy(keyPreview = checked) }
        })
        addView(toggleCard(getString(R.string.typing_autocorrect), getString(R.string.typing_autocorrect_help), store.get().autocorrect) { checked ->
            store.update { it.copy(autocorrect = checked) }
        })
        addView(toggleCard(getString(R.string.typing_swipe), getString(R.string.typing_swipe_help), store.get().swipeTyping) { checked ->
            store.update { it.copy(swipeTyping = checked) }
        })
        if (gh.otumfour.o24.BuildConfig.DEBUG) {
            addView(toggleCard(getString(R.string.typing_glide_trace), getString(R.string.typing_glide_trace_help), store.get().glideTrace) { checked ->
                store.update { it.copy(glideTrace = checked) }
            })
        }
        addView(toggleCard(getString(R.string.typing_caps), getString(R.string.typing_caps_help), store.get().autoCapitalise) { checked ->
            store.update { it.copy(autoCapitalise = checked) }
        })
        addView(toggleCard(getString(R.string.typing_haptic), getString(R.string.typing_haptic_help), store.get().haptic) { checked ->
            store.update { it.copy(haptic = checked) }
        })
        addView(toggleCard(getString(R.string.typing_sound), getString(R.string.typing_sound_help), store.get().keySound) { checked ->
            store.update { it.copy(keySound = checked) }
        })
        addView(homeCard(getString(R.string.settings_learned), getString(R.string.home_learned_blurb)) { openSection(5) })
    }

    private fun phrasesCard(): View {
        val phrases = PhrasesStore(this)
        val field = android.widget.EditText(this).apply {
            hint = getString(R.string.phrases_hint)
            setTextColor(o24Color(O24Color.CREAM))
            setHintTextColor(o24Color(O24Color.MUTED))
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var editing = -1
        var paint: () -> Unit = {}
        val save = goldAction(getString(R.string.phrases_add)) {
            val text = field.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                val current = phrases.all().toMutableList()
                if (editing in current.indices) current[editing] = text else current.add(text)
                editing = -1
                phrases.save(current)
                field.setText("")
                paint()
            }
        }
        paint = {
            list.removeAllViews()
            val current = phrases.all().toMutableList()
            if (editing !in current.indices) editing = -1
            save.text = if (editing >= 0) "Save" else getString(R.string.phrases_add)
            current.forEachIndexed { index, phrase ->
                val line = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                line.addView(bodyText(this@MainActivity, phrase), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                line.addView(outlineAction("Edit") {
                    editing = index
                    field.setText(phrase)
                    field.setSelection(phrase.length)
                    paint()
                })
                line.addView(outlineAction("Up") {
                    if (index > 0) {
                        val item = current.removeAt(index)
                        current.add(index - 1, item)
                        editing = when (editing) {
                            index -> index - 1
                            index - 1 -> index
                            else -> editing
                        }
                        phrases.save(current)
                        paint()
                    }
                })
                line.addView(outlineAction("Down") {
                    if (index < current.lastIndex) {
                        val item = current.removeAt(index)
                        current.add(index + 1, item)
                        editing = when (editing) {
                            index -> index + 1
                            index + 1 -> index
                            else -> editing
                        }
                        phrases.save(current)
                        paint()
                    }
                })
                line.addView(outlineAction("Remove") {
                    current.removeAt(index)
                    editing = when {
                        editing == index -> -1
                        editing > index -> editing - 1
                        else -> editing
                    }
                    if (editing < 0) field.setText("")
                    phrases.save(current)
                    paint()
                })
                list.addView(line)
            }
        }
        paint()
        return o24Card(this) {
            addView(sectionLabel(this@MainActivity, getString(R.string.phrases_title)))
            addView(mutedText(this@MainActivity, getString(R.string.phrases_help)))
            addView(field)
            addView(save)
            addView(list)
        }
    }

    private fun outlineAction(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(o24Color(O24Color.GOLD))
        textSize = 13f
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setOnClickListener { onClick() }
    }

    private fun goldAction(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(o24Color(O24Color.INK))
        textSize = 15f
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(o24Color(O24Color.GOLD))
        }
        setOnClickListener { onClick() }
    }

    private fun choiceCard(
        title: String,
        help: String,
        options: List<Pair<String, String>>,
        selected: String,
        onPick: (String) -> Unit,
    ): View {
        val row = ChipFlow(this)
        fun paint(chip: TextView, on: Boolean) {
            chip.setTextColor(if (on) o24Color(O24Color.INK) else o24Color(O24Color.GOLD))
            chip.background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                if (on) setColor(o24Color(O24Color.GOLD)) else {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1), o24Color(O24Color.GOLD))
                }
            }
        }
        options.forEach { (value, label) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 14f
                tag = value
                setPadding(dp(12), dp(8), dp(12), dp(8))
                paint(this, value == selected)
                setOnClickListener {
                    onPick(value)
                    for (index in 0 until row.childCount) {
                        val child = row.getChildAt(index) as? TextView ?: continue
                        paint(child, child.tag == value)
                    }
                }
            }
            row.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = dp(8) })
        }
        val card = o24Card(this) {
            addView(TextView(this@MainActivity).apply {
                this.text = title
                setTextColor(o24Color(O24Color.CREAM))
                textSize = 16f
            })
            addView(mutedText(this@MainActivity, help))
            addView(row.apply { setPadding(0, dp(8), 0, 0) })
        }
        marginBelow(card, 8)
        return card
    }

    private fun toggleCard(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val card = o24Card(this) {
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val text = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            text.addView(TextView(this@MainActivity).apply {
                this.text = title
                setTextColor(o24Color(O24Color.CREAM))
                textSize = 16f
            })
            text.addView(mutedText(this@MainActivity, help))
            row.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Switch(this@MainActivity).apply {
                isChecked = checked
                switchTint(this)
                setOnCheckedChangeListener { _, value -> onChange(value) }
            })
            addView(row)
        }
        marginBelow(card, 8)
        return card
    }

    private fun aiPage(): View = scrollPage {
        addView(sectionLabel(this@MainActivity, getString(R.string.settings_ai)))
        val settings = store.get()
        addView(toggleCard(getString(R.string.ai_toggle), getString(R.string.ai_friendly), settings.aiEnabled) { checked ->
            store.update { it.copy(aiEnabled = checked) }
        })
        aiAllowanceSlot = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        addView(aiAllowanceSlot)
        bindAiAllowance()
        addView(exampleCard(getString(R.string.ai_example_formal_title), getString(R.string.ai_example_formal_body)))
        addView(exampleCard(getString(R.string.ai_example_short_title), getString(R.string.ai_example_short_body)))
        addView(exampleCard(getString(R.string.ai_example_twi_title), getString(R.string.ai_example_twi_body)))
        addView(sectionLabel(this@MainActivity, getString(R.string.akan_title)))
        addView(toggleCard(getString(R.string.akan_fix_toggle), getString(R.string.akan_fix_help), settings.akanFix) { checked ->
            store.update { it.copy(akanFix = checked) }
        })
        addView(akanCard())
        developerBox = developerCard()
        addView(developerBox)
        developerBox?.visibility = if (store.isDeveloper()) View.VISIBLE else View.GONE
    }

    private var aiAllowanceSlot: LinearLayout? = null

    private fun openPlus() = startActivity(Intent(this, PlusActivity::class.java))

    /** Free AI turns left today, with the way to Plus. Plus members see that it's on. */
    private fun bindAiAllowance() {
        val slot = aiAllowanceSlot ?: return
        slot.removeAllViews()
        val plus = gh.otumfour.o24.billing.PlusStore(this)
        val active = plus.isPlus()
        val text = if (active) getString(R.string.plus_status_active)
        else getString(R.string.plus_status_free, plus.freeUsesLeft(), gh.otumfour.o24.billing.PlusCatalog.FREE_AI_PER_DAY)
        val card = o24Card(this) {
            addView(TextView(this@MainActivity).apply {
                this.text = getString(R.string.plus_ai_card_title)
                setTextColor(o24Color(O24Color.GOLD))
                textSize = 15f
                typeface = Typeface.create("serif", Typeface.BOLD)
            })
            addView(bodyText(this@MainActivity, text).apply { setPadding(0, dp(4), 0, dp(8)) })
            if (!active) addView(goldAction(getString(R.string.plus_title)) { openPlus() })
        }
        marginBelow(card, 8)
        slot.addView(card)
    }

    private fun exampleCard(title: String, body: String): View {
        val card = o24Card(this) {
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(o24Color(O24Color.GOLD))
                textSize = 15f
                typeface = Typeface.create("serif", Typeface.BOLD)
            })
            addView(bodyText(this@MainActivity, body).apply { setPadding(0, dp(4), 0, 0) })
        }
        marginBelow(card, 8)
        return card
    }

    /** Akan API address, optional key, and the default Twi dialect. Nothing here is built into the app. */
    private fun akanCard(): View {
        val settings = store.get()
        val url = field(settings.akanUrl).apply {
            hint = gh.otumfour.o24.BuildConfig.AKAN_API_URL.ifBlank { "https://…" }
            inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_VARIATION_URI
            tag = "akan-url"
        }
        val key = field(settings.akanKey, password = true).apply {
            hint = getString(R.string.akan_key_hint)
            tag = "akan-key"
        }
        val watch = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                store.update { it.copy(akanUrl = url.text.toString().trim(), akanKey = key.text.toString().trim()) }
            }
        }
        listOf(url, key).forEach { it.addTextChangedListener(watch) }
        val dialects = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun fillDialects() {
            dialects.removeAllViews()
            val chosen = store.get().akanDialect
            gh.otumfour.o24.ai.AkanClient.DIALECTS.forEach { dialect ->
                val label = gh.otumfour.o24.ai.AkanClient.dialectLabel(dialect)
                dialects.addView(TextView(this).apply {
                    text = if (dialect == chosen) "$label ✓" else label
                    setTextColor(o24Color(if (dialect == chosen) O24Color.GOLD else O24Color.CREAM))
                    textSize = 15f
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setOnClickListener {
                        store.update { it.copy(akanDialect = dialect) }
                        fillDialects()
                    }
                })
            }
        }
        fillDialects()
        val card = o24Card(this) {
            addView(mutedText(this@MainActivity, getString(R.string.akan_note)))
            addView(sectionLabel(this@MainActivity, getString(R.string.akan_url)))
            addView(url)
            addView(sectionLabel(this@MainActivity, getString(R.string.akan_key)))
            addView(key)
            addView(sectionLabel(this@MainActivity, getString(R.string.akan_dialect)))
            addView(dialects)
        }
        marginBelow(card, 8)
        return card
    }

    private fun developerCard(): View {
        val settings = store.get()
        val endpoint = field(settings.aiEndpoint)
        val model = field(settings.aiModel)
        val key = field(settings.aiKey, password = true)
        val save = {
            store.update {
                it.copy(
                    aiEndpoint = endpoint.text.toString().trim(),
                    aiModel = model.text.toString().trim(),
                    aiKey = key.text.toString().trim(),
                )
            }
        }
        val watch = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = save()
        }
        listOf(endpoint, model, key).forEach { it.addTextChangedListener(watch) }
        return o24Card(this) {
            addView(mutedText(this@MainActivity, getString(R.string.developer_note)))
            addView(sectionLabel(this@MainActivity, getString(R.string.developer_endpoint)))
            addView(endpoint)
            addView(sectionLabel(this@MainActivity, getString(R.string.developer_model)))
            addView(model)
            addView(sectionLabel(this@MainActivity, getString(R.string.developer_key)))
            addView(key)
        }
    }

    private fun learnedPage(): View = scrollPage {
        addView(sectionLabel(this@MainActivity, getString(R.string.settings_learned)))
        val list = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        val query = field("")
        query.hint = getString(R.string.learned_search)
        query.inputType = EditorInfo.TYPE_CLASS_TEXT
        query.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = fillLearned(list, s?.toString().orEmpty())
        })
        addView(query)
        addView(list)
        addView(outlinePill(this@MainActivity, getString(R.string.learned_forget_all)) {
            AlertDialog.Builder(this@MainActivity)
                .setTitle(R.string.learned_forget_title)
                .setMessage(R.string.learned_forget_body)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.learned_forget_all) { _, _ ->
                    LearnedWords(this@MainActivity).clear()
                    fillLearned(list, query.text.toString())
                }
                .show()
        })
        fillLearned(list, "")
    }

    private fun fillLearned(list: LinearLayout, query: String) {
        list.removeAllViews()
        val needle = query.trim().lowercase()
        val entries = LearnedWords(this).entries().filter { needle.isEmpty() || it.word.contains(needle) || it.language.contains(needle) }
        if (entries.isEmpty()) {
            list.addView(EmptyShelfView(this))
            list.addView(bodyText(this, getString(R.string.learned_empty)).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(12))
            })
            return
        }
        entries.forEach { entry ->
            val language = KeyboardLanguage.fromCode(entry.language).label
            val card = o24Card(this) {
                val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
                val text = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                text.addView(TextView(this@MainActivity).apply {
                    this.text = entry.word
                    setTextColor(o24Color(O24Color.CREAM))
                    textSize = 16f
                })
                text.addView(mutedText(this@MainActivity, "$language  ·  ${entry.count}"))
                row.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(outlinePill(this@MainActivity, getString(R.string.learned_delete)) {
                    LearnedWords(this@MainActivity).forget(entry.language, entry.word)
                    fillLearned(list, query)
                })
                addView(row)
            }
            marginBelow(card, 8)
            list.addView(card)
        }
    }

    private fun aboutPage(): View = scrollPage {
        addView(toggleCard(
            getString(R.string.settings_splash),
            getString(R.string.settings_splash_help),
            store.get().splashAnimation,
        ) { checked ->
            store.update { it.copy(splashAnimation = checked) }
        })
        addView(aboutColumn(this@MainActivity) { revealDeveloper() })
    }

    private fun revealDeveloper() {
        versionTaps += 1
        if (versionTaps < 7) return
        versionTaps = 0
        store.setDeveloper(true)
        developerBox?.visibility = View.VISIBLE
        Toast.makeText(this, getString(R.string.developer_on), Toast.LENGTH_SHORT).show()
    }

    private fun applyFooterInset() {
        val inset = chromeFooter?.height ?: return
        if (inset <= 0) return
        for (column in insetColumns) {
            if (column.paddingBottom != inset) {
                column.setPadding(column.paddingLeft, column.paddingTop, column.paddingRight, inset)
            }
        }
        themeCarousel?.setBottomInset(inset)
    }

    private fun scrollPage(insetForFooter: Boolean = false, block: LinearLayout.() -> Unit): View {
        val frame = PatternFrame(this)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        if (insetForFooter) homeScroll = scroll
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
            block()
        }
        insetColumns.add(column)
        column.post { applyFooterInset() }
        val center = CenterFrame(this)
        center.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        scroll.addView(center, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return frame
    }

    private fun fillPage(child: View): View {
        val frame = PatternFrame(this)
        val center = CenterFrame(this)
        center.addView(child, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        frame.addView(center, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return frame
    }

    private fun field(value: String, password: Boolean = false) = EditText(this).apply {
        setText(value)
        setTextColor(o24Color(O24Color.CREAM))
        setHintTextColor(o24Color("#8C7B52"))
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#100E0A"))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), o24Color(O24Color.GOLD))
        }
        if (password) inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_VARIATION_PASSWORD
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageAdapter.Holder>() {
        inner class Holder(val frame: FrameLayout) : RecyclerView.ViewHolder(frame)
        override fun getItemCount(): Int = PAGE_COUNT
        override fun getItemViewType(position: Int): Int = SettingsPages.clamp(position)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val frame = FrameLayout(this@MainActivity)
            frame.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            frame.clipChildren = true
            frame.clipToPadding = true
            return Holder(frame)
        }
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val page = SettingsPages.clamp(position)
            if (holder.frame.tag == page && holder.frame.childCount > 0) return
            holder.frame.removeAllViews()
            val content = pageAt(page)
            content.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            holder.frame.addView(content)
            holder.frame.tag = page
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PLUS_CARD = 100
        const val EXTRA_AFTER_ONBOARDING = "from_onboarding"
        const val EXTRA_PAGE = "page"
        const val EXTRA_OPEN = "open"
        const val EXTRA_THEME = "theme_index"
        private const val STATE_PAGE = "page"
        private const val PAGE_COUNT = SettingsPages.COUNT
        private val PAGE_TITLES = intArrayOf(
            R.string.settings_home,
            R.string.settings_theme,
            R.string.settings_languages,
            R.string.settings_typing,
            R.string.settings_ai,
            R.string.settings_learned,
            R.string.settings_about,
        )
    }
}

fun aboutColumn(activity: AppCompatActivity, onVersion: () -> Unit): LinearLayout {
    val density = activity.resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()
    return LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        addView(o24Card(activity) {
            addView(titleText(activity, activity.getString(R.string.brand_name)).apply { gravity = Gravity.START })
            addView(mutedText(activity, activity.getString(R.string.brand_line)))
            addView(bodyText(activity, activity.getString(R.string.about_body)).apply { setPadding(0, dp(8), 0, 0) })
            val version = mutedText(activity, activity.getString(R.string.about_version, BuildConfig.VERSION_NAME))
            version.setPadding(0, dp(10), 0, 0)
            version.setOnClickListener { onVersion() }
            addView(version)
            CrashReport.read(activity)?.let { report ->
                addView(outlinePill(activity, activity.getString(R.string.crash_share)) {
                    val clipboard = activity.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Otumfour crash", report))
                    Toast.makeText(activity, R.string.crash_copied, Toast.LENGTH_SHORT).show()
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, activity.getString(R.string.crash_share_title))
                        .putExtra(Intent.EXTRA_TEXT, report)
                    activity.startActivity(Intent.createChooser(send, activity.getString(R.string.crash_share)))
                })
            }
        })
        addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        addView(o24Card(activity) {
            addView(sectionLabel(activity, activity.getString(R.string.about_photo)))
            val credit = bodyText(activity, activity.getString(R.string.photo_credit))
            credit.setTextColor(o24Color(O24Color.GOLD))
            credit.paint.isUnderlineText = true
            credit.setOnClickListener {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://commons.wikimedia.org/wiki/File:Ashanti_King_Otumfour_Osei_Tutu_II.jpg",
                )))
            }
            addView(credit)
            addView(mutedText(activity, activity.getString(R.string.history_disclaimer)).apply { setPadding(0, dp(8), 0, 0) })
        })
        addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
        addView(o24Card(activity) {
            addView(bodyText(activity, activity.getString(R.string.ai_about)))
        })
        ThemeId.entries.forEach { theme ->
            addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, dp(10)) })
            addView(o24Card(activity) {
                addView(TextView(activity).apply {
                    text = activity.getString(theme.titleRes)
                    setTextColor(o24Color(O24Color.GOLD_SOFT))
                    textSize = 18f
                    typeface = Typeface.create("serif", Typeface.BOLD)
                })
                addView(bodyText(activity, activity.getString(theme.historyRes)).apply { setPadding(0, dp(6), 0, 0) })
            })
        }
    }
}
