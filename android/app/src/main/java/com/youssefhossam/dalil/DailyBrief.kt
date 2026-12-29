package com.youssefhossam.dalil

/**
 * The one paragraph Dalil can say about today without asking anyone anything.
 *
 * It is built only from what the phone already told it: the messages that arrived and still look like they
 * want an answer, what got finished, and what is still stuck. No calendar permission, no server, no
 * guesswork about the user's life — if there is nothing to say, it says nothing.
 *
 * Pure Kotlin with an injected clock, so the wording and the rules are unit tests.
 */
data class DayInput(
    val messages: List<DayMessage> = emptyList(),
    val done: Int = 0,
    val stuck: Int = 0,
    val topRoutine: String? = null,
)

data class DayMessage(val app: String, val who: String, val text: String, val at: Long)

object DailyBrief {

    /** Messages older than this are yesterday's news, not today's. */
    const val WINDOW_MS = 12 * 60 * 60_000L

    fun build(input: DayInput, now: Long, maxItems: Int = 3): String {
        val parts = ArrayList<String>()

        val waiting = input.messages
            .filter { now - it.at <= WINDOW_MS }
            .filter { NotificationScorer.score(it.app, it.who, it.text, 4) >= 0.6 }
            .sortedByDescending { it.at }
            .take(maxItems)

        if (waiting.isNotEmpty()) {
            val who = waiting.map { it.who.ifBlank { it.app } }.distinct().take(2).joinToString(" و")
            parts += if (waiting.size == 1) "فيه رسالة من $who مستنية رد"
            else "فيه ${waiting.size} رسايل مستنية رد، أهمها من $who"
        }
        if (input.done > 0) parts += "خلصت ${input.done} حاجة النهاردة"
        if (input.stuck > 0) parts += "وفيه ${input.stuck} وقفت ومحتاجة إيدك"
        input.topRoutine?.let { parts += "وبتعمل «$it» كل يوم حوالي الوقت ده، أشغّله؟" }

        if (parts.isEmpty()) return ""
        return parts.joinToString("، ") + "."
    }

    /** True when there is enough to bother the user with a briefing at all. */
    fun worthSaying(text: String): Boolean = text.isNotBlank()
}

/**
 * Notices a routine the user keeps doing at about the same hour, and offers to run it for them.
 *
 * It never schedules anything by itself: it only produces the sentence, and the user decides. Three
 * separate days at the same hour is the bar, because twice is a coincidence.
 */
object HabitFinder {

    const val MIN_DAYS = 3

    /** Uses of one routine, as wall-clock timestamps. Returns the hour to suggest, or null. */
    fun habitHour(uses: List<Long>, hourOf: (Long) -> Int = ::hourOf): Int? {
        if (uses.size < MIN_DAYS) return null
        val hours = uses.map(hourOf)
        val best = hours.groupingBy { it }.eachCount().maxByOrNull { it.value } ?: return null
        // Count the neighbouring hour too: 8:55 and 9:05 are the same habit, not two.
        val near = hours.count { Math.floorMod(it - best.key, 24) <= 1 }
        return if (near >= MIN_DAYS) best.key else null
    }

    fun suggest(routine: Routine, uses: List<Long>): String? {
        val hour = habitHour(uses) ?: return null
        val clock = "%02d:%02d".format(hour, 0)
        return "بتعمل «${routine.name}» كل يوم حوالي $clock، تحب أعمله لوحده؟"
    }

    private fun hourOf(ts: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = ts }.get(java.util.Calendar.HOUR_OF_DAY)
}
