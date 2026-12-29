package com.youssefhossam.dalil

import java.io.File
import java.util.Calendar

/**
 * المهام الدائمة: the user gives a goal in their own words, and Dalil keeps doing it.
 *
 * A task is four things and nothing more: when it runs (a message from someone, or a time of day), what it
 * does (a reply, a command line, or a sentence to say), how much it may do (runs per day, and when it
 * ends), and whether it is still on. Every run is counted and written to the ledger, so the user can see
 * what Dalil did on their behalf.
 *
 * Pure Kotlin over a file with the clock passed in: parsing, the limits and the run bookkeeping are all
 * unit tests. The service only calls [due] and [afterRun].
 */
data class StandingTask(
    val id: String,
    val goal: String,
    val trigger: String,
    val action: String,
    val perDay: Int = 3,
    val until: Long = 0L,
    val runs: Int = 0,
    val day: Int = 0,
    val lastRun: Long = 0L,
    val paused: Boolean = false,
) {
    fun encode(): String = listOf(
        id, clean(goal), trigger, action, perDay.toString(), until.toString(),
        runs.toString(), day.toString(), lastRun.toString(), if (paused) 1 else 0,
    ).joinToString(SEP)

    companion object {
        const val SEP = "\u001F"
        fun clean(s: String) = s.replace(SEP, " ").replace("\n", " ").trim()

        fun decode(raw: String): StandingTask? {
            val p = raw.split(SEP)
            if (p.size < 10) return null
            val trigger = p[2].trim()
            val action = p[3].trim()
            if (p[0].isBlank() || trigger.isEmpty() || action.isEmpty()) return null
            return StandingTask(
                id = p[0],
                goal = p[1],
                trigger = trigger,
                action = action,
                perDay = p[4].toIntOrNull() ?: 3,
                until = p[5].toLongOrNull() ?: 0L,
                runs = p[6].toIntOrNull() ?: 0,
                day = p[7].toIntOrNull() ?: 0,
                lastRun = p[8].toLongOrNull() ?: 0L,
                paused = p[9] == "1",
            )
        }
    }
}

class StandingTaskStore(private val file: File) {

