package com.youssefhossam.dalil

/**
 * The router's one job: when the normal path could not make sense of a request, offer a command — and only
 * offer it. Nothing here executes anything. A suggestion is a card with two buttons, and the user's yes is
 * the only thing that turns it into an action.
 *
 * The model predicts the whole command now (verb and object), so a confident answer is directly runnable.
 * The object is re-read from the words when it names an installed app or a settings panel, because the
 * model confuses two short Arabic names in the same slot far more often than the words themselves do.
 */
object RouterSuggest {

    const val THRESHOLD = 0.8

    /** Panels the app can open by name; the model only ever suggests one of these. */
    val PANELS = listOf(
        "wifi", "bluetooth", "display", "sound", "battery", "apps", "notifications", "location",
        "language", "keyboard",
    )

    /** How each panel is said in Arabic, so «الواي فاي» finds wifi and not nothing. */
    private val PANEL_WORDS = mapOf(
        "wifi" to listOf("wifi", "واي فاي", "الواي فاي", "الشبكه", "الوايرلس"),
        "bluetooth" to listOf("bluetooth", "بلوتوث", "البلوتوث"),
        "display" to listOf("display", "الشاشه", "العرض", "الاضاءه"),
        "sound" to listOf("sound", "الصوت", "النغمه", "الاصوات"),
        "battery" to listOf("battery", "البطاريه", "الطاقه"),
        "apps" to listOf("apps", "التطبيقات", "البرامج"),
        "notifications" to listOf("notifications", "الاشعارات"),
        "location" to listOf("location", "الموقع"),
        "language" to listOf("language", "اللغه", "اللغات"),
        "keyboard" to listOf("keyboard", "الكيبورد"),
    )

    /**
     * The command to offer, or null when the model is not sure enough to bother the user.
     * [route] is the loaded model (null when the file is missing), [apps] the installed app names.
     */
    fun suggestion(
        route: ((String) -> FastRouter.Route?)?,
        text: String,
        apps: List<String> = emptyList(),
    ): String? {
        if (route == null || text.isBlank()) return null
        val hit = runCatching { route(text) }.getOrNull() ?: return null
        if (hit.confidence < THRESHOLD) return null
        val command = hit.intent.trim()
        if (command.isBlank() || command == "unknown") return null
        return repair(command, text, apps)
    }

    /** Keeps the model's verb, but takes the object from the words when they name something we know. */
    fun repair(command: String, text: String, apps: List<String> = emptyList()): String {
        val verb = command.substringBefore(' ')
        val said = Words.norm(text)
        // «افتح اعدادات الواي فاي» names a settings panel even though the model heard «open».
        val panel = PANEL_WORDS
            .flatMap { (canonical, words) -> words.map { canonical to Words.norm(it) } }
            .filter { (_, key) -> key.length > 2 && said.contains(key) }
            .maxByOrNull { it.second.length }
        val aboutSettings = verb == "settings" || said.contains("اعدادات") || said.contains("settings")
        if (panel != null && aboutSettings) return "settings " + quote(panel.first)
        if (verb == "open") {
            val best = apps
                .filter { it.isNotBlank() }
                .map { it to Words.norm(it) }
                .filter { (_, key) -> key.length > 2 && said.contains(key) }
                .maxByOrNull { it.second.length }
            if (best != null) return "open " + quote(best.first)
        }
        if (verb == "settings") {
            val best = PANELS
                .map { it to Words.norm(it) }
                .filter { (_, key) -> said.contains(key) }
                .maxByOrNull { it.second.length }
            if (best != null) return "settings " + quote(best.first)
        }
        return command
    }

    /** The card the user answers: what was understood, and the command it would run. */
    fun card(command: String, arabic: Boolean): String =
        if (arabic) "فهمت إنك تقصد: $command — أنفّذ؟"
        else "I understood: $command — run it?"

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
