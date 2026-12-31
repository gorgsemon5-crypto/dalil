package com.youssefhossam.dalil

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * «تقرير اليوم»: everything Dalil actually did, read from the action log on disk.
 *
 * The settings screen shows one button and nothing else, so this is the only place the record appears.
 * Today first, yesterday under it, nothing older: the log itself drops anything past two days. It reads
 * the file, not the service, so it works while the service is stopped.
 */
class ReportActivity : Activity() {

    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            build()
        } catch (t: Throwable) {
            // Whatever goes wrong here, the phone keeps running and the screen says what happened. The
            // stack also goes into the action log, so the next report carries the real reason.
            runCatching {
                ActionLog.of(this).add(
                    LogEntry(System.currentTimeMillis(), "report", "خطأ في شاشة التقرير: ${t.javaClass.simpleName}: ${t.message}", false)
                )
            }
            showFault(t)
        }
    }

    /** The fault, on screen and in words, instead of a closed app. */
    private fun showFault(t: Throwable) {
        val view = TextView(this).apply {
            text = "معلش، التقرير مفتحش.\n${t.javaClass.simpleName}: ${t.message.orEmpty()}"
            textSize = 15f
            setTextColor(DalilPalette.INK)
            setPadding(dp(20f), dp(40f), dp(20f), dp(20f))
        }
        val wrap = ScrollView(this).apply { addView(view) }
        wrap.setBackgroundColor(DalilPalette.SKY_CALM_TOP)
        setContentView(wrap)
    }

    private fun build() {
        window.statusBarColor = DalilPalette.SKY_TOP
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(DalilPalette.SKY_CALM_TOP)
            setPadding(dp(18f), dp(18f), dp(18f), 0)
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(this).apply {
            text = getString(R.string.report_title)
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DalilPalette.INK)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(this).apply {
            text = getString(R.string.report_share)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DalilPalette.SKY_BLUE)
            setPadding(dp(10f), dp(6f), 0, dp(6f))
            setOnClickListener { share() }
        })
        root.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) })

        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
    }

    private fun entries(): List<LogEntry> = runCatching {
        ActionLog.of(this).keepRecent()
        ActionLog.of(this).all()
    }.getOrDefault(emptyList())

    private fun render() {
        body.removeAllViews()
        val all = entries()
        if (all.isEmpty()) {
            body.addView(muted(getString(R.string.report_empty)))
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

    /**
     * The numbers the wake word is tuned by: how many times it opened, how many of those were followed by
     * an actual request within half a minute, and the confidence it fired at. A wake with no request after
     * it is the count that matters: that is the false activation.
     */
    private fun wakeSummary(all: List<LogEntry>) {
        val wakes = all.filter { it.kind == "wake" && it.ok }
        if (wakes.isEmpty()) return
        val todayStart = LogEntry.startOfDaysAgo(0)
        val withCommand = wakes.count { w ->
            all.any { it.kind == "said" && it.at >= w.at && it.at - w.at <= 30_000L }
        }
        val scores = wakes.mapNotNull { Regex("ثقة ([0-9.]+)").find(it.text)?.groupValues?.get(1)?.toFloatOrNull() }
        val avg = if (scores.isEmpty()) 0f else scores.average().toFloat()
        val todayCount = wakes.count { it.at >= todayStart }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = dalilCardDrawable(resources.displayMetrics.density, radiusDp = 18f)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        }
        card.addView(TextView(this).apply {
            text = getString(R.string.report_wake_title)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DalilPalette.DETAIL)
        })
        card.addView(TextView(this).apply {
            text = getString(R.string.report_wake_counts, todayCount, wakes.size, withCommand, wakes.size - withCommand, avg)
            textSize = 12.5f
            setTextColor(DalilPalette.INK)
            setLineSpacing(dp(2f).toFloat(), 1f)
            setPadding(0, dp(4f), 0, 0)
        })
        card.addView(TextView(this).apply {
            text = Num.digits(WakeCalibration.summary(this@ReportActivity, arabic = true))
            textSize = 12f
            setTextColor(DalilPalette.MUTED)
            setPadding(0, dp(6f), 0, 0)
        })
        body.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
    }

    private fun section(title: String, list: List<LogEntry>) {
        if (list.isEmpty()) return
        body.addView(TextView(this).apply {
            text = Num.digits("$title · ${list.size}")
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(DalilPalette.DETAIL)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
            bottomMargin = dp(6f)
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = dalilCardDrawable(resources.displayMetrics.density, radiusDp = 18f)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        }
        val time = SimpleDateFormat("HH:mm", Locale.US)
        for (e in list) {
            card.addView(line(e, time))
        }
        body.addView(card)
    }

    private fun line(e: LogEntry, time: SimpleDateFormat): TextView {
        val colour = if (e.ok) DalilPalette.INK else DalilPalette.DETAIL
        val why = if (e.ok) "" else {
            val code = runCatching { Failure.classify(e.text)?.name }.getOrNull()
            if (code != null) " [$code]" else ""
        }
        return TextView(this).apply {
            text = Num.digits("${time.format(Date(e.at))}  ${label(e.kind)}$why\n${e.text}")
            textSize = 12.5f
            setTextColor(colour)
            setLineSpacing(dp(2f).toFloat(), 1f)
            setPadding(0, dp(5f), 0, dp(5f))
        }
    }

    /** The kind of thing it was, in the user's words rather than the code's. */
    private fun label(kind: String): String = when (kind) {
        "said" -> "طلب"
        "turn" -> "تنفيذ"
        "wake" -> "تفعيل «دليل»"
        "autoreply" -> "رد تلقائي"
        "notify" -> "إشعار"
        "reminder" -> "تذكير"
        "task" -> "مهمة"
        "place" -> "مكان"
        "watch" -> "مراقبة"
        "device" -> "جهاز"
        "morning" -> "ملخص الصبح"
        "night" -> "ملخص الليل"
        "weekly" -> "ملخص الأسبوع"
        "study" -> "مذاكرة"
        else -> kind
    }

    private fun muted(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(DalilPalette.MUTED)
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
                for (e in list.asReversed()) appendLine("${fmt.format(Date(e.at))} ${e.kind} ${if (e.ok) "ok" else "fail"} ${e.text}")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.report_share)))
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()
}
