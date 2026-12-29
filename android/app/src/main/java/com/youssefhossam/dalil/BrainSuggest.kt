package com.youssefhossam.dalil

/**
 * The brain's only output is a suggestion.
 *
 * It is asked last, after the instant commands, the grammar and the local tools have all failed to make
 * sense of the request. It answers with a whole command line and a confidence; the caller shows it and
 * waits. Nothing in this file runs anything, and nothing here acts on its own.
 */
object BrainSuggest {

    const val THRESHOLD = 0.8

    fun suggestion(
        brain: FastRouter?,
        text: String,
        apps: List<String> = emptyList(),
        contacts: List<String> = emptyList(),
        places: List<String> = emptyList(),
    ): String? {
        if (brain == null || text.isBlank()) return null
        val route = runCatching { brain.route(text) }.getOrNull() ?: return null
        if (route.confidence < THRESHOLD) return null
        if (route.intent == "unknown") return null
        return BrainSlots.resolve(route.intent, text, apps, contacts, places)
    }

    fun card(command: String, arabic: Boolean): String =
        if (arabic) "فهمت إنك تقصد: $command — أنفّذ؟"
        else "I understood: $command — run it?"
}
