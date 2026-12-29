package com.youssefhossam.dalil

/**
 * Finds the control a recorded step meant, on the screen as it looks now.
 *
 * Signals are weighted so a moved button still matches by its id, a renamed button still matches by its
 * place in the tree, and a step that matches nothing stops the routine instead of tapping a guess. Two
 * matches that are too close to call are reported as a tie and handed back to the user — never resolved
 * by picking one.
 */
object RoutineMatcher {

    const val MIN_SCORE = 0.6
    const val MIN_SIGNALS = 2
    const val TIE_MARGIN = 0.1

    data class Hit(val item: SnapItem, val score: Double, val signals: Int)

    data class Result(val hit: Hit?, val tie: List<Hit> = emptyList(), val reason: String = "") {
        val ok: Boolean get() = hit != null && tie.isEmpty()
        val ambiguous: Boolean get() = hit != null && tie.isNotEmpty()
    }

    fun score(step: RoutineStep, item: SnapItem): Hit {
        var total = 0.0
        var signals = 0

        if (step.viewId.isNotBlank() && sameId(step.viewId, item.viewId)) {
            total += 0.45
            signals++
        }
        val wanted = ElementMatcher.normalize(step.label)
        val seen = ElementMatcher.normalize(item.label)
        if (wanted.isNotBlank() && wanted == seen) {
            total += 0.30
            signals++
        }
        if (step.role.isNotBlank() && step.role.equals(item.role, ignoreCase = true)) {
            total += 0.10
            signals++
        }
        if (step.path.isNotBlank() && item.path.isNotBlank() && samePath(step.path, item.path)) {
            total += 0.15
            signals++
        }
        return Hit(item, total, signals)
    }

    fun find(step: RoutineStep, snap: Snap): Result {
        val scored = snap.items
            .map { score(step, it) }
            .filter { it.signals >= MIN_SIGNALS && it.score >= MIN_SCORE }
            .sortedByDescending { it.score }
        val best = scored.firstOrNull()
            ?: return Result(null, reason = "مفيش عنصر بيطابق «${step.goal}» على الشاشة دي")
        val rivals = scored.drop(1).filter { best.score - it.score < TIE_MARGIN }
        return if (rivals.isEmpty()) Result(best) else Result(best, rivals)
    }

    private fun sameId(recorded: String, seen: String): Boolean {
        if (seen.isBlank()) return false
        if (recorded == seen) return true
        return recorded.substringAfterLast('/') == seen.substringAfterLast('/') &&
            recorded.substringAfterLast('/').isNotBlank()
    }

    /** The parent chain recorded at capture time against the bounds path the snapshot carries. */
    private fun samePath(recorded: String, seen: String): Boolean {
        val a = recorded.split('>').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val b = seen.split('>').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (a.isEmpty() || b.isEmpty()) return false
        return a.takeLast(3) == b.takeLast(3)
    }
}
