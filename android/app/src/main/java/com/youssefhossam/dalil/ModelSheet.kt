package com.youssefhossam.dalil

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.text.method.PasswordTransformationMethod
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One row in a [showChoices] menu. */
class Choice(val title: String, val detail: String = "", val icon: Int = 0, val selected: Boolean = false, val pick: () -> Unit)

private fun Activity.px(v: Float) = (v * resources.displayMetrics.density).toInt()

fun Activity.iconView(res: Int, tint: Int) = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(tint)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
}

/**
 * Hides an API key while the user types it, but does not declare a password field to the keyboard.
 * vivo replaces the keyboard for password fields with its own protected one, and that one also blocks
 * every screenshot. Accessibility still reports the field as a password.
 */
fun EditText.maskSecret() {
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    transformationMethod = PasswordTransformationMethod.getInstance()
}

/** A rounded menu next to [anchor]. The active row has a check mark. */
fun Activity.showChoices(anchor: View, choices: List<Choice>) {
    val d = resources.displayMetrics.density
    val dark = dalilIsDark(this)
    fun tint(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    val list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = anchor.layoutDirection
        setPadding(px(6f), px(6f), px(6f), px(6f))
    }
    val scroll = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        addView(list)
    }
    val width = px(if (choices.any { it.detail.isNotEmpty() }) 292f else 232f)
    val popup = PopupWindow(scroll, width, WindowManager.LayoutParams.WRAP_CONTENT, true).apply {
        // The popup casts its shadow from the outline of this background.
        setBackgroundDrawable(dalilCardDrawable(d, DalilRadius.CARD, DalilPalette.line(dark), DalilPalette.cardFill(dark)))
        elevation = 10f * d
        isOutsideTouchable = true
    }
    var checkedRow: View? = null
    for (choice in choices) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(48f)
            setPadding(px(12f), px(9f), px(12f), px(9f))
            if (choice.selected) background = GradientDrawable().apply { cornerRadius = 16f * d; setColor(tint(DalilPalette.brand(dark), 0x18)) }
            isSelected = choice.selected
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                popup.dismiss()
                choice.pick()
            }
        }
        if (choice.icon != 0) {
            row.addView(iconView(choice.icon, if (choice.selected) DalilPalette.brandStrong(dark) else DalilPalette.textSecondary(dark)),
                LinearLayout.LayoutParams(px(20f), px(20f)).apply { marginEnd = px(12f) })
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = choice.title
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START // a Latin name in an Arabic row
            textSize = DalilType.LABEL
            setTextColor(DalilPalette.textPrimary(dark))
            setTypeface(typeface, if (choice.selected) Typeface.BOLD else Typeface.NORMAL)
        })
        if (choice.detail.isNotEmpty()) texts.addView(TextView(this).apply {
            text = choice.detail
            textSize = DalilType.SMALL
            setTextColor(DalilPalette.textSecondary(dark))
        })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (choice.selected) {
            checkedRow = row
            row.addView(iconView(R.drawable.ic_check, DalilPalette.brandStrong(dark)), LinearLayout.LayoutParams(px(20f), px(20f)).apply { marginStart = px(8f) })
        }
        list.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    scroll.measure(
        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    )
    popup.height = scroll.measuredHeight.coerceAtMost(px(380f))
    scroll.post { checkedRow?.let { scroll.scrollTo(0, (it.top - px(120f)).coerceAtLeast(0)) } }
    // Center the menu on the chip, but keep a margin to the screen edges.
    val at = IntArray(2).also(anchor::getLocationInWindow)
    val margin = px(12f)
    val left = (at[0] + (anchor.width - width) / 2).coerceIn(margin, (anchor.rootView.width - width - margin).coerceAtLeast(margin))
    popup.showAsDropDown(anchor, left - at[0], px(6f), Gravity.LEFT)
}

/**
 * Picks the assistant: providers on the side, the models of one provider, and the reasoning level.
 * A provider with no account shows its sign-in here, so the choice never sends the user back to setup.
 */
