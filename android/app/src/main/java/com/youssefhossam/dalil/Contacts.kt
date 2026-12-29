package com.youssefhossam.dalil

import android.Manifest
import android.content.pm.PackageManager
import android.provider.ContactsContract

/**
 * Finding someone by the name the user says out loud.
 *
 * «كلم ماما» only works if Dalil can turn a name into a number, and the phone already knows it. This reads
 * the contacts on the device, folds the Arabic the same way the rest of Dalil does, and returns the few
 * closest names with their numbers so the caller can confirm before anything is dialled.
 *
 * It never places a call and never writes anything: it answers a question. Off in Settings until the user
 * turns it on, and with no permission it says so instead of failing.
 */
class Contacts(private val svc: AgentService) {

    data class Hit(val name: String, val number: String, val score: Double)

    fun allowed(): Boolean = svc.prefs.contactsLookup &&
        svc.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Every contact name, for reading an object out of a sentence. Empty without the permission. */
    fun names(limit: Int = 300): List<String> {
        if (!allowed()) return emptyList()
        val out = LinkedHashSet<String>()
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            svc.contentResolver.query(uri, cols, null, null, null)?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(cols[0])
                while (c.moveToNext() && out.size < limit) {
                    c.getString(nameCol)?.trim()?.takeIf { it.isNotBlank() }?.let { out += it }
                }
            }
        }
        return out.toList()
    }

    /** The closest names to [query], best first. Empty when the permission is off or nothing matches. */
    fun find(query: String, limit: Int = 5): List<Hit> {
        if (!allowed()) return emptyList()
        val q = ElementMatcher.normalize(query)
        if (q.isEmpty()) return emptyList()
        val rows = ArrayList<Hit>()
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val cols = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            svc.contentResolver.query(uri, cols, null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC")?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(cols[0])
                val numCol = c.getColumnIndexOrThrow(cols[1])
                while (c.moveToNext() && rows.size < 400) {
                    val name = c.getString(nameCol)?.trim().orEmpty()
                    val number = c.getString(numCol)?.trim().orEmpty()
                    if (name.isEmpty() || number.isEmpty()) continue
                    val score = score(q, ElementMatcher.normalize(name))
                    if (score >= 0.55) rows += Hit(name, number, score)
                }
            }
        }
        return rows.sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.name }).take(limit)
    }

    /**
     * A name match, not a text match: «ماما» has to find «ماما» stored as «ماما ❤», and «محمد» has to find
     * «محمد أحمد» without also pulling every «أحمد» in the phone.
     */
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

    /** What the model gets to see: the names it can offer, with the numbers behind them. */
    fun describe(query: String): String {
        if (!svc.prefs.contactsLookup) return "reading contacts is off in Dalil settings"
        if (svc.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "contacts permission is not granted to Dalil; allow it in the phone's app permissions and ask again"
        }
        val hits = find(query)
        if (hits.isEmpty()) return "no contact matches «$query»"
        return hits.joinToString("\n") { "${it.name}: ${it.number}" }
    }
}
