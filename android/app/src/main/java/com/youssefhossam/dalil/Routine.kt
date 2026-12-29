package com.youssefhossam.dalil

/**
 * One routine the user taught by doing it once by hand.
 *
 * A step is a fingerprint, never a coordinate: the package, the view id, the text, the role and the way
 * down the tree. That is what lets the same routine still work after a button moves or gets renamed, and
 * what makes it impossible for a routine to tap blindly at a spot on the screen.
 *
 * Pure Kotlin with its own tiny text format, so it is stored, read and tested without Android.
 */
data class RoutineStep(
    /** The Arabic sentence the user reads in the list: «دوس على محمد». */
    val goal: String,
    val pkg: String = "",
    val viewId: String = "",
    val label: String = "",
    val role: String = "",
    val path: String = "",
    /** What was typed here, with `{{اسم}}` for anything the user wrote (filled in before the run). */
    val input: String = "",
    /** True for the step that sends, calls, pays or deletes: the run stops and asks before it. */
    val needsConfirm: Boolean = false,
    /** A password field or a banking app: the value was never stored and the routine never replays it. */
    val blocked: Boolean = false,
) {
    /** True when this step is where something leaves the phone. */
    val sends: Boolean get() = needsConfirm || blocked

    fun encode(): String = listOf(
        clean(goal), clean(pkg), clean(viewId), clean(label), clean(role), clean(path), clean(input),
        if (needsConfirm) "1" else "0",
        if (blocked) "1" else "0",
    ).joinToString(SEP)

    companion object {
        const val SEP = "\u001F"

        fun clean(raw: String): String = raw.replace(SEP, " ").replace("\n", " ").trim()

        fun decode(line: String): RoutineStep? {
            val parts = line.split(SEP)
            if (parts.size < 9) return null
            return RoutineStep(
                goal = parts[0],
                pkg = parts[1],
                viewId = parts[2],
                label = parts[3],
                role = parts[4],
                path = parts[5],
                input = parts[6],
                needsConfirm = parts[7] == "1",
                blocked = parts[8] == "1",
            )
        }
    }
}

/** A whole routine: the name the user gave it, its steps, and whether it asks before sending. */
data class Routine(
    val id: String,
    val name: String,
    val steps: List<RoutineStep> = emptyList(),
    val askBeforeSend: Boolean = true,
    val createdAt: Long = 0L,
    val lastUsed: Long = 0L,
) {
    /** Names of the blanks the user must fill before the run starts, in the order they appear. */
    fun placeholders(): List<String> = steps
        .flatMap { PLACEHOLDER.findAll(it.input).map { m -> m.groupValues[1].trim() }.toList() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun encode(): String = buildString {
        appendLine(HEADER)
        appendLine("id=${RoutineStep.clean(id)}")
        appendLine("name=${RoutineStep.clean(name)}")
        appendLine("ask=${if (askBeforeSend) "1" else "0"}")
        appendLine("created=$createdAt")
        appendLine("used=$lastUsed")
        appendLine("steps=${steps.size}")
        for (step in steps) appendLine(step.encode())
    }

    companion object {
        const val HEADER = "dalil-routine 1"
        val PLACEHOLDER = Regex("\\{\\{([^{}]{1,40})\\}\\}")

        fun decode(text: String): Routine? {
            val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.isEmpty() || lines[0].trim() != HEADER) return null
            val fields = lines.drop(1)
                .takeWhile { it.contains('=') && !it.contains(RoutineStep.SEP) }
                .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
            val id = fields["id"] ?: return null
            val name = fields["name"] ?: return null
            val steps = lines.drop(1 + fields.size).mapNotNull { RoutineStep.decode(it) }
            return Routine(
                id = id,
                name = name,
                steps = steps,
                askBeforeSend = fields["ask"] != "0",
                createdAt = fields["created"]?.toLongOrNull() ?: 0L,
                lastUsed = fields["used"]?.toLongOrNull() ?: 0L,
            )
        }
    }
}
