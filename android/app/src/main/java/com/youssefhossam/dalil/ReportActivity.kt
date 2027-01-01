package com.youssefhossam.dalil

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dalil activity: a quiet, readable record of real device actions.
 * Data still comes from ActionLog on disk, so the page works when the assistant service is stopped.
 */
class ReportActivity : Activity() {

    private lateinit var body: LinearLayout
    private val dark: Boolean get() = dalilIsDark(this)
    private val density: Float get() = resources.displayMetrics.density
    private fun dp(value: Float): Int = (value * density).toInt()

    override fun attachBaseContext(newBase: Context) {
        val prefs = Prefs(newBase)
        val localized = Strings.localizedContext(newBase, prefs.appLanguage)
        val night = when (prefs.appearanceMode) {
            "light" -> Configuration.UI_MODE_NIGHT_NO
            "dark" -> Configuration.UI_MODE_NIGHT_YES
            else -> -1
        }
        val themed = if (night < 0) localized else {
            val config = Configuration(localized.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            localized.createConfigurationContext(config)
        }
        super.attachBaseContext(themed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            build()
        } catch (t: Throwable) {
            runCatching {
                ActionLog.of(this).add(
                    LogEntry(
                        System.currentTimeMillis(),
                        "report",
                        "خطأ في شاشة التقرير: ${t.javaClass.simpleName}: ${t.message}",
                        false,
                    ),
                )
            }
            showFault(t)
        }
    }

    private fun pageBackground() = DalilPalette.page(dark)
    private fun surfaceBackground() = DalilPalette.cardFill(dark)
    private fun hairline() = DalilPalette.line(dark)
    private fun primaryText() = DalilPalette.textPrimary(dark)
    private fun secondaryText() = DalilPalette.textSecondary(dark)
    private fun mutedTextColor() = DalilPalette.textMuted(dark)

    private fun cardDrawable(radius: Float = 20f): GradientDrawable =
        dalilCardDrawable(density, radius, hairline(), surfaceBackground())

    private fun iconButton(icon: Int, description: String, action: () -> Unit): ImageView =
        ImageView(this).apply {
            setImageResource(icon)
            setColorFilter(secondaryText())
            contentDescription = description
            isClickable = true
            isFocusable = true
            setPadding(dp(11f), dp(11f), dp(11f), dp(11f))
            background = cardDrawable(14f)
            setOnClickListener {
                it.dalilPressFeedback()
                action()
            }
        }

    private fun build() {
        window.statusBarColor = DalilPalette.pageTop(dark)
        window.navigationBarColor = pageBackground()
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (dark) 0 else
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground())
            setPadding(dp(20f), dp(16f), dp(20f), dp(20f))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(iconButton(R.drawable.ic_back, getString(R.string.report_back)) { finish() },
            LinearLayout.LayoutParams(dp(44f), dp(44f)))
        head.addView(TextView(this).apply {
            text = getString(R.string.report_title)
            textSize = DalilType.TITLE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(primaryText())
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(12f), 0, dp(8f), 0)
        }, LinearLayout.LayoutParams(0, dp(48f), 1f))
        head.addView(iconButton(R.drawable.ic_share, getString(R.string.report_share)) { share() },
            LinearLayout.LayoutParams(dp(44f), dp(44f)))
        root.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)).apply {
            bottomMargin = dp(16f)
        })

        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
    }

    private fun showFault(t: Throwable) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24f), dp(32f), dp(24f), dp(32f))
            setBackgroundColor(pageBackground())
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardDrawable()
            setPadding(dp(20f), dp(24f), dp(20f), dp(24f))
        }
        card.addView(TextView(this).apply {
            text = getString(R.string.report_error_title)
            textSize = DalilType.TITLE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(primaryText())
            gravity = Gravity.CENTER
        })
        card.addView(TextView(this).apply {
            text = "${t.javaClass.simpleName}: ${t.message.orEmpty()}"
            textSize = DalilType.SMALL
            setTextColor(mutedTextColor())
            gravity = Gravity.CENTER
            setPadding(0, dp(8f), 0, dp(16f))
        })
        card.addView(TextView(this).apply {
            text = getString(R.string.report_try_again)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DalilPalette.brandStrong(dark))
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            isClickable = true
            setOnClickListener { recreate() }
        })
        root.addView(card, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    private fun entries(): List<LogEntry> = runCatching {
        ActionLog.of(this).keepRecent()
        ActionLog.of(this).all()
    }.getOrDefault(emptyList())

    private fun render() {
        body.removeAllViews()
        body.gravity = Gravity.TOP
        val all = entries()
        if (all.isEmpty()) {
            emptyState()
            return
        }
        val todayStart = LogEntry.startOfDaysAgo(0)
        val yesterdayStart = LogEntry.startOfDaysAgo(1)
        val today = all.filter { it.at >= todayStart }.asReversed()
        val yesterday = all.filter { it.at in yesterdayStart until todayStart }.asReversed()

        wakeSummary(all)
        section(getString(R.string.report_today_h), today)
        section(getString(R.string.report_yesterday_h), yesterday)
    }

    private fun emptyState() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardDrawable()
            setPadding(dp(24f), dp(32f), dp(24f), dp(32f))
        }
        val icon = ImageView(this).apply {
            // The same line-icon family as the rest of the app, not a filled glyph.
            setImageResource(R.drawable.nav_report)
            setColorFilter(mutedTextColor())
        }
        card.addView(icon, LinearLayout.LayoutParams(dp(32f), dp(32f)).apply { bottomMargin = dp(12f) })
        card.addView(TextView(this).apply {
            text = getString(R.string.report_empty)
            textSize = DalilType.BODY
            setTextColor(primaryText())
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        card.addView(TextView(this).apply {
            text = getString(R.string.report_empty_hint)
            textSize = DalilType.SMALL
            setTextColor(mutedTextColor())
            gravity = Gravity.CENTER
            setPadding(0, dp(6f), 0, 0)
        })
        // The empty state is the page, so it sits in the middle of it instead of hanging under the
        // header with a blank half-screen below.
        body.gravity = Gravity.CENTER
        body.addView(card, LinearLayout.LayoutParams(-1, -2))
    }

    /** A compact summary of real wake-word activity, not a decorative analytics dashboard. */
    private fun wakeSummary(all: List<LogEntry>) {
        val wakes = all.filter { it.kind == "wake" && it.ok }
        if (wakes.isEmpty()) return
        val todayStart = LogEntry.startOfDaysAgo(0)
        val withCommand = wakes.count { wake ->
            all.any { it.kind == "said" && it.at >= wake.at && it.at - wake.at <= 30_000L }
        }
        val scores = wakes.mapNotNull {
            Regex("ثقة ([0-9.]+)").find(it.text)?.groupValues?.get(1)?.toFloatOrNull()
        }
        val average = if (scores.isEmpty()) "—" else String.format(Locale.US, "%.0f%%", scores.average() * 100.0)
        val todayCount = wakes.count { it.at >= todayStart }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable()
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        }
        card.addView(TextView(this).apply {
            text = getString(R.string.report_wake_title)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(secondaryText())
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12f) })

        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        stats.addView(statCell(getString(R.string.report_stat_today), Num.digits(todayCount.toString())), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(statCell(getString(R.string.report_stat_wakes), Num.digits(wakes.size.toString())), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(statCell(getString(R.string.report_stat_followed), Num.digits(withCommand.toString())), LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(stats)
        card.addView(TextView(this).apply {
            text = getString(R.string.report_avg_confidence_fmt, average, Num.digits((wakes.size - withCommand).toString()))
            textSize = DalilType.MICRO
            setTextColor(mutedTextColor())
            setPadding(0, dp(12f), 0, 0)
        })
        card.addView(TextView(this).apply {
            text = Num.digits(WakeCalibration.summary(this@ReportActivity, arabic = Strings.isRtl(Prefs(this@ReportActivity).appLanguage)))
            textSize = DalilType.MICRO
            setTextColor(mutedTextColor())
            setPadding(0, dp(6f), 0, 0)
        })
        body.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18f) })
    }

    private fun statCell(label: String, value: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.START
        addView(TextView(this@ReportActivity).apply {
            text = value
            textSize = DalilType.TITLE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(primaryText())
            includeFontPadding = false
        })
        addView(TextView(this@ReportActivity).apply {
            text = label
            textSize = DalilType.MICRO
            setTextColor(mutedTextColor())
            setPadding(0, dp(4f), 0, 0)
        })
    }

    private fun section(title: String, list: List<LogEntry>) {
        if (list.isEmpty()) return
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = title
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(primaryText())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = Num.digits(list.size.toString())
            textSize = DalilType.MICRO
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(secondaryText())
            setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
            background = GradientDrawable().apply {
                cornerRadius = dp(10f).toFloat()
                setColor(DalilPalette.fieldFill(dark))
            }
        })
        body.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(4f)
            bottomMargin = dp(8f)
        })

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable()
            setPadding(dp(16f), dp(4f), dp(16f), dp(4f))
        }
        val time = SimpleDateFormat("HH:mm", Locale.US)
        list.forEachIndexed { index, entry ->
            card.addView(line(entry, time))
            if (index != list.lastIndex) {
                card.addView(View(this).apply { setBackgroundColor(hairline()) },
                    LinearLayout.LayoutParams(-1, dp(1f)))
            }
        }
        body.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18f) })
    }

    private fun line(entry: LogEntry, time: SimpleDateFormat): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(11f), 0, dp(11f))
        }
        val meta = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        meta.addView(TextView(this).apply {
            text = Num.digits(time.format(Date(entry.at)))
            textSize = DalilType.MICRO
            setTextColor(mutedTextColor())
            includeFontPadding = false
        })
        meta.addView(TextView(this).apply {
            text = label(entry.kind)
            textSize = DalilType.BODY
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(primaryText())
            setPaddingRelative(dp(9f), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        meta.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (entry.ok) DalilPalette.success(dark) else DalilPalette.danger(dark))
            }
        }, LinearLayout.LayoutParams(dp(8f), dp(8f)))
        row.addView(meta)

        val why = if (entry.ok) "" else {
            val code = runCatching { Failure.classify(entry.text)?.name }.getOrNull()
            if (code != null) " · $code" else ""
        }
        row.addView(TextView(this).apply {
            text = Num.digits(entry.text + why)
            textSize = DalilType.BODY
            setTextColor(secondaryText())
            setLineSpacing(dp(2f).toFloat(), 1f)
            setPadding(0, dp(5f), 0, 0)
        })
        return row
    }

    /** The kind of thing it was, in the user's words rather than the code's. */
    private fun label(kind: String): String = when (kind) {
        "said" -> getString(R.string.report_kind_request)
        "turn" -> getString(R.string.report_kind_execution)
        "wake" -> getString(R.string.report_kind_wake)
        "autoreply" -> getString(R.string.report_kind_autoreply)
        "notify" -> getString(R.string.report_kind_notification)
        "reminder" -> getString(R.string.report_kind_reminder)
        "task" -> getString(R.string.report_kind_task)
        "place" -> getString(R.string.report_kind_place)
        "watch" -> getString(R.string.report_kind_watch)
        "device" -> getString(R.string.report_kind_device)
        "morning" -> getString(R.string.report_kind_morning)
        "night" -> getString(R.string.report_kind_night)
        "weekly" -> getString(R.string.report_kind_weekly)
        "study" -> getString(R.string.report_kind_study)
        else -> kind
    }

    private fun share() {
        val all = entries()
        val text = buildString {
            appendLine(getString(R.string.report_title) + " · " + BuildConfig.VERSION_NAME)
            val todayStart = LogEntry.startOfDaysAgo(0)
            val yesterdayStart = LogEntry.startOfDaysAgo(1)
            val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
            for ((title, list) in listOf(
                getString(R.string.report_today_h) to all.filter { it.at >= todayStart },
                getString(R.string.report_yesterday_h) to all.filter { it.at in yesterdayStart until todayStart },
            )) {
                if (list.isEmpty()) continue
                appendLine("— $title")
                for (entry in list.asReversed()) {
                    appendLine("${fmt.format(Date(entry.at))} ${entry.kind} ${if (entry.ok) "ok" else "fail"} ${entry.text}")
                }
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.report_share)))
    }
}
