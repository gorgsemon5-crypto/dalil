package com.youssefhossam.dalil

/**
 * «ده» و«اللي فوق» و«التاني»: what a person means when they point with a word instead of a name.
 *
 * Without this, every follow-up has to repeat the whole name of the thing on screen, which is not how
 * anyone talks. The answer is always an element that is actually on the screen right now — when the words
 * do not pick exactly one, the answer is null and the assistant asks, rather than guessing.
 *
 * Pure Kotlin over a [Snap], so the pointing is a unit test.
 */
object Deixis {

    private val thisWords = listOf("ده", "دي", "دا", "هو", "هي", "this", "it", "that")
    private val aboveWords = listOf("اللي فوق", "فوق", "اللي فوقه", "above", "the one above")
    private val belowWords = listOf("اللي تحت", "تحت", "اللي تحته", "below", "the one below")
    private val lastWords = listOf("الاخير", "الأخير", "اخر واحد", "آخر واحد", "last", "the last one")
    private val ordinals = listOf(
        "الاول" to 1, "الأول" to 1, "first" to 1,
        "التاني" to 2, "الثاني" to 2, "second" to 2,
        "التالت" to 3, "الثالث" to 3, "third" to 3,
        "الرابع" to 4, "fourth" to 4,
    )

    /**
     * The element the words point at, or null when they point at nothing or at more than one thing.
     * [anchor] is the element the user was last talking about, if the app knows it.
     */
    fun resolve(spoken: String, snap: Snap, anchor: SnapItem? = null): SnapItem? {
        val t = Words.norm(spoken)
        if (t.isBlank()) return null
        val actionable = snap.items.filter { it.label.isNotBlank() || it.viewId.isNotBlank() }
        if (actionable.isEmpty()) return null

        if (thisWords.any { t == it || t.endsWith(" $it") }) {
            // «ده» means the one being talked about; without one, the only field on screen is the guess
            // that cannot be wrong — more than one and we ask instead.
            anchor?.let { if (it in actionable) return it }
            val fields = actionable.filter { it.editable }
            return fields.singleOrNull()
        }
        if (aboveWords.any { t.contains(it) }) return neighbour(actionable, anchor, -1)
        if (belowWords.any { t.contains(it) }) return neighbour(actionable, anchor, +1)
        if (lastWords.any { t.contains(it) }) return actionable.lastOrNull()

        for ((word, index) in ordinals) {
            if (t.contains(word)) {
                val ordered = actionable.sortedBy { top(it) }
                return ordered.getOrNull(index - 1)
            }
        }
        return null
    }

    /** The nearest element strictly above (or below) the anchor on the screen. */
    private fun neighbour(items: List<SnapItem>, anchor: SnapItem?, direction: Int): SnapItem? {
        if (anchor == null) return null
        val y = top(anchor)
        return items
            .filter { it != anchor }
            .filter { if (direction < 0) top(it) < y else top(it) > y }
            .minByOrNull { kotlin.math.abs(top(it) - y) }
    }

    /** Vertical position from the snapshot's "left,top" bounds; items without bounds sort last. */
    fun top(item: SnapItem): Int =
        item.bounds.substringAfter(',', "").substringBefore(')').trim().toIntOrNull() ?: Int.MAX_VALUE
}
