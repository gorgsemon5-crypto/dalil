package com.youssefhossam.dalil

import java.util.Calendar

/**
 * «فكرني بكرة ٨» — when that actually is.
 *
 * A reminder is a time, and the time is in the user's words: today or tomorrow, morning or night, a clock
 * time or "in two hours". This turns those words into the next moment they mean, and nothing else: the
 * firing is a standing task, which already counts runs and says what it did.
 */
object Reminders {

    /** The moment the reminder should fire, or null when the words do not name a time. */
    fun at(whenText: String, now: Long): Long? {
        val t = Words.norm(whenText)
        if (t.isBlank()) return null
        relative(t, now)?.let { return it }
        val clock = clock(t) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, clock.first)
            set(Calendar.MINUTE, clock.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (tomorrow(t)) cal.add(Calendar.DAY_OF_YEAR, 1)
        // "8" said in the evening means eight tonight; said in the morning, eight tomorrow.
        if (!tomorrow(t) && cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /** «بعد ساعتين» / «بعد نص ساعة» / «in 20 minutes». */
    private fun relative(t: String, now: Long): Long? {
        val after = listOf("بعد", "in ").any { t.contains(it) } || t.startsWith("in ")
        if (!after) return null
        val n = Regex("(\\d{1,3})").find(t)?.groupValues?.get(1)?.toIntOrNull()
        val half = t.contains("نص") || t.contains("half")
        val minutes = when {
            // Dual and plural forms do not contain the singular: «ساعتين» is two hours on its own.
            t.contains("ساعتين") || t.contains("ساعتان") -> 120
            t.contains("ساعات") || t.contains("hours") -> (n ?: 1) * 60
            t.contains("ساعه") || t.contains("ساعة") || t.contains("hour") ->
                ((n ?: if (half) 0 else 1) * 60) + if (half) 30 else 0
            t.contains("دقيقه") || t.contains("دقيقة") || t.contains("دقايق") || t.contains("minute") -> n ?: 0
            else -> return null
        }
        if (minutes <= 0) return null
        return now + minutes * 60_000L
    }

    /** «٨» / «8:30» / «8 الصبح» → hour and minute on a 24-hour clock. */
    private fun clock(t: String): Pair<Int, Int>? {
        val match = Regex("(\\d{1,2})(?::(\\d{2}))?").find(t) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        if (minute !in 0..59) return null
        val evening = listOf("مساء", "بالليل", "بعد الظهر", "pm", "evening", "night").any { t.contains(it) }
        val morning = listOf("الصبح", "صباح", "am", "morning").any { t.contains(it) }
        if (evening && hour in 1..11) hour += 12
        if (morning && hour == 12) hour = 0
        if (hour !in 0..23) return null
        return hour to minute
    }

    private fun tomorrow(t: String) = listOf("بكره", "بكرة", "غدا", "غداً", "tomorrow").any { t.contains(it) }

    /** How the reminder is said back: «تمام، هفكرك بكرة الساعة ٨:٠٠». */
    fun describe(at: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = at }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val today = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
        val day = when {
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "النهاردة"
            else -> "بكره"
        }
        return "$day الساعة $hour:${minute.toString().padStart(2, '0')}"
    }
}
