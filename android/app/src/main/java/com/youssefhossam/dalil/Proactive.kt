package com.youssefhossam.dalil

/**
 * When Dalil is allowed to speak first, and when it must stay quiet.
 *
 * The rule this file exists to enforce: a nudge is a card the user can ignore, never an action. Nothing
 * here executes anything. What it decides is only whether now is a moment worth one line of text, and it
 * says no by default — three a day at most, fifteen minutes apart, nothing during quiet hours, and any
 * kind of nudge that gets turned down three times stops being offered at all.
 *
 * Pure Kotlin with an injected clock, so every one of those limits is a unit test rather than a promise.
 */
enum class NudgeKind { NOTIF, EVENT, STUCK, TASK_DONE }

data class Nudge(val kind: NudgeKind, val text: String, val action: String = "")

class ProactiveEngine(
    private val capPerDay: Int = 3,
    private val cooldownMs: Long = 15 * 60_000L,
    private val quietFrom: Int = 23,
    private val quietTo: Int = 8,
    private val muteAfter: Int = 3,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val hourOf: (Long) -> Int = { java.util.Calendar.getInstance().apply { timeInMillis = it }.get(java.util.Calendar.HOUR_OF_DAY) },
) {

    data class Decision(val show: Boolean, val reason: String)

    private var day = ""
    private var shownToday = 0
    private var lastAt = 0L
    private val refusals = HashMap<NudgeKind, Int>()

    fun offer(nudge: Nudge, now: Long = clock()): Decision {
        if (nudge.text.isBlank()) return Decision(false, "empty")
        if (isMuted(nudge.kind)) return Decision(false, "the user turned this kind off")
        val today = dayKey(now)
        if (today != day) {
            day = today
            shownToday = 0
        }
        if (inQuietHours(hourOf(now))) return Decision(false, "quiet hours")
        if (shownToday >= capPerDay) return Decision(false, "already $shownToday today")
        if (lastAt != 0L && now - lastAt < cooldownMs) return Decision(false, "too soon after the last one")
        shownToday++
        lastAt = now
        return Decision(true, "ok")
    }

    /** The user said «مش دلوقتي» / «بلاش النوع ده». Three of those and the kind stops appearing. */
    fun refused(kind: NudgeKind): Boolean {
        val count = (refusals[kind] ?: 0) + 1
        refusals[kind] = count
        return count >= muteAfter
    }

    fun isMuted(kind: NudgeKind): Boolean = (refusals[kind] ?: 0) >= muteAfter

    fun shownToday(): Int = shownToday

    fun inQuietHours(hour: Int): Boolean =
        if (quietFrom <= quietTo) hour in quietFrom until quietTo
        else hour >= quietFrom || hour < quietTo

    private fun dayKey(now: Long): String = (now / 86_400_000L).toString()

    companion object {
        /** The apps whose notifications are worth reading at all; everything else is ignored outright. */
        val ALLOWED = setOf(
            "com.whatsapp", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.facebook.orca",
            "com.google.android.gm", "com.microsoft.office.outlook", "com.Slack", "com.microsoft.teams",
        )
    }
}

/**
 * Reads one notification and says whether it is the kind a person would want to be told about: from an app
 * they care about, marked important by the system, and actually asking for something.
 */
object NotificationScorer {

    private val asksForSomething = listOf(
        "?", "؟", "ممكن", "متى", "امتى", "فين", "إيه", "ايه", "رد", "تأكيد", "موافق", "ينفع",
        "confirm", "can you", "could you", "are you", "when", "where", "what time", "reply", "call me",
        "rsvp", "deadline", "meeting", "اجتماع", "ميعاد",
    )

    /** Importance at or above this is what Android calls HIGH: it already made a sound. */
    const val IMPORTANT = 3

    fun score(pkg: String, title: String, body: String, importance: Int): Double {
        if (pkg !in ProactiveEngine.ALLOWED) return 0.0
        if (importance < IMPORTANT) return 0.0
        val hay = "$title $body".lowercase()
        if (hay.isBlank()) return 0.0
        val hits = asksForSomething.count { hay.contains(it) }
        if (hits == 0) return 0.0
        return (0.5 + 0.15 * hits).coerceAtMost(0.95)
    }

    fun worthNudging(pkg: String, title: String, body: String, importance: Int): Boolean =
        score(pkg, title, body, importance) >= 0.6
}
