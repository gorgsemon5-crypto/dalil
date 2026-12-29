package com.youssefhossam.dalil

/**
 * One list of reasons, in the user's own language.
 *
 * «مقدرش» is not an answer: it says nothing about what to fix. Every capability that fails says which of
 * these it hit, and what would make it work. The list is closed on purpose, so a new failure cannot
 * invent a new vague sentence.
 */
object Failure {

    enum class Why(val ar: String, val en: String) {
        PERMISSION("محتاج صلاحية", "permission missing"),
        SETTING_OFF("المفتاح مقفول في الإعدادات", "the setting is off"),
        MISSING("مش موجود على الجهاز", "not on this phone"),
        NOT_READY("الشاشة مش جاهزة", "the screen is not ready"),
        NETWORK("الشبكة مش مساعدة", "the network is not cooperating"),
        UNSURE("مش متأكد من اللي تقصده", "not sure which one was meant"),
        UNSUPPORTED("مش مدعوم على نسخة أندرويد دي", "not supported on this Android version"),
        BUSY("مشغول بحاجة تانية", "busy with something else"),
    }

    /** The sentence the user hears: the reason, then the detail that makes it actionable. */
    fun say(why: Why, detail: String = "", arabic: Boolean = true): String {
        val head = if (arabic) why.ar else why.en
        if (detail.isBlank()) return head
        return if (arabic) "$head: $detail" else "$head: $detail"
    }

    /** Which reason an older message was really about, so old paths can be brought onto the list. */
    fun classify(message: String): Why? {
        val m = Words.norm(message)
        return when {
            m.contains("permission") || m.contains("صلاحيه") || m.contains("صلاحية") -> Why.PERMISSION
            m.contains("off in dalil settings") || m.contains("مقفول") -> Why.SETTING_OFF
            m.contains("not supported") || m.contains("android 12") || m.contains("needs android") -> Why.UNSUPPORTED
            m.contains("no contact") || m.contains("no torch") || m.contains("not readable") || m.contains("مش موجود") -> Why.MISSING
            m.contains("screen") || m.contains("شاشه") || m.contains("الشاشة") -> Why.NOT_READY
            m.contains("network") || m.contains("connection") || m.contains("الشبكه") -> Why.NETWORK
            m.contains("more than one") || m.contains("أكتر من") || m.contains("not sure") -> Why.UNSURE
            m.contains("busy") || m.contains("مشغول") -> Why.BUSY
            else -> null
        }
    }
}
