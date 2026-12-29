package com.youssefhossam.dalil

/**
 * «كلم ماما» / «ابعت لمحمد»: the number the user meant, taken from the contacts the phone already holds.
 *
 * Pure Kotlin on purpose: the caller reads the contacts and passes them in, so the rule that decides
 * "this name is that number" is a unit test without a phone. A number spoken in the request always wins,
 * because a number the user said is never something to look up.
 */
object PhoneTarget {

    sealed class Pick {
        /** The request itself carried a number. */
        class Number(val digits: String) : Pick()

        /** One contact, clearly the one meant. */
        class Contact(val name: String, val digits: String) : Pick()

        /** Several contacts are close enough that guessing would dial the wrong person. */
        class Many(val names: List<String>) : Pick()

        /** Nothing in the phone matches. */
        object None : Pick()
    }

    fun pick(target: String, contacts: List<Pair<String, String>>): Pick {
        val digits = target.filter { it.isDigit() || it == '+' || it == ' ' }.trim()
        if (digits.count { it.isDigit() } >= 3) return Pick.Number(digits.filter { it.isDigit() || it == '+' })
        val said = Words.norm(target).trim()
        if (said.isEmpty()) return Pick.None
        val scored = contacts.mapNotNull { (name, number) ->
            val clean = number.filter { it.isDigit() || it == '+' }
            if (clean.isEmpty()) return@mapNotNull null
            val s = score(said, Words.norm(name))
            if (s <= 0.0) null else Triple(name, clean, s)
        }.sortedByDescending { it.third }
        val best = scored.firstOrNull() ?: return Pick.None
        val next = scored.getOrNull(1)
        // Two names that score the same are two people: asking is better than dialling the wrong one.
        if (next != null && next.third >= 0.8 && best.third - next.third < 0.05) {
            return Pick.Many(scored.take(3).map { it.first })
        }
        return Pick.Contact(best.first, best.second)
    }

    /** A name match, not a text match: «ماما» finds «ماما ❤» but «محمد» does not pull every «أحمد». */
    private fun score(query: String, name: String): Double {
        if (name.isEmpty()) return 0.0
        if (query == name) return 1.0
        val qWords = query.split(' ').filter { it.isNotEmpty() }
        val nWords = name.split(' ').filter { it.isNotEmpty() }
        if (nWords.isEmpty()) return 0.0
        if (name.startsWith(query)) return 0.92
        if (qWords.all { qw -> nWords.any { it == qw } }) return 0.85
        if (nWords.all { nw -> qWords.any { it == nw } }) return 0.80
        if (name.contains(query)) return 0.75
        if (qWords.any { qw -> qw.length >= 3 && nWords.any { it.startsWith(qw) } }) return 0.65
        return 0.0
    }
}
