package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * Routines on disk: one small file per routine, the same way long memory is kept.
 *
 * A file the user deletes is gone for good, a routine that is never used is the first to go when the
 * list is full, and nothing here ever touches the network. Takes a directory so the rules can be tested
 * on the JVM without a device.
 */
class RoutineStore(private val dir: File) {

    /** Set by [save] when the list was full and an older routine made way. */
    var evicted: String? = null
        private set

    fun all(): List<Routine> = dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }
        ?.mapNotNull { read(it) }
        ?.sortedWith(compareByDescending<Routine> { it.lastUsed }.thenByDescending { it.createdAt })
        ?: emptyList()

    fun count(): Int = all().size

    fun get(id: String): Routine? = read(File(dir, "$id$SUFFIX"))

    /**
     * Writes the routine. At the limit, the least recently used one is removed first, and its name is
     * left in [evicted] so the screen can say which one made way instead of losing it silently.
     */
    fun save(routine: Routine): Boolean {
        evicted = null
        if (!dir.exists() && !dir.mkdirs()) return false
        val existing = all()
        if (existing.none { it.id == routine.id } && existing.size >= MAX) {
            val oldest = existing.lastOrNull() ?: return false
            delete(oldest.id)
            evicted = oldest.name
        }
        val file = File(dir, "${routine.id}$SUFFIX")
        return runCatching { file.writeText(routine.encode()) }.isSuccess
    }

    fun delete(id: String): Boolean {
        val file = File(dir, "$id$SUFFIX")
        return file.exists() && file.delete()
    }

    fun markUsed(id: String, now: Long = System.currentTimeMillis()): Boolean {
        val routine = get(id) ?: return false
        return save(routine.copy(lastUsed = now))
    }

    fun clear() {
        dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }?.forEach { it.delete() }
    }

    private fun read(file: File): Routine? = runCatching {
        if (!file.exists()) null else Routine.decode(file.readText())
    }.getOrNull()

    companion object {
        const val MAX = 30
        const val SUFFIX = ".routine"
        fun of(ctx: Context) = RoutineStore(File(ctx.filesDir, "routines"))
    }
}
