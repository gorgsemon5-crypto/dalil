package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * «امسح كل حاجة»: one button that takes Dalil back to knowing nothing about the user.
 *
 * The list is written down here, in one place, so nothing is left behind by accident: what it learned
 * about the phone, the screens it remembered, how the user writes, the routines, the standing tasks, the
 * promises it is watching, and the log of what it did. It is asked for once, with a confirmation, and it
 * never touches the user's own apps or files.
 */
object Wipe {

    /** Every file Dalil wrote about the user. A directory name is removed whole. */
    val files = listOf(
        "long_memory.txt",
        "macros.json",
        "app_notes.json",
        "place_watches.tsv",
        "smart_watches.tsv",
        "device_watches.txt",
        "standing_tasks.txt",
        "auto_replies.txt",
        "user_commands.txt",
        "style_samples.txt",
        "seen_screens.tsv",
        "study.txt",
        "action_log.tsv",
        "routines",
        "stt",
    )

    /** Deletes them and says how many were there. Safe to run twice. */
    fun all(context: Context): Int {
        var removed = 0
        for (name in files) {
            val f = File(context.filesDir, name)
            if (!f.exists()) continue
            val gone = runCatching { f.deleteRecursively() }.getOrDefault(false)
            if (gone) removed++
        }
        return removed
    }
}
