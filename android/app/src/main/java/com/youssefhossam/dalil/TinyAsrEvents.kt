package com.youssefhossam.dalil

import org.json.JSONArray

/**
 * The library's JSON events turned into one running text.
 *
 * tinyasr answers every push with a small array of events: `commit` (words that are final, appended),
 * `replace` (the whole sentence rewritten by the full-context pass), `partial` (the open words, which replace
 * the previous partial) and `eou` (the end-of-turn head and how sure it is). Keeping this apart from the audio
 * loop means the streaming rules are tested on a JVM, without a phone or a model.
 */
object TinyAsrEvents {

    /** One utterance being heard. */
    class Turn {
        val committed = StringBuilder()

        /** The words that are not final yet; replaces the previous partial. */
        var partial: String = ""

        /** The model's end-of-turn probability for the last sentence it finished, 0 when it said nothing. */
        var eou: Float = 0f

        /** What the screen shows: everything final, then the open words. */
        val text: String
            get() {
                val head = committed.toString().trim()
                val tail = partial.trim()
                return when {
                    head.isEmpty() -> tail
                    tail.isEmpty() -> head
                    else -> "$head $tail"
                }
            }

        /** Only what is final: the text a task may act on. */
        val finalText: String get() = committed.toString().trim()
    }

    /** Apply one answer of the library to [turn]. Unknown event types are ignored, as the library may add some. */
    fun apply(turn: Turn, json: String) {
        val events = runCatching { JSONArray(json) }.getOrNull() ?: return
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            when (event.optString("type")) {
                "commit" -> {
                    append(turn.committed, words(event.optJSONArray("words")))
                    turn.partial = ""
                }
                "replace" -> {
                    turn.committed.setLength(0)
                    append(turn.committed, words(event.optJSONArray("words")))
                    turn.partial = ""
                }
                "partial" -> {
                    val open = words(event.optJSONArray("open"))
                    val tail = words(event.optJSONArray("tail"))
                    turn.partial = when {
                        open.isEmpty() -> tail
                        tail.isEmpty() -> open
                        else -> "$open $tail"
                    }
                }
                "eou" -> turn.eou = event.optDouble("p", 0.0).toFloat()
            }
        }
    }

    /** The words of one array, written the way the library says: `join` means no space before the word. */
    fun words(array: JSONArray?): String {
        if (array == null || array.length() == 0) return ""
        val out = StringBuilder()
        for (i in 0 until array.length()) {
            val word = array.optJSONObject(i) ?: continue
            val text = word.optString("text")
            if (text.isEmpty()) continue
            if (out.isNotEmpty() && !word.optBoolean("join", false)) out.append(' ')
            out.append(text)
        }
        return out.toString().trim()
    }

    private fun append(into: StringBuilder, text: String) {
        if (text.isEmpty()) return
        if (into.isNotEmpty()) into.append(' ')
        into.append(text)
    }
}
