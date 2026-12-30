package com.youssefhossam.dalil

import org.json.JSONObject

/**
 * What the sentence means, as the model reads it.
 *
 * The rules in [StandingGoal] and [AutoReplyRules] are patterns written by hand, and a sentence that does
 * not match one of them is simply not understood. The model is asked first for the same facts in a fixed
 * shape; the patterns stay as the fallback for when there is no network or no key.
 */
data class Understanding(
    val kind: String,
    val person: String = "",
    val app: String = "",
    val reply: String = "",
    val time: String = "",
    val task: String = "",
) {
    /** The one field that has to be asked for before anything is saved. */
    val missing: String
        get() = when (kind) {
            Understand.RULE, Understand.TASK -> when {
                person.isBlank() -> "person"
                reply.isBlank() -> "reply"
                else -> ""
            }
            else -> ""
        }
}

object Understand {

    const val RULE = "auto_reply"
    const val TASK = "standing_task"
    const val REMINDER = "reminder"
    const val ACTION = "action"
    const val CHAT = "chat"

    /** The instruction. It asks for one JSON object and nothing else, in the user's own language. */
    fun systemPrompt(): String = """
        أنت تفهم أوامر صاحب التليفون وتحوّلها لبيانات.
        رجّع JSON فقط، بدون أي كلام قبله أو بعده، بالشكل:
        {"kind":"auto_reply|standing_task|reminder|action|chat","person":"","app":"","reply":"","time":"","task":""}
        - auto_reply: يطلب الرد تلقائيًا على شخص لما يبعت. املأ person باسم الشخص فقط (من غير أفعال ولا اسم تطبيق)،
          و reply بالنص اللي هيتبعت. لو مفيش نص رد متكتبش حاجة في reply.
        - standing_task: مهمة متكررة مربوطة بشخص أو وقت. املأ person أو time و task.
        - reminder: تذكير في وقت معين. املأ time و task.
        - action: أمر يتنفذ دلوقتي على التليفون. املأ task بالطلب زي ما هو.
        - chat: كلام عادي مش أمر.
        - app: اسم التطبيق لو اتذكر (واتساب، تلجرام...)، وإلا سيبها فاضية.
        - لو حقل مش معروف سيبه فاضي. ممنوع تخترع اسم شخص أو نص رد.
    """.trimIndent()

    /** Reads the model's answer. Tolerates a sentence wrapped around the object. */
    fun parse(raw: String): Understanding? = runCatching {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = JSONObject(raw.substring(start, end + 1))
        val kind = json.optString("kind").trim().lowercase()
        if (kind.isBlank()) return null
        Understanding(
            kind = kind,
            person = json.optString("person").trim(),
            app = json.optString("app").trim(),
            reply = json.optString("reply").trim(),
            time = json.optString("time").trim(),
            task = json.optString("task").trim(),
        )
    }.getOrNull()

    /** The rule this describes, or null when it is not a rule or is still missing a piece. */
    fun toRule(u: Understanding): AutoReplyRule? {
        if (u.kind != RULE && u.kind != TASK) return null
        if (u.person.isBlank() || u.reply.isBlank()) return null
        return AutoReplyRule(u.person, u.reply)
    }

    /**
     * Does the model read this sentence before the patterns do?
     *
     * Anything that is not a command Dalil already knows how to run. The length check keeps two-word
     * answers ("أيوه"، "كمّل") out of a model round trip they do not need.
     */
    fun readFirst(text: String, knownCommand: Boolean): Boolean =
        !knownCommand && text.trim().split(' ').count { it.isNotBlank() } > 2

    /** The sentence a rule is shown back as, before anything is saved. */
    fun describe(u: Understanding): String {
        val where = if (u.app.isBlank()) "" else " على ${u.app}"
        return "لما ${u.person} يبعت$where، أرد: «${u.reply}»"
    }
}
