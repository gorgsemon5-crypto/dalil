package com.youssefhossam.dalil

/**
 * The difference between two looks at the same screen, in the few words a model actually needs.
 *
 * Sending the whole element table on every step is what burns the quota: most of it is the same screen it
 * already saw. A [Snap] is the small, comparable form of one look, and [Delta] says what appeared, what
 * went, and what changed since the previous one — so a step costs a handful of lines instead of a page.
 *
 * Pure Kotlin: the diff is unit tested on hand-built screens, and the Android reader only has to fill a Snap.
 */
data class SnapItem(
    val label: String,
    val value: String = "",
    val viewId: String = "",
    val role: String = "",
    val bounds: String = "",
    val editable: Boolean = false,
    /** The parent chain, three levels deep, as recorded when a routine step was captured. */
    val path: String = "",
) {
    /** The identity used to follow one control across two looks: its id if it has one, else its label. */
    val key: String get() = when {
        viewId.isNotBlank() -> "id:$viewId"
        label.isNotBlank() -> "t:$label"
        else -> "b:$bounds"
    }

    /** The short name used when this control is mentioned in a diff. */
    fun describe(): String = (label.ifBlank { role.ifBlank { viewId } }).take(40)
}

data class Snap(val pkg: String = "", val items: List<SnapItem> = emptyList()) {

    data class Changed(val before: SnapItem, val after: SnapItem)

    data class Delta(
        val appeared: List<SnapItem>,
        val gone: List<SnapItem>,
        val changed: List<Changed>,
        val sameScreen: Boolean,
        val appChanged: Boolean,
    ) {
        val empty: Boolean get() = appeared.isEmpty() && gone.isEmpty() && changed.isEmpty() && !appChanged

        /** What goes to the model instead of the full table: a few lines, or one line saying nothing moved. */
        fun summary(maxEach: Int = 8): String {
            if (appChanged) return "the screen moved to another app"
            if (empty) return "nothing changed on screen"
            val parts = ArrayList<String>()
            if (appeared.isNotEmpty()) {
                parts += "appeared: " + appeared.take(maxEach).joinToString(", ") { it.describe() }
            }
            if (gone.isNotEmpty()) {
                parts += "gone: " + gone.take(maxEach).joinToString(", ") { it.describe() }
            }
            if (changed.isNotEmpty()) {
                parts += "changed: " + changed.take(maxEach).joinToString(", ") {
                    if (it.before.value != it.after.value) "${it.after.describe()}: «${it.before.value}» -> «${it.after.value}»"
                    else it.after.describe()
                }
            }
            return parts.joinToString(" · ")
        }

        /** True when an action did nothing at all, which is the signal to stop repeating it. */
        fun nothingHappened(): Boolean = !appChanged && appeared.isEmpty() && gone.isEmpty() && changed.isEmpty()
    }

    fun hash(): Int {
        val sb = StringBuilder(pkg)
        for (i in items) sb.append('|').append(i.key).append('=').append(i.value).append(':').append(i.label)
        return sb.toString().hashCode()
    }

    /** What changed from this look to [next]. */
    fun diffTo(next: Snap): Delta {
        if (pkg.isNotEmpty() && next.pkg.isNotEmpty() && pkg != next.pkg) {
            return Delta(emptyList(), emptyList(), emptyList(), sameScreen = false, appChanged = true)
        }
        val before = items.associateBy { it.key }
        val after = next.items.associateBy { it.key }
        val appeared = next.items.filter { it.key !in before }
        val gone = items.filter { it.key !in after }
        val changed = ArrayList<Changed>()
        for ((key, old) in before) {
            val new = after[key] ?: continue
            if (old.label != new.label || old.value != new.value || old.bounds != new.bounds) changed += Changed(old, new)
        }
        val same = appeared.isEmpty() && gone.isEmpty() && changed.isEmpty()
        return Delta(appeared, gone, changed, sameScreen = same, appChanged = false)
    }

    companion object {
        /** Keeps only the controls and labels worth spending tokens on, and caps the list. */
        fun of(pkg: String, items: List<SnapItem>, limit: Int = 60): Snap {
            val useful = items.filter { it.label.isNotBlank() || it.value.isNotBlank() || it.editable }
            return Snap(pkg, useful.take(limit))
        }
    }
}