    fun all(): List<StandingTask> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { StandingTask.decode(it) }
    }.getOrDefault(emptyList())

    fun active(): List<StandingTask> = all().filterNot { it.paused }

    fun get(id: String): StandingTask? = all().firstOrNull { it.id == id }

    fun save(task: StandingTask): Boolean = runCatching {
        val kept = all().filterNot { it.id == task.id }
        if (kept.size >= MAX_TASKS && task.id !in all().map { it.id }) return false
        file.parentFile?.mkdirs()
        file.writeText((kept + task).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(id: String): Boolean = runCatching {
        file.writeText(all().filterNot { it.id == id }.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    /** «وقف المهمة دي»: by id, or by the words the user used to describe it. */
    fun stop(words: String): StandingTask? {
        val said = Words.norm(words)
        val hit = all().firstOrNull { it.id == words.trim() }
            ?: all().firstOrNull { Words.norm(it.goal).contains(said) && said.isNotBlank() }
            ?: return null
        return if (save(hit.copy(paused = true))) hit.copy(paused = true) else null
    }

    companion object {
        const val MAX_TASKS = 20
        fun of(context: android.content.Context) = StandingTaskStore(File(context.filesDir, "standing_tasks.txt"))
    }
}

object StandingGoal {

    /** «كل ما محمد يبعت رُد عليه إني مشغول» / «كل يوم ٨ الصبح ابعتلي ملخص». */
    fun parse(spoken: String, now: Long): StandingTask? {
        val t = Words.norm(spoken)
        if (t.isBlank()) return null
        val time = timeOf(t)
        val message = messageOf(t)
        return when {
            time != null -> StandingTask(
                id = "t$now",
                goal = spoken.trim(),
                trigger = "time:${time.first}:${time.second}",
                action = time.third,
                perDay = 1,
            )
            message != null -> {
                // The reply is sent as the user's words, so take them from what they actually said, not
                // from the folded form used for matching (which drops the hamza).
                var raw = spoken.substringAfter("رد عليه", "").trim()
                if (raw.startsWith(":")) raw = raw.removePrefix(":").trim()
                StandingTask(
                    id = "t$now",
                    goal = spoken.trim(),
                    trigger = "message:${message.first}",
                    action = "reply:" + raw.ifBlank { message.second },
                    perDay = 5,
                )
            }
            else -> null
        }
    }

    /** «كل يوم ٨ الصبح …» → (hour, minute, what to do). */
    private fun timeOf(t: String): Triple<Int, Int, String>? {
        val daily = listOf("كل يوم", "يوميا", "كل صباح", "every day", "daily").any { t.contains(it) }
        if (!daily) return null
        val hour = Regex("(\\d{1,2})(?::(\\d{2}))?").find(t) ?: return null
        var h = hour.groupValues[1].toIntOrNull() ?: return null
        val m = hour.groupValues[2].toIntOrNull() ?: 0
        if (t.contains("مساء") || t.contains("بالليل") || t.contains("pm")) if (h in 1..11) h += 12
        if (h !in 0..23 || m !in 0..59) return null
        val action = t.substringAfter("الصبح").substringAfter("بالليل").substringAfter("مساء").trim()
        if (action.isBlank()) return null
        return Triple(h, m, "say:$action")
    }

    /** «كل ما محمد يبعت رُد عليه إني مشغول» → (name, reply words). */
    private fun messageOf(t: String): Pair<String, String>? {
        val watched = listOf("كل ما", "كل مرة", "لما", "whenever", "every time").any { t.contains(it) }
        if (!watched) return null
        val wantsReply = listOf("رد", "رُد", "قول", "reply", "answer").any { t.contains(it) }
        if (!wantsReply) return null
        val text = t.substringAfter("رد عليه").ifBlank { t.substringAfter("قول").ifBlank { return null } }
            .substringAfter(":").trim().ifBlank { return null }
        if (text.length > 200) return null
        val start = listOf("كل ما", "كل مره", "لما", "whenever", "every time")
            .mapNotNull { k -> t.indexOf(k).takeIf { it >= 0 }?.let { it + k.length } }
            .minOrNull() ?: return null
        val tail = t.substring(start).trim()
        val stop = listOf("يبعت", "تبعت", "يكتب", "يكلمك", "تكلمك", "sends", "texts", "calls")
            .mapNotNull { k -> tail.indexOf(k).takeIf { it >= 0 } }
            .minOrNull() ?: return null
        val who = tail.substring(0, stop).trim().trim('،', ',', '.').ifBlank { return null }
        return who to text
    }

    /** May this task run right now? The caps are the promise that Dalil does not become noise. */
    fun allowed(task: StandingTask, now: Long): Boolean {
        if (task.paused) return false
        if (task.until != 0L && now > task.until) return false
        val today = dayOf(now)
        val runs = if (task.day == today) task.runs else 0
        return runs < task.perDay.coerceIn(1, 50)
    }

    /** A task after one run: the counter moves and the day rolls over. */
    fun afterRun(task: StandingTask, now: Long): StandingTask {
        val today = dayOf(now)
        val runs = if (task.day == today) task.runs else 0
        return task.copy(runs = runs + 1, day = today, lastRun = now)
    }

    fun dayOf(now: Long): Int = (now / 86_400_000L).toInt()

    /** Is a time trigger due in this minute? Once per minute, and the caller counts the run. */
    fun dueNow(task: StandingTask, now: Long): Boolean {
        if (!task.trigger.startsWith("time:")) return false
        val parts = task.trigger.removePrefix("time:").split(':')
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return false
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return false
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        if (cal.get(Calendar.HOUR_OF_DAY) != h || cal.get(Calendar.MINUTE) != m) return false
        // Once per minute even if the tick runs twice.
        return now - task.lastRun > 60_000L
    }

    /** «إيه المهام الشغالة؟» — the list the user hears. */
    fun describe(tasks: List<StandingTask>, now: Long): String {
        if (tasks.isEmpty()) return "مفيش مهام دائمة"
        return tasks.joinToString("\n") { t ->
            val whenIt = when {
                t.trigger.startsWith("time:") -> "كل يوم ${t.trigger.removePrefix("time:")}"
                t.trigger.startsWith("message:") -> "لما ${t.trigger.removePrefix("message:")} يبعت"
                t.trigger.startsWith("place:") -> "لما توصل ${t.trigger.removePrefix("place:")}"
                else -> t.trigger
            }
            val what = when {
                t.action.startsWith("reply:") -> "أرد بـ«${t.action.removePrefix("reply:")}»"
                t.action.startsWith("say:") -> "أقول «${t.action.removePrefix("say:")}»"
                t.action.startsWith("command:") -> "أنفّذ ${t.action.removePrefix("command:")}"
                else -> t.action
            }
            val state = if (t.paused) "متوقفة" else "شغالة"
            val today = if (t.day == dayOf(now)) t.runs else 0
            "• $state · $whenIt → $what · $today/${t.perDay} النهاردة"
        }
    }
}
