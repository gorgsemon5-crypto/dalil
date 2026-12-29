package com.youssefhossam.dalil

/**
 * Fifty notifications are not information. This turns a pile of them into at most three lines a person can
 * hold in their head: who is waiting on them, what is only noise, and what looks urgent.
 *
 * Pure Kotlin with the clock passed in, so the grouping and the wording are unit tests.
 */
object NotifSummary {

    data class Line(val app: String, val who: String, val count: Int, val urgent: Boolean)

    /**
     * Groups the last [windowMs] of messages by app and sender, newest first, and keeps at most [maxLines].
     * Anything that scored as a question outranks anything that did not.
     */
    fun lines(items: List<DayMessage>, now: Long, maxLines: Int = 3, windowMs: Long = 8 * 60 * 60_000L): List<Line> {
        val recent = items.filter { now - it.at <= windowMs && it.text.isNotBlank() }
        if (recent.isEmpty()) return emptyList()

        val groups = LinkedHashMap<String, Line>()
        for (m in recent.sortedByDescending { it.at }) {
            val key = m.app + "|" + m.who
            val urgent = NotificationScorer.score(m.app, m.who, m.text, 4) >= 0.6
            val existing = groups[key]
            groups[key] = if (existing == null) {
                Line(m.app, m.who, 1, urgent)
            } else {
                existing.copy(count = existing.count + 1, urgent = existing.urgent || urgent)
            }
        }
        return groups.values
            .sortedWith(compareByDescending<Line> { it.urgent }.thenByDescending { it.count })
            .take(maxLines)
    }

    /** The three lines as one short paragraph, or "" when there is nothing worth saying. */
    fun text(items: List<DayMessage>, now: Long, maxLines: Int = 3): String {
        val lines = lines(items, now, maxLines)
        if (lines.isEmpty()) return ""
        return lines.joinToString("، ") { line ->
            val who = line.who.ifBlank { appName(line.app) }
            when {
                line.count == 1 && line.urgent -> "$who مستني رد"
                line.count == 1 -> "$who كتب"
                line.urgent -> "${line.count} من $who، فيهم اللي مستني رد"
                else -> "${line.count} رسايل من $who"
            }
        } + "."
    }

    private fun appName(pkg: String): String = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}
