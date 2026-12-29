package com.youssefhossam.dalil

/**
 * Turns what the user actually did into the few steps worth keeping.
 *
 * The raw event stream from the accessibility service is noisy: a single tap can arrive twice, a scroll
 * that reveals nothing is still an event, and a password field must never be written down. This is the
 * filter between the two, and it is pure Kotlin so every rule is a unit test.
 */
data class RecordedEvent(
    val at: Long,
    val kind: Kind,
    val pkg: String = "",
    val viewId: String = "",
    val label: String = "",
    val role: String = "",
    val path: String = "",
    /** Whether the view the user touched can actually be acted on (a button, a field) rather than a label. */
    val actionable: Boolean = true,
    val password: Boolean = false,
    val typed: String = "",
    /** For a scroll: did anything new come into view? */
    val revealsNewContent: Boolean = true,
) {
    enum class Kind { WINDOW, CLICK, TEXT, SCROLL }
}

object StepNormalizer {

    /** Two events closer than this are one gesture with a duplicate echo. */
    private const val MIN_GAP_MS = 200L

    /** Apps where a recorded tap could move money: the routine stops and hands the phone back. */
    private val MONEY = listOf(
        "bank", "paypal", "wallet", "instapay", "fawry", "binance", "cash", "visa", "mastercard",
        "billing", "payment", "stcpay", "vodafone", "etisalat", "orange",
    )

    fun isMoneyApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        return MONEY.any { p.contains(it) }
    }

    fun fromEvents(events: List<RecordedEvent>): List<RoutineStep> {
        val kept = ArrayList<RoutineStep>()
        var lastAt = 0L
        var lastPkg = ""
        var opened = ""

        for (event in events) {
            // A window change is not a step: it is how we learn which app the run has to start in.
            if (event.kind == RecordedEvent.Kind.WINDOW) {
                if (event.pkg.isNotBlank() && event.pkg != opened) {
                    opened = event.pkg
                    lastPkg = event.pkg
                    kept += RoutineStep(
                        goal = "افتح ${appName(event.pkg)}",
                        pkg = event.pkg,
                        role = "open",
                    )
                    lastAt = event.at
                }
                continue
            }
            if (event.at - lastAt < MIN_GAP_MS && event.pkg == lastPkg) continue
            if (event.kind == RecordedEvent.Kind.CLICK && !event.actionable) continue
            if (event.kind == RecordedEvent.Kind.SCROLL && !event.revealsNewContent) continue

            val step = when {
                isMoneyApp(event.pkg) || event.password -> RoutineStep(
                    goal = if (event.password) "خطوة محجوبة: كلمة سر" else "سيبها للمستخدم: تطبيق دفع",
                    pkg = event.pkg,
                    blocked = true,
                )

                event.kind == RecordedEvent.Kind.TEXT -> RoutineStep(
                    goal = if (event.typed.isBlank()) "اكتب في ${name(event)}"
                    else "اكتب: ${event.typed.take(40)}",
                    pkg = event.pkg,
                    viewId = event.viewId,
                    label = event.label,
                    role = event.role,
                    path = event.path,
                    input = event.typed,
                )

                event.kind == RecordedEvent.Kind.SCROLL -> RoutineStep(
                    goal = "مرّر لتحت",
                    pkg = event.pkg,
                    role = "scroll",
                )

                else -> RoutineStep(
                    goal = "دوس على ${name(event)}",
                    pkg = event.pkg,
                    viewId = event.viewId,
                    label = event.label,
                    role = event.role,
                    path = event.path,
                    needsConfirm = looksLikeSend(event),
                )
            }
            kept += step
            lastAt = event.at
            lastPkg = event.pkg
        }
        return kept
    }

    private fun name(event: RecordedEvent): String =
        event.label.ifBlank { event.viewId.substringAfterLast('/') }.ifBlank { "العنصر" }.take(40)

    private fun appName(pkg: String): String = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

    /** A tap on send/reply/call/delete is the one that needs a yes before it runs again. */
    fun looksLikeSend(event: RecordedEvent): Boolean {
        val words = listOf(
            "send", "إرسال", "ارسال", "reply", "رد", "call", "اتصال", "delete", "حذف", "مسح",
            "pay", "دفع", "submit", "إرسال الطلب", "share", "مشاركة", "block", "حظر",
        )
        val hay = (event.label + " " + event.viewId).lowercase()
        return words.any { hay.contains(it) }
    }
}
