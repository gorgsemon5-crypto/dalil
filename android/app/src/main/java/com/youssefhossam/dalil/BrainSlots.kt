package com.youssefhossam.dalil

/**
 * The small local brain: a family classifier plus exact slot filling.
 *
 * The 121-command model was right about the verb and wrong about the object — «أحمد» came back as «محمد».
 * Splitting the job fixes that at the root: 33 families come from a 1 MB model, and the object is read
 * from the words with a lexicon (installed apps, the phone's contacts, saved places, panels, numbers). The
 * result is a whole command line, and a family the words do not support is refused instead of guessed.
 *
 * Pure Kotlin, so every rule here is a unit test.
 */
object BrainSlots {

    /** How each settings panel is said, Arabic and English. */
    val PANEL_WORDS = mapOf(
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

    private val APP_ALIASES = mapOf(
        "الواتس" to "واتساب", "الواتساب" to "واتساب", "whatsapp" to "واتساب",
        "اليوتيوب" to "يوتيوب", "youtube" to "يوتيوب",
        "الفيس" to "فيسبوك", "facebook" to "فيسبوك",
        "الانستا" to "انستجرام", "instagram" to "انستجرام",
        "التليجرام" to "تليجرام", "telegram" to "تليجرام",
        "chrome" to "كروم", "camera" to "الكاميرا", "calculator" to "الحاسبه",
    )

    private val CONTACT_ALIASES = mapOf(
        "mohamed" to "محمد", "mohammed" to "محمد", "ahmed" to "احمد", "sara" to "ساره",
        "sarah" to "ساره", "ali" to "علي", "mona" to "منى", "youssef" to "يوسف",
        "karim" to "كريم", "nour" to "نوره", "mariam" to "مريم", "hisham" to "هشام",
    )

    private val PLACE_ALIASES = mapOf(
        "home" to "البيت", "work" to "الشغل", "university" to "الجامعه", "school" to "المدرسه",
        "airport" to "المطار", "mall" to "المول", "hospital" to "المستشفي",
    )

    /** Words that must appear before a family's command is allowed: a suggestion with no anchor is noise. */
    private val ANCHORS = mapOf(
        "back" to listOf("ارجع", "رجوع", "باك", "ورا", "back"),
        "home" to listOf("رئيسي", "هوم", "home"),
        "recents" to listOf("التطبيقات", "اخيره", "recents", "فاتحه"),
        "notifications" to listOf("اشعارات", "notifications"),
        "quicksettings" to listOf("سريعه", "الاختصارات", "quick"),
        "enter" to listOf("انتر", "كيبورد", "enter"),
        "screenshot" to listOf("سكرين", "لقطه", "صور", "screenshot"),
        "brief" to listOf("اخبار", "ملخص", "brief"),
        "where" to listOf("فين", "مكاني", "where"),
        "device_info" to listOf("الجهاز", "بطاريه", "مساحه", "device"),
        "study" to listOf("مذاكره", "ذاكره", "study"),
        "read_notifs" to listOf("اقرا", "اشعارات", "read"),
        "volume_up" to listOf("الصوت", "volume", "ارفع"),
        "volume_down" to listOf("الصوت", "volume", "وطي", "اخفض"),
        "volume_mute" to listOf("الصوت", "mute", "اسكت", "اكتم"),
        "media_play" to listOf("الموسيقى", "اغنيه", "play", "شغل"),
        "media_pause" to listOf("الموسيقى", "اغنيه", "pause", "وقف"),
        "media_next" to listOf("بعدها", "next", "التايه"),
        "media_prev" to listOf("قبلها", "prev", "فاتت"),
        "torch_on" to listOf("كشاف", "فلاش", "torch", "نور"),
        "torch_off" to listOf("كشاف", "فلاش", "torch", "اطفي", "اقفل"),
        "alarm" to listOf("منبه", "نبهني", "صحي", "alarm"),
        "timer" to listOf("مؤقت", "تايمر", "timer", "دقايق", "دقيقه"),
    )

    private val FIXED = mapOf(
        "volume_up" to "volume up", "volume_down" to "volume down", "volume_mute" to "volume mute",
        "media_play" to "media play", "media_pause" to "media pause", "media_next" to "media next",
        "media_prev" to "media prev", "torch_on" to "torch on", "torch_off" to "torch off",
        "screenshot" to "screenshot", "back" to "back", "home" to "home", "recents" to "recents",
        "notifications" to "notifications", "quicksettings" to "quicksettings", "enter" to "enter",
        "brief" to "brief", "where" to "where", "device_info" to "device_info", "study" to "study",
        "read_notifs" to "read_notifs",
    )

    fun hasPanel(text: String): Boolean {
        val said = Words.norm(text)
        if (!said.contains("اعدادات") && !said.contains("settings")) return false
        return PANEL_WORDS.values.any { words -> words.any { Words.norm(it).isNotBlank() && said.contains(Words.norm(it)) } }
    }

    fun anchored(family: String, text: String): Boolean {
        val words = ANCHORS[family] ?: return true
        val said = Words.norm(text)
        return words.any { said.contains(Words.norm(it)) }
    }

    /** The whole command for a family, or null when the words do not supply what it needs. */
    fun fill(
        family: String,
        text: String,
        apps: List<String> = emptyList(),
        contacts: List<String> = emptyList(),
        places: List<String> = emptyList(),
    ): String? {
        val said = Words.norm(text)
        fun bestIn(pool: List<String>): String? {
            var best: Pair<Int, String>? = null
            for (item in pool) {
                val key = Words.norm(item)
                if (key.length <= 2) continue
                val stem = if (key.startsWith("ال")) key.substring(2) else key
                for (probe in listOf(key, stem, "ل$stem", "ب$stem", "و$stem")) {
                    if (probe.length > 2 && said.contains(probe)) {
                        if (best == null || probe.length > best!!.first) best = probe.length to item
                        break
                    }
                }
            }
            return best?.second
        }
        fun aliasIn(aliases: Map<String, String>): String? =
            aliases.entries.firstOrNull { said.contains(Words.norm(it.key)) }?.value

        return when (family) {
            "open" -> (bestIn(apps) ?: aliasIn(APP_ALIASES))?.let { "open ${quote(it)}" }
            "settings" -> {
                var panel: String? = null
                for ((canonical, words) in PANEL_WORDS) {
                    if (words.any { said.contains(Words.norm(it)) }) {
                        panel = canonical
                        break
                    }
                }
                panel?.let { "settings ${quote(it)}" }
            }
            "call", "whatsapp", "sms" ->
                (bestIn(contacts) ?: aliasIn(CONTACT_ALIASES))?.let { "$family ${quote(it)}" }
            "maps", "navigate" ->
                (bestIn(places) ?: aliasIn(PLACE_ALIASES))?.let { "$family ${quote(it)}" }
            "alarm" -> {
                val nums = digits(text).split(' ').mapNotNull { it.trim().toIntOrNull() }.take(2)
                if (nums.size == 2) "alarm ${nums[0]} ${nums[1]}" else null
            }
            "timer" -> {
                val n = digits(text).split(' ').mapNotNull { it.trim().toIntOrNull() }.firstOrNull()
                n?.let { "timer ${it * 60}" }
            }
            else -> FIXED[family]
        }
    }

    /** The family resolved against the words, with the guards in one place. */
    fun resolve(
        text: String,
        family: String,
        apps: List<String> = emptyList(),
        contacts: List<String> = emptyList(),
        places: List<String> = emptyList(),
    ): String? {
        var kind = family
        if (hasPanel(text)) kind = "settings"
        else if (kind == "settings" && fill("open", text, apps, contacts, places) != null) kind = "open"
        if (!anchored(kind, text)) return null
        return fill(kind, text, apps, contacts, places)
    }

    private fun digits(raw: String): String = LocalTools.arabicDigitsToLatin(raw)
        .replace(Regex("[^0-9]+"), " ")
        .trim()

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
