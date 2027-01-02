package com.youssefhossam.dalil

import androidx.annotation.RequiresApi
import java.util.Locale
import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import android.speech.RecognizerIntent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import android.service.quicksettings.TileService
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.view.HapticFeedbackConstants
import android.view.WindowInsets
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The control hub: warm paper, deep ink, one emerald.
 * with Dalil's own App Icon sky-blue, sunlit gold, and coral-amber styling.
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var memory: Memory
    private lateinit var chatGptAuth: ChatGptAuth
    private lateinit var skydiveAuth: SkydiveAuth
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var skyDrawable: DalilSkyDrawable
    private lateinit var heroCloud: RingMarkView
    private lateinit var heroStage: LinearLayout
    private lateinit var readyDot: View
    private lateinit var readyRow: LinearLayout
    private lateinit var readyLabel: TextView
    private lateinit var heroHeadline: TextView
    private lateinit var statusDot: View
    private lateinit var statusBadge: TextView
    private lateinit var settingsToggleBtn: ImageView
    private lateinit var settingsDoneBtn: View
    private lateinit var settingsTitle: TextView
    private lateinit var brandRow: LinearLayout
    private lateinit var cockpitPage: LinearLayout
    private lateinit var settingsPage: LinearLayout
    private lateinit var statusPill: LinearLayout
    private lateinit var themeToggle: ThemeToggleView
    private var themeSwitching = false
    private lateinit var starfield: StarfieldView
    private lateinit var dock: LinearLayout
    private var practiceStarted = false
    private lateinit var setupBanner: LinearLayout
    private lateinit var updateBox: LinearLayout
    private lateinit var cockpitMain: LinearLayout
    private var showKeyEntry = false
    private var pendingRequest: String? = null
    private var showMoreAi = false
    private var checkingKey = false
    private lateinit var faultCardBox: LinearLayout
    private lateinit var pageScroll: ScrollView
    /** Android 13 and later. Older versions call [onBackPressed]. */
    @get:RequiresApi(33)
    private val settingsBackCallback by lazy { OnBackInvokedCallback { setSettingsVisible(false) } }
    private var backCallbackRegistered = false
    private lateinit var shortcutTipBox: LinearLayout
    private lateinit var startButton: Button
    private lateinit var permList: LinearLayout
    private lateinit var appLangBar: LinearLayout
    private lateinit var appLangHint: TextView
    private lateinit var appearanceBar: LinearLayout
    private lateinit var appearanceHint: TextView
    private lateinit var providerChips: LinearLayout
    private lateinit var providerConfig: LinearLayout
    private lateinit var micBar: LinearLayout
    private lateinit var micHint: TextView
    private lateinit var busyBar: LinearLayout
    private lateinit var busyHint: TextView
    private lateinit var langBar: LinearLayout
    private lateinit var langHint: TextView
    private lateinit var pauseBar: LinearLayout
    private lateinit var pauseHint: TextView
    private lateinit var ttsBar: LinearLayout
    private lateinit var ttsExtra: LinearLayout
    private var showingSettings = false

    /** The bottom bar: home, report, settings. The copper bar slides between the pages that live here. */
    private lateinit var navHost: android.widget.FrameLayout
    private lateinit var navRow: LinearLayout
    private lateinit var navIndicator: View
    private val navIcons = ArrayList<ImageView>()
    private val navLabels = ArrayList<TextView>()
    private var navAt = 0
    private var serviceStateLine: TextView? = null
    private var serviceStateHint: TextView? = null
    private var serviceStateFix: View? = null
    private var diagnosticsText: TextView? = null
    private var lastServiceState = ServiceState.Shown.STOPPED
    private lateinit var suggestionRow: LinearLayout
    private lateinit var homeSetup: LinearLayout
    private lateinit var homeModelPill: TextView
    private lateinit var homeMicPill: TextView
    private lateinit var homeModelOptions: LinearLayout
    private lateinit var homeMicOptions: LinearLayout
    private lateinit var homeMicBar: LinearLayout
    private var pendingStartAfterMicGrant = false
    private var micBlocked = false

    private val d get() = resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()

    // The active scheme, pinned from the Appearance setting in attachBaseContext.
    // Every colour below reads it live, so switching Appearance repaints the whole screen coherently.
    /** Set when the owner flips the scheme: the page is rebuilt against it in the same activity. */
    private var forcedDark: Boolean? = null
    private val darkNow: Boolean get() = forcedDark ?: dalilIsDark(this)
    private val bgPage: Int get() = DalilPalette.pageBottom(darkNow)
    private val bgCard: Int get() = DalilPalette.cardFill(darkNow)
    private val bgField: Int get() = DalilPalette.fieldFill(darkNow)
    /** The raised surface: warm white by day, the charcoal card by night. */
    private val cream: Int get() = DalilPalette.cardFill(darkNow)
    private val strokeSubtle: Int get() = DalilPalette.line(darkNow)
    private val textPrimary: Int get() = DalilPalette.textPrimary(darkNow)
    private val textMuted: Int get() = DalilPalette.textSecondary(darkNow)
    private val textHint: Int get() = DalilPalette.textMuted(darkNow)
    private val accentBlue: Int get() = DalilPalette.brand(darkNow)
    private val accentBlueDeep: Int get() = DalilPalette.brandStrong(darkNow)
    // What sits on the action button: black on the white pill by night, white on the black one by day.
    private val onWarm: Int get() = DalilPalette.onAccent(darkNow)

    /** On the page: ink by day, soft white by night. Inside a card: the same rule. */
    private val onMarble: Int get() = DalilPalette.textPrimary(darkNow)
    private val onMarbleSoft: Int get() = withAlphaMode(DalilPalette.textSecondary(darkNow), 0xCC)
    private val accentGreen: Int get() = DalilPalette.accent(darkNow)
    private val accentRed: Int get() = DalilPalette.dangerDeep(darkNow)

    private fun withAlphaMode(color: Int, alpha: Int): Int =
        android.graphics.Color.argb(alpha, android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color))

    override fun attachBaseContext(newBase: Context) {
        val prefs = Prefs(newBase)
        val base = Strings.localizedContext(newBase, prefs.appLanguage)
        super.attachBaseContext(base)
        // The stored scheme has to be pinned here, before anything reads this activity's resources:
        // applyOverrideConfiguration throws once getResources() has been called, and onCreate is far
        // too late. Doing it there is what made a stored light scheme crash on every launch.
        val night = when (prefs.appearanceMode) {
            "light" -> Configuration.UI_MODE_NIGHT_NO
            "dark" -> Configuration.UI_MODE_NIGHT_YES
            else -> -1
        }
        if (night < 0) return
        val local = Configuration(newBase.resources.configuration)
        local.uiMode = (local.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        applyOverrideConfiguration(local)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOWING_SETTINGS, showingSettings)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        applyLightEdgeToEdge(this)
        memory = Memory(this)
        // The first time the app is opened, everything it needs is asked for in one go. Nothing waits
        // behind a switch any more.
        if (!prefs.askedPermissions) {
            prefs.askedPermissions = true
            window.decorView.post { askAllPermissions() }
        }
        chatGptAuth = ChatGptAuth(prefs)
        skydiveAuth = SkydiveAuth(prefs)
        showingSettings = savedInstanceState?.getBoolean(STATE_SHOWING_SETTINGS, false) ?: false

        buildPage()
    }

    /**
     * The page, built for the scheme that is active right now.
     *
     * Every colour is read when a view is made, so a scheme change is a rebuild of this page inside
     * the same activity: no restart, no lifecycle, no reloading of anything the page only displays.
     */
    private fun buildPage() {
        val isRtl = Strings.isRtl(prefs.appLanguage)
        window.decorView.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        skyDrawable = DalilSkyDrawable(calm = showingSettings)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16f), dp(24f), dp(16f), dp(24f))
        }

        // ---- Top Airy Header ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        // The header is the word alone; the mark is on the home screen, not beside the name.
        brandRow.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = DalilType.TITLE
            letterSpacing = 0f
            setTextColor(onMarble)
            setTypeface(typeface, Typeface.BOLD)
        })
        header.addView(brandRow)

        statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
            background = dalilCardDrawable(d, DalilRadius.PILL, strokeSubtle, bgCard)
            applySkyElevation(2f)
        }
        statusDot = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accentGreen) }
        }
        statusBadge = TextView(this).apply {
            textSize = DalilType.SMALL
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
            setPaddingRelative(dp(7f), 0, 0, 0)
        }
        statusDot.visibility = View.GONE
        statusPill.addView(statusBadge)
        header.addView(statusPill, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8f) })
        // «جاهز» sits in the header row itself: it does not move when anything below it changes.
        readyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = if (Strings.isRtl(prefs.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(dp(12f), 0, dp(12f), 0)
            minimumHeight = dp(40f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(withAlphaMode(accentGreen, 0x1F))
            }
        }
        readyDot = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accentGreen) }
        }
        Motion.pulseLoop(readyDot)
        readyLabel = TextView(this).apply {
            text = getString(R.string.ready_badge)
            textSize = DalilType.SMALL
            setTextColor(textPrimary)
            setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }
        // Child order is decided here, not left to the row's direction: the dot is the first thing the
        // eye meets, and it always carries the state's colour.
        if (Strings.isRtl(prefs.appLanguage)) {
            readyRow.addView(readyLabel, LinearLayout.LayoutParams(-2, -2))
        } else {
            readyRow.addView(readyLabel, LinearLayout.LayoutParams(-2, -2))
        }
        // The ready chip is gone: the theme switch is the one thing that sits in the header, and the
        // state itself is a single dot beside the name.
        readyRow.visibility = View.GONE
        themeToggle = ThemeToggleView(this).apply {
            setDark(darkNow, animate = false)
            onThemeChosen = { wantDark ->
                val target = if (wantDark) "dark" else "light"
                if (prefs.appearanceMode != target && !themeSwitching) {
                    themeSwitching = true
                    prefs.appearanceMode = target
                    // The page is rebuilt against the new scheme in this same activity: the icon has
                    // already turned in the press frame, and the page follows as the stars gather.
                    starfield.setPresence(if (wantDark) 1f else 0f, 380L)
                    postDelayed({
                        forcedDark = wantDark
                        buildPage()
                        applyLightEdgeToEdge(this@MainActivity)
                        // The buttons carry their colours from the state, and the state is painted by
                        // refresh: without it a primary button keeps the other scheme's fill.
                        refresh()
                        themeSwitching = false
                    }, 380L)
                }
            }
        }


        settingsDoneBtn = iconView(R.drawable.ic_back, textPrimary).apply {
            contentDescription = getString(R.string.report_back)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
            setOnClickListener { setSettingsVisible(false) }
        }
        header.addView(settingsDoneBtn)
        // One header pattern on every page: back, then the name of the page you are on.
        settingsTitle = TextView(this).apply {
            text = getString(R.string.nav_settings)
            textSize = DalilType.TITLE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(onMarble)
            includeFontPadding = false
            visibility = View.GONE
        }
        header.addView(settingsTitle, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8f) })
        // The switch is the last child, which in Arabic is the far left of the header, on the page and
        // on the settings alike.
        header.addView(themeToggle, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8f) })
        settingsToggleBtn = iconView(R.drawable.ic_settings, textPrimary).apply {
            contentDescription = getString(R.string.action_settings)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = dalilCardDrawable(d, DalilRadius.PILL, strokeSubtle, bgCard)
            applySkyElevation(2f)
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f))
            setOnClickListener { setSettingsVisible(true) }
        }
        root.addView(header, lp(bottom = 14))

        // ==================== PAGE 1: CLEAN 1-SCREEN SUNLIT COCKPIT ====================
        cockpitPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        // Compact Setup Card (ONLY shown while required permissions or keep-alive need attention)
        setupBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        cockpitPage.addView(setupBanner, lp(bottom = 14))
        updateBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; clipChildren = false; clipToPadding = false }
        cockpitPage.addView(updateBox, 0, lp())
        // The main controls show only after the required setup steps.
        cockpitMain = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        // Hero stage: the mark, the headline and the capsule action.
        heroStage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            // The orb draws on the page itself: nothing behind it may paint a rectangle.
            setBackgroundColor(Color.TRANSPARENT)
        }
        heroCloud = RingMarkView(this).apply {
            themeDark = darkNow
            setOnClickListener { pulse() }
        }
        // The mark has one size per screen class instead of growing into whatever is left: the free
        // height belongs to the gaps, shared out evenly, so no single hole opens above or below it.
        val orbSide = if (resources.displayMetrics.heightPixels / resources.displayMetrics.density < 760f) dp(160f) else dp(200f)
        heroStage.addView(heroCloud, LinearLayout.LayoutParams(orbSide, orbSide).apply { bottomMargin = dp(8f) })
        // The orb is drawn by the ordinary view. Three GL surfaces failed to be transparent on the
        // phone, and a view's alpha is part of the view hierarchy, so it cannot fail that way.

        heroHeadline = TextView(this).apply {
            text = getString(R.string.hero_headline_ready)
            textSize = 26f
            letterSpacing = 0f
            gravity = Gravity.CENTER
            setTextColor(onMarble)
            setTypeface(typeface, Typeface.BOLD)
        }
        heroStage.addView(heroHeadline, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12f) })

        // Suggested voice commands: short, useful, and they run through the exact same path as typed text.
        suggestionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }
        val suggestions = listOf(
            getString(R.string.suggest_open_whatsapp),
            getString(R.string.suggest_weather),
            getString(R.string.suggest_reminder),
        )
        for (label in suggestions) {
            val chip = TextView(this).apply {
                text = label
                textSize = DalilType.SMALL
                setTypeface(typeface, Typeface.NORMAL)
                setTextColor(textPrimary)
                // One line, one height, one padding: three chips have to look like three of the same.
                maxLines = 1
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                includeFontPadding = false
                minHeight = dp(40f)
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                background = dalilCardDrawable(d, 20f, DalilPalette.line(darkNow), bgField)
                applySkyElevation(2f)
                isClickable = true
                setOnClickListener {
                    it.dalilPressFeedback()
                    val svc = AgentService.instance ?: run {
                        Toast.makeText(this@MainActivity, getString(R.string.toast_enable_controls_first), Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    submitRequest(svc, label)
                }
            }
            suggestionRow.addView(chip, LinearLayout.LayoutParams(0, dp(40f), 1f).apply {
                marginStart = dp(4f); marginEnd = dp(4f)
            })
        }
        // Posted, not called: the chips rise once the row is on screen, the way the hero does.
        suggestionRow.post {
            Motion.stagger((0 until suggestionRow.childCount).map { suggestionRow.getChildAt(it) })
        }


        // Two sections under the headline, side by side: the model on one side, the way Dalil listens
        // on the other. Each pill carries only its current value, not a label; touching it opens its
        // own choices under the row and closes them again once one is picked.
        homeSetup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        // The model sits on the right in Arabic and on the left in English, so the row reads the same
        // direction the page does.
        val sectionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = if (Strings.isRtl(prefs.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            clipChildren = false
            clipToPadding = false
        }
        homeModelPill = sectionPill {
            // The list behind the model is the sheet it has always been: the providers on one side, the
            // saved model of the provider you are on, and its own key row. It opens on the provider the
            // app is already using, so it reads as "this is what you have", never as a first setup.
            Motion.nudge(homeModelPill)
            showModelSheet()
        }
        homeMicPill = sectionPill {
            Motion.nudge(homeMicPill)
            Motion.crossfade(homeMicPill)
            homeMicOptions.visibility = if (homeMicOptions.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        // The pair runs the full content width, the same width «ابدأ» takes below it, split in two
        // equal halves with 8dp between them. The model is the leading pill: the right in Arabic, the
        // left in English.
        // The listening mode leads and the model follows: the mode on the right in Arabic, on the left
        // in English, with the model beside it.
        sectionsRow.addView(homeMicPill, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4f) })
        sectionsRow.addView(homeModelPill, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4f) })
        // The pair runs 72% of the content width, centred: wide enough to carry the two values, not
        // a full-width bar. The two side spacers take the rest in equal shares.
        val sectionsBand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 0, 0.14f))
            addView(sectionsRow, LinearLayout.LayoutParams(0, -2, 0.72f))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 0, 0.14f))
        }
        homeSetup.addView(sectionsBand, LinearLayout.LayoutParams(-1, -2))

        homeModelOptions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8f), 0, dp(4f))
        }
        homeSetup.addView(homeModelOptions, LinearLayout.LayoutParams(-1, -2))
        homeMicOptions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8f), 0, dp(4f))
        }
        homeMicBar = segmentedContainer()
        homeMicOptions.addView(homeMicBar, LinearLayout.LayoutParams(-1, -2))
        homeSetup.addView(homeMicOptions, LinearLayout.LayoutParams(-1, -2))

        startButton = pillButton(getString(R.string.btn_start), accentBlue, large = true) {
            Motion.pulse(startButton)
            handleStartOrStopTap()
        }
        startButton.minHeight = dp(DalilSize.BUTTON.toFloat())
        // The page reads downwards: the mark, its headline, the two sections, then «ابدأ». The free
        // height is shared by the three gaps, so the sections sit in the middle of the page instead of
        // hanging from the ceiling.
        cockpitMain.addView(weightedGap(), LinearLayout.LayoutParams(-1, 0, 1f))
        cockpitMain.addView(heroStage, LinearLayout.LayoutParams(-1, -2))
        cockpitMain.addView(weightedGap(), LinearLayout.LayoutParams(-1, 0, 1f))
        cockpitMain.addView(homeSetup, LinearLayout.LayoutParams(-1, -2))
        cockpitMain.addView(weightedGap(), LinearLayout.LayoutParams(-1, 0, 1f))
        cockpitMain.addView(startButton, LinearLayout.LayoutParams(-1, -2))

        // Actionable Coded Session Fault Card (PD-60..PD-65)
        faultCardBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        cockpitMain.addView(faultCardBox, lp(bottom = 14))

        // Slim one-time tip: adds the Quick Settings tile
        shortcutTipBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        cockpitMain.addView(shortcutTipBox, lp())
        // The same gap again under the button, so the space between the mark, the headline, the button
        // and the field is one rhythm instead of two holes and a crowd.
        cockpitMain.addView(weightedGap(), LinearLayout.LayoutParams(-1, 0, 1f))

        // Dock at the bottom of the screen: suggestions and the command field
        dock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = root.layoutDirection
            clipChildren = false
            clipToPadding = false
        }
        val runWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(20f), dp(6f), dp(6f), dp(6f))
            background = dalilCardDrawable(d, DalilRadius.PILL, strokeSubtle, bgField)
            applySkyElevation(6f)
        }
        val quickInput = EditText(this).apply {
            hint = getString(R.string.hint_quick_command)
            setHintTextColor(textHint)
            setTextColor(textPrimary)
            textSize = DalilType.LABEL
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            background = null
            setPaddingRelative(0, dp(9f), dp(8f), dp(9f))
        }
        // The send button is its own control at the field's end: the mark is on this screen once, and a
        // second copy of it in the field read as an avatar with no job. It is always there and arms
        // itself when there is something to send, so nothing appears or shifts under the finger.
        val runBtn = ImageView(this).apply {
            contentDescription = getString(R.string.btn_run)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(R.drawable.ic_send)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener {
                val t = quickInput.text.toString().trim()
                if (t.isEmpty()) return@setOnClickListener
                val svc = AgentService.instance ?: run {
                    Toast.makeText(this@MainActivity, getString(R.string.toast_enable_controls_first), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                quickInput.setText("")
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                submitRequest(svc, t)
            }
        }
        quickInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { paintSend(runBtn, !s.isNullOrBlank()) }
        })
        quickInput.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_DONE) { runBtn.performClick(); true } else false
        }
        runWrap.addView(quickInput, LinearLayout.LayoutParams(0, -2, 1f))
        runWrap.addView(runBtn, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        paintSend(runBtn, armed = false)
        // The suggestions sit on the field they fill: they are shortcuts for typing, so they live with
        // the typing, not up under the mark.
        // A chip keeps its whole label: in English the three do not fit one row, so the row scrolls
        // sideways instead of writing "..." on the last one.
        // Three equal columns across the content width: every chip is the same width, whatever its
        // label, and the row never scrolls or clips.
        dock.addView(suggestionRow, LinearLayout.LayoutParams(-1, -2).apply {
            marginStart = dp(16f); marginEnd = dp(16f); bottomMargin = dp(4f)
        })
        dock.addView(runWrap, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(16f); marginEnd = dp(16f) })
        cockpitPage.addView(cockpitMain, LinearLayout.LayoutParams(-1, 0, 1f))
        // The hero sits in the middle of the free space on a tall screen.
        root.addView(cockpitPage, LinearLayout.LayoutParams(-1, 0, 1f))

        // ==================== PAGE 2: SETTINGS (ALL CONFIG, KEYS, VOICE, PERMISSIONS) ====================
        settingsPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
        }
        // The engraved glyph sheet behind the settings: measured against the real children, so it only
        // ever draws in the margins, the free half of a title row, and the gaps between cards.
        // The stage behind the page owns the colour, so the sky can show through the page itself.
        root.setBackgroundColor(Color.TRANSPARENT)
        // The page is built in sections and then placed in the owner's order at the bottom:
        // الصوت → الذاكرة → الصلاحيات → التطبيق → تقرير اليوم → عن دليل → التحديثات.
        val appSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val voiceSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val memorySection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val accessSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ---- App: interface language only (the model lives in its own first section) ----
        appSection.addView(sectionLabel(getString(R.string.section_app)), lp(bottom = 8))

        val appLangCard = card()
        appLangCard.addView(rowLabel(getString(R.string.label_app_language)), lp(bottom = 6))
        appLangBar = segmentedContainer()
        appLangCard.addView(appLangBar, lp(bottom = 6))
        appLangHint = mutedText("")
        appLangCard.addView(appLangHint, lp(bottom = 14))
        // Appearance: follow the system (default), or stay light / dark. The orb reads the same
        // configuration, so the sphere and the page always agree.
        appLangCard.addView(rowLabel(getString(R.string.label_appearance)), lp(bottom = 6))
        appearanceBar = segmentedContainer()
        appLangCard.addView(appearanceBar, lp(bottom = 6))
        appearanceHint = mutedText("")
        appLangCard.addView(appearanceHint)
        appSection.addView(appLangCard, lp(bottom = 10))

        // ---- Section 1: Models ----
        // The main screen keeps its one-tap shortcut; the full picture (every provider, its state and its
        // key or account) lives here. Same rows and same logic as before 1.0.27, grouped under one heading.
        providerChips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        providerConfig = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8f), 0, 0)
        }
        val modelCard = card()
        modelCard.addView(providerChips)
        modelCard.addView(providerConfig)
        // The two capsules the home screen used to carry: the model above, and the way Dalil listens
        // here. Same controls and same wording, now where settings belong.
        modelCard.addView(divider(), lp(top = 10, bottom = 12))
        modelCard.addView(rowLabel(getString(R.string.label_listening)), lp(bottom = 6))
        micBar = segmentedContainer()
        modelCard.addView(micBar, lp(bottom = 6))
        micHint = mutedText("")
        modelCard.addView(micHint)
        val modelSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        modelSection.addView(sectionLabel(getString(R.string.section_model)), lp(bottom = 8))
        modelSection.addView(modelCard, lp(bottom = 6))

        // ---- Section 2: Voice & Input ----
        voiceSection.addView(sectionLabel(getString(R.string.section_voice)), lp(bottom = 8))
        val voiceCard = card()
        voiceCard.addView(rowLabel(getString(R.string.busy_label)), lp(bottom = 6))
        busyBar = segmentedContainer()
        voiceCard.addView(busyBar, lp(bottom = 6))
        busyHint = mutedText("")
        voiceCard.addView(busyHint, lp(bottom = 14))

        voiceCard.addView(rowLabel(getString(R.string.label_voice_language)), lp(bottom = 6))
        voiceCard.addView(mutedText(SpeechNote.line(this, prefs)), lp(bottom = 8))
        langBar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        voiceCard.addView(langBar, lp(bottom = 6))
        langHint = mutedText("")
        voiceCard.addView(langHint, lp(bottom = 14))

        voiceCard.addView(rowLabel(getString(R.string.label_pause_sentence)), lp(bottom = 6))
        pauseBar = segmentedContainer()
        voiceCard.addView(pauseBar, lp(bottom = 6))
        pauseHint = mutedText("")
        voiceCard.addView(pauseHint, lp(bottom = 14))

        voiceCard.addView(rowLabel(getString(R.string.label_spoken_replies)), lp(bottom = 6))
        ttsBar = segmentedContainer()
        voiceCard.addView(ttsBar, lp(bottom = 6))
        ttsExtra = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        voiceCard.addView(ttsExtra, lp(bottom = 8))

        voiceCard.addView(divider(), lp(top = 4, bottom = 6))
        voiceCard.addView(switchRow(getString(R.string.switch_volume_ptt), prefs.volumePtt) { prefs.volumePtt = it })
        voiceCard.addView(switchRow(getString(R.string.switch_quiet_after_actions), prefs.quietAfterActions) { prefs.quietAfterActions = it })
        voiceCard.addView(mutedText(getString(R.string.hint_quiet_after_actions)), lp(bottom = 8))
        if (Build.VERSION.SDK_INT >= 33) {
            voiceCard.addView(switchRow(getString(R.string.switch_native_aec), prefs.nativeAecEnabled) {
                prefs.nativeAecEnabled = it
                AgentService.instance?.applySettings()
            })
            voiceCard.addView(mutedText(getString(R.string.hint_native_aec)), lp(bottom = 8))
        }
        voiceCard.addView(switchRow(getString(R.string.switch_quiet_auto_end), prefs.quietAutoEnd) { prefs.quietAutoEnd = it })
        voiceCard.addView(mutedText(getString(R.string.hint_quiet_auto_end)), lp(bottom = 8))
        voiceCard.addView(divider(), lp(top = 4, bottom = 6))
        voiceCard.addView(tinyAsrRow())
        voiceSection.addView(voiceCard, lp(bottom = 6))

        // ---- Section: what Dalil keeps between sessions ----
        memorySection.addView(sectionLabel(getString(R.string.section_memory)), lp(bottom = 8))
        val memoryCard = card()
        memoryCard.addView(switchRow(getString(R.string.switch_long_memory), prefs.longMemory) {
            prefs.longMemory = it
        })
        // The number is everything Dalil keeps, not only the facts: screens it remembered and standing
        // tasks are the same promise, and a row that says 0 while three things are stored is a lie.
        val remembered = LongMemory.of(this).all().size +
            runCatching { VisualMemory.of(this).all().size }.getOrDefault(0) +
            runCatching { StandingTaskStore.of(this).all().size }.getOrDefault(0)
        memoryCard.addView(setupLink(getString(R.string.btn_forget_memory, remembered)) {
            // One confirmation, because this does not come back: it clears the facts, the screens Dalil
            // remembered and the standing tasks together.
            DalilAlert(this)
                .setTitle(R.string.wipe_confirm_title)
                .setMessage(R.string.wipe_confirm_body)
                .setPositiveButton(R.string.wipe_confirm_yes) { _, _ ->
                    Wipe.all(this)
                    Toast.makeText(this, R.string.toast_memory_cleared, Toast.LENGTH_SHORT).show()
                    refresh()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }, lp(bottom = 4))
        memorySection.addView(memoryCard, lp(bottom = 6))

        // ---- Section 3: Access (Required + Keep Alive) ----
        accessSection.addView(sectionLabel(getString(R.string.section_required_access)), lp(bottom = 8))
        val accessCard = card()
        permList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        accessCard.addView(permList)
        accessSection.addView(accessCard, lp(bottom = 6))

        // In the order a person meets them: what Dalil needs to work at all, how it hears you, which
        // model answers, what it remembers, and only then the app's own preferences.
        settingsPage.addView(accessSection, lp(bottom = 24))
        settingsPage.addView(voiceSection, lp(bottom = 24))
        settingsPage.addView(modelSection, lp(bottom = 24))
        settingsPage.addView(memorySection, lp(bottom = 24))
        settingsPage.addView(appSection, lp(bottom = 24))
        // The end of the page: «عن دليل», then updates. The report lives beside «الرئيسية» in the bar,
        // so it is not repeated here.
        settingsPage.addView(sectionLabel(getString(R.string.about_title)), lp(bottom = 8))
        settingsPage.addView(aboutCard(), lp(bottom = 12))
        // Updates are a row you can press, not a line of text: the version it is on, and one copper
        // button that checks. The card carries its own title, so it needs no section label above it.
        settingsPage.addView(updatesCard(), lp(bottom = 24))
        root.addView(settingsPage)

        pageScroll = ScrollView(this).apply {
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
            addView(root)
        }
        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // The page colour lives on the stage behind this frame; the frame itself stays clear so
            // the stars sit between the page and the content.
            background = null
            addView(pageScroll, LinearLayout.LayoutParams(-1, 0, 1f))
            // No copyright line under the dock: the page ends at the send box, and the gap under it
            // belongs to the bar. The same credit lives in the settings' «عن دليل».
            addView(dock, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10f) })
            addView(buildNavBar(), LinearLayout.LayoutParams(-1, -2))
        }
        frame.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
            root.setPadding(dp(16f), dp(12f), dp(16f), dp(16f))
            // The bar at the bottom belongs to the bottom of the screen: it never rides the keyboard.
            // What rides the keyboard is the box he writes in, and the page behind it.
            v.setPadding(0, bars.top, 0, bars.bottom)
            val lift = (keyboard - bars.bottom).coerceAtLeast(0)
            dock.translationY = -lift.toFloat()
            pageScroll.setPadding(0, 0, 0, lift)
            val hidden = lift > 0
            val targetY = if (hidden) (navHost.height + bars.bottom + dp(12f)).toFloat() else 0f
            if (navHost.translationY != targetY || navHost.alpha != (if (hidden) 0f else 1f)) {
                navHost.animate()
                    .translationY(targetY)
                    .alpha(if (hidden) 0f else 1f)
                    .setDuration(180L)
                    .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                    .start()
            }
            insets
        }
        // Edge to edge: the marble is drawn behind the status and navigation bars, so the system
        // icons sit on the artwork instead of on a black strip. The insets listener above keeps the
        // content itself clear of the bars.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        // The stage is the page: its own colour first, then the stars, then everything the page draws.
        // A view's alpha is part of the hierarchy, so this cannot fail the way a GL surface did.
        starfield = StarfieldView(this)
        val stage = android.widget.FrameLayout(this).apply {
            setBackgroundColor(DalilPalette.page(darkNow))
            addView(starfield, android.widget.FrameLayout.LayoutParams(-1, -1))
            addView(frame, android.widget.FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(stage)
        // The sky leaves from the switch and returns to it, so the switch's own place is the origin.
        stage.post {
            val t = IntArray(2)
            val f = IntArray(2)
            themeToggle.getLocationInWindow(t)
            starfield.getLocationInWindow(f)
            starfield.setOrigin(
                t[0] - f[0] + themeToggle.width / 2f,
                t[1] - f[1] + themeToggle.height / 2f,
            )
        }
        // A dark page opens with the sky spreading out of the switch; a light page never shows one.
        starfield.setPresence(if (darkNow) 1f else 0f, if (darkNow) 700L else 0L)
        // Layer one: every pressable view in the tree gets the same press and ripple, from the outside.
        Motion.installPress(frame)
        heroCloud.post { heroStage.dalilEnterChildren(60L); startButton.dalilEnter(180L) }
        setSettingsVisible(showingSettings, sync = false)
    }

    /** A gap with no height of its own: it takes an equal share of whatever height is left over. */
    private fun weightedGap() = View(this)

    /** One collapsed section: its current value on one line, its choices behind a tap. */
    private fun sectionPill(onTap: () -> Unit): TextView = TextView(this).apply {
        textSize = DalilType.BODY
        setTypeface(Typeface.create(typeface, 500, false))
        setTextColor(textPrimary)
        gravity = Gravity.CENTER
        maxLines = 1
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        minHeight = dp(56f)
        minWidth = dp(64f)
        setPadding(dp(24f), 0, dp(24f), 0)
        background = dalilCardDrawable(d, DalilRadius.PILL, strokeSubtle, bgField)
        applySkyElevation(2f)
        isClickable = true
        setOnClickListener { it.dalilPressFeedback(); onTap() }
    }

    private fun paintSend(btn: ImageView, armed: Boolean) {
        btn.background = if (armed) dalilGradientPill(d, DalilPalette.accent(darkNow), DalilPalette.accent(darkNow), strokeColor = 0)
        else GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(withAlphaMode(textPrimary, 0x14))
        }
        // The glyph sits on the accent, so it takes the colour that contrasts with the accent.
        btn.setColorFilter(if (armed) DalilPalette.onAccent(darkNow) else textHint)
    }

    private fun setSettingsVisible(show: Boolean, sync: Boolean = true) {
        showingSettings = show
        // The gear in the header and the bar are the same destination, so the bar follows both.
        if (this::navRow.isInitialized && navAt != if (show) 2 else 0) {
            navAt = if (show) 2 else 0
            paintNav(navAt, pop = false)
            navHost.post { placeIndicator(false) }
        }
        skyDrawable.setCalmMode(show)
        cockpitPage.visibility = if (show) View.GONE else View.VISIBLE
        settingsPage.visibility = if (show) View.VISIBLE else View.GONE
        settingsToggleBtn.visibility = if (show) View.GONE else View.VISIBLE
        settingsDoneBtn.visibility = if (show) View.VISIBLE else View.GONE
        if (this::settingsTitle.isInitialized) {
            settingsTitle.visibility = if (show) View.VISIBLE else View.GONE
            // On the settings the title takes the room, so the switch stays at the far left.
            (settingsTitle.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.weight = if (show) 1f else 0f
                settingsTitle.layoutParams = it
            }
        }
        // On a sub page the app name is not a second title: the row starts with the back arrow.
        if (this::brandRow.isInitialized) brandRow.visibility = if (show) View.GONE else View.VISIBLE
        // The settings page is a full cover: the bar and the ready pill step aside while it is open.
        if (this::navHost.isInitialized) navHost.visibility = if (show) View.GONE else View.VISIBLE
        // The box he writes in belongs to the home page: it must not sit on top of the settings.
        if (this::dock.isInitialized) dock.visibility = if (show) View.GONE else View.VISIBLE
        if (this::readyRow.isInitialized) readyRow.visibility = if (show) View.GONE else View.VISIBLE
        if (Build.VERSION.SDK_INT < 33) {
            // onBackPressed closes the settings.
        } else if (show && !backCallbackRegistered) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                settingsBackCallback,
            )
            backCallbackRegistered = true
        } else if (!show && backCallbackRegistered) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(settingsBackCallback)
            backCallbackRegistered = false
        }
        if (sync) {
            refresh()
            pageScroll.post { pageScroll.scrollTo(0, 0) }
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    // API 33+ back gestures go through the OnBackInvokedCallback registered in setSettingsVisible; this override is the
    // fallback for API 30-32, which the lint check cannot see.
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        if (showingSettings) {
            setSettingsVisible(false)
        } else {
            super.onBackPressed()
        }
    }

    private fun handleStartOrStopTap() {
        val svc = AgentService.instance ?: run {
            openAccessibilitySettings()
            return
        }
        if (svc.sessionOn) {
            svc.endSession("hub")
            refresh()
            return
        }
        if (!prefs.hasActiveCredentials) {
            refresh()
            return
        }
        val wantVoice = prefs.micMode != "type"
        val hasMic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (wantVoice && !hasMic) {
            pendingStartAfterMicGrant = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC_AND_START)
            return
        }
        launchSessionWithOptionalProjection(svc, wantVoice)
    }

    private fun submitRequest(svc: AgentService, text: String) {
        if (!svc.sessionOn) {
            pendingRequest = text
            launchSessionWithOptionalProjection(svc, false)
        } else {
            moveTaskToBack(true)
            svc.agent.handle(text, typedByUser = true)
        }
    }

    private fun deliverPending(svc: AgentService) {
        val text = pendingRequest ?: return
        pendingRequest = null
        if (svc.sessionOn) svc.agent.handle(text, typedByUser = true)
    }

    /** Asks for the whole screen only. With one shared app, Dalil would see nothing in other apps. */
    private fun wholeScreenRequest(mgr: android.media.projection.MediaProjectionManager): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mgr.createScreenCaptureIntent(
                android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
        } else {
            mgr.createScreenCaptureIntent()
        }

    private fun launchSessionWithOptionalProjection(svc: AgentService, wantVoice: Boolean) {
        val wantProjection = ((prefs.provider == "skydive" && prefs.skydiveSignedIn) || prefs.fastScreenCapture) &&
            !svc.projectionStream.isActive && svc.pendingProjectionIntent == null
        if (wantProjection) {
            val mgr = getSystemService(android.media.projection.MediaProjectionManager::class.java)
            val request = pendingRequest
            pendingRequest = null
            if (!shareRequest.begin(prefs.provider, wantVoice, request)) return
            if (mgr == null || runCatching {
                    startActivityForResult(wholeScreenRequest(mgr), REQ_MEDIA_PROJECTION)
                }.isFailure) {
                shareRequest.finish(prefs.provider, false, false)
                Toast.makeText(this, R.string.share_failed, Toast.LENGTH_LONG).show()
            }
            return
        }
        svc.startSession(listenNow = wantVoice)
        moveTaskToBack(true)
        deliverPending(svc)
        refresh()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_MEDIA_PROJECTION) {
            val request = shareRequest.finish(prefs.provider, resultCode == RESULT_OK, data != null)
            val svc = AgentService.instance
            if (request == null || data == null || svc == null || svc.sessionOn || !prefs.hasActiveCredentials) {
                Toast.makeText(this, R.string.share_cancelled, Toast.LENGTH_LONG).show()
                return
            }
            pendingRequest = request.text
            svc.startSession(listenNow = request.voice && prefs.micMode != "type", projectionIntent = data)
            moveTaskToBack(true)
            deliverPending(svc)
            refresh()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC_AND_START && pendingStartAfterMicGrant) {
            pendingStartAfterMicGrant = false
            val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!granted) { refresh(); return }
            AgentService.instance?.let { svc ->
                launchSessionWithOptionalProjection(svc, prefs.micMode != "type")
            }
        }
        if (requestCode == REQ_SETUP_MIC &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED &&
            !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        ) {
            // Android does not show the dialog again after a permanent refusal.
            micBlocked = true
        }
        refresh()
    }



    /** Opens the Accessibility settings. The service brings Dalil back when the user turns it on. */
    /**
     * The honest answer to «دليل شغال؟».
     *
     * Three different things look the same from outside: the service is running, the system stopped it and
     * it is coming back, or the battery saver will stop it at any moment. Each gets its own line.
     */
    private fun refreshServiceState() {
        val line = serviceStateLine ?: return
        val hint = serviceStateHint ?: return
        val wanted = prefs.sessionWanted
        val on = AgentService.instance?.sessionOn == true
        val batteryOk = isBatteryUnrestricted()
        val shown = ServiceState.of(sessionOn = on, wanted = wanted, batteryUnrestricted = batteryOk)
        lastServiceState = shown
        line.text = getString(
            when (shown) {
                ServiceState.Shown.RUNNING -> R.string.service_state_on
                ServiceState.Shown.RUNNING_ON_BORROWED_TIME -> R.string.service_state_battery
                ServiceState.Shown.STOPPED_BUT_WANTED -> R.string.service_state_system
                ServiceState.Shown.STOPPED -> R.string.service_state_off
            },
        )
        hint.text = getString(
            when (shown) {
                ServiceState.Shown.RUNNING -> R.string.service_state_ok
                ServiceState.Shown.RUNNING_ON_BORROWED_TIME -> R.string.service_state_hint_battery
                ServiceState.Shown.STOPPED_BUT_WANTED -> R.string.service_state_hint_system
                ServiceState.Shown.STOPPED -> R.string.service_state_hint_stopped
            },
        )
        // One button, and what it says is what it does: fix the battery, or start the service again.
        (serviceStateFix as? TextView)?.text = getString(
            when (ServiceState.fixFor(shown)) {
                ServiceState.Fix.BATTERY -> R.string.service_state_fix_battery
                ServiceState.Fix.START -> if (wanted) R.string.service_state_restart else R.string.service_state_start
                ServiceState.Fix.NONE -> R.string.service_state_fix_battery
            },
        )
        serviceStateFix?.visibility = if (ServiceState.fixFor(shown) == ServiceState.Fix.NONE) View.GONE else View.VISIBLE
    }

    /** A report the user can send instead of describing the problem: state first, then the events. */
    private fun shareDiagnostics() {
        val svc = AgentService.instance
        val batteryOk = isBatteryUnrestricted()
        val entries = runCatching { ActionLog.of(this).all().takeLast(20) }.getOrNull().orEmpty()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val header = buildString {
            appendLine(getString(R.string.diag_share_title))
            appendLine("app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("session ${if (svc?.sessionOn == true) "on" else "off"} / wanted ${prefs.sessionWanted}")
            appendLine("provider ${prefs.provider}, mic ${prefs.micMode}")
            appendLine("battery unrestricted: $batteryOk")
            appendLine("accessibility: ${AccessibilityState.isEnabled(this@MainActivity)}")
            appendLine("notifications: ${PhoneBrain.connected}")
            appendLine("events:")
        }
        val body = if (entries.isEmpty()) {
            getString(R.string.diag_empty)
        } else {
            entries.asReversed().joinToString("\n") { e ->
                val why = if (e.ok) "ok" else (Failure.classify(e.text)?.name?.lowercase() ?: "failed")
                "${fmt.format(Date(e.at))}\t${e.kind}\t$why\t${e.text.take(160)}"
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.diag_share_title))
            putExtra(Intent.EXTRA_TEXT, header + body)
        }
        runCatching { startActivity(Intent.createChooser(intent, getString(R.string.diag_share))) }
            .onFailure { Toast.makeText(this, it.message ?: "…", Toast.LENGTH_SHORT).show() }
    }

    private fun openAccessibilitySettings() {
        prefs.accessSetupAt = System.currentTimeMillis()
        // These extras make the Settings app scroll to the Dalil entry and highlight it.
        val entry = "$packageName/${AgentService::class.java.name}"
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(":settings:fragment_args_key", entry)
            putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", entry) })
        })
    }

    private fun openAppInfo() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun isBatteryUnrestricted(): Boolean {
        val pm = getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun requestUnrestrictedBattery() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        try {
            startActivity(direct)
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    override fun onResume() {
        super.onResume()
        AgentService.onStateChanged = { runOnUiThread { refresh() } }
        AgentService.instance?.onLevel = { rms ->
            heroCloud.level(rms)
        }
        UpdateInstaller.listener = { runOnUiThread { renderUpdateCard() } }
        memory.load()
        continueRestriction()
        refresh()
        checkForUpdate()
    }

    override fun onPause() {
        AgentService.instance?.onLevel = null
        AgentService.onStateChanged = null
        UpdateInstaller.listener = null
        super.onPause()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && backCallbackRegistered) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(settingsBackCallback)
            backCallbackRegistered = false
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        refreshServiceState()
        val access = AccessibilityState.isEnabled(this)
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val on = AgentService.instance?.sessionOn == true

        (statusDot.background as GradientDrawable).setColor(when {
            on -> accentGreen
            !setupRequired(access, mic) -> accentBlue
            else -> accentRed
        })
        statusBadge.text = getString(when {
            on -> R.string.status_active
            !setupRequired(access, mic) -> R.string.status_ready
            else -> R.string.status_setup
        })
        // "Ready" is already the headline, so the pill shows only the other states.
        // A pill with no text in it is an empty box in the header: it is only shown when it says
        // something.
        val says = statusBadge.text?.isNotBlank() == true
        statusPill.visibility = if (says && (on || setupRequired(access, mic))) View.VISIBLE else View.GONE

        // Voice states drive the mark: ready -> listening -> thinking -> acting -> done/failed.
        // Each state is a colour + motion treatment on the same element, never a new widget.
        val uiState = AgentService.instance?.uiState
        val listening = uiState in setOf(AgentState.LISTENING, AgentState.HEARING, AgentState.FOLLOW_UP, AgentState.WAKE)
        val thinking = uiState in setOf(AgentState.THINKING, AgentState.FINISHING)
        val acting = uiState == AgentState.ACTING
        val done = uiState == AgentState.DONE
        val speaking = AgentService.instance?.voice?.tts?.speaking == true
        heroCloud.live = listening
        heroCloud.thinking = thinking
        heroCloud.acting = acting
        heroCloud.speaking = speaking
        heroCloud.done = done
        heroCloud.alert = AgentService.lastFault != null
        readyLabel.text = getString(when {
            listening -> R.string.state_listening
            thinking -> R.string.state_thinking
            acting -> R.string.state_acting
            speaking -> R.string.state_speaking
            done -> R.string.state_done
            AgentService.lastFault != null -> R.string.state_failed
            else -> R.string.ready_badge
        })
        val readyTint = when {
            AgentService.lastFault != null -> accentRed
            done -> accentGreen
            listening || acting -> accentBlue
            thinking -> DalilPalette.warning(darkNow)
            else -> accentGreen
        }
        (readyRow.background as? GradientDrawable)?.setColor(withAlphaMode(readyTint, 0x1F))
        // The dot is part of the word: a glyph in the state's colour, so it can never drift to the
        // wrong end of the pill in one direction or the other.
        val readyText = getString(R.string.ready_badge)
        readyLabel.text = android.text.SpannableString("\u25CF  $readyText").apply {
            setSpan(
                android.text.style.ForegroundColorSpan(readyTint),
                0, 1, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        readyDot.visibility = View.GONE
        readyDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(when {
                AgentService.lastFault != null -> accentRed
                done -> accentGreen
                listening || acting -> accentBlue
                thinking -> DalilPalette.warning(darkNow)
                else -> textHint
            })
        }
        heroHeadline.text = getString(when {
            !access -> R.string.btn_enable_controls
            listening -> R.string.state_listening
            thinking -> R.string.state_thinking
            acting -> R.string.state_acting
            speaking -> R.string.state_speaking
            done -> R.string.state_done
            on -> R.string.hero_headline_active
            else -> R.string.hero_headline_ready
        })

        startButton.text = startLabel(getString(when {
            !access -> R.string.btn_enable_controls
            on -> R.string.btn_stop_session
            else -> R.string.btn_start
        }), mic = !on && access)
        startButton.background = when {
            // Waiting on a permission: a quiet field, not a black slab, so the eye reads it as inactive.
            !access -> rounded(withAlphaMode(textPrimary, 0x10), 999f, strokeSubtle)
            // The action carries no colour at all: white on black by night, black on white by day.
            on -> dalilGradientPill(d, DalilPalette.actionFill(darkNow), DalilPalette.actionFill(darkNow), strokeColor = 0)
            else -> dalilGradientPill(d, DalilPalette.actionFill(darkNow), DalilPalette.actionFill(darkNow), strokeColor = 0)
        }
        startButton.setTextColor(when {
            !access -> textMuted
            else -> DalilPalette.onAction(darkNow)
        })
        startButton.applySkyElevation(6f, when {
            !access -> withAlphaMode(textMuted, 0x26)
            on -> withAlphaMode(accentBlueDeep, 0x45)
            else -> withAlphaMode(accentBlueDeep, 0x45)
        })

        renderSetupBanner(access, mic)
        renderUpdateCard()
        val homeReady = on || !setupRequired(access, mic)
        cockpitMain.visibility = View.VISIBLE
        // First run: the setup card is the page. The hero would only be a half sphere under the dock.
        if (this::heroStage.isInitialized) {
            heroStage.visibility = if (homeReady) View.VISIBLE else View.GONE
        }
        if (this::homeSetup.isInitialized) {
            homeSetup.visibility = if (homeReady) View.VISIBLE else View.GONE
        }
        dock.visibility = if (homeReady && !showingSettings) View.VISIBLE else View.GONE
        renderFaultCard()
        renderShortcutTip(access, mic)
        renderAppLanguageControls()
        renderAppearanceControls()
        renderProviders()
        renderVoiceControls()
        renderPermissions()
    }

private fun renderAppearanceControls() {
        appearanceBar.removeAllViews()
        listOf(
            "system" to getString(R.string.appearance_system),
            "light" to getString(R.string.appearance_light),
            "dark" to getString(R.string.appearance_dark),
        ).forEach { (mode, label) ->
            appearanceBar.addView(segmentBtn(label, prefs.appearanceMode == mode) {
                if (prefs.appearanceMode == mode) return@segmentBtn
                prefs.appearanceMode = mode
                val wantDark = when (mode) {
                    "dark" -> true
                    "light" -> false
                    else -> dalilIsDark(this)
                }
                forcedDark = wantDark
                buildPage()
                applyLightEdgeToEdge(this)
                refresh()
            })
        }
        appearanceHint.text = getString(R.string.hint_appearance)
    }

    private fun renderAppLanguageControls() {
        appLangBar.removeAllViews()
        listOf(
            Strings.LANG_EN to getString(R.string.lang_english),
            Strings.LANG_AR to getString(R.string.lang_arabic),
        ).forEach { (code, label) ->
            appLangBar.addView(segmentBtn(label, prefs.appLanguage == code) {
                if (prefs.appLanguage == code) return@segmentBtn
                prefs.appLanguage = code
                DalilWidget.updateAll(this)
                TileService.requestListeningState(this, ComponentName(this, StartTile::class.java))
                AgentService.instance?.applySettings()
                recreate()
            })
        }
        appLangHint.text = getString(
            if (prefs.appLanguage == Strings.LANG_AR) R.string.hint_app_language_ar else R.string.hint_app_language_en
        )
    }

    private enum class SetupStep(val titleRes: Int) {
        TEST(R.string.test_title),
        MIC(R.string.setup_step_mic),
        AI(R.string.setup_step_ai),
        BLOCK(R.string.setup_step_block),
        ACCESS(R.string.setup_step_access),
    }

    /** The user asked for the tap test in the settings. It is not a required step. */
    private var repeatTap = false

    /** The required steps in order. Type Only mode needs no microphone. */
    private fun setupSteps(access: Boolean, mic: Boolean): List<Pair<SetupStep, Boolean>> = buildList {
        if (RestrictedSettings.mayBlock(this@MainActivity)) add(SetupStep.BLOCK to (access || prefs.restrictedStage >= 2))
        add(SetupStep.ACCESS to access)
        if (repeatTap) add(SetupStep.TEST to false)
        add(SetupStep.AI to prefs.hasActiveCredentials)
        if (prefs.micMode != "type") add(SetupStep.MIC to mic)
    }

    private fun setupRequired(access: Boolean, mic: Boolean) = setupSteps(access, mic).any { !it.second }

    /** The setup shows one step at a time. The battery step is optional and comes last. */
    private fun renderSetupBanner(access: Boolean, mic: Boolean) {
        setupBanner.removeAllViews()
        val steps = setupSteps(access, mic)
        val current = steps.indexOfFirst { !it.second }
        if (current < 0) {
            if (!prefs.finishedPractice) { setupBanner.visibility = View.GONE; return }
            if (isBatteryUnrestricted() || prefs.dismissedBatteryTip) {
                setupBanner.visibility = View.GONE
            } else {
                setupBanner.visibility = View.VISIBLE
                setupBanner.addView(batteryTipCard())
            }
            return
        }
        if (mic) micBlocked = false
        setupBanner.visibility = View.VISIBLE
        val box = card()
        val setupHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // The mark, the same view the home screen draws. The old blue blob and its paper plane are
        // gone from the app.
        setupHead.addView(RingMarkView(this), LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { marginEnd = dp(12f) })
        val setupTitles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        setupTitles.addView(TextView(this).apply {
            text = getString(R.string.setup_title); textSize = DalilType.TITLE; setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
        })
        setupTitles.addView(TextView(this).apply {
            text = getString(R.string.setup_step_of, current + 1, steps.size); textSize = DalilType.SMALL; setTextColor(textMuted)
            setTypeface(typeface, Typeface.BOLD)
        }, lp(top = 2))
        setupHead.addView(setupTitles)
        box.addView(setupHead, lp(bottom = 12))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = if (Strings.isRtl(prefs.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        steps.forEachIndexed { i, _ ->
            bar.addView(View(this).apply {
                background = when {
                    // The bar reads as one run of progress from the start edge, right to left in
                    // Arabic. A step further along that is already done stays quiet, so the bar can
                    // never disagree with the "step 1 of 3" line above it.
                    i <= current -> rounded(accentBlue, 999f)
                    else -> rounded(strokeSubtle, 999f)
                }
            }, LinearLayout.LayoutParams(0, dp(5f), 1f).apply { if (i < steps.size - 1) marginEnd = dp(4f) })
        }
        box.addView(bar, lp(bottom = 12))
        steps.forEachIndexed { i, (step, done) ->
            if (i == current) {
                box.addView(currentStepView(step), lp(bottom = 8))
            } else {
                box.addView(TextView(this).apply {
                    text = (if (done) "✓  " else "○  ") + getString(step.titleRes)
                    textSize = DalilType.BODY
                    setTextColor(if (done) accentGreen else textMuted)
                    setPadding(0, dp(4f), 0, dp(4f))
                }, lp(bottom = 4))
            }
        }
        setupBanner.addView(box)
    }

    private fun currentStepView(step: SetupStep) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        background = dalilFieldDrawable(d, 18f, strokeSubtle, bgField)
        addView(TextView(this@MainActivity).apply {
            text = getString(step.titleRes); textSize = DalilType.SUBTITLE; setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
        }, lp(bottom = 4))
        when (step) {
            SetupStep.TEST -> {
                addView(setupDetail(getString(R.string.test_note)), lp(bottom = 10))
                val target = Button(this@MainActivity).apply {
                    text = getString(R.string.test_target); isAllCaps = false; textSize = DalilType.LABEL
                    setTextColor(accentBlueDeep); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
                    background = dalilQuietPill(d, 16f)
                    setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                }
                var touchedAt: Long? = null
                target.setOnClickListener { touchedAt = android.os.SystemClock.uptimeMillis() }
                addView(target)
                val run = pillButton(getString(R.string.test_title), accentBlue) {}
                run.setOnClickListener {
                    val svc = AgentService.instance ?: return@setOnClickListener
                    val rect = android.graphics.Rect()
                    if (!hasWindowFocus() || !target.getGlobalVisibleRect(rect) ||
                        rect.height() != target.height || rect.width() != target.width) {
                        Toast.makeText(this@MainActivity, R.string.test_visible, Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val origin = IntArray(2).also { target.getLocationOnScreen(it) }
                    val x = origin[0] + target.width / 2f
                    val y = origin[1] + target.height / 2f
                    run.isEnabled = false
                    touchedAt = null
                    val began = android.os.SystemClock.uptimeMillis()
                    scope.launch {
                        val sent = kotlinx.coroutines.withTimeoutOrNull(2500L) {
                            svc.executor.testTap(x, y)
                        } == true
                        kotlinx.coroutines.delay(200)
                        val stable = target.isAttachedToWindow && hasWindowFocus() &&
                            origin.contentEquals(IntArray(2).also { target.getLocationOnScreen(it) })
                        val elapsed = (touchedAt ?: android.os.SystemClock.uptimeMillis()) - began
                        val ok = sent && touchedAt != null && elapsed in 0..2500 && stable && svc === AgentService.instance
                        L.i("Dalil", "PD_METRIC test_tap_ms=$elapsed ok=${if (ok) 1 else 0}")
                        Toast.makeText(this@MainActivity, if (ok) R.string.test_passed else R.string.test_uncertain, Toast.LENGTH_LONG).show()
                        run.isEnabled = true
                        if (ok) {
                            prefs.verifiedTapMs = elapsed
                            prefs.tapChecked = true
                            repeatTap = false
                            refresh()
                        }
                    }
                }
                addView(run, lp(top = 8))
                addView(setupLink(getString(R.string.btn_not_now)) { repeatTap = false; refresh() })
            }
            SetupStep.MIC -> {
                addView(setupDetail(getString(if (micBlocked) R.string.setup_mic_blocked_desc else R.string.setup_mic_desc)), lp(bottom = 10))
                addView(pillButton(getString(if (micBlocked) R.string.btn_open_app_settings else R.string.btn_allow_mic), accentBlue) {
                    if (micBlocked) openAppInfo()
                    else requestPermissions(
                        arrayOf(Manifest.permission.RECORD_AUDIO), REQ_SETUP_MIC
                    )
                })
                addView(setupLink(getString(R.string.link_type_instead)) { prefs.micMode = "type"; refresh() }, lp(top = 6))
            }
            SetupStep.AI -> {
                addView(setupDetail(getString(R.string.setup_ai_desc)), lp(bottom = 10))
                addView(aiChoice("skydive", "ChatGPT", getString(R.string.setup_ai_chatgpt_about)) {
                    signInForSetup(R.string.skydive_opening, "skydive") { skydiveAuth.signIn(this@MainActivity) }
                }, lp(bottom = 8))
                addView(aiChoice("gemini_live", "Google Gemini", getString(R.string.setup_ai_gemini_about), getString(R.string.setup_ai_free)) {
                    showKeyEntry = !showKeyEntry
                    refresh()
                }, lp(bottom = 8))
                if (showKeyEntry) {
                    addView(setupLink(getString(R.string.link_get_free_gemini_key)) {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                    })
                    val keyField = cleanInput(getString(R.string.hint_paste_gemini_key), "", secret = true)
                    addView(keySaveRow(keyField, getString(R.string.btn_save)) {
                        keyField.text.toString().trim().takeIf { it.isNotEmpty() }?.let { saveSetupKey(it) }
                    }, lp(top = 4, bottom = 8))
                }
                if (showMoreAi) {
                    addView(aiChoice("chatgpt", getString(R.string.setup_ai_single), getString(R.string.setup_ai_single_about)) {
                        signInForSetup(R.string.toast_opening_chatgpt, "chatgpt") { chatGptAuth.signIn(this@MainActivity) }
                    })
                } else {
                    addView(setupLink(getString(R.string.setup_ai_more)) { showMoreAi = true; refresh() })
                }
            }
            SetupStep.BLOCK -> addBlockStep()
            SetupStep.ACCESS -> {
                addView(setupDetail(getString(R.string.setup_access_desc) + samsungHint()), lp(bottom = 10))
                addView(pillButton(getString(R.string.btn_open_accessibility), accentBlue) { openAccessibilitySettings() }, lp(bottom = 12))
                addGuidePicture(R.drawable.guide_switch, R.string.setup_access_desc)
                addView(setupDetail(getString(R.string.setup_picture_note)).apply { textSize = DalilType.SMALL })
                if (RestrictedSettings.mayBlock(this@MainActivity)) {
                    addView(setupLink(getString(R.string.setup_block_again)) { prefs.restrictedStage = 0; refresh() }, lp(top = 6))
                }
            }
        }
    }

    /** A wrong key would show only later, as a failed first session. */
    private fun saveSetupKey(key: String) {
        if (checkingKey) return
        checkingKey = true
        scope.launch {
            val refused = Http.geminiRefuses(key)
            checkingKey = false
            if (refused) {
                Toast.makeText(this@MainActivity, R.string.setup_key_refused, Toast.LENGTH_LONG).show()
                return@launch
            }
            prefs.geminiKey = key
            if (!prefs.hasActiveCredentials) prefs.provider = "gemini_live"
            refresh()
        }
    }

    private fun signInForSetup(openingRes: Int, provider: String, signIn: suspend () -> Unit) {
        scope.launch {
            Toast.makeText(this@MainActivity, getString(openingRes), Toast.LENGTH_SHORT).show()
            runCatching { signIn() }
                .onSuccess { prefs.provider = provider; refresh() }
                .onFailure { Toast.makeText(this@MainActivity, it.message, Toast.LENGTH_LONG).show() }
        }
    }

    /** One AI to pick. The whole row is the button. */
    private fun aiChoice(provider: String, name: String, about: String, badge: String? = null, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = rounded(Color.WHITE, 16f, strokeSubtle)
            addView(iconView(Assistants.provider(provider).icon, accentBlue), LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(12f) })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(this@MainActivity).apply {
                        text = name; textSize = DalilType.LABEL; setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
                    })
                    if (badge != null) addView(TextView(this@MainActivity).apply {
                        text = badge; textSize = DalilType.MICRO; setTextColor(accentGreen); setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(8f), 0, dp(8f), 0)
                        background = rounded((accentGreen and 0xFFFFFF) or 0x24000000, 999f)
                    }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8f) })
                })
                addView(TextView(this@MainActivity).apply { text = about; textSize = DalilType.SMALL; setTextColor(textMuted) }, lp(top = 2))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            isClickable = true
            isFocusable = true
            setOnClickListener { it.dalilPressFeedback(); onClick() }
        }

    private fun samsungHint() =
        if (AccessGuide.current().isSamsung) "\n\n" + getString(R.string.setup_samsung_hint) else ""

    /**
     * Android restricts the Accessibility switch of an app from a website. App info shows the menu that removes the
     * restriction only after the user has tapped the restricted switch once, so the tap comes first. When the user
     * comes back from that tap, [continueRestriction] opens App info.
     */
    private fun LinearLayout.addBlockStep() {
        addView(setupDetail(getString(R.string.setup_block_desc)), lp(bottom = 10))
        addView(TextView(this@MainActivity).apply {
            text = getString(R.string.setup_block_steps, RestrictedSettings.menuLabel(this@MainActivity))
            textSize = DalilType.LABEL; setLineSpacing(dp(4f).toFloat(), 1f); setTextColor(textPrimary)
        }, lp(bottom = 12))
        addView(pillButton(getString(R.string.setup_step_block), accentBlue) {
            prefs.restrictedStage = 1
            Toast.makeText(this@MainActivity, R.string.setup_block_toast_tap, Toast.LENGTH_LONG).show()
            openAccessibilitySettings()
        }, lp(bottom = 12))
        addGuidePicture(R.drawable.guide_block_tap, R.string.setup_block_toast_tap)
        addGuidePicture(R.drawable.guide_block_allow, R.string.setup_step_block)
        addView(setupDetail(getString(R.string.setup_picture_note)).apply { textSize = DalilType.SMALL })
        addView(setupLink(getString(R.string.setup_block_skip_tap)) { openRestrictionMenu() }, lp(top = 6))
    }

    private fun continueRestriction() {
        if (prefs.restrictedStage == 1 && AgentService.instance == null) openRestrictionMenu()
    }

    private fun openRestrictionMenu() {
        prefs.restrictedStage = 2
        Toast.makeText(this, getString(R.string.setup_block_toast_menu, RestrictedSettings.menuLabel(this)), Toast.LENGTH_LONG).show()
        openAppInfo()
    }

    /** A marked screenshot of the Settings screen that the user sees next. */
    private fun LinearLayout.addGuidePicture(picture: Int, description: Int) {
        addView(ImageView(this@MainActivity).apply {
            setImageResource(picture)
            adjustViewBounds = true
            contentDescription = getString(description)
            background = rounded(Color.WHITE, 14f)
            foreground = rounded(Color.TRANSPARENT, 14f, strokeSubtle)
            clipToOutline = true
        }, lp(bottom = 8))
    }

    /** Asks GitHub for the newest version at most twice a day, or at once when the user asks. */
    private fun checkForUpdate(asked: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!asked && now - prefs.updateCheckedAt < Updates.CHECK_EVERY_MS) return
        scope.launch {
            val latest = Updates.latest()
            if (latest != null) {
                prefs.updateCheckedAt = now
                prefs.latestVersion = latest
                if (asked) prefs.laterVersion = ""
                renderUpdateCard()
            }
            if (asked) Toast.makeText(this@MainActivity, getString(when {
                latest == null -> R.string.update_no_answer
                Updates.isNewer(latest, BuildConfig.VERSION_NAME) -> R.string.update_title
                else -> R.string.update_none
            }, latest), Toast.LENGTH_LONG).show()
        }
    }

    private fun renderUpdateCard() {
        updateBox.removeAllViews()
        val latest = prefs.latestVersion
        val state = UpdateInstaller.state
        val show = (Updates.isNewer(latest, BuildConfig.VERSION_NAME) || state.phase != UpdateInstaller.Phase.Idle) &&
            prefs.laterVersion != latest && AgentService.instance?.sessionOn != true
        updateBox.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        updateBox.addView(card().apply {
            addView(TextView(this@MainActivity).apply {
                text = getString(R.string.update_title, latest); textSize = DalilType.SUBTITLE
                setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
            }, lp(bottom = 4))
            when (state.phase) {
                UpdateInstaller.Phase.Downloading, UpdateInstaller.Phase.Verifying -> {
                    addView(setupDetail(if (state.phase == UpdateInstaller.Phase.Verifying) {
                        getString(R.string.update_verifying)
                    } else {
                        getString(
                            R.string.update_progress,
                            megabytes(state.done),
                            if (state.total > 0) megabytes(state.total) else "?",
                            (state.fraction * 100).toInt(),
                        )
                    }), lp(bottom = 8))
                    addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 1000
                        progress = (state.fraction * 1000).toInt()
                        isIndeterminate = state.phase == UpdateInstaller.Phase.Verifying || state.total <= 0
                    }, lp(bottom = 8))
                    addView(setupLink(getString(R.string.update_cancel)) { UpdateInstaller.cancel() })
                }
                UpdateInstaller.Phase.Ready, UpdateInstaller.Phase.NeedsPermission -> {
                    addView(setupDetail(if (state.phase == UpdateInstaller.Phase.NeedsPermission) {
                        getString(R.string.update_allow_install)
                    } else {
                        getString(R.string.update_ready)
                    }), lp(bottom = 10))
                    val apk = state.apk
                    if (apk != null) addView(pillButton(getString(R.string.update_install_now), accentBlue) {
                        if (!UpdateInstaller.install(this@MainActivity, apk)) renderUpdateCard()
                    })
                }
                UpdateInstaller.Phase.Failed -> {
                    // Plain language only: an HTTP code or a check name means nothing to the person reading it.
                    val message = when (state.note) {
                        "signature" -> getString(R.string.update_failed_signature)
                        "not an apk", "wrong package", "download digest", "patch digest" ->
                            getString(R.string.update_failed_broken)
                        else -> getString(R.string.update_failed_net)
                    }
                    addView(setupDetail(message), lp(bottom = 10))
                    addView(pillButton(getString(R.string.update_retry), accentBlue) {
                        prefs.latestVersion?.let { UpdateInstaller.start(this@MainActivity, it) }
                    })
                    addView(setupLink(getString(R.string.update_open_link)) {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updates.APK_URL)))
                    }, lp(top = 6))
                }
                UpdateInstaller.Phase.Idle -> {
                    addView(setupDetail(getString(R.string.update_desc)), lp(bottom = 10))
                    addView(pillButton(getString(R.string.update_button), accentBlue) {
                        prefs.latestVersion?.let { UpdateInstaller.start(this@MainActivity, it) }
                    })
                }
            }
            addView(setupLink(getString(R.string.btn_not_now)) {
                prefs.laterVersion = latest; UpdateInstaller.cancel(); renderUpdateCard()
            }, lp(top = 6))
        }, lp(bottom = 14))
    }

    private fun megabytes(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)

    private fun batteryTipCard() = card().apply {
        addView(TextView(this@MainActivity).apply {
            text = getString(R.string.battery_tip_title); textSize = DalilType.LABEL
            setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
        }, lp(bottom = 4))
        addView(setupDetail(getString(R.string.battery_tip_desc)), lp(bottom = 10))
        addView(pillButton(getString(R.string.btn_allow), accentBlue) { requestUnrestrictedBattery() })
        addView(setupLink(getString(R.string.btn_not_now)) { prefs.dismissedBatteryTip = true; refresh() }, lp(top = 6))
    }

    private fun setupDetail(s: String) = TextView(this).apply {
        text = s; textSize = DalilType.BODY; setTextColor(textMuted); setLineSpacing(dp(2f).toFloat(), 1f)
    }

    private fun setupLink(s: String, onClick: () -> Unit) = TextView(this).apply {
        text = s; textSize = DalilType.BODY; gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD); setTextColor(accentBlueDeep)
        setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        setOnClickListener { it.dalilPressFeedback(); onClick() }
    }

    private fun renderShortcutTip(access: Boolean, mic: Boolean) {
        shortcutTipBox.removeAllViews()
        val batteryCardShows = !isBatteryUnrestricted() && !prefs.dismissedBatteryTip
        if (!access || !mic || !prefs.hasActiveCredentials || prefs.dismissedShortcutTip || batteryCardShows) {
            shortcutTipBox.visibility = View.GONE
            return
        }
        shortcutTipBox.visibility = View.VISIBLE
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(TextView(this).apply {
            text = getString(R.string.tile_tip)
            textSize = DalilType.BODY
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(accentBlueDeep)
            setPadding(dp(8f), 0, dp(4f), 0)
            setOnClickListener { addQuickSettingsTile() }
        })
        row.addView(iconView(R.drawable.ic_close, textHint).apply {
            contentDescription = getString(R.string.btn_not_now)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener { prefs.dismissedShortcutTip = true; refresh() }
        }, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        shortcutTipBox.addView(row, lp(top = 6))
    }

    /** Android asks the user, then adds the tile. The tip goes away when the tile is there. */
    private fun addQuickSettingsTile() {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, R.string.shortcut_tip_desc, Toast.LENGTH_LONG).show()
            return
        }
        val bar = getSystemService(StatusBarManager::class.java) ?: return
        bar.requestAddTileService(
            ComponentName(this, StartTile::class.java),
            getString(R.string.app_name),
            Icon.createWithResource(this, R.drawable.ic_mic),
            mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                prefs.dismissedShortcutTip = true
                refresh()
            } else if (result >= StatusBarManager.TILE_ADD_REQUEST_ERROR_MISMATCHED_PACKAGE) {
                Toast.makeText(this, R.string.shortcut_tip_desc, Toast.LENGTH_LONG).show()
            }
        }
    }



    private fun showHelpDialog() {
        DalilAlert(this).setTitle(R.string.setup_help).setMessage(R.string.setup_help_body)
            .setPositiveButton(R.string.btn_open_app_settings) { _, _ -> openAppInfo() }
            .setNeutralButton(R.string.help_preview) { _, _ ->
                val report = "Dalil " + num(BuildConfig.VERSION_NAME) + " · Android API " + Num.localize(android.os.Build.VERSION.SDK_INT.toString(), prefs.appLanguage == Strings.LANG_AR) +
                    "\nControls: " + (AgentService.instance != null) +
                    "\nMicrophone permission: " + (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) +
                    "\nType only: " + (prefs.micMode == "type") + "\nTap verified: " + prefs.tapChecked +
                    (AgentService.lastFault?.let { "\nLast code: ${it.label}" } ?: "") +
                    if (prefs.verifiedTapMs >= 0) "\nPD_METRIC test_tap_ms=" + prefs.verifiedTapMs + " ok=1" else ""
                DalilAlert(this).setTitle(R.string.help_preview).setMessage(report)
                    .setPositiveButton(R.string.help_copy) { _, _ ->
                        getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText("Dalil", report))
                    }.setNegativeButton(android.R.string.cancel, null).show()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /**
     * The bottom bar. Three items in the owner's order, read right to left in Arabic: home at the right
     * edge, the report in the middle, the settings at the left. One copper bar marks where you are and it
     * slides to the next item instead of blinking out and back.
     */
    private fun buildNavBar(): View {
        navHost = android.widget.FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(4f), 0, dp(8f))
        }
        navIndicator = View(this).apply {
            background = rounded(accentBlue, 999f)
            alpha = 0.92f
        }
        navHost.addView(navIndicator, android.widget.FrameLayout.LayoutParams(dp(26f), dp(3f)))
        navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Triple(R.drawable.nav_home, R.string.nav_home, 0),
            Triple(R.drawable.nav_report, R.string.nav_report, 1),
            Triple(R.drawable.nav_settings, R.string.nav_settings, 2),
        ).forEach { (icon, label, index) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(8f), 0, dp(8f))
                isClickable = true
                contentDescription = getString(label)
                setOnClickListener { onNavTap(index) }
            }
            val glyph = iconView(icon, onMarbleSoft).apply {
                layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val caption = TextView(this).apply {
                text = getString(label)
                textSize = DalilType.MICRO
                gravity = Gravity.CENTER
                setTextColor(onMarbleSoft)
                includeFontPadding = false
            }
            item.addView(glyph)
            item.addView(caption, lp(top = 3))
            navIcons.add(glyph)
            navLabels.add(caption)
            navRow.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        navHost.addView(navRow, android.widget.FrameLayout.LayoutParams(-1, -2))
        // Position on every layout, not only once: rotation, a font-size change and the first frame all
        // move the items, and the bar has to be under the right one in each of them.
        navHost.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeIndicator(false) }
        navHost.post { placeIndicator(false) }
        paintNav(navAt, pop = false)
        return navHost
    }

    private fun onNavTap(index: Int) {
        // The report is its own screen, so it opens the way «تقرير اليوم» already opens it.
        if (index == 1) {
            startActivity(Intent(this@MainActivity, ReportActivity::class.java))
            return
        }
        if (index == navAt) return
        val direction = if (index > navAt) 1 else -1
        navAt = index
        paintNav(index)
        setSettingsVisible(index == 2, sync = true)
        // The page arrives from the side it was travelling from: a short slide and a fade, never a cut.
        val incoming: View = if (index == 0) cockpitPage else settingsPage
        incoming.alpha = 0f
        incoming.translationX = (direction * dp(22f)).toFloat()
        incoming.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(380)
            .setInterpolator(Motion.EMPHASIZED_DECELERATE)
            .start()
    }

    private fun paintNav(active: Int, pop: Boolean = true) {
        navIcons.forEachIndexed { i, glyph ->
            val on = i == active
            // The icon and its word are the same colour on the same item, so the bar never shows a
            // copper icon over a cream label.
            glyph.setColorFilter(if (on) accentBlue else onMarbleSoft)
            navLabels.getOrNull(i)?.setTextColor(if (on) accentBlue else onMarbleSoft)
        }
        if (pop) navIcons.getOrNull(active)?.let { glyph ->
            glyph.animate().scaleX(1.06f).scaleY(1.06f).setDuration(160)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE).withEndAction {
                    glyph.animate().scaleX(1f).scaleY(1f).setDuration(280)
                        .setInterpolator(Motion.EMPHASIZED_DECELERATE).start()
                }.start()
        }
    }

    private fun placeIndicator(animate: Boolean) {
        if (navRow.childCount == 0) return
        val item = navRow.getChildAt(navAt) ?: return
        if (item.width == 0) return
        val width = dp(26f)
        val params = navIndicator.layoutParams as android.widget.FrameLayout.LayoutParams
        if (params.width != width) {
            params.width = width
            navIndicator.layoutParams = params
        }
        val x = item.left + (item.width - width) / 2f
        val y = (navRow.top + navRow.height - dp(5f)).toFloat()
        if (animate) {
            navIndicator.animate()
                .x(x)
                .y(y)
                .setDuration(360)
                .setInterpolator(Motion.EMPHASIZED_DECELERATE)
                .start()
        } else {
            navIndicator.x = x
            navIndicator.y = y
        }
    }

    private fun showModelSheet() {
        ModelSheet(
            this, prefs, scope, chatGptAuth, skydiveAuth,
            onChanged = { refresh() },
            onAllOpenRouterModels = { showOpenRouterModelPicker(isBackup = false) },
            onMoreSettings = { setSettingsVisible(true) },
        ).show()
    }

    private fun renderFaultCard() {
        faultCardBox.removeAllViews()
        val fault = AgentService.lastFault
        if (fault == null) {
            faultCardBox.visibility = View.GONE
            return
        }
        faultCardBox.visibility = View.VISIBLE
        val cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = dalilCardDrawable(d, DalilRadius.DIALOG, 0x66C0392B, 0xEEFFFFFF.toInt())
            applySkyElevation(4f, 0x33C0392B)
        }
        val titleRes = when (fault.code) {
            60 -> R.string.fault_pd60_title
            61 -> R.string.fault_pd61_title
            62 -> R.string.fault_pd62_title
            63 -> R.string.fault_pd63_title
            65 -> R.string.fault_pd65_title
            else -> R.string.fault_pd64_title
        }
        val stepsRes = when (fault.code) {
            60 -> R.string.fault_pd60_steps
            61 -> R.string.fault_pd61_steps
            62 -> R.string.fault_pd62_steps
            63 -> R.string.fault_pd63_steps
            65 -> R.string.fault_pd65_steps
            else -> R.string.fault_pd64_steps
        }
        val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        headerRow.addView(TextView(this).apply {
            text = getString(titleRes, fault.provider)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        headerRow.addView(TextView(this).apply {
            text = "✕"
            textSize = DalilType.BODY
            setTextColor(textMuted)
            setPadding(dp(8f), 0, 0, 0)
            setOnClickListener { AgentService.clearFault(); refresh() }
        })
        cardBox.addView(headerRow, lp(bottom = 4))
        cardBox.addView(TextView(this).apply {
            text = fault.detail
            textSize = DalilType.SMALL
            setTextColor(textPrimary)
        }, lp(bottom = 4))
        cardBox.addView(mutedText(getString(stepsRes)), lp(bottom = 10))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val (actionText, actionClick) = when (fault.fix) {
            SessionFault.Fix.SWITCH_ASSISTANT -> getString(R.string.fault_action_switch_assistant) to {
                AgentService.clearFault()
                refresh()
                showModelSheet()
            }
            SessionFault.Fix.TYPE_ONLY -> getString(R.string.link_type_instead) to {
                prefs.micMode = "type"
                AgentService.clearFault()
                AgentService.instance?.applySettings()
                refresh()
            }
            SessionFault.Fix.CHECK_CONTROLS -> getString(R.string.btn_enable_controls) to {
                AgentService.clearFault()
                openAccessibilitySettings()
            }
            SessionFault.Fix.RETRY -> getString(R.string.fault_action_try_again) to {
                AgentService.clearFault()
                handleStartOrStopTap()
            }
        }
        btnRow.addView(TextView(this).apply {
            text = actionText
            textSize = DalilType.SMALL
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            background = dalilGradientPill(d, DalilPalette.accent(darkNow), DalilPalette.accent(darkNow))
            setOnClickListener { actionClick() }
        })
        cardBox.addView(btnRow)
        faultCardBox.addView(cardBox)
    }

    // ---- Contextual Provider Selector (Shows ONLY selected provider's settings!) ----

    private fun providerTag(id: String): String = when (id) {
        "skydive" -> getString(if (prefs.skydiveSignedIn) R.string.provider_tag_connected else R.string.provider_tag_skydive_webrtc)
        "gemini_live" -> getString(R.string.provider_tag_free_voice_vision)
        "openai_realtime" -> getString(if (prefs.openaiKey != null) R.string.provider_tag_voice_vision else R.string.provider_tag_api_key)
        "openrouter" -> getString(if (prefs.openrouterKey != null) R.string.provider_tag_ready else R.string.provider_tag_100_models)
        "chatgpt" -> getString(if (prefs.chatGptSignedIn) R.string.provider_tag_connected else R.string.provider_tag_your_plan)
        "deepseek" -> getString(if (prefs.deepseekKey != null) R.string.provider_tag_ready else R.string.provider_tag_api_key)
        "gemini_flash" -> getString(R.string.provider_tag_free_api)
        else -> getString(R.string.provider_tag_local_bridge)
    }

    private fun renderProviders() {
        providerChips.removeAllViews()
        // The list and its order come from Assistants, so this page and the sheet's strip are the
        // same list in the same order; only the state line under each name is local.
        val items = Assistants.all.map { Triple(it.id, it.title, providerTag(it.id)) }
        for ((id, title, tag) in items) {
            val active = prefs.provider == id
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                minimumHeight = dp(DalilSpace.ROW_MIN_HEIGHT.toFloat())
                background = rounded(
                    if (active) 0x1D177E70 else Color.TRANSPARENT,
                    14f,
                    if (active) 0x66177E70 else 0
                )
                setOnClickListener {
                    prefs.provider = id
                    if ((id == "skydive" || id == "gemini_live" || id == "openai_realtime") && prefs.micMode == "smart") {
                        prefs.micMode = "live"
                    }
                    AgentService.instance?.applySettings()
                    refresh()
                }
            }
            row.layoutDirection = if (Strings.isRtl(prefs.appLanguage)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            // The mark, then the name with its state on the next line inside the SAME text view. One
            // text block cannot drift away from its own second line, which is what two stacked
            // children kept doing in an RTL row.
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) accentBlue else withAlphaMode(textPrimary, 0x26))
                }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(10f), dp(10f)).apply { marginEnd = dp(12f) })
            // A right-to-left mark opens each line, so a Latin provider name keeps the row's own
            // direction instead of flipping its line to the left edge.
            val firstLine = "\u200F$title"
            val label = android.text.SpannableString("$firstLine\n\u200F$tag")
            label.setSpan(
                android.text.style.StyleSpan(if (active) Typeface.BOLD else Typeface.NORMAL),
                0, firstLine.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            label.setSpan(
                android.text.style.AbsoluteSizeSpan(DalilType.SMALL.toInt(), true),
                firstLine.length + 1, label.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            label.setSpan(
                android.text.style.ForegroundColorSpan(if (active) accentBlueDeep else textMuted),
                firstLine.length + 1, label.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            row.addView(TextView(this).apply {
                text = label
                // VIEW_START, not START: a Latin name resolves its own paragraph direction to LTR,
                // so gravity alone would leave it stranded at the left edge of an Arabic row.
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                gravity = Gravity.START
                textSize = DalilType.LABEL
                setTextColor(textPrimary)
                setLineSpacing(dp(3f).toFloat(), 1f)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            providerChips.addView(row, lp(bottom = 4))
        }

        // Contextual config panel for ONLY the chosen provider.
        providerConfig.removeAllViews()
        providerConfig.addView(divider(), lp(bottom = 10))
        when (prefs.provider) {
            "skydive" -> {
                val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val signBtn = pillButton(
                    getString(if (prefs.skydiveSignedIn) R.string.skydive_reconnect else R.string.skydive_sign_in),
                    accentGreen,
                ) {
                    scope.launch {
                        Toast.makeText(this@MainActivity, getString(R.string.skydive_opening), Toast.LENGTH_SHORT).show()
                        runCatching { skydiveAuth.signIn(this@MainActivity) }
                            .onSuccess {
                                Toast.makeText(this@MainActivity, getString(R.string.skydive_signed_in), Toast.LENGTH_SHORT).show()
                                AgentService.instance?.applySettings()
                                refresh()
                            }
                            .onFailure { Toast.makeText(this@MainActivity, it.message, Toast.LENGTH_LONG).show() }
                    }
                }
                btnRow.addView(signBtn, LinearLayout.LayoutParams(0, -2, 1f))
                if (prefs.skydiveSignedIn) {
                    btnRow.addView(pillButton(getString(R.string.btn_sign_out), accentRed) {
                        skydiveAuth.signOut()
                        AgentService.instance?.applySettings()
                        refresh()
                    }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8f) })
                }
                providerConfig.addView(btnRow, lp(bottom = 8))
                providerConfig.addView(mutedText(getString(R.string.skydive_note)))
            }
            "openai_realtime" -> {
                val models = listOf("gpt-realtime-2.1", "gpt-realtime-2.1-mini", "gpt-realtime-2")
                val bar = segmentedContainer()
                (models + prefs.openaiRealtimeModel).distinct().forEach { m ->
                    bar.addView(segmentBtn(m.removePrefix("gpt-"), prefs.openaiRealtimeModel == m) {
                        prefs.openaiRealtimeModel = m
                        AgentService.instance?.applySettings()
                        refresh()
                    })
                }
                providerConfig.addView(bar, lp(bottom = 6))
                providerConfig.addView(mutedText(getString(R.string.openai_rt_desc)), lp(bottom = 10))
                val key = cleanInput(getString(if (prefs.openaiKey != null) R.string.hint_key_saved_update else R.string.hint_openai_key), "", secret = true)
                providerConfig.addView(keySaveRow(key, getString(R.string.btn_save)) {
                    key.text.toString().trim().takeIf { it.isNotEmpty() }?.let {
                        prefs.openaiKey = it; key.setText(""); key.hint = getString(R.string.hint_key_saved)
                        AgentService.instance?.applySettings()
                        Toast.makeText(this, getString(R.string.toast_openai_key_saved), Toast.LENGTH_SHORT).show()
                        renderProviders()
                    }
                })
            }
            "openrouter" -> {
                val savedKey = prefs.openrouterKey
                val hint = if (!savedKey.isNullOrBlank()) {
                    getString(R.string.hint_key_saved_last4_fmt, savedKey.takeLast(4))
                } else {
                    getString(R.string.hint_openrouter_key)
                }
                val keyField = cleanInput(hint, "", secret = true)
                providerConfig.addView(keySaveRow(keyField, getString(R.string.btn_save)) {
                    keyField.text.toString().trim().takeIf { it.isNotEmpty() }?.let {
                        prefs.openrouterKey = it
                        keyField.setText("")
                        AgentService.instance?.applySettings()
                        Toast.makeText(this, getString(R.string.toast_openrouter_key_saved), Toast.LENGTH_SHORT).show()
                        renderProviders()
                    }
                }, lp(bottom = 6))
                val keyActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                keyActions.addView(TextView(this).apply {
                    text = getString(R.string.link_get_openrouter_key)
                    textSize = DalilType.SMALL
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(accentBlueDeep)
                    setPadding(0, dp(4f), dp(12f), dp(4f))
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                    setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://openrouter.ai/keys"))) }
                })
                if (!savedKey.isNullOrBlank()) {
                    keyActions.addView(TextView(this).apply {
                        text = getString(R.string.btn_remove)
                        textSize = DalilType.SMALL
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(accentRed)
                        setPadding(dp(8f), dp(4f), 0, dp(4f))
                        setOnClickListener {
                            prefs.openrouterKey = null
                            Toast.makeText(this@MainActivity, getString(R.string.toast_key_removed), Toast.LENGTH_SHORT).show()
                            renderProviders()
                        }
                    })
                }
                providerConfig.addView(keyActions, lp(bottom = 6))
                addOpenRouterModelPickers()
                addThinkingPicker()
            }
            "chatgpt" -> {
                val btn = pillButton(
                    getString(if (prefs.chatGptSignedIn) R.string.btn_sign_out else R.string.btn_signin_chatgpt),
                    if (prefs.chatGptSignedIn) DalilPalette.DETAIL else DalilPalette.accent(darkNow)
                ) {
                    if (prefs.chatGptSignedIn) {
                        scope.launch { chatGptAuth.signOut(); refresh() }
                    } else {
                        scope.launch {
                            Toast.makeText(this@MainActivity, getString(R.string.toast_opening_chatgpt), Toast.LENGTH_SHORT).show()
                            runCatching { chatGptAuth.signIn(this@MainActivity) }
                                .onSuccess { refresh() }
                                .onFailure { Toast.makeText(this@MainActivity, it.message, Toast.LENGTH_LONG).show() }
                        }
                    }
                }
                providerConfig.addView(btn, lp(bottom = 8))
                addChatGptModelPickers()
                addThinkingPicker()
                providerConfig.addView(mutedText(getString(R.string.skydive_desktop)).apply {
                    setOnClickListener {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://help.openai.com/en/articles/20001745-using-skydive-on-mac-and-windows")))
                    }
                })
            }
            "gemini_live", "gemini_flash" -> {
                if (prefs.provider == "gemini_live") {
                    val models = listOf("gemini-live-1", "gemini-4-live")
                    val bar = segmentedContainer()
                    (models + prefs.geminiLiveModel).distinct().forEach { m ->
                        bar.addView(segmentBtn(m, prefs.geminiLiveModel == m) {
                            prefs.geminiLiveModel = m
                            AgentService.instance?.applySettings()
                            refresh()
                        })
                    }
                    providerConfig.addView(bar, lp(bottom = 6))
                    providerConfig.addView(mutedText(getString(R.string.live_reasoning)))
                    val reasoning = segmentedContainer()
                    listOf("MINIMAL" to R.string.live_minimal, "LOW" to R.string.live_low, "MEDIUM" to R.string.live_medium).forEach { (level, label) ->
                        reasoning.addView(segmentBtn(getString(label), prefs.geminiLiveReasoning == level) {
                            prefs.geminiLiveReasoning = level
                            AgentService.instance?.applySettings()
                            renderProviders()
                        })
                    }
                    providerConfig.addView(reasoning, lp(bottom = 6))
                    providerConfig.addView(mutedText(getString(when (prefs.geminiLiveModel) {
                        "gemini-live-1" -> R.string.gemini_live_model_1_desc
                        "gemini-4-live" -> R.string.gemini_live_model_4_desc
                        else -> R.string.gemini_live_model_custom_desc
                    })), lp(bottom = 10))
                }
                val key = cleanInput(getString(if (prefs.geminiKey != null) R.string.hint_key_saved_update else R.string.hint_gemini_key), "", secret = true)
                providerConfig.addView(keySaveRow(key, getString(R.string.btn_save)) {
                    key.text.toString().trim().takeIf { it.isNotEmpty() }?.let {
                        prefs.geminiKey = it; key.setText(""); key.hint = getString(R.string.hint_key_saved)
                        Toast.makeText(this, getString(R.string.toast_gemini_key_saved), Toast.LENGTH_SHORT).show()
                    }
                })
                if (prefs.provider == "gemini_flash") addThinkingPicker()
            }
            "deepseek" -> {
                val key = cleanInput(getString(if (prefs.deepseekKey != null) R.string.hint_key_saved_update else R.string.hint_deepseek_key), "", secret = true)
                providerConfig.addView(keySaveRow(key, getString(R.string.btn_save)) {
                    key.text.toString().trim().takeIf { it.isNotEmpty() }?.let {
                        prefs.deepseekKey = it; key.setText(""); key.hint = getString(R.string.hint_key_saved)
                        Toast.makeText(this, getString(R.string.toast_deepseek_key_saved), Toast.LENGTH_SHORT).show()
                    }
                })
                addThinkingPicker()
            }
            "claude" -> {
                val m = cleanInput(getString(R.string.hint_claude_model), prefs.claudeModel)
                val e = cleanInput(getString(R.string.hint_claude_effort), prefs.claudeEffort)
                val u = cleanInput(getString(R.string.hint_bridge_url), prefs.bridgeUrl)
                providerConfig.addView(rowLabel(getString(R.string.label_bridge_model)), lp(top = 4, bottom = 6))
                providerConfig.addView(m, lp(bottom = 12))
                providerConfig.addView(rowLabel(getString(R.string.label_bridge_effort)), lp(bottom = 6))
                providerConfig.addView(e, lp(bottom = 12))
                providerConfig.addView(rowLabel(getString(R.string.label_bridge_url)), lp(bottom = 6))
                providerConfig.addView(u, lp(bottom = 10))
                providerConfig.addView(pillButton(getString(R.string.btn_save), accentBlue, large = false) {
                    prefs.claudeModel = m.text.toString().trim().ifEmpty { "sonnet" }
                    prefs.claudeEffort = e.text.toString().trim().ifEmpty { "low" }
                    prefs.bridgeUrl = u.text.toString().trim().ifEmpty { "http://127.0.0.1:8765" }
                    Toast.makeText(this, getString(R.string.toast_saved), Toast.LENGTH_SHORT).show()
                })
            }
        }
        // Global Automatic Backup Failover selector (for all turn-based providers)
        if (prefs.provider != "skydive" && prefs.provider != "gemini_live" && prefs.provider != "openai_realtime") {
            addBackupProviderPicker()
        }
    }

    // ---- Segmented Voice & TTS Controls ----

    private fun renderHomeSetup() {
        if (!this::homeMicBar.isInitialized) return
        homeMicBar.removeAllViews()
        listOf(
            "smart" to getString(R.string.mic_smart),
            "wake" to getString(R.string.mic_wake),
            "live" to getString(R.string.mic_live),
            "type" to getString(R.string.mic_type),
        ).forEach { (id, label) ->
            homeMicBar.addView(segmentBtn(label, prefs.micMode == id) {
                prefs.micMode = id
                AgentService.instance?.applySettings()
                refresh()
            })
        }
        homeModelPill.text = Assistants.provider(prefs.provider).title
        homeModelPill.contentDescription = getString(R.string.section_model)
        // The choices behind the row: the same list and the same order the sheet and settings read.
        val micName = getString(
            when (prefs.micMode) {
                "wake" -> R.string.mic_wake
                "live" -> R.string.mic_live
                "type" -> R.string.mic_type
                else -> R.string.mic_smart
            },
        )
        homeMicPill.text = micName
        homeMicPill.contentDescription = getString(R.string.label_listening)
    }

    private fun renderVoiceControls() {
        renderHomeSetup()
        micBar.removeAllViews()
        listOf(
            "smart" to getString(R.string.mic_smart),
            "wake" to getString(R.string.mic_wake),
            "live" to getString(R.string.mic_live),
            "type" to getString(R.string.mic_type),
        ).forEach { (id, label) ->
            micBar.addView(segmentBtn(label, prefs.micMode == id) {
                prefs.micMode = id
                AgentService.instance?.applySettings()
                refresh()
            })
        }
        micHint.text = getString(when (prefs.micMode) {
            "wake" -> R.string.mic_hint_wake
            "live" -> R.string.mic_hint_live
            "type" -> R.string.mic_hint_type
            else -> R.string.mic_hint_smart
        })

        busyBar.removeAllViews()
        listOf("steer" to getString(R.string.busy_steer), "queue" to getString(R.string.busy_queue)).forEach { (id, label) ->
            busyBar.addView(segmentBtn(label, prefs.whileBusy == id) {
                prefs.whileBusy = id
                renderVoiceControls()
            })
        }
        busyHint.text = getString(if (prefs.whileBusy == "queue") R.string.busy_queue_hint else R.string.busy_steer_hint)

        langBar.removeAllViews()
        val autoLabel = getString(R.string.lang_auto)
        val currentLangCode = prefs.languageMode
        val currentLangDisplay = VoiceLanguages.displayName(currentLangCode, autoLabel)
        // The picker shows each language in its own name; the sentence around it speaks the screen's language.
        val hintLang = if (resources.configuration.locales[0].language == "ar") currentLangDisplay
            else VoiceLanguages.englishName(currentLangCode)
        langBar.addView(pickerField(currentLangDisplay) {
            val presets = VoiceLanguages.presets
            val labels = presets.map { opt ->
                when {
                    opt.code == VoiceLanguages.AUTO_CODE -> autoLabel
                    opt.nativeName.equals(opt.englishName, ignoreCase = true) -> opt.nativeName
                    else -> "${opt.nativeName} (${opt.englishName})"
                }
            } + getString(R.string.option_other_language)
            val checked = presets.indexOfFirst { it.code == currentLangCode }
            DalilAlert(this)
                .setTitle(getString(R.string.dialog_voice_language_title))
                .setSingleChoiceItems(labels.toTypedArray(), checked) { d, which ->
                    d.dismiss()
                    if (which < presets.size) {
                        prefs.languageMode = presets[which].code
                        AgentService.instance?.applySettings()
                        refresh()
                    } else {
                        askCustomVoiceLanguage()
                    }
                }
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show()
        })
        langHint.text = if (currentLangCode == VoiceLanguages.AUTO_CODE) {
            getString(R.string.lang_hint_auto)
        } else {
            getString(R.string.lang_hint_locked_fmt, hintLang)
        }

        pauseBar.removeAllViews()
        val pauses = listOf(800, 1200, 1800, 2500)
        (pauses + prefs.pauseMs).distinct().sorted().forEach { ms ->
            pauseBar.addView(segmentBtn(getString(R.string.pause_seconds_fmt, ms / 1000f), prefs.pauseMs == ms) {
                prefs.pauseMs = ms
                renderVoiceControls()
            })
        }
        pauseHint.text = getString(when {
            prefs.geminiKey.isNullOrBlank() -> R.string.pause_hint_no_key
            AgentService.instance?.voice?.engineName == "android" -> R.string.pause_hint_android_fallback
            else -> R.string.pause_hint_gemini
        })

        ttsBar.removeAllViews()
        listOf(
            "off" to getString(R.string.tts_off),
            "gemini_tts" to getString(R.string.tts_gemini),
            "system" to getString(R.string.tts_system),
        ).forEach { (id, label) ->
            ttsBar.addView(segmentBtn(label, prefs.ttsMode == id) {
                prefs.ttsMode = id
                renderVoiceControls()
            })
        }
        ttsExtra.removeAllViews()
        if (prefs.ttsMode == "system") {
            ttsExtra.addView(TextView(this).apply {
                text = getString(R.string.link_offline_voice)
                textSize = DalilType.SMALL
                setTextColor(accentBlueDeep)
                setPaddingRelative(dp(2f), dp(4f), 0, dp(4f))
                setOnClickListener {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html")))
                }
            })
        }
    }

    // ---- Compact Permission Rows ----

    private fun renderPermissions() {
        permList.removeAllViews()
        var first = true
        fun add(title: String, granted: Boolean, onClick: () -> Unit) {
            if (granted) return
            if (!first) permList.addView(divider())
            first = false
            permList.addView(accessRow(title, false, onClick))
        }
        // Only what is still missing. A permission that is already on is not shown at all.
        add(getString(R.string.perm_accessibility), AccessibilityState.isEnabled(this)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        add(getString(R.string.perm_microphone), checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        add(getString(R.string.perm_battery), isBatteryUnrestricted()) {
            requestUnrestrictedBattery()
        }
        add(getString(R.string.perm_notifications), PhoneBrain.isEnabled(this)) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        if (first) permList.addView(mutedText(getString(R.string.perms_all_set)))
    }
    private fun rounded(color: Int, radiusDp: Float, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
        if (stroke != 0) setStroke(dp(1f), stroke)
    }

    private fun iconBadge(glyph: String, hue: DalilPalette.Hue, sizeDp: Float = 34f) = TextView(this).apply {
        text = glyph
        textSize = (sizeDp * 0.44f).coerceIn(12f, 16f)
        gravity = Gravity.CENTER
        setTextColor(textPrimary)
        background = dalilBadgeDrawable(d, hue, sizeDp * 0.32f)
    }

    /** The app name, who made it and the version. The notices of the original project live in NOTICE.md. */
    private fun aboutCard() = card().apply {
        addView(TextView(this@MainActivity).apply {
            text = getString(R.string.app_name) + " " + num(BuildConfig.VERSION_NAME)
            textSize = DalilType.BODY
            setTextColor(textMuted)
        }, lp(top = 6))
        addView(TextView(this@MainActivity).apply {
            text = getString(R.string.about_developer)
            textSize = DalilType.BODY
            setTextColor(textMuted)
        }, lp(top = 2))
    }

    /** A small pill that hugs its words: the card's actions are not full-width banners. */
    private fun smallButton(label: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = DalilType.BODY
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        minHeight = 0
        minWidth = 0
        background = dalilGradientPill(d, DalilPalette.accent(darkNow), DalilPalette.accent(darkNow))
        setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = dp(8f) }
        setOnClickListener { it.dalilPressFeedback(); onClick() }
    }


    /** «شغّل دليل» من الكارت: نفس مسار زرار التشغيل، بدون ما يفتح شاشة تانية. */
    private fun startFromCard() {
        val svc = AgentService.instance ?: run { openAccessibilitySettings(); return }
        prefs.sessionWanted = true
        runCatching { svc.resumeAfterBoot() }
            .onFailure { Toast.makeText(this, it.message ?: "…", Toast.LENGTH_SHORT).show() }
        refresh()
    }

    /**
     * «السمع المحلي» in one collapsed line: what it is, how big, and one button. The pack is downloaded
     * once, kept by Android, and used from then on with no key and no network.
     */
    /**
     * «السمع على الجهاز»: tinyasr, the engine that really hears Arabic on this phone. The Android pack above it
     * does not exist for Arabic on this class of device (the phone answers error 12), so this row is the one that
     * turns the microphone into something that works without a network.
     *
     * Everything on it is the truth of the files on disk: whether the model is there, how big it is, which
     * library version reads it, and how far a download got before it stopped.
     */
    private fun tinyAsrRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(switchRow(getString(R.string.switch_tiny_asr), prefs.tinyAsr) {
            prefs.tinyAsr = it
            if (!it) TinyAsrSpeech.forget()
            AgentService.instance?.applySettings()
        })
        addView(mutedText(getString(R.string.hint_tiny_asr)), lp(bottom = 6))
        val state = TextView(this@MainActivity).apply {
            text = num(tinyAsrState())
            textSize = DalilType.SMALL
            setTextColor(textMuted)
        }
        addView(state, lp(bottom = 6))
        val progress = android.widget.ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        addView(progress, lp(bottom = 6))
        val buttons = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        fun refresh() {
            val info = TinyAsrModel.info(this@MainActivity)
            state.text = num(tinyAsrState())
            progress.visibility = View.GONE
            buttons.getChildAt(0)?.visibility = if (info.state == TinyAsrModel.State.READY) View.GONE else View.VISIBLE
            buttons.getChildAt(1)?.visibility = if (info.state == TinyAsrModel.State.MISSING) View.GONE else View.VISIBLE
        }
        val download = smallButton(getString(R.string.tiny_asr_download), accentBlue) {
            progress.visibility = View.VISIBLE
            progress.isIndeterminate = false
            progress.progress = 0
            state.text = getString(R.string.tiny_asr_working, 0)
            // 31 MB over a phone connection: off the main thread, with the byte count the server actually sent.
            Thread({
                val result = TinyAsrModel.download(this@MainActivity) { p ->
                    runOnUiThread {
                        when (p.stage) {
                            TinyAsrModel.STAGE_VERIFY -> {
                                progress.isIndeterminate = true
                                state.text = getString(R.string.tiny_asr_verifying)
                            }
                            TinyAsrModel.STAGE_UNPACK -> {
                                progress.isIndeterminate = true
                                state.text = getString(R.string.tiny_asr_unpacking)
                            }
                            else -> {
                                progress.isIndeterminate = false
                                progress.progress = p.percent
                                state.text = getString(R.string.tiny_asr_working, p.percent)
                            }
                        }
                    }
                }
                runOnUiThread {
                    refresh()
                    val message = if (result.ok) getString(R.string.tiny_asr_done) else tinyAsrFailure(result)
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                    runCatching {
                        ActionLog.of(this@MainActivity).add(
                            LogEntry(System.currentTimeMillis(), "speech", "تنزيل موديل tinyasr: ${result.code} ${result.detail}".trim(), result.ok)
                        )
                    }
                    if (result.ok) {
                        TinyAsrSpeech.forget()
                        TinyAsrSpeech.warmUp(this@MainActivity)
                    }
                }
            }, "Dalil-tinyasr-download").start()
        }
        val remove = smallButton(getString(R.string.tiny_asr_delete), accentBlueDeep) {
            TinyAsrSpeech.forget()
            TinyAsrModel.delete(this@MainActivity)
            runCatching {
                ActionLog.of(this@MainActivity).add(LogEntry(System.currentTimeMillis(), "speech", "مسح موديل tinyasr", true))
            }
            refresh()
        }
        buttons.addView(download)
        buttons.addView(remove)
        addView(buttons, lp(bottom = 4))
        refresh()
    }

    /** The state of the on-device engine, in the words of the screen's language. */
    private fun tinyAsrState(): String {
        if (!TinyAsr.available) return getString(R.string.tiny_asr_unavailable, TinyAsr.loadError ?: "?")
        val info = TinyAsrModel.info(this)
        return when (info.state) {
            TinyAsrModel.State.MISSING -> getString(R.string.tiny_asr_missing)
            TinyAsrModel.State.BROKEN -> getString(R.string.tiny_asr_broken, info.bytes)
            TinyAsrModel.State.READY ->
                getString(R.string.tiny_asr_ready, (info.bytes / (1024 * 1024)).toInt(), TinyAsr.version())
        }
    }

    /** Why a download stopped, said as what happened rather than as an error number. */
    private fun tinyAsrFailure(result: TinyAsrModel.Result): String = when (result.code) {
        "offline" -> getString(R.string.tiny_asr_failed_offline)
        "http" -> getString(R.string.tiny_asr_failed_http, result.detail)
        "short" -> getString(R.string.tiny_asr_failed_short)
        "checksum" -> getString(R.string.tiny_asr_failed_checksum)
        "unpack" -> getString(R.string.tiny_asr_failed_unpack)
        else -> getString(R.string.tiny_asr_failed_io, result.detail)
    }

    /**
     * «التحديثات» as a real element: the current version, what pressing does, and one copper button.
     * The whole card is pressable, so a thumb that lands anywhere on it starts the check.
     */
    private fun updatesCard() = card().apply {
        setOnClickListener { checkForUpdate(asked = true) }
        val row = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        titles.addView(TextView(this@MainActivity).apply {
            text = getString(R.string.settings_updates_title)
            textSize = DalilType.LABEL
            setTextColor(textPrimary)
            setTypeface(typeface, Typeface.BOLD)
        })
        titles.addView(TextView(this@MainActivity).apply {
            text = getString(R.string.settings_updates_body, num(BuildConfig.VERSION_NAME))
            textSize = DalilType.BODY
            setTextColor(textMuted)
        }, lp(top = 3))
        row.addView(titles)
        row.addView(pillButton(getString(R.string.settings_updates_action), accentBlue) {
            checkForUpdate(asked = true)
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8f) })
        addView(row)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        background = dalilCardDrawable(d, DalilSpace.CARD_RADIUS, strokeSubtle, bgCard)
        applySkyElevation(4f)
    }

    /** One heading style for the whole screen: the marker pen behind the words, hugging the text. */
    private fun markedLabel(s: String) = TextView(this).apply {
        text = s
        textSize = DalilType.BODY
        letterSpacing = 0f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(textMuted)
        setPadding(0, 0, 0, 0)
    }

    /** A heading that hugs its words, so the ink is a stroke over the text and never a full-width bar. */
    private fun sectionRow(label: TextView): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        // Professional header: label at the start, a hairline under it. No marker band.
        addView(label, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(View(this@MainActivity).apply {
            setBackgroundColor(strokeSubtle)
        }, LinearLayout.LayoutParams(-1, dp(1f)).apply { topMargin = dp(8f) })
    }

    private fun sectionLabel(s: String): LinearLayout = sectionRow(markedLabel(s))

    /** Numbers stay Latin 0-9 in both interfaces, per the project owner. */
    private fun num(text: String): String = Num.localize(text, prefs.appLanguage == Strings.LANG_AR)

    /** Adaptive reasoning selector for turn-based models. */
    private fun addThinkingPicker() {
        providerConfig.addView(rowLabel(getString(R.string.label_thinking)), lp(top = 10, bottom = 6))
        val bar = segmentedContainer()
        val options = listOf(
            "auto" to getString(R.string.thinking_auto),
            "off" to getString(R.string.thinking_off),
            "low" to getString(R.string.thinking_low),
        )
        for ((value, label) in options) {
            bar.addView(segmentBtn(label, prefs.thinkingMode == value) {
                prefs.thinkingMode = value
                renderProviders()
            })
        }
        providerConfig.addView(bar, lp(bottom = 4))
        providerConfig.addView(mutedText(getString(when (prefs.thinkingMode) {
            "off" -> R.string.thinking_hint_off
            "low" -> R.string.thinking_hint_low
            else -> R.string.thinking_hint_auto
        })), lp(bottom = 6))
    }

    private fun addOpenRouterModelPickers() {
        val models = prefs.openrouterModels
        val mainId = prefs.openrouterModel
        val matchedPreset = OpenRouterPreset.matching(mainId)
        val presetHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        presetHeader.addView(rowLabel(getString(R.string.openrouter_preset_label)), LinearLayout.LayoutParams(0, -2, 1f))
        if (matchedPreset == null) {
            presetHeader.addView(TextView(this).apply {
                text = getString(R.string.openrouter_preset_custom)
                textSize = DalilType.SMALL
                setTextColor(accentBlue)
            })
        }
        providerConfig.addView(presetHeader, lp(top = 4, bottom = 6))
        val presetBar = segmentedContainer()
        listOf(
            OpenRouterPreset.FASTEST to R.string.openrouter_preset_fastest,
            OpenRouterPreset.BALANCED to R.string.openrouter_preset_balanced,
            OpenRouterPreset.CAREFUL to R.string.openrouter_preset_careful,
        ).forEach { (preset, labelRes) ->
            presetBar.addView(segmentBtn(getString(labelRes), matchedPreset == preset) {
                prefs.openrouterModel = preset.modelId
                if (prefs.openrouterBackupModel.isBlank()) prefs.openrouterBackupModel = preset.backupModelId
                AgentService.instance?.applySettings()
                refresh()
            })
        }
        providerConfig.addView(presetBar, lp(bottom = 10))
        if (OpenRouterStats.requests > 0) {
            val avg = OpenRouterStats.avgStepSeconds?.let { String.format(Locale.US, "%.1fs", it) } ?: "–"
            providerConfig.addView(mutedText(getString(R.string.openrouter_session_tally, OpenRouterStats.requests, avg, OpenRouterStats.totalUsd)), lp(bottom = 4))
        }
        OpenRouterStats.remainingCreditUsd?.let { credit ->
            providerConfig.addView(TextView(this).apply {
                text = getString(R.string.openrouter_credit_remaining, credit)
                textSize = DalilType.SMALL
                setTextColor(accentGreen)
            }, lp(bottom = 8))
        }
        if (!prefs.openrouterKey.isNullOrBlank() && OpenRouterStats.remainingCreditUsd == null) {
            val k = prefs.openrouterKey!!
            scope.launch {
                OpenRouterPlanner(k, mainId).warm("")
                if (OpenRouterStats.remainingCreditUsd != null && prefs.provider == "openrouter") renderProviders()
            }
        }

        val mainInfo = models.firstOrNull { it.id == mainId }
        val mainDisplay = buildString {
            append(mainInfo?.name ?: mainId)
            val price = mainInfo?.pricingLabel
            if (!price.isNullOrBlank()) append("  ·  ").append(price)
        }

        providerConfig.addView(rowLabel(getString(R.string.label_main_model)), lp(top = 4, bottom = 6))
        providerConfig.addView(pickerField(mainDisplay) {
            showOpenRouterModelPicker(isBackup = false)
        }, lp(bottom = 8))

        val backupId = prefs.openrouterBackupModel
        val backupInfo = models.firstOrNull { it.id == backupId }
        val backupDisplay = if (backupId.isBlank()) {
            getString(R.string.option_none)
        } else {
            buildString {
                append(backupInfo?.name ?: backupId)
                val price = backupInfo?.pricingLabel
                if (!price.isNullOrBlank()) append("  ·  ").append(price)
            }
        }
        providerConfig.addView(rowLabel(getString(R.string.label_backup_model)), lp(bottom = 6))
        providerConfig.addView(pickerField(backupDisplay) {
            showOpenRouterModelPicker(isBackup = true)
        }, lp(bottom = 6))

        providerConfig.addView(TextView(this).apply {
            text = getString(R.string.btn_refresh_list)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(accentBlueDeep)
            setPadding(0, dp(8f), 0, dp(8f))
            setOnClickListener {
                text = getString(R.string.btn_refreshing)
                isEnabled = false
                scope.launch {
                    runCatching { OpenRouterCatalog.fetchModels(prefs.openrouterKey) }
                        .onSuccess { fetched ->
                            prefs.openrouterModelsJson = OpenRouterModelInfo.listToJson(fetched)
                            Toast.makeText(this@MainActivity, getString(R.string.toast_models_count, fetched.size), Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(this@MainActivity, it.message, Toast.LENGTH_LONG).show() }
                    renderProviders()
                }
            }
        }, lp(bottom = 4))
    }

    /** Searchable dark OpenRouter model picker with Vision filter, pricing tags, and Custom ID option. */
    private fun showOpenRouterModelPicker(isBackup: Boolean) {
        val allModels = prefs.openrouterModels
        val selectedId = if (isBackup) prefs.openrouterBackupModel else prefs.openrouterModel
        var visionOnly = true
        var query = ""

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(8f))
            setBackgroundColor(Color.TRANSPARENT)
        }
        val searchField = cleanInput(getString(R.string.hint_search_models), "")
        container.addView(searchField, lp(bottom = 8))

        val filterBar = segmentedContainer()
        val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(340f))
            addView(listContainer)
        }

        lateinit var dialog: DalilAlert

        fun renderFilterAndList() {
            filterBar.removeAllViews()
            filterBar.addView(segmentBtn(getString(R.string.filter_vision_only), visionOnly) {
                visionOnly = true
                renderFilterAndList()
            })
            filterBar.addView(segmentBtn(getString(R.string.filter_all_models), !visionOnly) {
                visionOnly = false
                renderFilterAndList()
            })

            listContainer.removeAllViews()
            if (isBackup && query.isBlank()) {
                val noneActive = selectedId.isBlank()
                listContainer.addView(openRouterRow(
                    title = getString(R.string.option_none),
                    subtitle = "",
                    badge = "",
                    active = noneActive
                ) {
                    prefs.openrouterBackupModel = ""
                    AgentService.instance?.applySettings()
                    dialog.dismiss()
                    renderProviders()
                }, lp(bottom = 4))
            }

            val q = query.trim().lowercase(Locale.US)
            val filtered = allModels.filter { m ->
                (!visionOnly || m.supportsVision) &&
                    (q.isEmpty() || m.id.lowercase(Locale.US).contains(q) || m.name.lowercase(Locale.US).contains(q))
            }.take(80)

            if (filtered.isEmpty()) {
                listContainer.addView(mutedText(getString(R.string.empty_model_search)), lp(top = 12, bottom = 12))
            } else {
                for (m in filtered) {
                    val active = m.id == selectedId
                    val badge = buildString {
                        if (m.supportsVision) append(getString(R.string.badge_vision))
                        if (m.pricingLabel.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(m.pricingLabel)
                        }
                    }
                    listContainer.addView(openRouterRow(m.name, m.id, badge, active) {
                        if (isBackup) prefs.openrouterBackupModel = m.id else prefs.openrouterModel = m.id
                        AgentService.instance?.applySettings()
                        dialog.dismiss()
                        refresh()
                    }, lp(bottom = 4))
                }
            }
        }

        container.addView(filterBar, lp(bottom = 10))
        container.addView(scroll, lp(bottom = 8))

        val customBtn = TextView(this).apply {
            text = getString(R.string.option_other_model)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(accentBlueDeep)
            gravity = Gravity.CENTER
            setPadding(dp(8f), dp(8f), dp(8f), dp(4f))
            setOnClickListener {
                dialog.dismiss()
                askCustomOpenRouterModel(isBackup)
            }
        }
        container.addView(customBtn)

        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                query = s?.toString().orEmpty()
                renderFilterAndList()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        dialog = DalilAlert(this)
            .setTitle(getString(if (isBackup) R.string.label_backup_model else R.string.dialog_openrouter_model_title))
            .setView(container)
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .create()
        renderFilterAndList()
        dialog.show()
    }

    private fun openRouterRow(title: String, subtitle: String, badge: String, active: Boolean, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            background = rounded(
                if (active) 0x1D177E70 else bgField,
                12f,
                if (active) accentBlue else strokeSubtle
            )
            setOnClickListener { it.dalilPressFeedback(); onClick() }
            val topRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(TextView(this@MainActivity).apply {
                text = (if (active) "✓ " else "") + title
                textSize = DalilType.BODY
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (active) accentBlueDeep else textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4f) }
            })
            if (badge.isNotBlank()) {
                topRow.addView(TextView(this@MainActivity).apply {
                    text = badge
                    textSize = DalilType.MICRO
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(if (active) accentBlueDeep else accentGreen)
                })
            }
            addView(topRow)
            if (subtitle.isNotBlank()) {
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = DalilType.SMALL
                    setTextColor(textMuted)
                    setPadding(0, dp(0f), 0, 0)
                })
            }
        }

    private fun askCustomOpenRouterModel(isBackup: Boolean) {
        val current = if (isBackup) prefs.openrouterBackupModel else prefs.openrouterModel
        val field = cleanInput("provider/model-id", current)
        DalilAlert(this)
            .setTitle(getString(R.string.dialog_other_model_title))
            .setView(field)
            .setPositiveButton(getString(R.string.btn_use)) { _, _ ->
                val id = field.text.toString().trim()
                if (id.isNotEmpty() || isBackup) {
                    if (isBackup) prefs.openrouterBackupModel = id else prefs.openrouterModel = id
                    AgentService.instance?.applySettings()
                    refresh()
                }
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    private fun backupOptions() = listOf(
            "auto" to getString(R.string.backup_auto),
            "off" to getString(R.string.backup_off),
            "openrouter" to "OpenRouter",
            "gemini_flash" to "Gemini Flash",
            "deepseek" to "DeepSeek",
            "chatgpt" to "ChatGPT",
            "claude" to "Claude",
        )

    private fun addBackupProviderPicker() {
        val options = backupOptions()
        val currentLabel = options.firstOrNull { it.first == prefs.backupProvider }?.second ?: prefs.backupProvider
        providerConfig.addView(divider(), lp(top = 8, bottom = 10))
        providerConfig.addView(rowLabel(getString(R.string.label_backup_provider)), lp(bottom = 6))
        providerConfig.addView(pickerField(currentLabel) {
            val labels = options.map { it.second }.toTypedArray()
            val idx = options.indexOfFirst { it.first == prefs.backupProvider }
            DalilAlert(this)
                .setTitle(getString(R.string.dialog_backup_provider_title))
                .setSingleChoiceItems(labels, idx) { d, which ->
                    d.dismiss()
                    prefs.backupProvider = options[which].first
                    AgentService.instance?.applySettings()
                    refresh()
                }
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show()
        }, lp(bottom = 4))
        providerConfig.addView(mutedText(getString(R.string.hint_backup_provider)), lp(bottom = 4))
    }

    private fun addChatGptModelPickers() {
        val models = prefs.chatGptModels
        val model = prefs.chatGptModel
        val info = models.firstOrNull { it.id == model }
        val efforts = info?.efforts?.ifEmpty { null } ?: ChatGptModelInfo.STANDARD_EFFORTS
        val effort = prefs.chatGptEffectiveEffort(model)

        providerConfig.addView(rowLabel(getString(R.string.label_model)), lp(top = 4, bottom = 6))
        providerConfig.addView(pickerField(info?.name ?: model) {
            val names = models.map { it.name } + getString(R.string.option_other_model)
            DalilAlert(this)
                .setTitle(getString(R.string.dialog_chatgpt_model_title))
                .setSingleChoiceItems(names.toTypedArray(), models.indexOfFirst { it.id == model }) { d, which ->
                    d.dismiss()
                    if (which < models.size) {
                        prefs.chatGptModel = models[which].id
                        AgentService.instance?.applySettings()
                        refresh()
                    } else askCustomChatGptModel()
                }
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show()
        }, lp(bottom = 4))
        val hint = when {
            models.isEmpty() && prefs.chatGptSignedIn -> getString(R.string.hint_no_model_list_refresh)
            models.isEmpty() -> getString(R.string.hint_signin_model_list)
            info == null -> getString(R.string.hint_model_not_in_list)
            else -> info.description
        }
        if (hint.isNotBlank()) providerConfig.addView(mutedText(hint), lp(bottom = 10))

        providerConfig.addView(rowLabel(getString(R.string.label_reasoning)), lp(bottom = 6))
        providerConfig.addView(pickerField(effortLabel(effort)) {
            DalilAlert(this)
                .setTitle(getString(R.string.dialog_reasoning_title))
                .setSingleChoiceItems(efforts.map { effortLabel(it) }.toTypedArray(), efforts.indexOf(effort)) { d, which ->
                    d.dismiss()
                    prefs.setChatGptEffort(model, efforts[which])
                    AgentService.instance?.applySettings()
                    renderProviders()
                }
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show()
        }, lp(bottom = 4))
        providerConfig.addView(mutedText(getString(R.string.hint_reasoning_slower)), lp(bottom = 8))

        if (prefs.chatGptSignedIn) {
            providerConfig.addView(TextView(this).apply {
                text = getString(R.string.btn_refresh_list); textSize = DalilType.BODY; setTypeface(typeface, Typeface.BOLD)
                setTextColor(accentBlueDeep); setPadding(0, dp(8f), 0, dp(8f))
                setOnClickListener {
                    text = getString(R.string.btn_refreshing); isEnabled = false
                    scope.launch {
                        runCatching { chatGptAuth.refreshModels() }
                            .onSuccess { Toast.makeText(this@MainActivity, getString(R.string.toast_models_count, it.size), Toast.LENGTH_SHORT).show() }
                            .onFailure { Toast.makeText(this@MainActivity, it.message, Toast.LENGTH_LONG).show() }
                        renderProviders()
                    }
                }
            }, lp(bottom = 4))
        }
    }

    private fun askCustomVoiceLanguage() {
        val initial = if (prefs.languageMode == VoiceLanguages.AUTO_CODE) "" else prefs.languageMode
        val field = cleanInput(getString(R.string.hint_custom_language_code), initial)
        DalilAlert(this)
            .setTitle(getString(R.string.dialog_other_language_title))
            .setView(field)
            .setPositiveButton(getString(R.string.btn_use)) { _, _ ->
                val raw = field.text.toString().trim()
                if (raw.isNotEmpty()) {
                    prefs.languageMode = VoiceLanguages.normalize(raw)
                    AgentService.instance?.applySettings()
                    refresh()
                }
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    private fun askCustomChatGptModel() {
        val field = cleanInput(getString(R.string.hint_custom_model_id), prefs.chatGptModel)
        DalilAlert(this)
            .setTitle(getString(R.string.dialog_other_model_title))
            .setView(field)
            .setPositiveButton(getString(R.string.btn_use)) { _, _ ->
                val id = field.text.toString().trim()
                if (id.isNotEmpty()) {
                    prefs.chatGptModel = id
                    AgentService.instance?.applySettings()
                    refresh()
                }
            }
            .setNegativeButton(getString(R.string.btn_cancel), null)
            .show()
    }

    private fun effortLabel(e: String) = when (e.lowercase(Locale.US)) {
        "xhigh" -> getString(R.string.effort_xhigh)
        "high" -> getString(R.string.effort_high)
        "medium" -> getString(R.string.effort_medium)
        "low" -> getString(R.string.effort_low)
        "minimal" -> getString(R.string.effort_minimal)
        "none" -> getString(R.string.effort_none)
        else -> e.replaceFirstChar { it.uppercase() }
    }

    private fun pickerField(value: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        background = dalilCardDrawable(d, DalilRadius.CARD, strokeSubtle, bgField)
        setOnClickListener { it.dalilPressFeedback(); onClick() }
        addView(TextView(this@MainActivity).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            text = value; textSize = DalilType.LABEL; setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        addView(iconView(R.drawable.ic_expand, textMuted).apply {
            layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f))
            scaleType = ImageView.ScaleType.CENTER
        })
    }

    /**
     * The start button's label, with the microphone inside the words: the button is the voice, the
     * field under it is the typing. The icon is an image span rather than a compound drawable so it
     * centres with the text instead of sitting at the button's edge.
     */
    private fun startLabel(text: String, mic: Boolean): CharSequence {
        if (!mic) return text
        val icon = runCatching { getDrawable(R.drawable.ic_mic)?.mutate() }.getOrNull() ?: return text
        icon.setTint(onWarm)
        // The glyph is drawn at roughly the cap height of the word, with one clear space between
        // them, so the icon and the label are one centred group instead of a small mark on a letter.
        val size = dp(22f)
        icon.setBounds(0, 0, size, size)
        val span = android.text.SpannableString("\u00A0\u00A0$text")
        // ALIGN_CENTER puts the glyph's middle on the word's middle. The default bottom alignment is
        // what made the microphone sit low beside «ابدأ».
        span.setSpan(android.text.style.ImageSpan(icon, android.text.style.ImageSpan.ALIGN_CENTER), 0, 1, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    private fun rowLabel(s: String) = TextView(this).apply {
        text = s; textSize = DalilType.LABEL; setTextColor(textPrimary); setTypeface(typeface, Typeface.BOLD)
    }

    private fun mutedText(s: String) = TextView(this).apply {
        text = s; textSize = DalilType.BODY; setTextColor(textMuted); setLineSpacing(0f, 1.2f)
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(strokeSubtle)
        layoutParams = LinearLayout.LayoutParams(-1, dp(1f))
    }

    private fun segmentedContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        background = rounded(withAlphaMode(textPrimary, 0x10), 14f, strokeSubtle)
    }

    private fun segmentBtn(label: String, active: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = DalilType.BODY; gravity = Gravity.CENTER
        setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(if (active) onWarm else textPrimary)
        setPadding(0, dp(8f), 0, dp(8f))
        // The chosen segment is the primary button's own teal in both schemes, with white on it:
        // the lightened dark accent left white at 1.9:1, which is unreadable.
        background = if (active) GradientDrawable().apply {
            cornerRadius = dp(11f).toFloat()
            setColor(DalilPalette.accent(darkNow))
        } else null
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        setOnClickListener { it.dalilPressFeedback(); onClick() }
    }

    private fun accessRow(title: String, enabled: Boolean, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4f), dp(12f), dp(4f), dp(12f))
        minimumHeight = dp(DalilSpace.ROW_MIN_HEIGHT.toFloat())
        setOnClickListener { it.dalilPressFeedback(); onClick() }
        // The label owns the row's start; the state answers it from the far end, with one clear gap
        // on the side that faces the label.
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = DalilType.LABEL
            setTextColor(textPrimary)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        addView(TextView(this@MainActivity).apply {
            text = getString(if (enabled) R.string.status_on else R.string.btn_enable)
            textSize = DalilType.LABEL
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (enabled) accentGreen else accentBlueDeep)
            setPadding(0, 0, dp(12f), 0)
        })
    }

    /**
     * Everything Dalil needs, in one system sheet. Whatever the phone refuses stays visible in the access
     * list as needing approval, and the capability that needs it says so in words instead of failing.
     */
    private fun askAllPermissions() {
        val want = ArrayList<String>()
        fun need(permission: String) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) want += permission
        }
        need(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) need(Manifest.permission.POST_NOTIFICATIONS)
        need(Manifest.permission.READ_CONTACTS)
        need(Manifest.permission.READ_CALENDAR)
        need(Manifest.permission.ACCESS_FINE_LOCATION)
        need(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) need(Manifest.permission.BLUETOOTH_CONNECT)
        need(Manifest.permission.CAMERA)
        if (want.isNotEmpty()) runCatching { requestPermissions(want.toTypedArray(), REQ_ALL) }
    }

    /** «رجّعني للنسخة اللي فاتت»: the kept APK goes to the system installer, which asks the user. */
    private fun rollBackToPrevious() {
        DalilAlert(this)
            .setTitle(R.string.rollback_title)
            .setMessage(R.string.rollback_message)
            .setPositiveButton(R.string.rollback_yes) { _, _ ->
                val ok = runCatching { Rollback.restore(this) }.getOrDefault(false)
                Toast.makeText(this, if (ok) R.string.rollback_started else R.string.rollback_failed, Toast.LENGTH_LONG).show()
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }


    /** «امسح كل حاجة»: one confirmation, then Dalil forgets everything it wrote about the user. */
    private fun wipeEverything() {
        DalilAlert(this)
            .setTitle(R.string.wipe_title)
            .setMessage(R.string.wipe_message)
            .setPositiveButton(R.string.wipe_yes) { _, _ ->
                val removed = Wipe.all(this)
                AgentService.instance?.applySettings()
                refresh()
                Toast.makeText(this, getString(R.string.wipe_done_fmt, removed), Toast.LENGTH_LONG).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun switchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4f), 0, dp(4f))
        addView(TextView(this@MainActivity).apply {
            text = title; textSize = DalilType.LABEL; setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        val sw = DalilSwitch(this@MainActivity)
        sw.setCheckedSilently(checked)
        sw.onChange = { v -> onChange(v) }
        addView(sw, LinearLayout.LayoutParams(dp(48f), dp(28f)))
    }

    private fun cleanInput(hint: String, value: String, secret: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); isSingleLine = true
        setHintTextColor(textHint); setTextColor(textPrimary); textSize = DalilType.BODY
        // The value starts on the same edge as the label above it: VIEW_START, because a Latin value
        // inside an Arabic field would otherwise resolve to the left.
        // The field itself has to be right to left, not only its alignment: a hint follows the
        // view's direction, so an LTR EditText puts an Arabic placeholder at the left edge.
        if (Strings.isRtl(prefs.appLanguage)) {
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        background = dalilCardDrawable(d, DalilRadius.CARD, strokeSubtle, bgField)
        if (secret) maskSecret()
    }

    private fun keySaveRow(field: EditText, btnLabel: String, onSave: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(field, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8f) })
        addView(TextView(this@MainActivity).apply {
            text = btnLabel; textSize = DalilType.BODY; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 1
            minWidth = dp(64f)
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
            background = dalilGradientPill(d, DalilPalette.accent(darkNow), DalilPalette.accent(darkNow), 14f, strokeColor = 0)
            setOnClickListener { onSave() }
        })
    }

    private fun pillButton(label: String, color: Int, large: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = if (large) 16.5f else 15f
        setTextColor(if (color == accentRed) Color.WHITE else onWarm)
        setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
        minHeight = dp((if (large) DalilSize.BUTTON else DalilSize.BUTTON_SECONDARY).toFloat())
        background = when (color) {
            accentBlue -> dalilGradientPill(d, DalilPalette.accent(darkNow), DalilPalette.accent(darkNow), strokeColor = 0)
            accentRed -> dalilGradientPill(d, accentRed, accentRed, strokeColor = 0)
            accentGreen -> dalilGradientPill(d, accentGreen, accentGreen, strokeColor = 0)
            else -> rounded(color, 999f)
        }
        applySkyElevation(if (large) 4f else 2f, withAlphaMode(if (color == accentRed) accentRed else accentBlueDeep, 0x45))
        setPadding(dp(16f), dp(if (large) 16f else 12f), dp(16f), dp(if (large) 16f else 12f))
        setOnClickListener { it.dalilPressFeedback(); onClick() }
    }

    private fun lp(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top.toFloat()); bottomMargin = dp(bottom.toFloat()) }

    private val shareRequest = ShareRequest()

    private companion object {
        const val REQ_MIC_AND_START = 101
        const val REQ_SETUP_MIC = 102
        const val REQ_CONTACTS = 103
        const val REQ_CALENDAR = 104
        const val REQ_LOCATION = 105
        const val REQ_CAMERA = 106
        const val REQ_BLUETOOTH = 107
        const val REQ_ALL = 108
        const val REQ_MEDIA_PROJECTION = 103
        const val STATE_SHOWING_SETTINGS = "showing_settings"
    }
}
