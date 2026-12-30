package com.youssefhossam.dalil

import java.io.File

/**
 * The request being worked on, kept outside the session.
 *
 * A live session is replaced on its own, and a paused request used to live only in memory: after a renewal
 * or a restart the user had to say the whole thing again. This is the request and the steps it already
 * took, written down, so work continues from where it stopped instead of from the beginning.
 */
data class RequestState(
    val text: String,
    val steps: List<String> = emptyList(),
    val paused: Boolean = false,
) {
    fun encode(): String = buildString {
        append(if (paused) "P" else "R").append('\n')
        append(RequestState.clean(text)).append('\n')
        steps.takeLast(MAX_STEPS).forEach { append(RequestState.clean(it)).append('\n') }
    }

    companion object {
        const val MAX_STEPS = 40
        const val SEP = "\n"

        fun clean(s: String) = s.replace('\n', ' ').trim()

        fun decode(raw: String): RequestState? {
            val lines = raw.split('\n')
            if (lines.size < 2) return null
            val text = lines[1].trim()
            if (text.isEmpty()) return null
            return RequestState(
                text = text,
                steps = lines.drop(2).map { it.trim() }.filter { it.isNotEmpty() },
                paused = lines[0].trim() == "P",
            )
        }
    }
}

/** One file, one request: the one in flight or the one that was paused. */
class RequestStore(private val file: File) {

    fun current(): RequestState? = runCatching {
        if (!file.exists()) null else RequestState.decode(file.readText())
    }.getOrNull()

    fun save(state: RequestState): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.writeText(state.encode())
        true
    }.getOrDefault(false)

    /** A step that already ran, so a resumed request does not repeat it. */
    fun step(text: String): Boolean {
        val now = current() ?: return false
        if (text.isBlank()) return true
        return save(now.copy(steps = (now.steps + RequestState.clean(text)).takeLast(RequestState.MAX_STEPS)))
    }

    /** Kept for later: the request stays, marked so «كمّل» can find it after a restart. */
    fun pause(): Boolean {
        val now = current() ?: return false
        return save(now.copy(paused = true))
    }

    fun clear(): Boolean = runCatching {
        if (file.exists()) file.delete() else true
    }.getOrDefault(false)

    companion object {
        fun of(context: android.content.Context) = RequestStore(File(context.filesDir, "request_state.txt"))
    }
}
