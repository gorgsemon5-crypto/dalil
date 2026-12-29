package com.youssefhossam.dalil

/**
 * The two moments of the day Dalil is allowed to speak first: the start and the end.
 *
 * One morning line and one night line, each at most once a day, never during quiet hours, and only if the
 * user turned the switch on. The night line looks back at what happened; the morning line looks at what is
 * coming. Neither one does anything — they are a sentence, and the user decides what to do with it.
 *
 * Pure Kotlin with the clock passed in, so the timing rules are unit tests.
 */
object DayRoutines {

    enum class Kind { MORNING, NIGHT }

    const val MORNING_HOUR = 8
    const val NIGHT_HOUR = 22
    const val DAY_MS = 86_400_000L

    /** Which line is due now, if any. At most one per day per kind. */
    fun due(
        now: Long,
        lastMorning: Long,
        lastNight: Long,
        hourOf: (Long) -> Int = ::hourOf,
    ): Kind? {
        val hour = hourOf(now)
        if (hour in MORNING_HOUR until MORNING_HOUR + 3 && now - lastMorning >= DAY_MS) return Kind.MORNING
        if (hour in NIGHT_HOUR until 24 && now - lastNight >= DAY_MS) return Kind.NIGHT
        return null
    }

    fun morning(brief: String): String =
        if (brief.isBlank()) "صباح الخير. مفيش حاجة مستعجلة النهاردة."
        else "صباح الخير. $brief"

    fun night(done: Int, stuck: Int, tomorrow: String = ""): String = buildString {
        append("تصبح على خير. ")
        when {
            done == 0 && stuck == 0 -> append("يوم هادي، مفيش حاجة معلقة.")
            else -> {
                if (done > 0) append("خلصت $done حاجة النهاردة")
                if (done > 0 && stuck > 0) append("، ")
                if (stuck > 0) append("وفاضل $stuck محتاجين إيدك بكرة")
                append(".")
            }
        }
        if (tomorrow.isNotBlank()) append(" وبكرة: $tomorrow.")
    }

    private fun hourOf(ts: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = ts }.get(java.util.Calendar.HOUR_OF_DAY)
}