class ModelSheet(
    private val activity: Activity,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    private val chatGptAuth: ChatGptAuth,
    private val skydiveAuth: SkydiveAuth,
    private val onChanged: () -> Unit,
    private val onAllOpenRouterModels: () -> Unit,
    private val onMoreSettings: () -> Unit,
) {
    private val d = activity.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()
    private fun str(id: Int, vararg args: Any) = activity.getString(id, *args)
    private val dark = dalilIsDark(activity)
    private fun tint(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private val dialog = DalilSheet(activity, light = !dark)
    private val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        // The strip reads from the same edge as the app: the first provider sits on the right in Arabic.
        layoutDirection = activity.window.decorView.layoutDirection
    }
    private var railStrip: android.widget.HorizontalScrollView? = null
    private val detail = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private var shown = prefs.provider
    private var busy = false
    private var error = ""

    fun show() {
        // The providers are one horizontal strip, so the list can never decide the sheet's height:
        // the detail below it does, and nothing is clipped at the bottom.
        val railScroll = android.widget.HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(4f), 0, dp(4f), 0)
            clipToPadding = false
            addView(rail)
        }
        railStrip = railScroll
        val columns = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(railScroll, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(View(activity).apply { setBackgroundColor(DalilPalette.line(dark)) },
                LinearLayout.LayoutParams(-1, dp(1f)).apply { topMargin = dp(8f) })
            addView(detail, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) })
        }
        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = activity.window.decorView.layoutDirection
            setPadding(dp(12f), dp(8f), dp(16f), dp(12f))
            // Wrap the content: the panel is only as tall as what it holds, and the sheet caps it.
            addView(columns, LinearLayout.LayoutParams(-1, -2))
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
                // The window already ends above the keyboard, so the sheet must not add that height again.
                v.setPadding(dp(12f), dp(8f), dp(16f), dp(12f) + if (keyboard > 0) 0 else bars.bottom)
                insets
            }
        }
        dialog.setContentView(sheet)
        render()
        dialog.show()
    }

    private fun render() {
        renderRail()
        renderDetail()
    }

    private fun renderRail() {
        rail.removeAllViews()
        // No name is ever cut. Every item is as wide as the longest name measured in both weights,
        // so the bold selected one fits too, and the strip scrolls instead of writing "...".
        val metrics = activity.resources.displayMetrics
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = DalilType.MICRO * metrics.scaledDensity
        }
        val widest = Assistants.all.maxOf { p ->
            paint.typeface = android.graphics.Typeface.DEFAULT
            val normal = paint.measureText(p.railTitle)
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            maxOf(normal, paint.measureText(p.railTitle))
        }
        val labelWidth = widest.toInt() + dp(4f)
        val itemWidth = maxOf(dp(84f), labelWidth + dp(10f))
        // The strip keeps the settings order exactly; the one in use is scrolled into view below.
        for (p in Assistants.all) {
            val open = p.id == shown
            val active = p.id == prefs.provider
            rail.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(56f)
                contentDescription = p.title
                isSelected = open
                if (open) background = GradientDrawable().apply { cornerRadius = 18f * d; setColor(tint(DalilPalette.brand(dark), 0x18)) }
                addView(activity.iconView(p.icon, if (open || active) DalilPalette.brandStrong(dark) else DalilPalette.textSecondary(dark)),
                    LinearLayout.LayoutParams(dp(22f), dp(22f)))
                addView(TextView(activity).apply {
                    text = p.railTitle
                    textSize = DalilType.MICRO
                    maxLines = 1
                    isSingleLine = true
                    gravity = Gravity.CENTER
                    setTextColor(if (open) DalilPalette.textPrimary(dark) else DalilPalette.textSecondary(dark))
                    setTypeface(typeface, if (open) Typeface.BOLD else Typeface.NORMAL)
                }, LinearLayout.LayoutParams(labelWidth, -2).apply { topMargin = dp(4f) })
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    shown = p.id
                    error = ""
                    render()
                }
            }, LinearLayout.LayoutParams(itemWidth, dp(72f)).apply { marginEnd = dp(4f) })
        }
        // Open on the provider in use, not on the first one in the list. In Arabic the strip runs
        // right to left, so scrollX 0 is the end of it and the start edge is the right one.
        railStrip?.post {
            val strip = railStrip ?: return@post
            val index = Assistants.all.indexOfFirst { it.id == shown }.coerceAtLeast(0)
            val item = rail.getChildAt(index) ?: return@post
            val rtl = strip.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val x = if (rtl) item.left - (strip.width - item.width) else item.left
            strip.scrollTo(x.coerceAtLeast(0), 0)
        }
    }

    private fun renderDetail() {
        detail.removeAllViews()
        val p = Assistants.provider(shown)
        val connected = prefs.hasCredentialsFor(shown)
        detail.addView(text(p.title, 17f, DalilPalette.textPrimary(dark), bold = true))
        detail.addView(text(str(ABOUT.getValue(shown)), 12.5f, DalilPalette.textSecondary(dark)),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(0f); bottomMargin = dp(12f) })

        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        detail.addView(ScrollView(activity).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (connected) addModels(body) else addConnect(body)
        if (connected) addOptions()
    }

    private fun addModels(body: LinearLayout) {
        if (shown == "skydive" && prefs.provider != "skydive") {
            body.addView(primary(str(R.string.sheet_use, "Skydive")) { choose("") })
            return
        }
        val current = if (shown == prefs.provider) Assistants.currentModel(prefs) else null
        if (shown == "openrouter") {
            val presets = listOf(
                OpenRouterPreset.FASTEST to R.string.openrouter_preset_fastest,
                OpenRouterPreset.BALANCED to R.string.openrouter_preset_balanced,
                OpenRouterPreset.CAREFUL to R.string.openrouter_preset_careful,
            )
            for ((preset, label) in presets) {
                body.addView(modelRow(str(label), Assistants.displayName("openrouter", preset.modelId), current == preset.modelId) {
                    if (prefs.openrouterBackupModel.isBlank()) prefs.openrouterBackupModel = preset.backupModelId
                    choose(preset.modelId)
                })
            }
            val saved = prefs.openrouterModel
            if (OpenRouterPreset.matching(saved) == null) {
                val info = prefs.openrouterModels.firstOrNull { it.id == saved }
                body.addView(modelRow(info?.name ?: Assistants.displayName("openrouter", saved), "", current == saved) { choose(saved) })
            }
            body.addView(link(str(R.string.sheet_all_models)) {
                Assistants.activate(prefs, "openrouter")
                AgentService.instance?.applySettings()
                onChanged()
                dialog.dismiss()
                onAllOpenRouterModels()
            })
            return
        }
        for (m in Assistants.models(prefs, shown)) {
            body.addView(modelRow(m.name, m.note, current == m.id) { choose(m.id) })
        }
        if (shown in CUSTOM_MODEL_PROVIDERS) body.addView(link(str(R.string.sheet_custom_model)) { askModelId() })
    }

    private fun choose(model: String) {
        Assistants.select(prefs, shown, model)
        AgentService.instance?.applySettings()
        onChanged()
        dialog.dismiss()
    }

    private fun modelRow(name: String, note: String, selected: Boolean, onClick: () -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(50f)
        setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        isSelected = selected
        background = if (selected) GradientDrawable().apply { cornerRadius = 18f * d; setColor(tint(DalilPalette.brand(dark), 0x18)) } else null
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4f) }
        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(name, 15f, DalilPalette.textPrimary(dark), bold = selected))
        if (note.isNotBlank()) texts.addView(text(note, 12f, DalilPalette.textSecondary(dark)).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (selected) addView(activity.iconView(R.drawable.ic_check, DalilPalette.brandStrong(dark)), LinearLayout.LayoutParams(dp(20f), dp(20f)))
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onClick() }
    }

    /** The reasoning row and the way to the full settings. */
    private fun addOptions() {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = dalilCardDrawable(d, DalilRadius.CARD, DalilPalette.line(dark), DalilPalette.cardFill(dark))
        }
        reasoning()?.let { (value, choices) ->
            card.addView(optionRow(str(R.string.label_reasoning), value) { row -> activity.showChoices(row, choices) })
            card.addView(View(activity).apply { setBackgroundColor(DalilPalette.line(dark)) },
                LinearLayout.LayoutParams(-1, dp(1f)).apply { marginStart = dp(12f); marginEnd = dp(12f) })
        }
        if (shown in STT_PROVIDERS) {
            card.addView(View(activity).apply { setBackgroundColor(DalilPalette.line(dark)) },
                LinearLayout.LayoutParams(-1, dp(1f)).apply { marginStart = dp(12f); marginEnd = dp(12f) })
            card.addView(optionRow(str(R.string.label_stt_model), prefs.sttModel) { askSttModel() })
        }
        card.addView(optionRow(str(R.string.sheet_more_settings), "") { Assistants.activate(prefs, shown); onChanged(); dialog.dismiss(); onMoreSettings() })
        detail.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f) })
    }

    private fun optionRow(title: String, value: String, onClick: (View) -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48f)
        setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
        addView(text(title, 14f, DalilPalette.textPrimary(dark)), LinearLayout.LayoutParams(0, -2, 1f))
        if (value.isNotEmpty()) addView(text(value, 14f, DalilPalette.textSecondary(dark)))
        addView(activity.iconView(R.drawable.ic_expand, DalilPalette.textSecondary(dark)).apply {
            if (value.isEmpty()) rotation = if (layoutDirection == View.LAYOUT_DIRECTION_RTL || activity.window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL) 90f else -90f
        }, LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginStart = dp(4f) })
        setOnClickListener { onClick(this) }
    }

    /** The current level and the menu for it, or null for a provider with no such setting. */
    private fun reasoning(): Pair<String, List<Choice>>? {
        fun menu(options: List<Pair<String, String>>, now: String, set: (String) -> Unit): Pair<String, List<Choice>> {
            val rows = options.map { (id, label) ->
                Choice(label, selected = id == now) {
                    set(id)
                    AgentService.instance?.applySettings()
                    onChanged()
                    renderDetail()
                }
            }
            return (options.firstOrNull { it.first == now }?.second ?: now) to rows
        }
        return when (shown) {
            "gemini_live" -> menu(
                listOf("MINIMAL" to str(R.string.live_minimal), "LOW" to str(R.string.live_low), "MEDIUM" to str(R.string.live_medium)),
                prefs.geminiLiveReasoning,
            ) { prefs.geminiLiveReasoning = it }
            "chatgpt" -> {
                val model = prefs.chatGptModel
                val efforts = prefs.chatGptModels.firstOrNull { it.id == model }?.efforts?.ifEmpty { null } ?: ChatGptModelInfo.STANDARD_EFFORTS
                menu(efforts.map { it to effortName(it) }, prefs.chatGptEffectiveEffort(model)) { prefs.setChatGptEffort(model, it) }
            }
            "claude" -> menu(listOf("low", "medium", "high").map { it to effortName(it) }, prefs.claudeEffort) { prefs.claudeEffort = it }
            "deepseek", "gemini_flash", "openrouter" -> menu(
                listOf("auto" to str(R.string.thinking_auto), "off" to str(R.string.thinking_off), "low" to str(R.string.thinking_low)),
                prefs.thinkingMode,
            ) { prefs.thinkingMode = it }
            else -> null
        }
    }

    private fun effortName(e: String) = when (e) {
        "xhigh" -> str(R.string.effort_xhigh)
        "high" -> str(R.string.effort_high)
        "medium" -> str(R.string.effort_medium)
        "low" -> str(R.string.effort_low)
        "minimal" -> str(R.string.effort_minimal)
        "none" -> str(R.string.effort_none)
        else -> e.replaceFirstChar { it.uppercase() }
    }

    private fun addConnect(body: LinearLayout) {
        when (shown) {
            "skydive" -> body.addView(signIn { skydiveAuth.signIn(activity) })
            "chatgpt" -> body.addView(signIn { chatGptAuth.signIn(activity) })
            "claude" -> body.addView(link(str(R.string.sheet_more_settings)) { Assistants.activate(prefs, shown); onChanged(); dialog.dismiss(); onMoreSettings() })
            else -> addKeyField(body)
        }
        if (error.isNotEmpty()) body.addView(text(error, 12.5f, DalilPalette.dangerDeep(dark)), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f) })
    }

    private fun signIn(run: suspend () -> Unit) = primary(str(if (busy) R.string.sheet_opening else R.string.sheet_sign_in)) {
        if (busy) return@primary
        val target = shown
        busy = true
        error = ""
        renderDetail()
        scope.launch {
            val failure = runCatching { run() }.exceptionOrNull()
            busy = false
            if (failure != null && shown == target) error = failure.message ?: failure.javaClass.simpleName
            onChanged()
            if (dialog.isShowing) render()
        }
    }

    private fun addKeyField(body: LinearLayout) {
        val hint = when (shown) {
            "openai_realtime" -> R.string.hint_openai_key
            "openrouter" -> R.string.hint_openrouter_key
            "deepseek" -> R.string.hint_deepseek_key
            else -> R.string.hint_gemini_key
        }
        val field = EditText(activity).apply {
            this.hint = str(hint)
            // The hint follows the field's own direction, so the field has to be right to left in an
            // Arabic app: alignment alone leaves the placeholder at the left edge.
            if (activity.window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                textDirection = View.TEXT_DIRECTION_RTL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            isSingleLine = true
            textSize = DalilType.BODY
            setTextColor(DalilPalette.textPrimary(dark))
            setHintTextColor(DalilPalette.textMuted(dark))
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = dalilCardDrawable(d, DalilRadius.CARD, DalilPalette.line(dark), DalilPalette.cardFill(dark))
            maskSecret()
        }
        body.addView(field, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })
        body.addView(primary(str(R.string.btn_save)) {
            val key = field.text.toString().trim()
            if (key.isEmpty()) return@primary
            when (shown) {
                "openai_realtime" -> prefs.openaiKey = key
                "openrouter" -> prefs.openrouterKey = key
                "deepseek" -> prefs.deepseekKey = key
                else -> prefs.geminiKey = key
            }
            onChanged()
            render()
        })
    }

    /**
     * A model id that is not in the short list, so a model the provider renamed never locks the user out
     * of the provider. It saves into the same setting the list rows write.
     */
    private fun askModelId() {
        val field = modelIdField(Assistants.currentModel(prefs, shown))
        DalilAlert(activity)
            .setTitle(R.string.label_model)
            .setView(field)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val id = field.text.toString().trim()
                if (id.isNotEmpty()) choose(id)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** The Gemini speech-to-text model, which the voice modes use to turn speech into text. */
    private fun askSttModel() {
        val field = modelIdField(prefs.sttModel)
        DalilAlert(activity)
            .setTitle(R.string.label_stt_model)
            .setView(field)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val id = field.text.toString().trim()
                if (id.isEmpty()) return@setPositiveButton
                prefs.sttModel = id
                AgentService.instance?.applySettings()
                onChanged()
                renderDetail()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun modelIdField(value: String) = EditText(activity).apply {
        hint = str(R.string.hint_model_id)
        if (activity.window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        setText(value)
        isSingleLine = true
        textSize = DalilType.BODY
        setTextColor(DalilPalette.textPrimary(dark))
        setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
    }

    private fun primary(label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        textSize = DalilType.LABEL
        gravity = Gravity.CENTER
        minHeight = dp(48f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = dalilGradientPill(d, DalilPalette.brand(dark), DalilPalette.brand(dark), strokeColor = 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        setOnClickListener { onClick() }
    }

    private fun link(label: String, onClick: () -> Unit) = text(label, 14f, DalilPalette.brandStrong(dark), bold = true).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(48f)
        setPadding(dp(12f), 0, dp(12f), 0)
        setOnClickListener { onClick() }
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        text = s
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private companion object {
        /** Providers whose model can be typed in when the built-in list does not have it. */
        val CUSTOM_MODEL_PROVIDERS = setOf("gemini_live", "openai_realtime", "gemini_flash", "deepseek", "claude")
        /** Providers that use Gemini speech-to-text, so the transcription model is theirs to set. */
        val STT_PROVIDERS = setOf("gemini_live", "gemini_flash")

        val ABOUT = mapOf(
            "skydive" to R.string.about_skydive,
            "gemini_live" to R.string.about_gemini_live,
            "openai_realtime" to R.string.about_openai_realtime,
            "chatgpt" to R.string.about_chatgpt,
            "gemini_flash" to R.string.about_gemini_flash,
            "deepseek" to R.string.about_deepseek,
            "openrouter" to R.string.about_openrouter,
            "claude" to R.string.about_claude,
        )
    }
}
