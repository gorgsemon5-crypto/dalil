package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * The phrases the user writes for themselves: «لما أقول يلا ننام، شغّل وضع النوم».
 *
 * A taught phrase runs a fixed command line — the same lines the model is allowed to produce — so a user
 * command can never do more than a normal request could. The phrase has to match the whole sentence, which
 * is what stops «ننام» from hijacking «مش عايز ننام».
 *
 * Pure Kotlin over a directory, so it is stored and tested without Android.
 */
data class UserCommand(val phrase: String, val line: String) {
    fun encode(): String = clean(phrase) + SEP + clean(line)

    companion object {
        const val SEP = "\u001F"
        fun clean(s: String) = s.replace(SEP, " ").replace("\n", " ").trim()
        fun decode(raw: String): UserCommand? {
            val parts = raw.split(SEP)
            if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) return null
            return UserCommand(parts[0], parts[1])
        }
    }
}

class UserCommands(private val file: File) {

    fun all(): List<UserCommand> = runCatching {
        if (!file.exists()) emptyList()
        else file.readLines().mapNotNull { UserCommand.decode(it) }
    }.getOrDefault(emptyList())

    fun save(command: UserCommand): Boolean = runCatching {
        val kept = all().filterNot { Words.norm(it.phrase) == Words.norm(command.phrase) }
        file.parentFile?.mkdirs()
        file.writeText((kept + command).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(phrase: String): Boolean = runCatching {
        val kept = all().filterNot { Words.norm(it.phrase) == Words.norm(phrase) }
        file.writeText(kept.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    /** The command line for an exact taught phrase, or null. Whole-sentence match only. */
    fun match(spoken: String): String? {
        val said = Words.norm(spoken)
        if (said.isBlank()) return null
        return all().firstOrNull { Words.norm(it.phrase) == said }?.line
    }

    companion object {
        /** «لما أقول X اعمل Y» / «when I say X, do Y» — the teaching sentence itself. */
        private val teaching = Regex(
            "^(?:لما|لو|اما|when)\\s+(?:اقول|أقول|بقول|i say)\\s+(.+?)\\s+(?:اعمل|أعمل|نفذ|شغل|do|run)\\s+(.+)$",
        )

        fun parse(spoken: String): UserCommand? {
            val t = Words.norm(spoken)
            val m = teaching.matchEntire(t) ?: return null
            val phrase = m.groupValues[1].trim()
            val line = m.groupValues[2].trim()
            if (phrase.isBlank() || line.isBlank()) return null
            return UserCommand(phrase, line)
        }

        fun of(ctx: Context) = UserCommands(File(ctx.filesDir, "user_commands.txt"))
    }
}
