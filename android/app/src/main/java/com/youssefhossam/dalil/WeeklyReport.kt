package com.youssefhossam.dalil

/**
 * The week in four lines: what got done, what kept stopping, and what is worth changing next week.
 *
 * Built only from what the phone recorded itself — no server, no calendar scraping beyond what the user
 * allowed, and no advice that is not backed by a count. Pure Kotlin so the arithmetic is a unit test.
 */
object WeeklyReport {

    data class Day(val start: Long, val done: Int, val stuck: Int)

    const val WEEK_MS = 7 * 86_400_000L

    /** True when there is enough of a week to be worth reporting. */
    fun worthSaying(days: List<Day>): Boolean = days.any { it.done > 0 || it.stuck > 0 }

    fun build(days: List<Day>, topRoutine: String? = null, now: Long = System.currentTimeMillis()): String {
        val week = days.filter { now - it.start <= WEEK_MS }
        if (!worthSaying(week)) return ""
        val done = week.sumOf { it.done }
        val stuck = week.sumOf { it.stuck }
        val parts = ArrayList<String>()
        parts += "الأسبوع ده: $done حاجة خلصت"
        if (stuck > 0) parts += "$stuck وقفة محتاجة إيدك"
        val worst = week.maxByOrNull { it.stuck }
        if (worst != null && worst.stuck >= 2) parts += "أكتر يوم اتوقف فيه كان ${weekday(worst.start)}"
        topRoutine?.let { parts += "أكتر حاجة بتعملها «$it»" }
        return parts.joinToString("، ") + "."
    }

    private fun weekday(start: Long): String {
        val names = listOf("الأحد", "الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت")
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = start }
        return names[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1]
    }
}
