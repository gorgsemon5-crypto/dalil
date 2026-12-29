package com.youssefhossam.dalil

import java.io.File

/**
 * «كل ما محمد يبعت، رُد عليه: مشغول هكلمك».
 *
 * A saved rule, one person, one reply. It fires from the notification itself through the reply action the
 * app published, once per message and never twice for the same one, and only while the switch is on. The
 * words are the user's: a rule is saved only after they see the exact sentence Dalil will send.
 */
data class AutoReplyRule(val who: String, val text: String) {
    fun encode(): String = AutoReplyRule.clean(who) + SEP + AutoReplyRule.clean(text)

    companion object {
        const val SEP = "\u001F"
        fun clean(s: String) = s.replace(SEP, " ").replace("\n", " ").trim()

        fun decode(raw: String): AutoReplyRule? {
            val p = raw.split(SEP)
            if (p.size < 2) return null
            val who = p[0].trim()
            val text = p[1].trim()
            if (who.isEmpty() || text.isEmpty()) return null
            return AutoReplyRule(who, text)
        }
    }
}

class AutoReplyStore(private val file: File) {

    fun all(): List<AutoReplyRule> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { AutoReplyRule.decode(it) }
    }.getOrDefault(emptyList())

    fun save(rule: AutoReplyRule): Boolean = runCatching {
        val kept = all().filterNot { Words.norm(it.who) == Words.norm(rule.who) }
        file.parentFile?.mkdirs()
        file.writeText((kept + rule).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(who: String): Boolean = runCatching {
        file.writeText(all().filterNot { Words.norm(it.who) == Words.norm(who) }.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    /** The rule for this sender, or null. */
    fun forSender(name: String): AutoReplyRule? {
        val said = Words.norm(name)
        if (said.isBlank()) return null
        return all().firstOrNull { Words.norm(it.who) == said }
            ?: all().firstOrNull { r -> val w = Words.norm(r.who); w.isNotBlank() && said.contains(w) }
    }

    companion object {
        fun of(context: android.content.Context) = AutoReplyStore(File(context.filesDir, "auto_replies.txt"))
    }
}

/**
 * «محمد بعت على الواتساب» → «محمد».
 *
 * The verb that ends the name comes in either tense, and the app a message arrived on is never part of
 * who sent it. Getting this wrong is silent: the rule is saved, matches nothing, and never fires.
 */
object PersonName {

    /** The verb that ends the name: «يبعت» and «بعت» both do. */
    private val STOP = listOf(
        "يبعت", "تبعت", "بعت", "بعتت", "بعته", "بعتلي", "يبعتلي",
        "يكتب", "كتب", "كتبت", "يكلمك", "تكلمك", "كلمك", "كلمتك",
        "ترد", "يرد", "راسلك", "يراسلك", "تراسلك",
        "sends", "texts", "calls", "messaged", "wrote",
    )

    /** Where it arrived, never who sent it. */
    private val CHANNELS = listOf(
        "علي واتساب", "علي واتس", "في الواتساب", "واتساب", "واتس",
        "تلجرام", "تليجرام", "ماسنجر", "فيسبوك", "انستجرام", "sms",
    )

    private val CHANNEL_WORDS = setOf(
        "علي", "على", "في", "من", "on", "via", "whatsapp", "واتساب", "واتس", "تلجرام", "ال",
    )

    fun from(head: String): String? {
        var name = head.trim()
        STOP.mapNotNull { k -> name.indexOf(k).takeIf { it >= 0 } }.minOrNull()?.let { name = name.substring(0, it) }
        CHANNELS.forEach { c -> name = name.substringBefore(c) }
        name = name.split(" ").filter { it.isNotBlank() }
            .dropLastWhile { it in CHANNEL_WORDS }
            .joinToString(" ")
            .trim()
            .trim('،', ',', '.')
        return name.ifBlank { null }
    }
}

object AutoReplyRules {

    /**
     * «كل ما محمد يبعت، رُد عليه: مشغول هكلمك» / «لو سارة كلمتك قولها: هكلمك بعدين».
     * The person and the exact words, or null when the sentence is something else.
     */
    fun parse(spoken: String): AutoReplyRule? {
        val t = Words.norm(spoken)
        val trigger = listOf("كل ما", "كل مرة", "لما", "لو", "whenever", "every time").any { t.contains(it) }
        if (!trigger) return null
        val wantsReply = listOf("رد", "رُد", "قول", "قولها", "قوليله", "reply", "answer").any { t.contains(it) }
        if (!wantsReply) return null
        // substringAfter returns the whole sentence when the delimiter is missing, so ask first.
        val cut = if (t.contains(':')) t.substringAfter(':') else t.substringAfter("رد عليه", "")
        if (cut.isBlank()) return null
        val text = if (filler(cut)) "" else cut.trim()
        if (text.length > 200) return null
        val who = who(t.substringBefore(':').ifBlank { t.substringBefore("رد") }) ?: return null
        return AutoReplyRule(who, text)
    }

    /** The name the rule is about: the word after «كل ما»/«لو»/«لما», minus the verbs around it. */
    private fun who(head: String): String? {
        val start = listOf("كل ما", "كل مره", "لما", "لو", "whenever", "every time")
            .mapNotNull { k -> head.indexOf(k).takeIf { it >= 0 }?.let { it + k.length } }
            .minOrNull() ?: return null
        return PersonName.from(head.substring(start))
    }

    /** «تلقائي» is how they asked for the behaviour, not the words to send. */
    fun filler(text: String): Boolean = Words.norm(text).split(" ").all { it in FILLER || it.isBlank() }

    private val FILLER = setOf("تلقايي", "تلقائي", "اوتوماتيك", "auto", "automatically", "لوحده", "بنفسك", "")

    /** True when this notification is from the person the rule is about. */
    fun matches(rule: AutoReplyRule, title: String, body: String): Boolean {
        val who = Words.norm(rule.who)
        if (who.isBlank()) return false
        val t = Words.norm(title)
        val b = Words.norm(body)
        return t.contains(who) || b.contains(who)
    }
}

/** Which notifications have already been answered, so one message never gets two replies. */
class AutoReplySeen(private val keep: Int = 60) {
    private val seen = LinkedHashSet<String>()

    /** True when this message key has not been answered yet. Records it when it is new. */
    fun first(key: String): Boolean {
        if (key.isBlank()) return false
        if (!seen.add(key)) return false
        while (seen.size > keep) {
            val oldest = seen.firstOrNull() ?: break
            seen.remove(oldest)
        }
        return true
    }
}
