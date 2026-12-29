package com.youssefhossam.dalil

/**
 * The two sentences that create a place watch: «سجّل المكان ده اسمه البيت» and «لما أوصل البيت شغّل الكشاف».
 *
 * The first remembers where the user is standing under a name; the second attaches an action to arriving
 * there. Both are parsed here and nothing else: no location is read and no watch is saved in this file.
 *
 * Pure Kotlin, so what the user's sentence means is a unit test.
 */
object PlacePhrases {

    sealed class Phrase {
        /** «سجّل المكان ده اسمه البيت» */
        data class Save(val name: String) : Phrase()
        /** «لما أوصل البيت شغّل الكشاف» */
        data class Arrive(val name: String, val action: String) : Phrase()
        /** «لما أسيب البيت اقفل الكشاف» */
        data class Leave(val name: String, val action: String) : Phrase()
    }

    private val saveRx = Regex(
        "^(?:سجل|احفظ|خزن)\\s+(?:المكان|مكان|هنا|ده)(?:\\s+ده)?\\s*(?:اسمه|باسم|باسمه|اسمها)?\\s*(.{1,30})$",
    )
    private val arriveRx = Regex(
        "^(?:لما|لو|when)\\s+(?:اوصل|أوصل|وصلت|i arrive)\\s+(.{1,30}?)\\s+(?:شغل|اعمل|نفذ|افتح|اقفل|قول|do|run|open)\\s+(.{1,120})$",
    )
    private val leaveRx = Regex(
        "^(?:لما|لو|when)\\s+(?:اسيب|أسيب|سيب|اطلع من|i leave)\\s+(.{1,30}?)\\s+(?:شغل|اعمل|نفذ|افتح|اقفل|قول|do|run|open)\\s+(.{1,120})$",
    )

    fun parse(spoken: String): Phrase? {
        val t = Words.norm(spoken)
        if (t.isBlank()) return null
        arriveRx.matchEntire(t)?.let { m ->
            val name = m.groupValues[1].trim()
            val action = m.groupValues[2].trim()
            if (name.isNotEmpty() && action.isNotEmpty()) return Phrase.Arrive(name, action)
        }
        leaveRx.matchEntire(t)?.let { m ->
            val name = m.groupValues[1].trim()
            val action = m.groupValues[2].trim()
            if (name.isNotEmpty() && action.isNotEmpty()) return Phrase.Leave(name, action)
        }
        saveRx.matchEntire(t)?.let { m ->
            val name = m.groupValues[1].trim()
            if (name.isNotEmpty()) return Phrase.Save(name)
        }
        return null
    }
}
